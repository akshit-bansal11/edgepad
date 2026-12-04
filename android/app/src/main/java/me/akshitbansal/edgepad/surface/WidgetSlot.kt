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
    val ring = RectF()
    var drawScale = 1f

    /** Nothing to show (the laptop does not provide this widget, or sent nothing yet): drawn as nothing at all. */
    var empty = true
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

    /** The ring's percent, or -1. */
    var pct = -1

    /** The clock's facts, built once a minute. */
    var time = ""
    var time12 = ""
    var ampm = ""
    var dayShort = ""
    var dayLong = ""
    var dateShort = ""
    var dateLong = ""
    var hour = 0
    var minute = 0

    /** The second agent's shortest window: its percent (-1 when there is none), name and window. */
    var pct2 = -1
    var name2 = ""
    var label2 = ""
}
