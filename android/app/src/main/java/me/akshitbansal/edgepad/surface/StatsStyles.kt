package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.RectF

/** The stats' styles' content boxes, in design-tile units. Style 1 (index 0) is the classic row of cards: null. */
object StatsTiles {
    const val UNIT_DP = 1f

    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.STATS.styles)

    fun bounds(style: Int): TileBounds? = BOUNDS.getOrNull(style)
}

/** Draws the stats in their chosen style. */
internal class StatsStyles(
    private val kit: WidgetKit,
) {
    private val cell = RectF()

    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        style: Int,
        look: OverlayLook,
    ) {
        when (style) {
            else -> style1(canvas, box, slot, look)
        }
    }

    /** The metrics the laptop reports and the owner shows, as square cards in a row, the row centred in the box. */
    private fun style1(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        val count = StatMetric.entries.count { drawn(slot, look, it) }
        if (count == 0) return
        val gap = kit.cardGap
        val side = minOf(box.height(), (box.width() - (count - 1) * gap) / count)
        var x = box.centerX() - (count * side + (count - 1) * gap) / 2
        val top = box.centerY() - side / 2
        val ring = if (look.shows(OverlayPart.GRAPH)) kit.stats else null
        for (metric in StatMetric.entries) {
            if (!drawn(slot, look, metric)) continue
            val at = metric.ordinal
            cell.set(x, top, x + side, top + side)
            // One state while the first sample is on its way: every card quiet and empty, none half filled (UX-49).
            if (slot.ready) {
                kit.cards.card(canvas, cell, metric, kit.metricNames[at], slot.percents[at], ring, kit.cardAlpha)
            } else {
                kit.cards.card(canvas, cell, metric, kit.metricNames[at], "", null, kit.cardAlpha / 2)
            }
            x += side + gap
        }
    }

    private fun drawn(
        slot: WidgetSlot,
        look: OverlayLook,
        metric: StatMetric,
    ): Boolean = slot.reported[metric.ordinal] && look.shows(part(metric))

    private fun part(metric: StatMetric): OverlayPart =
        when (metric) {
            StatMetric.CPU -> OverlayPart.CPU
            StatMetric.GPU -> OverlayPart.GPU
            StatMetric.RAM -> OverlayPart.RAM
            StatMetric.VRAM -> OverlayPart.VRAM
        }
}
