package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The clock's styles' content boxes, in design-tile units. Style 1 (index 0) is the classic box ([classic]). */
object ClockTiles {
    /** One tile unit in dp: the large title's 32 sp over the design's 52. */
    const val UNIT_DP = 0.62f

    private const val MASKS = 32
    private const val PAD = 4f

    // Index = style * 32 + hidden mask. Each is the SVG's measured extents (strokes included) of what the style draws
    // with those parts hidden, padded by 4 tile units. Filled once, so drawing allocates nothing.
    private val BOUNDS =
        arrayOfNulls<TileBounds>(Overlay.CLOCK.styles * MASKS).also {
            for (style in 1 until Overlay.CLOCK.styles) {
                for (hidden in 0 until MASKS) it[style * MASKS + hidden] = build(style, hidden)
            }
        }

    /** The padded extents of [style] with the parts in the [hidden] mask left out. */
    private fun build(
        style: Int,
        hidden: Int,
    ): TileBounds {
        val day = OverlayRules.shows(Overlay.CLOCK, hidden, OverlayPart.DAY)
        val date = OverlayRules.shows(Overlay.CLOCK, hidden, OverlayPart.DATE)
        val any = day || date
        return when (style) {
            1 -> if (any) tile(64f, 52f, 242f, 101f) else tile(64f, 52f, 168f, 101f)
            2 -> if (any) tile(53f, 25f, 247f, 131f) else tile(53f, 25f, 247f, 115f)
            3 -> if (any) tile(95f, 23f, 205f, 152f) else tile(95f, 23f, 205f, 133f)
            4 -> tile(120f, 21f, 180f, 137f)
            5 -> if (any) tile(83f, 35f, 217f, 117f) else tile(83f, 35f, 217f, 96f)
            6 -> tile(66f, 44f, 234f, 116f)
            7 -> if (any) tile(72f, 53f, 267f, 109f) else tile(148f, 53f, 267f, 109f)
            8 -> if (any) tile(71f, 36f, 229f, 127f) else tile(71f, 36f, 229f, 108f)
            9 -> tile(90f, 20f, 210f, 140f)
            10 -> if (any) tile(88f, 43f, 231f, 127f) else tile(88f, 43f, 231f, 104f)
            else -> if (any) tile(62f, 38f, 226f, 122f) else tile(62f, 38f, 146f, 122f)
        }
    }

    private fun tile(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) = TileBounds(left - PAD, top - PAD, right + PAD, bottom + PAD)

    private fun measured(
        style: Int,
        hidden: Int,
    ): TileBounds? = if (style < 1) null else BOUNDS.getOrNull(style * MASKS + hidden)

    /** True while [look]'s style still draws in the classic box, which [WidgetPainter] sizes itself. */
    fun classic(look: OverlayLook): Boolean = look.style < 1

    /** [look]'s tile in design units: its measured extents, or the whole design tile where it has none. */
    fun bounds(look: OverlayLook): TileBounds = measured(look.style, look.hidden) ?: DESIGN_TILE
}

/** Draws the clock in its chosen style. */
internal class ClockStyles(
    private val kit: WidgetKit,
) {
    private val twoDigits = Array(MINUTES) { if (it < TEN) "0$it" else "$it" }

    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        if (ClockTiles.classic(look)) {
            style1(canvas, box, slot, look)
            return
        }
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, ClockTiles.bounds(look))
        when (look.style) {
            1 -> {
                oneLine(canvas, slot)
            }

            2 -> {
                thin(canvas, slot)
            }

            3 -> {
                dial(canvas, slot)
            }

            4 -> {
                hoursOverMinutes(canvas, slot)
            }

            5 -> {
                blue(canvas, slot)
            }

            6 -> {
                pill(canvas, slot)
            }

            7 -> {
                dateBeside(canvas, slot, look)
            }

            8 -> {
                outline(canvas, slot)
            }

            9 -> {
                minuteRing(canvas, slot, look)
            }

            10 -> {
                twelveHour(canvas, slot, look)
            }

            else -> {
                smallDial(canvas, slot, look)
            }
        }
        kit.endTile(canvas)
        canvas.restore()
    }

    private fun oneLine(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.fitText(canvas, slot.time, 168f, 92f, 40f, 108f, Type.black, kit.primaryInk, Paint.Align.RIGHT)
        kit.fitText(canvas, slot.secondary, 176f, 92f, 16f, 70f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
    }

    private fun thin(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.fitText(canvas, slot.time, 150f, 100f, 76f, 202f, Type.face, kit.primaryInk, Paint.Align.CENTER)
        kit.fitText(canvas, slot.secondary, 150f, 128f, 14f, 202f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    private fun dial(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.tStroke.color = kit.trackInk
        kit.tStroke.strokeWidth = 2f
        canvas.drawCircle(150f, 78f, 54f, kit.tStroke)
        dialFace(canvas, slot, 150f, 78f, 54f, true)
        kit.fitText(canvas, slot.secondary, 150f, 150f, 13f, 118f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    private fun hoursOverMinutes(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        text(canvas, twoDigits[slot.hour], 150f, 72f, 52f, Type.black, kit.primaryInk, Paint.Align.CENTER)
        text(canvas, twoDigits[slot.minute], 150f, 126f, 52f, Type.black, kit.lineInk, Paint.Align.CENTER)
    }

    private fun blue(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.fitText(canvas, slot.time, 150f, 86f, 52f, 142f, Type.black, kit.lineInk, Paint.Align.CENTER)
        kit.fitText(canvas, slot.secondary, 150f, 114f, 16f, 142f, Type.face, kit.softAccent, Paint.Align.CENTER)
    }

    private fun pill(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.tFill.color = kit.cardInk
        kit.rect.set(66f, 44f, 234f, 116f)
        canvas.drawRoundRect(kit.rect, 36f, 36f, kit.tFill)
        kit.fitText(canvas, slot.time, 150f, 95f, 40f, 150f, Type.black, kit.primaryInk, Paint.Align.CENTER)
    }

    /** The day and date to the left of the time, with the divider; a lone one is centred, none drops the divider. */
    private fun dateBeside(
        canvas: Canvas,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        val day = look.shows(OverlayPart.DAY)
        val date = look.shows(OverlayPart.DATE)
        if (day) {
            // NOTE: the plan asks for an uppercase day; WidgetSlot has none yet, so this is the locale's short day.
            val y = if (date) 74f else 85f
            kit.fitText(canvas, slot.dayShort, 118f, y, 14f, 50f, Type.bold, kit.secondaryInk, Paint.Align.RIGHT)
        }
        if (date) {
            val y = if (day) 98f else 87f
            kit.fitText(canvas, slot.dateShort, 118f, y, 18f, 50f, Type.bold, kit.primaryInk, Paint.Align.RIGHT)
        }
        if (day || date) line(canvas, 134f, 54f, 134f, 106f, kit.outlineInk, 2f)
        kit.fitText(canvas, slot.time, 148f, 99f, 46f, 123f, Type.black, kit.primaryInk, Paint.Align.LEFT)
    }

    private fun outline(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val p = kit.tStroke
        p.typeface = Type.black
        p.textSize = 60f
        p.textAlign = Paint.Align.CENTER
        p.color = kit.primaryInk
        p.strokeWidth = 1.6f
        val w = p.measureText(slot.time)
        if (w > OUTLINE_ROOM) {
            p.textSize = 60f * OUTLINE_ROOM / w
        }
        canvas.drawText(slot.time, 150f, 96f, p)
        kit.fitText(canvas, slot.secondary, 150f, 124f, 14f, 166f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    private fun minuteRing(
        canvas: Canvas,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        val p = kit.tStroke
        p.strokeWidth = 4f
        p.color = kit.trackInk
        canvas.drawCircle(150f, 80f, 58f, p)
        p.color = kit.lineInk
        kit.rect.set(92f, 22f, 208f, 138f)
        canvas.drawArc(kit.rect, -90f, FULL_TURN * slot.minute / MINUTES, false, p)
        val alone = !look.shows(OverlayPart.DAY) && !look.shows(OverlayPart.DATE)
        val y = if (alone) 92f else 88f
        kit.fitText(canvas, slot.time, 150f, y, 32f, 96f, Type.black, kit.primaryInk, Paint.Align.CENTER)
        kit.fitText(canvas, slot.secondary, 150f, 110f, 12f, 90f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    /** The 12-hour time with its AM or PM, and the long day and date centred as a pair. */
    private fun twelveHour(
        canvas: Canvas,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        kit.fitText(canvas, slot.time12, 140f, 94f, 52f, 112f, Type.black, kit.primaryInk, Paint.Align.CENTER)
        kit.fitText(canvas, slot.ampm, 204f, 68f, 16f, 31f, Type.black, kit.lineInk, Paint.Align.LEFT)
        val day = look.shows(OverlayPart.DAY)
        val date = look.shows(OverlayPart.DATE)
        val p = kit.tText
        p.typeface = Type.face
        p.textSize = 14f
        val dayW = if (day) p.measureText(slot.dayLong) else 0f
        val dateW = if (date) p.measureText(slot.dateLong) else 0f
        val gap = if (day && date) SPACE else 0f
        val k = minOf(1f, PAIR_ROOM / (dayW + gap + dateW).coerceAtLeast(1f))
        val size = 14f * k
        var x = 150f - (dayW + gap + dateW) * k / 2
        if (day) {
            text(canvas, slot.dayLong, x, 124f, size, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        }
        x += (dayW + gap) * k
        if (date) {
            text(canvas, slot.dateLong, x, 124f, size, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        }
    }

    private fun smallDial(
        canvas: Canvas,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        kit.tFill.color = kit.cardInk
        canvas.drawCircle(104f, 80f, 42f, kit.tFill)
        dialFace(canvas, slot, 104f, 80f, 42f, false)
        val day = look.shows(OverlayPart.DAY)
        val date = look.shows(OverlayPart.DATE)
        if (day) {
            val y = if (date) 76f else 88f
            kit.fitText(canvas, slot.dayLong, 164f, y, 22f, 66f, Type.bold, kit.primaryInk, Paint.Align.LEFT)
        }
        if (date) {
            val y = if (day) 102f else 86f
            kit.fitText(canvas, slot.dateShort, 164f, y, 16f, 66f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        }
    }

    /** Hour marks (when [ticks]), the two hands and the centre dot of a dial of radius [r] at ([cx], [cy]). */
    private fun dialFace(
        canvas: Canvas,
        slot: WidgetSlot,
        cx: Float,
        cy: Float,
        r: Float,
        ticks: Boolean,
    ) {
        if (ticks) {
            for (i in 0 until HOURS) {
                val a = i * 30 * PI.toFloat() / HALF_TURN
                val major = i % 3 == 0
                val inner = if (major) 0.72f else 0.8f
                val sa = sin(a)
                val ca = cos(a)
                line(
                    canvas,
                    cx + sa * r * 0.9f,
                    cy - ca * r * 0.9f,
                    cx + sa * r * inner,
                    cy - ca * r * inner,
                    if (major) kit.primaryInk else kit.secondaryInk,
                    if (major) 2.5f else 1.5f,
                )
            }
        }
        hand(canvas, cx, cy, 30f * (slot.hour % HOURS) + slot.minute / 2f, r * 0.5f, 4f)
        hand(canvas, cx, cy, 6f * slot.minute, r * 0.72f, 2.5f)
        kit.tFill.color = kit.lineInk
        canvas.drawCircle(cx, cy, 3.5f, kit.tFill)
    }

    private fun hand(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        degrees: Float,
        length: Float,
        width: Float,
    ) {
        val a = (degrees - 90f) * PI.toFloat() / HALF_TURN
        line(canvas, cx, cy, cx + cos(a) * length, cy + sin(a) * length, kit.primaryInk, width)
    }

    private fun line(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Int,
        width: Float,
    ) {
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = width
        canvas.drawLine(x1, y1, x2, y2, kit.tStroke)
    }

    private fun text(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
    ) {
        val p = kit.tText
        p.typeface = face
        p.textSize = size
        p.color = color
        p.textAlign = align
        canvas.drawText(s, x, y, p)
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

    private companion object {
        const val MINUTES = 60
        const val HOURS = 12
        const val TEN = 10
        const val FULL_TURN = 360f
        const val HALF_TURN = 180f
        const val SPACE = 4f
        const val OUTLINE_ROOM = 166f
        const val PAIR_ROOM = 132f
    }
}
