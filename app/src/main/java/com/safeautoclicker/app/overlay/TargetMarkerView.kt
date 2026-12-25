package com.safeautoclicker.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.safeautoclicker.app.R
import kotlin.math.hypot

enum class MarkerKind {
    TAP,
    SWIPE_START,
    SWIPE_END
}

@SuppressLint("ViewConstructor")
class TargetMarkerView(
    context: Context,
    val stepIndex: Int,
    val kind: MarkerKind,
    var centerX: Float,
    var centerY: Float,
    private val onMove: (newX: Float, newY: Float) -> Unit,
    private val onTapMarker: () -> Unit
) : View(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var startCenterX = 0f
    private var startCenterY = 0f
    private var dragging = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
    }
    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = dp(14f)
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        val (fillColor, strokeColor) = when (kind) {
            MarkerKind.TAP -> R.color.target_tap_fill to R.color.target_tap_stroke
            MarkerKind.SWIPE_START -> R.color.target_swipe_start_fill to R.color.target_swipe_start_stroke
            MarkerKind.SWIPE_END -> R.color.target_swipe_end_fill to R.color.target_swipe_end_stroke
        }
        fillPaint.color = ContextCompat.getColor(context, fillColor)
        strokePaint.color = ContextCompat.getColor(context, strokeColor)
        labelBgPaint.color = ContextCompat.getColor(context, strokeColor)
    }

    var isInteractive: Boolean = true
    var isPulsing: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (minOf(width, height) / 2f) - dp(3f)

        // Outer ring
        canvas.drawCircle(cx, cy, radius, fillPaint)
        strokePaint.strokeWidth = if (isPulsing) dp(4f) else dp(2.5f)
        canvas.drawCircle(cx, cy, radius, strokePaint)

        // Subtle crosshair ticks
        val innerTick = radius * 0.62f
        canvas.drawLine(cx - radius, cy, cx - innerTick, cy, crosshairPaint)
        canvas.drawLine(cx + innerTick, cy, cx + radius, cy, crosshairPaint)
        canvas.drawLine(cx, cy - radius, cx, cy - innerTick, crosshairPaint)
        canvas.drawLine(cx, cy + innerTick, cx, cy + radius, crosshairPaint)

        // Center badge with label
        val badgeRadius = radius * 0.50f
        canvas.drawCircle(cx, cy, badgeRadius, labelBgPaint)

        val label = when (kind) {
            MarkerKind.TAP -> "${stepIndex + 1}"
            MarkerKind.SWIPE_START -> "${stepIndex + 1}S"
            MarkerKind.SWIPE_END -> "${stepIndex + 1}E"
        }
        textPaint.textSize = if (label.length > 2) dp(11f) else dp(13f)
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, textY, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isInteractive) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                startCenterX = centerX
                startCenterY = centerY
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && hypot(dx, dy) > touchSlop) {
                    dragging = true
                }
                if (dragging) {
                    centerX = startCenterX + dx
                    centerY = startCenterY + dy
                    onMove(centerX, centerY)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    onTapMarker()
                }
                dragging = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return false
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
