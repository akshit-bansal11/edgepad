package me.akshitbansal.edgepad.screens

import android.content.Context
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Pages side by side, each as wide as the pager, that a finger slides between and that always come to rest
 * on one: a fling goes on to the next page in its direction, and a slow release goes to the nearer one. Add
 * the pages to [row]. It is a scroll view, so a screen reader pages through it with its own scroll actions.
 * [onPage] is told the page that is showing, as it changes.
 */
class Pager(
    context: Context,
    private val onPage: (Int) -> Unit,
) : HorizontalScrollView(context) {
    constructor(context: Context) : this(context, {})

    val row = LinearLayout(context)
    private var page = 0
    private var flung = false
    private val wheel = WheelPages(SystemClock::uptimeMillis)

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private val rtl get() = layoutDirection == LAYOUT_DIRECTION_RTL

    /** Where [index] sits as a scroll offset: the first page is at the right edge under right-to-left. */
    private fun offsetOf(index: Int) = (if (rtl) row.childCount - 1 - index else index) * width

    /** The page position (fractional) a scroll offset shows, counted in reading order. */
    private fun positionAt(scroll: Int): Float {
        val at = scroll.toFloat() / width
        return if (rtl) row.childCount - 1 - at else at
    }

    private var placed = false

    // Whether a scroll view starts at the right edge under right-to-left is the platform's business; the first
    // page is put there explicitly once, so this does not depend on it.
    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        super.onLayout(changed, l, t, r, b)
        if (!placed && width > 0 && rtl) {
            placed = true
            scrollTo(offsetOf(page), 0)
        }
    }

    /** Shows [index] without a slide, once the pager has been laid out. */
    fun jumpTo(index: Int) {
        post { scrollTo(offsetOf(index), 0) }
    }

    override fun onScrollChanged(
        l: Int,
        t: Int,
        oldl: Int,
        oldt: Int,
    ) {
        super.onScrollChanged(l, t, oldl, oldt)
        val now = if (width > 0 && row.childCount > 0) positionAt(l).roundToInt() else 0
        if (now != page) {
            page = now
            onPage(now)
        }
    }

    // A scroll view would slide part of a page by a sideways wheel and rest there.
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val across = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
        if (event.actionMasked != MotionEvent.ACTION_SCROLL || across == 0f || row.childCount == 0) {
            return super.onGenericMotionEvent(event)
        }
        val way = wheel.add(across)
        if (way != 0) settle(page + if (rtl) -way else way)
        return true
    }

    override fun fling(velocityX: Int) {
        flung = true
        val at = positionAt(scrollX)
        // The fling is in scroll terms; the next page is the other way under right-to-left.
        val forward = if (rtl) velocityX < 0 else velocityX > 0
        settle(if (forward) ceil(at).toInt() else floor(at).toInt())
    }

    // The scroll view handles the release inside this call, and starts a fling from it when the finger was quick.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val handled = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            if (!flung && width > 0) settle(positionAt(scrollX).roundToInt())
            flung = false
        }
        return handled
    }

    private fun settle(index: Int) {
        val x = offsetOf(index.coerceIn(0, row.childCount - 1))
        if (Motion.enabled()) smoothScrollTo(x, 0) else scrollTo(x, 0)
    }
}

/**
 * One dot per page of a [Pager], the showing page's in the accent; where the dots would not fit [across], "3 / 42"
 * instead. Its description says which page that is, and is a live region, so a screen reader reads it out when a slide
 * lands on another page.
 */
class PageDots(
    private val ui: Ui,
    private val count: Int,
    across: Int,
) : LinearLayout(ui.context) {
    constructor(context: Context) : this(Ui(context), 1, 0)

    // The current page's dot is longer, so the row needs that much more room.
    private val counted =
        !DeckLayout.dotsFit(count, ui.dp(DOT_DP), across - (ui.dp(DOT_CURRENT_DP) - ui.dp(DOT_DP)))
    private val dots = if (counted) emptyList() else List(count) { View(ui.context) }
    private val number =
        if (counted) {
            ui.text("", Type.SMALL, ui.palette.dim).apply {
                // Read left to right in every language, as a fraction is.
                textDirection = TEXT_DIRECTION_LTR
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        } else {
            null
        }

    init {
        gravity = Gravity.CENTER
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        dots.forEachIndexed { at, dot ->
            addView(
                dot,
                LinearLayout.LayoutParams(ui.dp(DOT_DP), ui.dp(DOT_DP)).apply {
                    if (at > 0) marginStart = ui.dp(DOT_DP)
                },
            )
        }
        number?.let { addView(it) }
        select(0)
    }

    fun select(page: Int) {
        dots.forEachIndexed { at, dot ->
            dot.background = ui.rounded(if (at == page) ui.palette.accent else ui.palette.track, DOT_DP / 2)
            // Longer as well as another colour: accent and track are under 3:1 against each other.
            dot.layoutParams =
                dot.layoutParams.apply { width = ui.dp(if (at == page) DOT_CURRENT_DP else DOT_DP) }
        }
        number?.text = ui.string(R.string.page_position, page + 1, count)
        contentDescription = ui.string(R.string.macros_page_of, page + 1, count)
    }
}

/** A page dot and the gap between two: big enough to see from arm length, where 8 dp was a speck (UX-9). */
private const val DOT_DP = 10f
private const val DOT_CURRENT_DP = 22f
