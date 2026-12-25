package com.safeautoclicker.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.safeautoclicker.app.R
import com.safeautoclicker.app.model.ActionType
import com.safeautoclicker.app.model.AppSettings
import com.safeautoclicker.app.model.ClickMode
import com.safeautoclicker.app.model.ClickProfile
import com.safeautoclicker.app.model.ClickStep
import kotlin.math.hypot

class OverlayManager(
    private val context: Context,
    private val onTogglePlay: () -> Unit,
    private val onSaveProfile: (ClickProfile) -> Unit,
    private val onCloseOverlay: () -> Unit
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var controlBarView: View? = null
    private var controlBarParams: WindowManager.LayoutParams? = null
    private var playPauseBtn: ImageButton? = null
    private var visibilityBtn: ImageButton? = null
    private var statusCountText: TextView? = null

    private var swipeConnectorView: SwipeConnectorView? = null
    private val markerViews = mutableListOf<TargetMarkerView>()
    private val markerParams = mutableMapOf<TargetMarkerView, WindowManager.LayoutParams>()

    private var activeProfile: ClickProfile? = null
    private var settings: AppSettings = AppSettings()
    private var targetsHidden = false
    private var isRunning = false

    fun isShowing(): Boolean = controlBarView != null

    fun show(profile: ClickProfile, appSettings: AppSettings) {
        hide()
        settings = appSettings
        activeProfile = profile

        val (screenW, screenH) = getScreenSize()
        if (profile.steps.isEmpty()) {
            profile.steps.add(
                ClickStep(
                    type = ActionType.TAP,
                    x = screenW / 2f,
                    y = screenH / 2f,
                    delayAfterMs = settings.defaultIntervalMs,
                    durationMs = settings.defaultHoldMs
                )
            )
        }

        targetsHidden = false
        isRunning = false

        addSwipeConnector()
        rebuildMarkers()
        addControlBar(screenH)
        updateRunningState(false, 0)
    }

    fun hide() {
        removeMarkers()
        swipeConnectorView?.let { safeRemoveView(it) }
        swipeConnectorView = null
        controlBarView?.let { safeRemoveView(it) }
        controlBarView = null
        controlBarParams = null
        playPauseBtn = null
        visibilityBtn = null
        statusCountText = null
    }

    fun getCurrentProfile(): ClickProfile? = activeProfile

    fun getScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
    }

    /**
     * When running, target markers become click-through (FLAG_NOT_TOUCHABLE) so injected gestures
     * pass straight through to the app underneath instead of hitting our marker views.
     */
    fun updateRunningState(running: Boolean, executedCount: Int) {
        isRunning = running
        playPauseBtn?.apply {
            setImageResource(if (running) R.drawable.ic_pause else R.drawable.ic_play)
            setColorFilter(
                ContextCompat.getColor(
                    context,
                    if (running) R.color.brand_accent else R.color.status_ok
                )
            )
        }
        statusCountText?.text = executedCount.toString()

        val markerAlpha = when {
            targetsHidden -> 0f
            running -> 0.30f
            else -> settings.targetOpacity
        }

        for (view in markerViews) {
            view.isInteractive = !running && !targetsHidden
            view.alpha = markerAlpha
            val params = markerParams[view] ?: continue
            params.flags = if (running || targetsHidden) {
                baseTargetFlags() or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                baseTargetFlags()
            }
            safeUpdateLayout(view, params)
        }
        swipeConnectorView?.alpha = if (targetsHidden) 0f else if (running) 0.25f else 0.9f
    }

    fun updateCount(executedCount: Int) {
        statusCountText?.text = executedCount.toString()
    }

    fun highlightStep(stepIndex: Int) {
        for (view in markerViews) {
            view.isPulsing = (view.stepIndex == stepIndex)
        }
    }

    private fun addSwipeConnector() {
        val view = SwipeConnectorView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        safeAddView(view, params)
        swipeConnectorView = view
    }

    private fun rebuildMarkers() {
        removeMarkers()
        val profile = activeProfile ?: return
        val sizePx = dp(settings.targetSizeDp)
        val half = sizePx / 2f

        profile.steps.forEachIndexed { index, step ->
            if (step.type == ActionType.TAP) {
                addMarker(index, MarkerKind.TAP, step.x, step.y, sizePx, half) { nx, ny ->
                    step.x = nx
                    step.y = ny
                }
            } else {
                addMarker(index, MarkerKind.SWIPE_START, step.x, step.y, sizePx, half) { nx, ny ->
                    step.x = nx
                    step.y = ny
                    swipeConnectorView?.invalidate()
                }
                addMarker(index, MarkerKind.SWIPE_END, step.endX, step.endY, sizePx, half) { nx, ny ->
                    step.endX = nx
                    step.endY = ny
                    swipeConnectorView?.invalidate()
                }
            }
        }
        swipeConnectorView?.updateSteps(profile.steps)
        updateRunningState(isRunning, statusCountText?.text?.toString()?.toIntOrNull() ?: 0)
    }

    private fun addMarker(
        stepIndex: Int,
        kind: MarkerKind,
        centerX: Float,
        centerY: Float,
        sizePx: Int,
        half: Float,
        onPositionChanged: (Float, Float) -> Unit
    ) {
        val profile = activeProfile ?: return
        val marker = TargetMarkerView(
            context = context,
            stepIndex = stepIndex,
            kind = kind,
            centerX = centerX,
            centerY = centerY,
            onMove = { newX, newY ->
                val (w, h) = getScreenSize()
                val cx = newX.coerceIn(1f, (w - 1).toFloat())
                val cy = newY.coerceIn(1f, (h - 1).toFloat())
                onPositionChanged(cx, cy)
                markerParams.entries.find { it.key.stepIndex == stepIndex && it.key.kind == kind }
                    ?.let { (v, p) ->
                        v.centerX = cx
                        v.centerY = cy
                        p.x = (cx - half).toInt()
                        p.y = (cy - half).toInt()
                        safeUpdateLayout(v, p)
                    }
            },
            onTapMarker = {
                if (isRunning) return@TargetMarkerView
                val step = profile.steps.getOrNull(stepIndex) ?: return@TargetMarkerView
                OverlayDialogs.showStepEditor(
                    context = context,
                    stepIndex = stepIndex,
                    step = step,
                    canDelete = profile.mode == ClickMode.MULTI && profile.steps.size > 1,
                    onSave = { rebuildMarkers() },
                    onDelete = {
                        if (profile.steps.size > 1) {
                            profile.steps.removeAt(stepIndex)
                            rebuildMarkers()
                        }
                    }
                )
            }
        )

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType(),
            baseTargetFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (centerX - half).toInt()
            y = (centerY - half).toInt()
        }

        markerViews.add(marker)
        markerParams[marker] = params
        safeAddView(marker, params)
    }

    private fun removeMarkers() {
        for (v in markerViews) {
            safeRemoveView(v)
        }
        markerViews.clear()
        markerParams.clear()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addControlBar(screenHeight: Int) {
        val profile = activeProfile ?: return
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_overlay_bar)
            val padH = dp(4)
            val padV = dp(8)
            setPadding(padH, padV, padH, padV)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // Drag handle
        val handle = ImageView(context).apply {
            setImageResource(R.drawable.ic_drag)
            val p = dp(4)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(26))
        }
        bar.addView(handle)

        // Play / Pause button
        val playBtn = makeBarButton(R.drawable.ic_play, "Play / Pause") {
            onTogglePlay()
        }
        playPauseBtn = playBtn
        bar.addView(playBtn)

        // Live click counter badge
        val counter = TextView(context).apply {
            text = "0"
            setTextColor(Color.WHITE)
            textSize = 10f
            gravity = Gravity.CENTER
            setPadding(0, dp(1), 0, dp(3))
        }
        statusCountText = counter
        bar.addView(counter)

        // Multi-mode action buttons
        if (profile.mode == ClickMode.MULTI) {
            bar.addView(makeBarButton(R.drawable.ic_add, "Add Tap") {
                if (isRunning) {
                    Toast.makeText(context, "Pause first to add targets", Toast.LENGTH_SHORT).show()
                    return@makeBarButton
                }
                val (w, h) = getScreenSize()
                val offset = (profile.steps.size % 5) * dp(24)
                profile.steps.add(
                    ClickStep(
                        type = ActionType.TAP,
                        x = (w / 2f) + offset - dp(48),
                        y = (h / 2f) + offset - dp(48),
                        delayAfterMs = settings.defaultIntervalMs,
                        durationMs = settings.defaultHoldMs
                    )
                )
                rebuildMarkers()
            })

            bar.addView(makeBarButton(R.drawable.ic_swipe, "Add Swipe") {
                if (isRunning) {
                    Toast.makeText(context, "Pause first to add swipes", Toast.LENGTH_SHORT).show()
                    return@makeBarButton
                }
                val (w, h) = getScreenSize()
                profile.steps.add(
                    ClickStep(
                        type = ActionType.SWIPE,
                        x = w * 0.5f,
                        y = h * 0.65f,
                        endX = w * 0.5f,
                        endY = h * 0.35f,
                        delayAfterMs = settings.defaultIntervalMs,
                        durationMs = settings.defaultSwipeMs
                    )
                )
                rebuildMarkers()
            })

            bar.addView(makeBarButton(R.drawable.ic_remove, "Remove Last") {
                if (isRunning) {
                    Toast.makeText(context, "Pause first to remove targets", Toast.LENGTH_SHORT).show()
                    return@makeBarButton
                }
                if (profile.steps.size > 1) {
                    profile.steps.removeAt(profile.steps.lastIndex)
                    rebuildMarkers()
                }
            })
        }

        // Toggle visibility button
        val visBtn = makeBarButton(R.drawable.ic_visibility, "Hide / Show Targets") {
            targetsHidden = !targetsHidden
            visibilityBtn?.setImageResource(
                if (targetsHidden) R.drawable.ic_visibility_off else R.drawable.ic_visibility
            )
            updateRunningState(isRunning, statusCountText?.text?.toString()?.toIntOrNull() ?: 0)
        }
        visibilityBtn = visBtn
        bar.addView(visBtn)

        // Settings button
        bar.addView(makeBarButton(R.drawable.ic_settings, "Settings") {
            if (isRunning) {
                Toast.makeText(context, "Pause first to edit settings", Toast.LENGTH_SHORT).show()
                return@makeBarButton
            }
            OverlayDialogs.showRunSettings(
                context = context,
                profile = profile,
                onApply = { rebuildMarkers() },
                onSaveProfile = { name ->
                    profile.name = name
                    onSaveProfile(profile.deepCopy())
                }
            )
        })

        // Close button
        bar.addView(makeBarButton(R.drawable.ic_close, "Close") {
            onCloseOverlay()
        })

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(10)
            y = (screenHeight / 4).coerceAtLeast(dp(80))
        }

        // Enable dragging the whole control bar via its handle
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && hypot(dx, dy) > touchSlop) dragging = true
                    if (dragging) {
                        params.x = (startX + dx).toInt().coerceAtLeast(0)
                        params.y = (startY + dy).toInt().coerceAtLeast(0)
                        safeUpdateLayout(bar, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    true
                }
                else -> false
            }
        }

        controlBarView = bar
        controlBarParams = params
        safeAddView(bar, params)
    }

    private fun makeBarButton(iconRes: Int, contentDesc: String, onClick: () -> Unit): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            contentDescription = contentDesc
            setBackgroundColor(Color.TRANSPARENT)
            setColorFilter(Color.WHITE)
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { onClick() }
        }
    }

    private fun baseTargetFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun safeAddView(view: View, params: WindowManager.LayoutParams) {
        runCatching { windowManager.addView(view, params) }
    }

    private fun safeUpdateLayout(view: View, params: WindowManager.LayoutParams) {
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun safeRemoveView(view: View) {
        runCatching { windowManager.removeView(view) }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
