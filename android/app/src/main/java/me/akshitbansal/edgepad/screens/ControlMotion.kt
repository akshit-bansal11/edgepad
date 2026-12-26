package me.akshitbansal.edgepad.screens

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.StateListAnimator
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.PathInterpolator
import me.akshitbansal.edgepad.Motion

// How the controls move: every move takes [Motion.PRESS], eases out and never bounces. An animator exists only from a
// change to its end, and with animations off the change is made at once.

private const val PRESSED_SCALE = 0.97f
private const val HELD_GROWTH = 0.25f
private const val OPAQUE = 255

/** The controls' ease-out. */
internal val controlEase = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)

/** The arithmetic of the moving controls, free of Android types so a JVM test can run it. */
internal object ControlMath {
    /**
     * The knob's left edge and width in a track [width] wide with [gap] around the knob: [on] is how far it has slid,
     * [held] how far it has widened from [knob] towards [wide]. The knob widens away from the side it rests on, and
     * [rtl] mirrors it.
     */
    fun knob(
        width: Float,
        gap: Float,
        knob: Float,
        wide: Float,
        on: Float,
        held: Float,
        rtl: Boolean,
    ): Pair<Float, Float> {
        val across = knob + (wide - knob) * held
        val left = gap + on * (width - 2 * gap - across)
        return (if (rtl) width - left - across else left) to across
    }

    /** Whether a change is animated: only on a control already drawn, with animations on. */
    fun animates(
        drawn: Boolean,
        motion: Boolean,
    ) = drawn && motion
}

/** One number that eases to where it is told to go. */
private class Eased(
    private val changed: () -> Unit,
) {
    var value = 0f
        private set
    private var running: ValueAnimator? = null

    fun go(
        target: Float,
        animate: Boolean,
    ) {
        running?.cancel()
        running = null
        if (!animate || value == target) {
            value = target
            changed()
            return
        }
        running =
            ValueAnimator.ofFloat(value, target).apply {
                duration = Motion.ms(Motion.PRESS)
                interpolator = controlEase
                addUpdateListener {
                    value = it.animatedValue as Float
                    changed()
                }
                start()
            }
    }

    fun end() {
        running?.end()
        running = null
    }
}

/** A drawable that draws itself from its view's state. */
internal abstract class StateArt : Drawable() {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected var drawn = false

    override fun isStateful() = true

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * The whole switch, track and knob, as the platform Switch's track: its own thumb is left clear, for the platform
 * slides it by its own timing. The knob slides as the track changes colour, and is wider while held.
 */
internal class SwitchArt(
    private val width: Int,
    private val height: Int,
    private val gap: Float,
    private val knob: Float,
    private val wide: Float,
    private val off: Int,
    private val on: Int,
    private val dot: Int,
    private val rim: Int?,
    private val rimWidth: Float,
    private val rtl: Boolean,
) : StateArt() {
    private val box = RectF()
    private var checked = false
    private var held = false
    private val slide = Eased(::invalidateSelf)
    private val stretch = Eased(::invalidateSelf)

    override fun getIntrinsicWidth() = width

    override fun getIntrinsicHeight() = height

    override fun onStateChange(state: IntArray): Boolean {
        val nowChecked = android.R.attr.state_checked in state
        val nowHeld = android.R.attr.state_pressed in state
        if (nowChecked == checked && nowHeld == held) return false
        val animate = ControlMath.animates(drawn, Motion.enabled())
        if (nowChecked != checked) slide.go(if (nowChecked) 1f else 0f, animate)
        if (nowHeld != held) stretch.go(if (nowHeld) 1f else 0f, animate)
        checked = nowChecked
        held = nowHeld
        return true
    }

    override fun jumpToCurrentState() {
        slide.end()
        stretch.end()
    }

    override fun draw(canvas: Canvas) {
        drawn = true
        box.set(bounds)
        val round = box.height() / 2
        paint.style = Paint.Style.FILL
        paint.color = off
        canvas.drawRoundRect(box, round, round, paint)
        paint.color = on
        paint.alpha = (slide.value * OPAQUE).toInt()
        canvas.drawRoundRect(box, round, round, paint)
        val (left, across) = ControlMath.knob(box.width(), gap, knob, wide, slide.value, stretch.value, rtl)
        val tall = box.height() - 2 * gap
        box.set(bounds.left + left, bounds.top + gap, bounds.left + left + across, bounds.top + gap + tall)
        paint.color = dot
        canvas.drawRoundRect(box, tall / 2, tall / 2, paint)
        if (rim != null) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = rimWidth
            paint.color = rim
            canvas.drawRoundRect(box, tall / 2, tall / 2, paint)
        }
    }
}

/** A slider's round handle, which grows while held. */
internal class HandleArt(
    private val side: Int,
    private val dot: Int,
    private val rim: Int,
    private val rimWidth: Float,
) : StateArt() {
    private var held = false
    private val growth = Eased(::invalidateSelf)

    override fun getIntrinsicWidth() = side

    override fun getIntrinsicHeight() = side

    override fun onStateChange(state: IntArray): Boolean {
        val now = android.R.attr.state_pressed in state
        if (now == held) return false
        held = now
        growth.go(if (now) 1f else 0f, ControlMath.animates(drawn, Motion.enabled()))
        return true
    }

    override fun jumpToCurrentState() = growth.end()

    override fun draw(canvas: Canvas) {
        drawn = true
        val radius = side / 2f * (1 + HELD_GROWTH * growth.value)
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        paint.style = Paint.Style.FILL
        paint.color = dot
        canvas.drawCircle(x, y, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = rimWidth
        paint.color = rim
        canvas.drawCircle(x, y, radius - rimWidth / 2, paint)
    }
}

/**
 * The visible press of a button or a row that is one surface: it gives way a little while held. Never for keys, dials
 * or the touchpad.
 */
internal fun pressScales(view: View) {
    fun to(scale: Float) =
        ObjectAnimator
            .ofPropertyValuesHolder(
                view,
                PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, scale),
            ).apply {
                duration = if (Motion.enabled()) Motion.ms(Motion.PRESS) else 0L
                interpolator = controlEase
            }
    view.stateListAnimator =
        StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled), to(PRESSED_SCALE))
            addState(intArrayOf(), to(1f))
        }
}
