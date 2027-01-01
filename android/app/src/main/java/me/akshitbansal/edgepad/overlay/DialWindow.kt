package me.akshitbansal.edgepad.overlay

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.excludeSystemGestures
import me.akshitbansal.edgepad.surface.Dial
import me.akshitbansal.edgepad.surface.DialSlide
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.RulerGeometry
import me.akshitbansal.edgepad.surface.RulerPainter
import me.akshitbansal.edgepad.surface.TrackpadRecognizer

/**
 * One dial's window over other apps: a small view the size of its ruler band (see [DialBounds]) that draws
 * the ruler as the control surface does and slides it with the finger. Everything outside the band belongs
 * to the app underneath, because the window is no larger than the band.
 *
 * The view is built empty and [bind] gives it its dial, so Android lint's (Context) constructor rule holds.
 */
class DialWindow(
    context: Context,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val hit = FloatArray(2)
    private val pt = FloatArray(4)
    private val exclusion = Rect()
    private val exclusions = listOf(exclusion)
    private var isBound = false
    private lateinit var dial: Dial
    private lateinit var perimeter: Perimeter
    private lateinit var painter: RulerPainter
    private lateinit var numberOf: (Dial) -> String
    private var centre = 0f
    private var after = 0f
    private var before = 0f
    private var originX = 0
    private var originY = 0
    private var ink = 0
    private var accent = 0
    private var dim = 0
    private val band = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastS = 0f
    private var leader = 0
    private var key = Int.MIN_VALUE
    private var number = ""

    /** The window whose dial a touch at a screen point belongs to, or null: where two meet, the nearer dial's. */
    var pick: ((Float, Float) -> DialWindow?)? = null
    private var held: DialWindow? = null

    /** Run once on the main thread when the screen turns, so the owner can lay the windows out again. */
    var onTurned: Runnable? = null

    /** This dial's own mark height; the painter is shared by the windows, so each sets it before drawing. */
    var markHeight = 1f

    /** Gives the view its dial and where its band sits; the paints and the text are the owner's. */
    fun bind(
        dial: Dial,
        perimeter: Perimeter,
        painter: RulerPainter,
        centre: Float,
        before: Float,
        after: Float,
        bounds: DialBounds,
        colors: IntArray,
        numberOf: (Dial) -> String,
    ) {
        this.dial = dial
        this.perimeter = perimeter
        this.painter = painter
        this.centre = centre
        this.before = before
        this.after = after
        this.numberOf = numberOf
        originX = bounds.left
        originY = bounds.top
        ink = colors[0]
        accent = colors[1]
        dim = colors[2]
        band.color = colors[3]
        isBound = true
        contentDescription = dial.label
        sync(true)
    }

    /** Reads the dial's text again when its value changed, or always when [force], then draws. */
    fun sync(force: Boolean) {
        if (!isBound) return
        val next = ((dial.value * KEY_PRIME + dial.steps) * 2 + bit(dial.known)) * 2 + bit(dial.flag)
        if (force || next != key) {
            key = next
            number = numberOf(dial)
        }
        invalidate()
    }

    private fun bit(on: Boolean) = if (on) 1 else 0

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Keeps Android's back gesture off the whole band; the one rectangle is reused.
        exclusion.set(0, 0, w, h)
        excludeSystemGestures(exclusions)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        onTurned?.let { post(it) }
    }

    override fun onDraw(canvas: Canvas) {
        if (!isBound) return
        // The window is the band, so filling it backs the ruler and its label over whatever app is underneath.
        val corner = BAND_CORNER_DP * density
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), corner, corner, band)
        canvas.save()
        // The painter works in screen pixels; this window is the piece of the screen at its origin.
        canvas.translate(-originX.toFloat(), -originY.toFloat())
        painter.height = markHeight
        painter.draw(
            canvas,
            perimeter,
            centre,
            after,
            before,
            dial.rulerDp,
            if (dial.control != null) dial.rulerLengthDp else null,
            dial.armed,
            ink,
            accent,
            dim,
            dial.label,
            number,
            pt,
            mirror = dial.sign < 0,
        )
        canvas.restore()
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isBound) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) held = pick?.invoke(event.rawX, event.rawY)
        val target = held ?: return false
        // The touch is read in screen pixels, so the other window takes it as it is.
        if (target !== this) return target.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                leader = event.getPointerId(0)
                perimeter.project(event.rawX, event.rawY, hit)
                dial.down()
                lastS = hit[0]
            }

            MotionEvent.ACTION_MOVE -> {
                if (!dial.pressed) return false
                val was = dial.armed
                lastS =
                    DialSlide.slide(
                        dial,
                        perimeter,
                        event.rawX,
                        event.rawY,
                        hit,
                        lastS,
                        density,
                        TrackpadRecognizer.SLOP_DP,
                    )
                if (dial.armed && !was) buzz(HapticFeedbackConstants.CLOCK_TICK)
            }

            MotionEvent.ACTION_UP -> {
                if (dial.up()) performClick()
            }

            // The finger that began the slide has lifted: a second one never takes it over.
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) != leader) return true
                if (dial.up()) performClick()
            }

            MotionEvent.ACTION_CANCEL -> {
                dial.cancel()
            }

            else -> {
                return true
            }
        }
        sync(false)
        return true
    }

    /** How far from its centre this dial's ruler runs on one side, in pixels. */
    fun reach(clockwise: Boolean): Float = minOf(if (clockwise) after else before, drawn(clockwise))

    // A level dial's notches stop at 0 and at its maximum, and so does its touch; a stepper's ruler has no ends.
    private fun drawn(clockwise: Boolean): Float {
        if (dial.control == null) return Float.MAX_VALUE
        val mirror = dial.sign < 0
        val run =
            if (clockwise) {
                RulerGeometry.runAfter(dial.rulerDp, dial.rulerLengthDp, mirror)
            } else {
                RulerGeometry.runBefore(dial.rulerDp, dial.rulerLengthDp, mirror)
            }
        return run * density
    }

    private companion object {
        const val KEY_PRIME = 31
        const val BAND_CORNER_DP = 16f
    }
}
