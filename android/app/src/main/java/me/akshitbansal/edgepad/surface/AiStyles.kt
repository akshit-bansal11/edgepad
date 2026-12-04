package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/** The AI usage styles' content boxes, in design-tile units. Style 1 (index 0) is the classic ring: null. */
object AiTiles {
    const val UNIT_DP = 1f

    /** The classic ring's largest diameter, in dp. */
    const val RING_DP = 56f

    private val BOUNDS =
        arrayOfNulls<TileBounds>(Overlay.AI.styles).also {
            it[1] = TileBounds(40f, 54f, 260f, 90f)
            it[2] = TileBounds(90f, 47f, 210f, 142f)
            it[3] = TileBounds(95f, 48f, 205f, 124f)
            it[4] = TileBounds(68f, 50f, 231f, 132f)
            it[5] = TileBounds(53f, 65f, 247f, 114f)
            it[6] = TileBounds(128f, 22f, 248f, 134f)
            it[7] = TileBounds(40f, 30f, 260f, 130f)
            it[8] = TileBounds(40f, 49f, 260f, 117f)
            it[9] = TileBounds(30f, 62f, 270f, 92f)
        }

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
        val bounds = AiTiles.bounds(style)
        if (bounds == null) {
            style1(canvas, box, slot, look)
            return
        }
        kit.beginTile(canvas, box, bounds)
        canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
        val agent = look.shows(OverlayPart.AGENT_LINE)
        val f = slot.pct.coerceIn(0, FULL) / FULL.toFloat()
        when (style) {
            1 -> {
                bar(canvas, slot, f, agent)
            }

            2 -> {
                half(canvas, slot, f, agent)
            }

            3 -> {
                big(canvas, slot, agent)
            }

            4 -> {
                battery(canvas, slot, f, agent)
            }

            5 -> {
                dots(canvas, slot, agent)
            }

            6 -> {
                upright(canvas, slot, f, agent)
            }

            7 -> {
                card(canvas, slot, f, agent)
            }

            8 -> {
                both(canvas, slot, f, agent)
            }

            else -> {
                thin(canvas, slot, f, agent)
            }
        }
        kit.endTile(canvas)
    }

    private fun bar(
        canvas: Canvas,
        slot: WidgetSlot,
        f: Float,
        agent: Boolean,
    ) {
        if (agent) text(canvas, slot.shownSecondary, 40f, 66f, 13f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        text(canvas, slot.shownPrimary, 260f, 66f, 13f, Type.black, kit.primaryInk, Paint.Align.RIGHT)
        meter(canvas, 40f, 78f, 220f, 10f, f, kit.lineInk)
    }

    private fun half(
        canvas: Canvas,
        slot: WidgetSlot,
        f: Float,
        agent: Boolean,
    ) {
        kit.rect.set(150f - 56f, 108f - 56f, 150f + 56f, 108f + 56f)
        kit.tStroke.strokeWidth = 9f
        kit.tStroke.color = kit.trackInk
        canvas.drawArc(kit.rect, 180f, 180f, false, kit.tStroke)
        kit.tStroke.color = kit.lineInk
        if (f > 0f) canvas.drawArc(kit.rect, 180f, 180f * f, false, kit.tStroke)
        text(canvas, slot.shownPrimary, 150f, 104f, 24f, Type.black, kit.primaryInk, Paint.Align.CENTER)
        if (agent) text(canvas, slot.shownSecondary, 150f, 136f, 13f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    private fun big(
        canvas: Canvas,
        slot: WidgetSlot,
        agent: Boolean,
    ) {
        text(canvas, slot.shownPrimary, 150f, 92f, 56f, Type.black, kit.lineInk, Paint.Align.CENTER)
        if (agent) text(canvas, slot.shownSecondary, 150f, 120f, 14f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    private fun battery(
        canvas: Canvas,
        slot: WidgetSlot,
        f: Float,
        agent: Boolean,
    ) {
        kit.rect.set(70f, 52f, 220f, 100f)
        kit.tStroke.strokeWidth = 2.5f
        kit.tStroke.color = kit.primaryInk
        canvas.drawRoundRect(kit.rect, 10f, 10f, kit.tStroke)
        kit.tFill.color = kit.primaryInk
        kit.rect.set(222f, 66f, 229f, 86f)
        canvas.drawRoundRect(kit.rect, 2f, 2f, kit.tFill)
        if (f > 0f) {
            kit.tFill.color = kit.lineInk
            kit.rect.set(77f, 59f, 77f + maxOf(136f * f, 12f), 93f)
            canvas.drawRoundRect(kit.rect, 6f, 6f, kit.tFill)
        }
        pair(canvas, slot, 128f, 13f, agent)
    }

    private fun dots(
        canvas: Canvas,
        slot: WidgetSlot,
        agent: Boolean,
    ) {
        val lit = (slot.pct.coerceIn(0, FULL) + DOT_STEP / 2) / DOT_STEP
        for (k in 0 until DOTS) {
            kit.tFill.color = if (k < lit) kit.lineInk else kit.trackInk
            canvas.drawCircle(60f + k * 20f, 72f, 7f, kit.tFill)
        }
        pair(canvas, slot, 110f, 14f, agent)
    }

    private fun upright(
        canvas: Canvas,
        slot: WidgetSlot,
        f: Float,
        agent: Boolean,
    ) {
        kit.tFill.color = kit.trackInk
        kit.rect.set(128f, 22f, 150f, 134f)
        canvas.drawRoundRect(kit.rect, 11f, 11f, kit.tFill)
        if (f > 0f) {
            kit.tFill.color = kit.lineInk
            kit.rect.set(128f, 134f - maxOf(112f * f, 22f), 150f, 134f)
            canvas.drawRoundRect(kit.rect, 11f, 11f, kit.tFill)
        }
        text(canvas, slot.shownPrimary, 166f, 80f, 26f, Type.black, kit.primaryInk, Paint.Align.LEFT)
        if (agent) text(canvas, slot.shownSecondary, 166f, 102f, 13f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
    }

    private fun card(
        canvas: Canvas,
        slot: WidgetSlot,
        f: Float,
        agent: Boolean,
    ) {
        kit.tFill.color = kit.cardInk
        kit.rect.set(40f, 30f, 260f, 130f)
        canvas.drawRoundRect(kit.rect, 16f, 16f, kit.tFill)
        kit.rect.set(92f - 28f, 80f - 28f, 92f + 28f, 80f + 28f)
        kit.tStroke.strokeWidth = 6f
        kit.tStroke.color = kit.trackInk
        canvas.drawArc(kit.rect, 0f, 360f, false, kit.tStroke)
        kit.tStroke.color = kit.lineInk
        if (f > 0f) canvas.drawArc(kit.rect, -90f, 360f * f, false, kit.tStroke)
        text(canvas, slot.shownPrimary, 134f, 76f, 22f, Type.black, kit.primaryInk, Paint.Align.LEFT)
        if (agent) text(canvas, slot.shownSecondary, 134f, 98f, 12f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
    }

    /** Two agents' bars; with only one agent it is the single bar. */
    private fun both(
        canvas: Canvas,
        slot: WidgetSlot,
        f: Float,
        agent: Boolean,
    ) {
        if (slot.pct2 < 0) {
            bar(canvas, slot, f, agent)
            return
        }
        val f2 = slot.pct2.coerceIn(0, FULL)
        text(canvas, slot.shownPrimary, 260f, 60f, 13f, Type.black, kit.primaryInk, Paint.Align.RIGHT)
        text(canvas, PERCENTS[f2], 260f, 100f, 13f, Type.black, kit.primaryInk, Paint.Align.RIGHT)
        if (agent) {
            text(canvas, slot.shownSecondary, 40f, 60f, 13f, Type.bold, kit.secondaryInk, Paint.Align.LEFT)
            text(canvas, slot.name2, 40f, 100f, 13f, Type.bold, kit.secondaryInk, Paint.Align.LEFT)
            val name = kit.tText.measureText(slot.name2)
            text(canvas, SEP, 40f + name, 100f, 13f, Type.bold, kit.secondaryInk, Paint.Align.LEFT)
            val sep = kit.tText.measureText(SEP)
            text(canvas, slot.label2, 40f + name + sep, 100f, 13f, Type.bold, kit.secondaryInk, Paint.Align.LEFT)
        }
        meter(canvas, 40f, 68f, 220f, 8f, f, kit.lineInk)
        meter(canvas, 40f, 108f, 220f, 8f, f2 / FULL.toFloat(), kit.upHue)
    }

    private fun thin(
        canvas: Canvas,
        slot: WidgetSlot,
        f: Float,
        agent: Boolean,
    ) {
        if (agent) text(canvas, slot.shownSecondary, 30f, 74f, 14f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        text(canvas, slot.shownPrimary, 270f, 74f, 14f, Type.bold, kit.primaryInk, Paint.Align.RIGHT)
        kit.tStroke.strokeWidth = 2f
        kit.tStroke.color = kit.outlineInk
        canvas.drawLine(30f, 90f, 270f, 90f, kit.tStroke)
        kit.tStroke.color = kit.lineInk
        if (f > 0f) canvas.drawLine(30f, 90f, 30f + 240f * f, 90f, kit.tStroke)
    }

    /** "62% · Claude · 5 h" centred on the tile's middle, or the percent alone when the agent line is hidden. */
    private fun pair(
        canvas: Canvas,
        slot: WidgetSlot,
        y: Float,
        size: Float,
        agent: Boolean,
    ) {
        if (!agent) {
            text(canvas, slot.shownPrimary, 150f, y, size, Type.face, kit.secondaryInk, Paint.Align.CENTER)
            return
        }
        kit.tText.textSize = size
        kit.tText.typeface = Type.face
        val first = kit.tText.measureText(slot.shownPrimary)
        val sep = kit.tText.measureText(SEP)
        val total = first + sep + kit.tText.measureText(slot.shownSecondary)
        val x = 150f - total / 2
        text(canvas, slot.shownPrimary, x, y, size, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        text(canvas, SEP, x + first, y, size, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        text(canvas, slot.shownSecondary, x + first + sep, y, size, Type.face, kit.secondaryInk, Paint.Align.LEFT)
    }

    /** A rounded track with [fill] of it drawn in [color]. */
    private fun meter(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        fill: Float,
        color: Int,
    ) {
        kit.tFill.color = kit.trackInk
        kit.rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(kit.rect, h / 2, h / 2, kit.tFill)
        if (fill <= 0f) return
        kit.tFill.color = color
        kit.rect.set(x, y, x + maxOf(w * fill, h), y + h)
        canvas.drawRoundRect(kit.rect, h / 2, h / 2, kit.tFill)
    }

    private fun text(
        canvas: Canvas,
        value: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
    ) {
        kit.tText.typeface = face
        kit.tText.textSize = size
        kit.tText.color = color
        kit.tText.textAlign = align
        canvas.drawText(value, x, y, kit.tText)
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
        const val DOTS = 10
        const val DOT_STEP = 10
        const val SEP = " · "
        val PERCENTS = Array(FULL + 1) { "$it%" }
        const val RING_SHARE = 0.8f
        const val ARC_START = 135f
        const val ARC_SWEEP = 270f
    }
}
