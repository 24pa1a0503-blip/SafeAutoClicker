package com.safeautoclicker.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.safeautoclicker.app.R
import com.safeautoclicker.app.data.ConfigRepository
import com.safeautoclicker.app.databinding.ActivityMainBinding
import com.safeautoclicker.app.model.AppSettings
import com.safeautoclicker.app.model.ClickMode
import com.safeautoclicker.app.model.MAX_DURATION_MS
import com.safeautoclicker.app.model.MIN_HOLD_MS
import com.safeautoclicker.app.model.MIN_INTERVAL_MS
import com.safeautoclicker.app.model.MIN_SWIPE_MS
import com.safeautoclicker.app.service.AutoClickerService
import com.safeautoclicker.app.util.PermissionUtils

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: ConfigRepository
    private lateinit var profileAdapter: ProfileAdapter

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshStatusUi() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repository = ConfigRepository(this)

        setupProfilesList()
        setupPermissionRows()
        setupModeButtons()
        setupSettingsForm()

        binding.btnHelp.setOnClickListener { showHelpDialog() }
        binding.btnImportProfile.setOnClickListener { showImportDialog() }

        AutoClickerService.onStateChanged = {
            runOnUiThread {
                refreshStatusUi()
                refreshProfiles()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatusUi()
        refreshProfiles()
    }

    override fun onDestroy() {
        if (AutoClickerService.onStateChanged != null) {
            AutoClickerService.onStateChanged = null
        }
        super.onDestroy()
    }

    private fun setupProfilesList() {
        profileAdapter = ProfileAdapter(
            onLoad = { profile ->
                val service = ensureReadyService() ?: return@ProfileAdapter
                service.launchProfile(profile)
                Toast.makeText(this, "Loaded \"${profile.name}\"", Toast.LENGTH_SHORT).show()
                refreshStatusUi()
            },
            onCopyJson = { profile ->
                val json = repository.exportProfileToJson(profile)
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SafeAutoClicker Profile", json))
                Toast.makeText(this, "Copied JSON for \"${profile.name}\"", Toast.LENGTH_SHORT).show()
            },
            onDelete = { profile ->
                MaterialAlertDialogBuilder(this)
                    .setTitle("Delete profile?")
                    .setMessage("Remove \"${profile.name}\" permanently?")
                    .setPositiveButton("Delete") { _, _ ->
                        repository.deleteProfile(profile.id)
                        refreshProfiles()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        )
        binding.recyclerProfiles.layoutManager = LinearLayoutManager(this)
        binding.recyclerProfiles.adapter = profileAdapter
    }

    private fun setupPermissionRows() {
        binding.rowOverlayPerm.setOnClickListener {
            PermissionUtils.openOverlaySettings(this)
        }

        binding.rowAccessibilityPerm.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.perm_accessibility)
                .setMessage(R.string.accessibility_dialog_msg)
                .setPositiveButton("Open Settings") { _, _ ->
                    PermissionUtils.openAccessibilitySettings(this)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        binding.rowNotifPerm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !PermissionUtils.hasNotificationPermission(this)
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                Toast.makeText(this, "Notification permission already granted", Toast.LENGTH_SHORT).show()
            }
        }

        binding.rowBatteryPerm.setOnClickListener {
            PermissionUtils.openBatteryOptimizationSettings(this)
        }
    }

    private fun setupModeButtons() {
        binding.btnEnableSingle.setOnClickListener {
            val service = ensureReadyService() ?: return@setOnClickListener
            service.launchMode(ClickMode.SINGLE)
            refreshStatusUi()
        }
        binding.btnEnableMulti.setOnClickListener {
            val service = ensureReadyService() ?: return@setOnClickListener
            service.launchMode(ClickMode.MULTI)
            refreshStatusUi()
        }
        binding.btnStopOverlay.setOnClickListener {
            AutoClickerService.instance?.hideOverlay()
            refreshStatusUi()
        }
    }

    private fun setupSettingsForm() {
        val current = repository.loadSettings()
        binding.editDefaultInterval.setText(current.defaultIntervalMs.toString())
        binding.editDefaultHold.setText(current.defaultHoldMs.toString())
        binding.editDefaultSwipe.setText(current.defaultSwipeMs.toString())
        binding.switchVolumeStop.isChecked = current.volumeDownStop

        binding.seekTargetSize.progress = (current.targetSizeDp - 40).coerceIn(0, 32)
        binding.txtTargetSize.text = getString(R.string.setting_target_size) + ": ${current.targetSizeDp} dp"
        binding.seekTargetSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val dpVal = 40 + progress
                binding.txtTargetSize.text = getString(R.string.setting_target_size) + ": $dpVal dp"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val opacityProgress = ((current.targetOpacity - 0.4f) * 100f).toInt().coerceIn(0, 60)
        binding.seekTargetOpacity.progress = opacityProgress
        binding.txtTargetOpacity.text =
            getString(R.string.setting_opacity) + ": ${(current.targetOpacity * 100).toInt()}%"
        binding.seekTargetOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = 40 + progress
                binding.txtTargetOpacity.text = getString(R.string.setting_opacity) + ": $pct%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.btnSaveDefaults.setOnClickListener {
            val interval = binding.editDefaultInterval.text?.toString()?.toLongOrNull() ?: 300L
            val hold = binding.editDefaultHold.text?.toString()?.toLongOrNull() ?: 50L
            val swipe = binding.editDefaultSwipe.text?.toString()?.toLongOrNull() ?: 350L
            val sizeDp = 40 + binding.seekTargetSize.progress
            val opacity = (40 + binding.seekTargetOpacity.progress) / 100f

            val updated = AppSettings(
                defaultIntervalMs = interval.coerceAtLeast(MIN_INTERVAL_MS),
                defaultHoldMs = hold.coerceIn(MIN_HOLD_MS, MAX_DURATION_MS),
                defaultSwipeMs = swipe.coerceIn(MIN_SWIPE_MS, MAX_DURATION_MS),
                targetSizeDp = sizeDp,
                targetOpacity = opacity,
                volumeDownStop = binding.switchVolumeStop.isChecked
            )
            repository.saveSettings(updated)
            AutoClickerService.instance?.reloadSettings()

            binding.editDefaultInterval.setText(updated.defaultIntervalMs.toString())
            binding.editDefaultHold.setText(updated.defaultHoldMs.toString())
            binding.editDefaultSwipe.setText(updated.defaultSwipeMs.toString())
            Toast.makeText(this, "Defaults saved", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshStatusUi() {
        updateBadge(binding.badgeOverlay, PermissionUtils.canDrawOverlays(this))
        updateBadge(binding.badgeAccessibility, PermissionUtils.isAccessibilityEnabled(this))
        updateBadge(binding.badgeNotif, PermissionUtils.hasNotificationPermission(this))
        updateBadge(binding.badgeBattery, PermissionUtils.isIgnoringBatteryOptimizations(this))

        val overlayVisible = AutoClickerService.instance?.isOverlayShowing() == true
        binding.btnStopOverlay.visibility = if (overlayVisible) View.VISIBLE else View.GONE
    }

    private fun updateBadge(badge: TextView, granted: Boolean) {
        if (granted) {
            badge.setText(R.string.status_granted)
            badge.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            badge.setBackgroundResource(R.drawable.bg_badge_ok)
        } else {
            badge.setText(R.string.status_needed)
            badge.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            badge.setBackgroundResource(R.drawable.bg_badge_warn)
        }
    }

    private fun refreshProfiles() {
        val list = repository.loadProfiles()
        profileAdapter.submitList(list)
        binding.txtProfilesEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun ensureReadyService(): AutoClickerService? {
        if (!PermissionUtils.canDrawOverlays(this) || !PermissionUtils.isAccessibilityEnabled(this)) {
            Toast.makeText(this, R.string.error_enable_permissions, Toast.LENGTH_LONG).show()
            return null
        }
        val service = AutoClickerService.instance
        if (service == null) {
            Toast.makeText(this, R.string.error_service_not_ready, Toast.LENGTH_LONG).show()
            return null
        }
        return service
    }

    private fun showImportDialog() {
        val input = EditText(this).apply {
            hint = "Paste exported profile JSON here"
            minLines = 4
            setPadding(40, 24, 40, 24)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Import Profile JSON")
            .setView(input)
            .setPositiveButton("Import") { _, _ ->
                val text = input.text?.toString().orEmpty()
                val imported = repository.importProfileFromJson(text)
                if (imported != null) {
                    Toast.makeText(this, "Imported \"${imported.name}\"", Toast.LENGTH_SHORT).show()
                    refreshProfiles()
                } else {
                    Toast.makeText(this, "Invalid profile JSON", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showHelpDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.help_title)
            .setMessage(R.string.help_body)
            .setPositiveButton("Got it", null)
            .show()
    }
}
