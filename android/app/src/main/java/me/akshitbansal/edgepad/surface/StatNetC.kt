package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.RectF

/** Stats and Network styles 16 to 20: Rings inside rings, Heat tiles, Big four, Ticker pill, Corner tag. */
internal object StatNetC : StatNetGroup {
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
