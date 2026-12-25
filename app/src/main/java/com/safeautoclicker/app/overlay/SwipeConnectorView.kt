package com.safeautoclicker.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.View
import androidx.core.content.ContextCompat
import com.safeautoclicker.app.R
import com.safeautoclicker.app.model.ActionType
import com.safeautoclicker.app.model.ClickStep
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen click-through overlay that draws arrows between Swipe start and end markers.
 */
class SwipeConnectorView(context: Context) : View(context) {

    private var steps: List<ClickStep> = emptyList()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_secondary)
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        pathEffect = DashPathEffect(floatArrayOf(dp(10f), dp(6f)), 0f)
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_accent)
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
    }

    fun updateSteps(newSteps: List<ClickStep>) {
        steps = newSteps
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val arrowLen = dp(14f)
        val arrowAngle = Math.toRadians(28.0)

        for (step in steps) {
            if (step.type != ActionType.SWIPE) continue
            val sx = step.x
            val sy = step.y
            val ex = step.endX
            val ey = step.endY

            canvas.drawLine(sx, sy, ex, ey, linePaint)

            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
            val midX = (sx + ex) / 2f
            val midY = (sy + ey) / 2f

            val x1 = (midX - arrowLen * cos(angle - arrowAngle)).toFloat()
            val y1 = (midY - arrowLen * sin(angle - arrowAngle)).toFloat()
            val x2 = (midX - arrowLen * cos(angle + arrowAngle)).toFloat()
            val y2 = (midY - arrowLen * sin(angle + arrowAngle)).toFloat()

            canvas.drawLine(midX, midY, x1, y1, arrowPaint)
            canvas.drawLine(midX, midY, x2, y2, arrowPaint)
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
