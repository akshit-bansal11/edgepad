package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import me.akshitbansal.edgepad.Space

/** The AI usage styles' content boxes, in design-tile units. Style 1 (index 0) is the classic ring: null. */
object AiTiles {
    const val UNIT_DP = 1f

    /** The classic ring's largest diameter, in dp. */
    const val RING_DP = 56f

    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.AI.styles)

    fun bounds(style: Int): TileBounds? = BOUNDS.getOrNull(style)
}

/** Draws the AI usage in its chosen style. */
internal class AiStyles(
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

    /** The ring with its words, or one line when the box is short. The agent line goes when it is hidden. */
    private fun style1(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        val agent = look.shows(OverlayPart.AGENT_LINE)
        if (box.height() < kit.compactBelow) {
            val line = if (agent) slot.shownCompact else slot.shownPrimary
            kit.centred(canvas, line, kit.valuePaint, box.centerX(), box.centerY())
        } else {
            drawAi(canvas, box, slot, agent)
        }
    }

    /** A ring with the percent beside it and, with [agent], the agent and window under that, centred in the box. */
    private fun drawAi(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        agent: Boolean,
    ) {
        val stroke = kit.stroke
        val title = kit.titleMetrics
        val small = kit.smallMetrics
        val diameter = minOf(box.height() * RING_SHARE, kit.dp(AiTiles.RING_DP))
        val gap = kit.dp(Space.M)
        val primaryWidth = kit.titlePaint.measureText(slot.shownPrimary)
        val words = if (agent) maxOf(primaryWidth, kit.smallPaint.measureText(slot.shownSecondary)) else primaryWidth
        val start = box.centerX() - (diameter + gap + words) / 2
        val half = stroke.strokeWidth / 2
        val ringTop = box.centerY() - diameter / 2 + half
        slot.ring.set(start + half, ringTop, start + diameter - half, ringTop + diameter - stroke.strokeWidth)
        stroke.color = kit.trackInk
        canvas.drawArc(slot.ring, ARC_START, ARC_SWEEP, false, stroke)
        stroke.color = kit.lineInk
        if (slot.pct > 0) canvas.drawArc(slot.ring, ARC_START, ARC_SWEEP * minOf(slot.pct, FULL) / FULL, false, stroke)
        val left = start + diameter + gap
        val titleHeight = title.descent - title.ascent
        val block = if (agent) titleHeight + small.descent - small.ascent else titleHeight
        val top = box.centerY() - block / 2
        kit.titlePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(slot.shownPrimary, left, top - title.ascent, kit.titlePaint)
        if (!agent) return
        kit.smallPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(slot.shownSecondary, left, top + titleHeight - small.ascent, kit.smallPaint)
    }

    private companion object {
        const val FULL = 100
        const val RING_SHARE = 0.8f
        const val ARC_START = 135f
        const val ARC_SWEEP = 270f
    }
}
