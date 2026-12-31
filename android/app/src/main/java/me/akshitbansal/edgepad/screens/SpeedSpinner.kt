package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.LinearInterpolator
import me.akshitbansal.edgepad.Motion

private const val TURN_MS = 900L
private const val GRID = 24f
private const val RADIUS = 9.7f
private const val TOP = -90f
private const val SWEEP = 96f
private const val FULL_TURN = 360f
private const val TRACK_ALPHA = 46

/**
 * The turning arc inside the Test speed button. It animates only between [run] true and false, and not at all when
 * animations are removed, where the arc holds still. It stops when [host] leaves the window.
 */
internal class SpeedSpinner(
    private val host: View,
    color: Int,
    private val size: Float,
) : Drawable() {
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = size / GRID * 2
            this.color = color
        }
    private val oval = RectF()
    private var angle = 0f
    private var turning: ValueAnimator? = null

    init {
        host.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) = run(false)
            },
        )
    }

    fun run(on: Boolean) {
        if (!on) {
            turning?.cancel()
            turning = null
            angle = 0f
            return
        }
        if (turning != null || !Motion.enabled()) return
        turning =
            ValueAnimator.ofFloat(0f, FULL_TURN).apply {
                duration = TURN_MS
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    angle = it.animatedValue as Float
                    host.invalidate()
                }
                start()
            }
    }

    override fun draw(canvas: Canvas) {
        val radius = size * RADIUS / GRID
        oval.set(bounds.exactCenterX(), bounds.exactCenterY(), bounds.exactCenterX(), bounds.exactCenterY())
        oval.inset(-radius, -radius)
        val alpha = paint.alpha
        paint.alpha = TRACK_ALPHA
        canvas.drawOval(oval, paint)
        paint.alpha = alpha
        canvas.drawArc(oval, TOP + angle, SWEEP, false, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
