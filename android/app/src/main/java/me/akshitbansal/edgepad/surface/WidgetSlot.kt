package me.akshitbansal.edgepad.surface

import android.graphics.RectF

/**
 * One widget on the surface: where it sits ([at], fractions), how it looks ([look]) and every string and number its
 * styles draw. [WidgetPainter] builds the strings in its update and clock tick, never while drawing.
 */
internal class WidgetSlot(
    val widget: SurfaceWidget,
    val at: Pair<Float, Float>,
    var look: OverlayLook,
) {
    /** The unscaled box; drawing scales the canvas about its centre by [drawScale]. */
    val box = RectF()
    var drawScale = 1f

    /** Nothing to show (the laptop does not provide this widget, or sent nothing yet): drawn as nothing at all. */
    var empty = true

    /** One dim line drawn in place of the numbers, saying why there are none; empty for none. */
    var note = ""
    var primary = ""
    var secondary = ""
    var compact = ""
    var shownPrimary = ""
    var shownSecondary = ""
    var shownCompact = ""

    /** The stat cards: which metrics the laptop reports, their percents as text, and the ring's version drawn. */
    val reported = BooleanArray(StatMetric.entries.size)
    val percents = Array(StatMetric.entries.size) { "" }
    var version = -1

    /** False until every reported metric has a first sample: the cards then draw as quiet placeholders. */
    var ready = false

    /** The clock's facts, built once a minute. */
    var time = ""
    var time24 = ""
    var time12 = ""
    var ampm = ""
    var dayShort = ""
    var dayLong = ""

    /** The day's own letters (M, Tu, W …), for Analog. */
    var dayTwo = ""

    /** The short day in capitals, for Separated. */
    var dayUpper = ""
    var dateShort = ""
    var dateLong = ""

    /** The date as dd/MM/yy, for Analog. */
    var dateDmy = ""
    var hour = 0
    var minute = 0

    /** The AI usage: [AI_SHORT], the shortest window, then [AI_WEEK], the week. */
    val ai = arrayOf(AiRow(), AiRow())

    companion object {
        const val AI_SHORT = 0
        const val AI_WEEK = 1
    }
}

/** One AI usage figure: its percent, agent and window, when it resets and, in the two-agent style, the other agent. */
internal class AiRow {
    /** The percent, -1 when unknown or stale. */
    var pct = -1
    var primary = ""
    var secondary = ""

    /** "Resets in 2 h", or empty when the reset time is unknown or past. */
    var reset = ""

    /** The duration alone of [reset], for where the sentence does not fit. */
    var left = ""
    var shownPrimary = ""
    var shownSecondary = ""
    var shownReset = ""
    val ring = RectF()

    /** The second agent's same window: its percent (-1 when there is none), name and window. */
    var pct2 = -1
    var name2 = ""
    var label2 = ""
}
