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

    private const val MASKS = 32

    // Index = style * 32 + hidden mask. Measured from the design's SVG with strokes, padded by 4 on every side and
    // clamped to the 300 by 160 tile. Only the half ring and the big percent shrink without the agent line: the rest
    // keep a percent on the same row. Filled once, so drawing allocates nothing.
    private val BOUNDS =
        arrayOfNulls<TileBounds>(Overlay.AI.styles * MASKS).also {
            for (style in 1 until Overlay.AI.styles) {
                for (hidden in 0 until MASKS) {
                    val agent = OverlayRules.shows(Overlay.AI, hidden, OverlayPart.AGENT_LINE)
                    it[style * MASKS + hidden] = build(style, agent)
                }
            }
        }

    private fun build(
        style: Int,
        agent: Boolean,
    ): TileBounds =
        when (style) {
            1 -> TileBounds(36f, 49f, 264f, 92f)

            2 -> TileBounds(86f, 44f, 215f, if (agent) 142f else 117f)

            3 -> TileBounds(91f, 33f, 209f, if (agent) 127f else 107f)

            4 -> TileBounds(65f, 47f, 233f, 134f)

            5 -> TileBounds(49f, 61f, 251f, 117f)

            6 -> TileBounds(124f, 18f, 236f, 138f)

            7 -> TileBounds(36f, 26f, 264f, 134f)

            8 -> TileBounds(36f, 43f, 264f, 120f)

            else -> TileBounds(25f, 56f, 275f, 95f)
        }

    fun bounds(
        style: Int,
        hidden: Int = 0,
    ): TileBounds? = if (style < 1) null else BOUNDS.getOrNull(style * MASKS + hidden)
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
        val bounds = AiTiles.bounds(style, look.hidden)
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
        if (agent) kit.fitText(canvas, slot.secondary, 40f, 66f, 13f, LINE_ROOM, Type.face, kit.secondaryInk, LEFT)
        kit.fitText(canvas, slot.primary, 260f, 66f, 13f, PERCENT_ROOM, Type.black, kit.primaryInk, RIGHT)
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
        kit.fitText(canvas, slot.primary, 150f, 104f, 24f, HALF_INNER, Type.black, kit.primaryInk, CENTER)
        if (agent) kit.fitText(canvas, slot.secondary, 150f, 136f, 13f, HALF_ROOM, Type.face, kit.secondaryInk, CENTER)
    }

    private fun big(
        canvas: Canvas,
        slot: WidgetSlot,
        agent: Boolean,
    ) {
        kit.fitText(canvas, slot.primary, 150f, 92f, 56f, BIG_ROOM, Type.black, kit.lineInk, CENTER)
        if (agent) kit.fitText(canvas, slot.secondary, 150f, 120f, 14f, BIG_ROOM, Type.face, kit.secondaryInk, CENTER)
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
        pair(canvas, slot, 128f, 13f, BATTERY_ROOM, agent)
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
        pair(canvas, slot, 110f, 14f, DOTS_ROOM, agent)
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
        val y = if (agent) 80f else 88f
        kit.fitText(canvas, slot.primary, 166f, y, 26f, UPRIGHT_ROOM, Type.black, kit.primaryInk, LEFT)
        if (agent) kit.fitText(canvas, slot.secondary, 166f, 102f, 13f, UPRIGHT_ROOM, Type.face, kit.secondaryInk, LEFT)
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
        val y = if (agent) 76f else 88f
        kit.fitText(canvas, slot.primary, 134f, y, 22f, CARD_ROOM, Type.black, kit.primaryInk, LEFT)
        if (agent) kit.fitText(canvas, slot.secondary, 134f, 98f, 12f, CARD_ROOM, Type.face, kit.secondaryInk, LEFT)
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
        kit.fitText(canvas, slot.primary, 260f, 60f, 13f, PERCENT_ROOM, Type.black, kit.primaryInk, RIGHT)
        text(canvas, PERCENTS[f2], 260f, 100f, 13f, Type.black, kit.primaryInk, RIGHT)
        if (agent) {
            kit.fitText(canvas, slot.secondary, 40f, 60f, 13f, LINE_ROOM, Type.bold, kit.secondaryInk, LEFT)
            // The second agent's name, separator and window are one run, shrunk together to the room left.
            kit.tText.typeface = Type.bold
            kit.tText.textSize = 13f
            val name = kit.tText.measureText(slot.name2)
            val sep = kit.tText.measureText(SEP)
            val total = name + sep + kit.tText.measureText(slot.label2)
            val k = if (total > LINE_ROOM) LINE_ROOM / total else 1f
            text(canvas, slot.name2, 40f, 100f, 13f * k, Type.bold, kit.secondaryInk, LEFT)
            text(canvas, SEP, 40f + name * k, 100f, 13f * k, Type.bold, kit.secondaryInk, LEFT)
            text(canvas, slot.label2, 40f + (name + sep) * k, 100f, 13f * k, Type.bold, kit.secondaryInk, LEFT)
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
        if (agent) kit.fitText(canvas, slot.secondary, 30f, 74f, 14f, THIN_LINE_ROOM, Type.face, kit.secondaryInk, LEFT)
        kit.fitText(canvas, slot.primary, 270f, 74f, 14f, PERCENT_ROOM, Type.bold, kit.primaryInk, RIGHT)
        kit.tStroke.strokeWidth = 2f
        kit.tStroke.color = kit.outlineInk
        canvas.drawLine(30f, 90f, 270f, 90f, kit.tStroke)
        kit.tStroke.color = kit.lineInk
        if (f > 0f) canvas.drawLine(30f, 90f, 30f + 240f * f, 90f, kit.tStroke)
    }

    /** "62% · Claude · 5 h" centred on the tile, shrunk as one run to [room]; the percent alone if hidden. */
    private fun pair(
        canvas: Canvas,
        slot: WidgetSlot,
        y: Float,
        size: Float,
        room: Float,
        agent: Boolean,
    ) {
        if (!agent) {
            kit.fitText(canvas, slot.primary, 150f, y, size, room, Type.face, kit.secondaryInk, CENTER)
            return
        }
        kit.tText.textSize = size
        kit.tText.typeface = Type.face
        val first = kit.tText.measureText(slot.primary)
        val sep = kit.tText.measureText(SEP)
        val total = first + sep + kit.tText.measureText(slot.secondary)
        val k = if (total > room) room / total else 1f
        val x = 150f - total * k / 2
        text(canvas, slot.primary, x, y, size * k, Type.face, kit.secondaryInk, LEFT)
        text(canvas, SEP, x + first * k, y, size * k, Type.face, kit.secondaryInk, LEFT)
        text(canvas, slot.secondary, x + (first + sep) * k, y, size * k, Type.face, kit.secondaryInk, LEFT)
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

        // Room, in tile units, each live string has inside the padded bounds from its anchor.
        val LEFT = Paint.Align.LEFT
        val CENTER = Paint.Align.CENTER
        val RIGHT = Paint.Align.RIGHT
        const val PERCENT_ROOM = 56f
        const val LINE_ROOM = 150f
        const val THIN_LINE_ROOM = 170f
        const val HALF_INNER = 96f
        const val HALF_ROOM = 126f
        const val BIG_ROOM = 116f
        const val BATTERY_ROOM = 166f
        const val DOTS_ROOM = 196f
        const val UPRIGHT_ROOM = 66f
        const val CARD_ROOM = 116f
    }
}
