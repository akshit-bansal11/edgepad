package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.RectF

/**
 * One figure the Stats and Network styles draw: a metric (CPU, GPU, RAM, VRAM) or a rate (down, up). [WidgetPainter]
 * refills a fixed array of these in place when the laptop sends something or the look changes, never while drawing.
 */
internal class StatItem {
    /** The short label drawn beside the value. */
    var lab = ""
    var name = ""
    var valueText = ""
    var shortText = ""

    /** The percent, -1 when unknown or not a percent (a rate). */
    var pct = -1

    /** The [me.akshitbansal.edgepad.link.StatsRing] series its history is read from. */
    var series = 0

    /** Its index in [OverlayCatalogue.colours] of its overlay. */
    var colourIndex = 0
    var reported = false
}

/** The Stats and Network styles' tiles; both overlays share one style list. */
object StatNetTiles {
    const val UNIT_DP = 1f

    /** True while [look]'s style still draws in the classic box, which [WidgetPainter] sizes itself. */
    fun classic(look: OverlayLook): Boolean = look.style < 1

    // Index = style. Every style draws in the whole design tile until its own extents are measured.
    private val BOUNDS = Array(OverlayCatalogue.count(Overlay.STATS)) { DESIGN_TILE }

    /** [look]'s tile in design units. */
    fun bounds(look: OverlayLook): TileBounds = BOUNDS.getOrElse(look.style) { DESIGN_TILE }
}

/** One group of the shared Stats and Network styles; each group lives in its own file. */
internal fun interface StatNetGroup {
    /** Draws the first [n] of [items] in [look]'s style into [box]. */
    fun draw(
        kit: WidgetKit,
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    )
}

/** Draws Stats or Network in its style, handing each style to its group. */
internal class StatNetStyles(
    private val kit: WidgetKit,
) {
    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val group: StatNetGroup =
            when {
                look.style < GROUP_B -> StatNetA
                look.style < GROUP_C -> StatNetB
                else -> StatNetC
            }
        group.draw(kit, canvas, box, slot, look, items, n)
    }

    private companion object {
        /** The first style of group B (Half gauges) and of group C (Rings inside rings). */
        const val GROUP_B = 8
        const val GROUP_C = 16
    }
}
