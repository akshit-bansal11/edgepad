package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.RectF

/**
 * Stats and Network styles 8 to 15: Half gauges, Arrow boxes, Graph, Big download, Chips, Two colours, Mirror graph,
 * Thin text.
 */
internal object StatNetB : StatNetGroup {
    override fun draw(
        kit: WidgetKit,
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        // Drawn by its painter step; nothing yet.
    }
}
