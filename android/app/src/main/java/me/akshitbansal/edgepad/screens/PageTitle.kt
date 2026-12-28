package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.content.Context
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Type

/** The pure arithmetic of a page's moving title, so a JVM test can run it. */
object TitleRules {
    private const val SMALL_FROM = 0.55f

    /** How far the title has travelled: 0 large, 1 gone under the bar, over the first [run] of [scroll]. */
    fun progress(
        scroll: Int,
        run: Int,
    ): Float = (scroll.toFloat() / run).coerceIn(0f, 1f)

    /** How much of the small title and the bar's hairline show at [progress]. */
    fun smallShown(progress: Float): Float = ((progress - SMALL_FROM) / (1f - SMALL_FROM)).coerceIn(0f, 1f)

    /**
     * Where a page let go at [scroll] comes to rest: the nearer of the two title states, no further than the page
     * scrolls ([range]). Null when it is already in one.
     */
    fun settle(
        scroll: Int,
        run: Int,
        range: Int,
    ): Int? {
        if (scroll <= 0 || scroll >= run) return null
        val to = if (scroll * 2 < run) 0 else minOf(run, range)
        return to.takeIf { it != scroll }
    }

    /** The size for a title [width] wide at [max] in [room]: [max] if it fits, else shrunk, never under [min]. */
    fun size(
        width: Float,
        room: Float,
        max: Float,
        min: Float,
    ): Float = if (width <= room) max else maxOf(min, max * room / width)

    /** Whether that title does not fit even at [min]. */
    fun tooWide(
        width: Float,
        room: Float,
        max: Float,
        min: Float,
    ): Boolean = width * min / max > room
}

/**
 * A heavy title that shrinks from [maxSp] to fit its width, down to [minSp]; past that it takes a second line when
 * [wraps] is set, and ends in an ellipsis.
 */
class FitTitle(
    context: Context,
    private val maxSp: Float,
    private val minSp: Float,
    private val wraps: Boolean,
) : TextView(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its sizes. */
    constructor(context: Context) : this(context, Type.LARGE_TITLE, Type.TITLE, true)

    init {
        typeface = Type.black
        letterSpacing = Type.TRACKING_TIGHT
        setTextSize(TypedValue.COMPLEX_UNIT_SP, maxSp)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            fit((MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight).toFloat())
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun fit(room: Float) {
        val metrics = resources.displayMetrics
        val max = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, maxSp, metrics)
        val min = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, minSp, metrics)
        val width = TextPaint(paint).apply { textSize = max }.measureText(text.toString())
        val size = TitleRules.size(width, room, max, min)
        val lines = if (wraps && TitleRules.tooWide(width, room, max, min)) 2 else 1
        if (textSize != size) setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        if (maxLines != lines) maxLines = lines
    }
}

private const val SETTLE_MS = 200L

/** How long the scroll has to stand still before a half-moved title settles: a running fling moves it sooner. */
private const val STILL_MS = 100L

private const val EASE_OUT = 1.5f

/**
 * A page's scroll view under a moving title. It tells [onTitle] how far the title has travelled over the first [run]
 * pixels, following the finger. Let go half way, it settles to the nearer end, never under a finger or during a
 * fling; with animations removed it stays where it was left.
 */
class TitleScroll(
    context: Context,
    private val run: Int,
    private val onTitle: (Float) -> Unit,
) : ScrollView(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its title. */
    constructor(context: Context) : this(context, 1, {})

    private var held = false
    private var settling: ValueAnimator? = null
    private val settle = Runnable { settle() }

    override fun onScrollChanged(
        l: Int,
        t: Int,
        oldl: Int,
        oldt: Int,
    ) {
        super.onScrollChanged(l, t, oldl, oldt)
        onTitle(TitleRules.progress(t, run))
        if (!held && settling?.isRunning != true) waitForStill()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                held = true
                stop()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                held = false
                waitForStill()
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    private fun stop() {
        removeCallbacks(settle)
        settling?.cancel()
    }

    private fun waitForStill() {
        removeCallbacks(settle)
        postDelayed(settle, STILL_MS)
    }

    private fun settle() {
        if (held || !Motion.enabled()) return
        val content = getChildAt(0) ?: return
        val range = (content.height - (height - paddingTop - paddingBottom)).coerceAtLeast(0)
        val to = TitleRules.settle(scrollY, run, range) ?: return
        settling =
            ValueAnimator.ofInt(scrollY, to).apply {
                duration = Motion.ms(SETTLE_MS)
                interpolator = DecelerateInterpolator(EASE_OUT)
                addUpdateListener { scrollTo(0, it.animatedValue as Int) }
                start()
            }
    }
}
