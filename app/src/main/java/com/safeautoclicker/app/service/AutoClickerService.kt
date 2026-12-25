package com.safeautoclicker.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.safeautoclicker.app.R
import com.safeautoclicker.app.SafeClickerApp
import com.safeautoclicker.app.data.ConfigRepository
import com.safeautoclicker.app.model.ActionType
import com.safeautoclicker.app.model.AppSettings
import com.safeautoclicker.app.model.ClickMode
import com.safeautoclicker.app.model.ClickProfile
import com.safeautoclicker.app.model.MAX_DURATION_MS
import com.safeautoclicker.app.model.MIN_HOLD_MS
import com.safeautoclicker.app.model.MIN_INTERVAL_MS
import com.safeautoclicker.app.model.MIN_SWIPE_MS
import com.safeautoclicker.app.model.StopCondition
import com.safeautoclicker.app.overlay.OverlayManager
import com.safeautoclicker.app.ui.MainActivity
import com.safeautoclicker.app.util.PermissionUtils

class AutoClickerService : AccessibilityService() {

    private lateinit var repository: ConfigRepository
    private lateinit var overlayManager: OverlayManager
    private val handler = Handler(Looper.getMainLooper())

    private var settings = AppSettings()
    private var isRunning = false
    private var currentStepIndex = 0
    private var completedCycles = 0
    private var totalExecuted = 0
    private var runStartElapsedMs = 0L
    private var stopReceiverRegistered = false

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_STOP) {
                stopClicking()
            }
        }
    }

    private val nextStepRunnable = Runnable { executeNextStep() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        repository = ConfigRepository(this)
        settings = repository.loadSettings()
        overlayManager = OverlayManager(
            context = this,
            onTogglePlay = {
                if (isRunning) stopClicking() else startClicking()
            },
            onSaveProfile = { profile ->
                repository.saveProfile(profile)
                onStateChanged?.invoke()
            },
            onCloseOverlay = {
                hideOverlay()
            }
        )

        if (!stopReceiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                stopReceiver,
                IntentFilter(ACTION_STOP),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            stopReceiverRegistered = true
        }

        instance = this
        onStateChanged?.invoke()
    }

    /**
     * Intentionally a no-op. canRetrieveWindowContent is false in accessibility_service_config.xml,
     * so this service cannot read screen text, OTPs, passwords, or app contents.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        stopClicking()
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event != null &&
            isRunning &&
            settings.volumeDownStop &&
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN &&
            event.action == KeyEvent.ACTION_DOWN
        ) {
            stopClicking()
            Toast.makeText(this, "Auto Clicker stopped (Volume Down)", Toast.LENGTH_SHORT).show()
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    fun isOverlayShowing(): Boolean = ::overlayManager.isInitialized && overlayManager.isShowing()

    fun isClickingActive(): Boolean = isRunning

    fun reloadSettings() {
        if (::repository.isInitialized) {
            settings = repository.loadSettings()
        }
    }

    fun launchMode(mode: ClickMode) {
        if (!::overlayManager.isInitialized) return
        stopClicking()
        settings = repository.loadSettings()
        repository.saveLastMode(mode)
        val profile = ClickProfile(
            name = if (mode == ClickMode.SINGLE) "Single Target" else "Multi Sequence",
            mode = mode
        )
        overlayManager.show(profile, settings)
        onStateChanged?.invoke()
    }

    fun launchProfile(profile: ClickProfile) {
        if (!::overlayManager.isInitialized) return
        stopClicking()
        settings = repository.loadSettings()
        overlayManager.show(profile.deepCopy(), settings)
        onStateChanged?.invoke()
    }

    fun hideOverlay() {
        stopClicking()
        if (::overlayManager.isInitialized) {
            overlayManager.hide()
        }
        onStateChanged?.invoke()
    }

    fun startClicking() {
        val profile = overlayManager.getCurrentProfile() ?: return
        if (profile.steps.isEmpty() || isRunning) return

        isRunning = true
        currentStepIndex = 0
        completedCycles = 0
        totalExecuted = 0
        runStartElapsedMs = SystemClock.elapsedRealtime()

        overlayManager.updateRunningState(true, 0)
        updateNotification(0)
        onStateChanged?.invoke()

        // Wait briefly so WindowManager applies FLAG_NOT_TOUCHABLE to target markers first.
        handler.removeCallbacks(nextStepRunnable)
        handler.postDelayed(nextStepRunnable, 80L)
    }

    fun stopClicking() {
        val wasRunning = isRunning
        isRunning = false
        handler.removeCallbacks(nextStepRunnable)

        if (::overlayManager.isInitialized && overlayManager.isShowing()) {
            overlayManager.highlightStep(-1)
            overlayManager.updateRunningState(false, totalExecuted)
        }
        cancelNotification()
        if (wasRunning) {
            onStateChanged?.invoke()
        }
    }

    private fun executeNextStep() {
        if (!isRunning) return
        val profile = overlayManager.getCurrentProfile() ?: run {
            stopClicking()
            return
        }
        if (profile.steps.isEmpty()) {
            stopClicking()
            return
        }

        // Check time-based stop condition
        if (profile.stopCondition == StopCondition.DURATION_SECONDS) {
            val elapsedMs = SystemClock.elapsedRealtime() - runStartElapsedMs
            if (elapsedMs >= profile.runDurationSeconds * 1000L) {
                Toast.makeText(this, "Finished (${profile.runDurationSeconds}s)", Toast.LENGTH_SHORT).show()
                stopClicking()
                return
            }
        }

        val stepIdx = currentStepIndex
        val step = profile.steps[stepIdx]
        val (screenW, screenH) = overlayManager.getScreenSize()

        val startX = step.x.coerceIn(1f, (screenW - 1).toFloat())
        val startY = step.y.coerceIn(1f, (screenH - 1).toFloat())

        val path = Path().apply {
            moveTo(startX, startY)
            if (step.type == ActionType.SWIPE) {
                val endX = step.endX.coerceIn(1f, (screenW - 1).toFloat())
                val endY = step.endY.coerceIn(1f, (screenH - 1).toFloat())
                lineTo(endX, endY)
            }
        }

        val duration = if (step.type == ActionType.SWIPE) {
            step.durationMs.coerceIn(MIN_SWIPE_MS, MAX_DURATION_MS)
        } else {
            step.durationMs.coerceIn(MIN_HOLD_MS, MAX_DURATION_MS)
        }

        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
            .build()

        overlayManager.highlightStep(stepIdx)

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onGestureFinished(profile, step.delayAfterMs, wasCancelled = false)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onGestureFinished(profile, step.delayAfterMs.coerceAtLeast(100L), wasCancelled = true)
                }
            },
            handler
        )

        if (!dispatched) {
            handler.postDelayed(nextStepRunnable, 150L)
        }
    }

    private fun onGestureFinished(profile: ClickProfile, delayAfterMs: Long, wasCancelled: Boolean) {
        if (!isRunning) return

        if (!wasCancelled) {
            totalExecuted++
            overlayManager.updateCount(totalExecuted)
            if (totalExecuted == 1 || totalExecuted % 5 == 0) {
                updateNotification(totalExecuted)
            }
        }

        currentStepIndex++
        if (currentStepIndex >= profile.steps.size) {
            currentStepIndex = 0
            completedCycles++
            if (profile.stopCondition == StopCondition.REPEAT_COUNT &&
                completedCycles >= profile.repeatCount
            ) {
                Toast.makeText(
                    this,
                    "Completed ${profile.repeatCount} cycles ($totalExecuted actions)",
                    Toast.LENGTH_SHORT
                ).show()
                stopClicking()
                return
            }
        }

        if (profile.stopCondition == StopCondition.DURATION_SECONDS) {
            val elapsedMs = SystemClock.elapsedRealtime() - runStartElapsedMs
            if (elapsedMs >= profile.runDurationSeconds * 1000L) {
                Toast.makeText(this, "Finished (${profile.runDurationSeconds}s)", Toast.LENGTH_SHORT).show()
                stopClicking()
                return
            }
        }

        handler.postDelayed(nextStepRunnable, delayAfterMs.coerceAtLeast(MIN_INTERVAL_MS))
    }

    private fun updateNotification(count: Int) {
        if (!PermissionUtils.hasNotificationPermission(this)) return

        val stopIntent = Intent(ACTION_STOP).setPackage(packageName)
        val stopPendingIntent = PendingIntent.getBroadcast(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPendingIntent = PendingIntent.getActivity(
            this,
            2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, SafeClickerApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_target)
            .setContentTitle(getString(R.string.notif_running_title))
            .setContentText("Actions performed: $count")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                R.drawable.ic_pause,
                getString(R.string.notif_action_stop),
                stopPendingIntent
            )
            .build()

        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(SafeClickerApp.NOTIFICATION_ID, notification)
        }
    }

    private fun cancelNotification() {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(SafeClickerApp.NOTIFICATION_ID)
        }
    }

    private fun cleanup() {
        stopClicking()
        if (::overlayManager.isInitialized) {
            overlayManager.hide()
        }
        if (stopReceiverRegistered) {
            runCatching { unregisterReceiver(stopReceiver) }
            stopReceiverRegistered = false
        }
        if (instance === this) {
            instance = null
        }
        onStateChanged?.invoke()
    }

    companion object {
        const val ACTION_STOP = "com.safeautoclicker.app.ACTION_STOP"

        @Volatile
        var instance: AutoClickerService? = null
            private set

        var onStateChanged: (() -> Unit)? = null
    }
}
