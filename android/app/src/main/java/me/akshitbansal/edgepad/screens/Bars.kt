package me.akshitbansal.edgepad.screens

import android.content.Context
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import me.akshitbansal.edgepad.Space

/**
 * A label and a control side by side, or stacked (label above, control under it, both at the start) when
 * together with [gap] they are wider than the row. The orientation is settled in [onMeasure], and only
 * written when it changes.
 */
internal class StackingRow(
    context: Context,
    private val label: View,
    private val control: View,
    private val gap: Int,
) : LinearLayout(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its label and control. */
    constructor(context: Context) : this(context, View(context), View(context), 0)

    private var stacked = false

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(label)
        addView(control)
        arrange()
    }

    private fun arrange() {
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        if (stacked) {
            orientation = VERTICAL
            // Room above the label and below the control: the side-by-side row gets it from its minimum height, and
            // without it a label's icon sat flush on the card's top edge.
            setPadding(paddingLeft, gap, paddingRight, gap)
            label.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap)
            control.layoutParams = LayoutParams(wrap, wrap).apply { gravity = Gravity.START }
        } else {
            orientation = HORIZONTAL
            setPadding(paddingLeft, 0, paddingRight, 0)
            label.layoutParams = LayoutParams(0, wrap, 1f)
            control.layoutParams = LayoutParams(wrap, wrap)
        }
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        label.measure(free, free)
        control.measure(free, free)
        val fits =
            label.measuredWidth + control.measuredWidth + gap <=
                MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (stacked == fits) {
            stacked = !fits
            arrange()
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/**
 * The nav bar's frame. Its centred title is kept clear of whatever sits at either end by measuring both ends
 * first, rather than by a fixed margin: at a large font size the back link alone outgrows any margin chosen
 * for the default size, and the title then ran under it.
 */
internal class NavBar(
    context: Context,
) : FrameLayout(context) {
    /** What sits at either end: the back link or the mark, and the actions. */
    var ends: List<View> = emptyList()

    /** The title, when it is centred over the whole bar rather than set beside the mark. */
    var centred: View? = null

    /** The back link's written name, hidden when it will not fit beside the title. */
    var label: View? = null

    /** The centred title shrinks into what the ends leave, so the back link keeps its words. */
    private var shrinks = false

    /** Puts a moving page's [title] in the centre, in place of any there, and [line] along the bottom edge. */
    fun collapse(
        title: View,
        line: View,
        thickness: Int,
    ) {
        centred?.visibility = View.GONE
        val wide = LayoutParams.MATCH_PARENT
        addView(title, LayoutParams(wide, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        centred = title
        shrinks = true
        clipToPadding = false
        addView(
            line,
            LayoutParams(wide, thickness, Gravity.BOTTOM).apply {
                marginStart = -paddingStart
                marginEnd = -paddingEnd
            },
        )
    }

    // DEV-13 (unproven cause): the last action's box was seen 45 px past the window edge, so half its glyph could
    // not be tapped. Whatever overhangs the right edge is pulled back inside, so the box stays whole and centred.
    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        super.onLayout(changed, left, top, right, bottom)
        ends.lastOrNull()?.let { end ->
            val over = end.right - (width - paddingRight)
            if (over > 0 && end.left - over >= paddingLeft) {
                Log.w("Edgepad", "Nav bar end pulled in by $over px (bar $width, end ${end.left}..${end.right})")
                end.offsetLeftAndRight(-over)
            }
        }
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        centred?.let { title ->
            val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            val gap = (resources.displayMetrics.density * Space.S).toInt()
            val atMost = MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST)

            // The ends are measured at their natural width and pinned, so the measure below keeps it.
            fun clear(): Int {
                ends.forEach {
                    it.layoutParams.width = ViewGroup.LayoutParams.WRAP_CONTENT
                    it.measure(atMost, heightMeasureSpec)
                    it.layoutParams.width = it.measuredWidth
                }
                // The same room on both sides, so the title stays centred on the bar and not between its ends.
                return (ends.maxOfOrNull { if (it.visibility == View.GONE) 0 else it.measuredWidth } ?: 0) + gap
            }
            if (!shrinks) title.measure(atMost, MeasureSpec.UNSPECIFIED)
            label?.visibility = View.VISIBLE
            var side = clear()
            // When the back label and the title cannot both fit, the label gives way to the chevron alone. The
            // back link keeps its full name for TalkBack.
            if (!shrinks && label != null && title.measuredWidth + 2 * side > room) {
                label?.visibility = View.GONE
                side = clear()
            }
            (title.layoutParams as ViewGroup.MarginLayoutParams).apply {
                marginStart = side
                marginEnd = side
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
