package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.RectF

/** Stats and Network styles 0 to 7: Cards, Bars, Rings, List, Grid of four, Biggest first, Lines, Dots. */
internal object StatNetA : StatNetGroup {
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
