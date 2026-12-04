package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The clock's styles' content boxes, in design-tile units. Style 1 (index 0) is the classic box: null. */
object ClockTiles {
    /** One tile unit in dp: the large title's 32 sp over the design's 52. */
    const val UNIT_DP = 0.62f

    // Index = style. Each is the style's tight content box in its 300x160 tile, all parts shown.
    private val BOUNDS =
        arrayOf<TileBounds?>(
            null,
            TileBounds(56f, 60f, 250f, 100f),
            TileBounds(40f, 42f, 260f, 132f),
            TileBounds(90f, 22f, 210f, 154f),
            TileBounds(116f, 32f, 184f, 128f),
            TileBounds(70f, 46f, 230f, 118f),
            TileBounds(66f, 44f, 234f, 116f),
            TileBounds(66f, 54f, 264f, 106f),
            TileBounds(70f, 50f, 230f, 128f),
            TileBounds(88f, 18f, 212f, 142f),
            TileBounds(84f, 54f, 234f, 128f),
            TileBounds(60f, 36f, 238f, 124f),
        )

    fun bounds(style: Int): TileBounds? = BOUNDS.getOrNull(style)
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
        style: Int,
        look: OverlayLook,
    ) {
        val bounds = ClockTiles.bounds(style)
        if (bounds == null) {
            style1(canvas, box, slot, look)
            return
        }
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, bounds)
        when (style) {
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
                minuteRing(canvas, slot)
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
        text(canvas, slot.shownPrimary, 168f, 92f, 40f, Type.black, kit.primaryInk, Paint.Align.RIGHT)
        text(canvas, slot.shownSecondary, 176f, 92f, 16f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
    }

    private fun thin(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        text(canvas, slot.shownPrimary, 150f, 100f, 76f, Type.face, kit.primaryInk, Paint.Align.CENTER)
        text(canvas, slot.shownSecondary, 150f, 128f, 14f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    private fun dial(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.tStroke.color = kit.trackInk
        kit.tStroke.strokeWidth = 2f
        canvas.drawCircle(150f, 78f, 54f, kit.tStroke)
        dialFace(canvas, slot, 150f, 78f, 54f, true)
        text(canvas, slot.shownSecondary, 150f, 150f, 13f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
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
        text(canvas, slot.shownPrimary, 150f, 86f, 52f, Type.black, kit.lineInk, Paint.Align.CENTER)
        text(canvas, slot.shownSecondary, 150f, 114f, 16f, Type.face, kit.softAccent, Paint.Align.CENTER)
    }

    private fun pill(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.tFill.color = kit.cardInk
        kit.rect.set(66f, 44f, 234f, 116f)
        canvas.drawRoundRect(kit.rect, 36f, 36f, kit.tFill)
        text(canvas, slot.shownPrimary, 150f, 95f, 40f, Type.black, kit.primaryInk, Paint.Align.CENTER)
    }

    /** The day and date to the left of the time; the divider stays when either is hidden. */
    private fun dateBeside(
        canvas: Canvas,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        if (look.shows(OverlayPart.DAY)) {
            // NOTE: the plan asks for an uppercase day; WidgetSlot has none yet, so this is the locale's short day.
            text(canvas, slot.dayShort, 118f, 74f, 14f, Type.bold, kit.secondaryInk, Paint.Align.RIGHT)
        }
        if (look.shows(OverlayPart.DATE)) {
            text(canvas, slot.dateShort, 118f, 98f, 18f, Type.bold, kit.primaryInk, Paint.Align.RIGHT)
        }
        line(canvas, 134f, 54f, 134f, 106f, kit.outlineInk, 2f)
        text(canvas, slot.shownPrimary, 148f, 99f, 46f, Type.black, kit.primaryInk, Paint.Align.LEFT)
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
        canvas.drawText(slot.shownPrimary, 150f, 96f, p)
        text(canvas, slot.shownSecondary, 150f, 124f, 14f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    private fun minuteRing(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val p = kit.tStroke
        p.strokeWidth = 4f
        p.color = kit.trackInk
        canvas.drawCircle(150f, 80f, 58f, p)
        p.color = kit.lineInk
        kit.rect.set(92f, 22f, 208f, 138f)
        canvas.drawArc(kit.rect, -90f, FULL_TURN * slot.minute / MINUTES, false, p)
        text(canvas, slot.shownPrimary, 150f, 88f, 32f, Type.black, kit.primaryInk, Paint.Align.CENTER)
        text(canvas, slot.shownSecondary, 150f, 110f, 12f, Type.face, kit.secondaryInk, Paint.Align.CENTER)
    }

    /** The 12-hour time with its AM or PM, and the long day and date centred as a pair. */
    private fun twelveHour(
        canvas: Canvas,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        text(canvas, slot.time12, 140f, 94f, 52f, Type.black, kit.primaryInk, Paint.Align.CENTER)
        text(canvas, slot.ampm, 204f, 68f, 16f, Type.black, kit.lineInk, Paint.Align.LEFT)
        val day = look.shows(OverlayPart.DAY)
        val date = look.shows(OverlayPart.DATE)
        val p = kit.tText
        p.typeface = Type.face
        p.textSize = 14f
        val dayW = if (day) p.measureText(slot.dayLong) else 0f
        val dateW = if (date) p.measureText(slot.dateLong) else 0f
        val gap = if (day && date) SPACE else 0f
        var x = 150f - (dayW + gap + dateW) / 2
        if (day) {
            text(canvas, slot.dayLong, x, 124f, 14f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
        }
        x += dayW + gap
        if (date) {
            text(canvas, slot.dateLong, x, 124f, 14f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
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
        if (look.shows(OverlayPart.DAY)) {
            text(canvas, slot.dayLong, 164f, 76f, 22f, Type.bold, kit.primaryInk, Paint.Align.LEFT)
        }
        if (look.shows(OverlayPart.DATE)) {
            text(canvas, slot.dateShort, 164f, 102f, 16f, Type.face, kit.secondaryInk, Paint.Align.LEFT)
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
    }
}
