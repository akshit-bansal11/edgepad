package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/** The clock's styles' content boxes, in design-tile units. Style 1 (index 0) is the classic box: null. */
object ClockTiles {
    /** One tile unit in dp: the large title's 32 sp over the design's 52. */
    const val UNIT_DP = 0.62f

    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.CLOCK.styles)

    fun bounds(style: Int): TileBounds? = BOUNDS.getOrNull(style)
}

/** Draws the clock in its chosen style. */
internal class ClockStyles(
    private val kit: WidgetKit,
) {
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

    /** The time over the day and date, or the time alone when both are hidden or the box is short. */
    private fun style1(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        when {
            box.height() < kit.compactBelow -> {
                kit.centred(canvas, slot.shownCompact, kit.bigPaint, box.centerX(), box.centerY())
            }

            !look.shows(OverlayPart.DAY) && !look.shows(OverlayPart.DATE) -> {
                kit.centred(canvas, slot.shownPrimary, kit.bigPaint, box.centerX(), box.centerY())
            }

            else -> {
                drawTwoLines(canvas, box, slot)
            }
        }
    }

    /** The big line over the small one, the pair centred in the box. */
    private fun drawTwoLines(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
    ) {
        val paint = kit.bigPaint
        val m = kit.bigMetrics
        val small = kit.smallMetrics
        val top = box.centerY() - (m.descent - m.ascent + small.descent - small.ascent) / 2
        paint.textAlign = Paint.Align.CENTER
        kit.smallPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(slot.shownPrimary, box.centerX(), top - m.ascent, paint)
        canvas.drawText(
            slot.shownSecondary,
            box.centerX(),
            top + m.descent - m.ascent - small.ascent,
            kit.smallPaint,
        )
    }
}
