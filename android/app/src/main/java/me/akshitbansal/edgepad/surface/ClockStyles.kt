package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The clock's styles' content boxes, in design-tile units. Each is the SVG's measured extents (strokes included) of
 * what the style draws for one layout, hours form and set of hidden parts, padded by 4 tile units.
 */
object ClockTiles {
    /** One tile unit in dp: the large title's 32 sp over the design's 52. */
    const val UNIT_DP = 0.62f

    private const val MASKS = 4
    private const val PAD = 4f

    // Index = ((style * 2 + one-line) * 2 + 12 h) * MASKS + hidden mask. Filled once, so drawing allocates nothing.
    private val BOUNDS = Array(OverlayCatalogue.count(Overlay.CLOCK) * 2 * 2 * MASKS) { build(it) }

    private fun key(
        style: Int,
        oneLine: Boolean,
        h12: Boolean,
        hidden: Int,
    ): Int = ((style * 2 + (if (oneLine) 1 else 0)) * 2 + (if (h12) 1 else 0)) * MASKS + hidden

    private fun build(i: Int): TileBounds {
        val hidden = i % MASKS
        val h12 = i / MASKS % 2 == 1
        val ln = i / (MASKS * 2) % 2 == 1
        val style = i / (MASKS * 4)
        val day = OverlayRules.shows(Overlay.CLOCK, hidden, OverlayPart.DAY)
        val date = OverlayRules.shows(Overlay.CLOCK, hidden, OverlayPart.DATE)
        val any = day || date
        return when (style) {
            0 -> {
                shaped(any, ln, tile(74f, 61f, 226f, 99f), tile(26f, 61f, 272f, 99f), tile(74f, 49f, 226f, 115f))
            }

            1 -> {
                tile(95f, 23f, 205f, 133f)
            }

            2 -> {
                hoursOverMinutes(ln, h12, any)
            }

            3 -> {
                shaped(any, ln, tile(66f, 44f, 234f, 116f), tile(31f, 47f, 269f, 113f), tile(70f, 34f, 230f, 118f))
            }

            4 -> {
                shaped(any, ln, tile(88f, 65f, 212f, 99f), tile(72f, 53f, 267f, 109f), tile(75f, 50f, 225f, 113f))
            }

            5 -> {
                shaped(any, ln, tile(67f, 56f, 233f, 102f), tile(20f, 61f, 270f, 99f), tile(67f, 48f, 233f, 123f))
            }

            6 -> {
                if (ln && any) tile(36f, 20f, 274f, 140f) else tile(90f, 20f, 210f, 140f)
            }

            7 -> {
                shaped(any, ln, tile(108f, 38f, 192f, 122f), tile(62f, 38f, 230f, 122f), tile(85f, 20f, 215f, 133f))
            }

            8 -> {
                tiles(ln, h12, any)
            }

            9 -> {
                shaped(day, ln, tile(80f, 63f, 220f, 99f), tile(20f, 62f, 282f, 94f), tile(76f, 33f, 224f, 112f))
            }

            else -> {
                dayFirst(ln, day, date)
            }
        }
    }

    /** [none] when nothing but the time shows, else [oneLine] or [stacked] by layout. */
    private fun shaped(
        something: Boolean,
        ln: Boolean,
        none: TileBounds,
        oneLine: TileBounds,
        stacked: TileBounds,
    ): TileBounds =
        when {
            !something -> none
            ln -> oneLine
            else -> stacked
        }

    private fun hoursOverMinutes(
        ln: Boolean,
        h12: Boolean,
        any: Boolean,
    ): TileBounds =
        when {
            !ln -> tile(92f, 25f, 208f, if (any) 143f else 113f)
            any -> tile(42f, 63f, 274f, 93f)
            else -> tile(42f, 63f, if (h12) 170f else 146f, 93f)
        }

    /** Two tiles, the colon and the AM or PM, with the date under them or, on one line, beside. */
    private fun tiles(
        ln: Boolean,
        h12: Boolean,
        any: Boolean,
    ): TileBounds {
        val width = TILES_WIDTH + (if (h12) TILES_AP else 0f) + (if (ln && any) TILES_DATE else 0f)
        val left = 150f - width / 2
        return if (!ln && any) tile(left, 38f, left + width, 134f) else tile(left, 48f, left + width, 112f)
    }

    private fun dayFirst(
        ln: Boolean,
        day: Boolean,
        date: Boolean,
    ): TileBounds {
        val any = day || date
        val h = (if (day) DAY_ROW else 0f) + TIME_ROW + (if (date) DATE_ROW else 0f)
        return when {
            !ln -> tile(70f, 80f - h / 2, 235f, 80f + h / 2)
            any -> tile(30f, 58f, 270f, 100f)
            else -> tile(30f, 64f, 160f, 98f)
        }
    }

    private fun tile(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) = TileBounds(left - PAD, top - PAD, right + PAD, bottom + PAD)

    /** True while [look]'s style still draws in the classic box, which [WidgetPainter] sizes itself: never now. */
    fun classic(look: OverlayLook): Boolean = false

    /** [look]'s tile in design units: its measured extents, or the whole design tile where it has none. */
    fun bounds(look: OverlayLook): TileBounds =
        BOUNDS.getOrNull(
            key(
                look.style,
                look.layout == OverlayLayout.ONE_LINE,
                look.hours == ClockHours.H12,
                look.hidden and (MASKS - 1),
            ),
        ) ?: DESIGN_TILE

    // The widths and rows the Tiles and Day first styles are laid out from, here so the bounds and the drawing agree.
    internal const val TILES_WIDTH = 187f
    internal const val TILES_AP = 26f
    internal const val TILES_DATE = 110f
    internal const val DAY_ROW = 28f
    internal const val TIME_ROW = 42f
    internal const val DATE_ROW = 23f
}

/**
 * Draws the clock in its chosen style. [weekLetters] are the seven day letters, Monday first, for the Week strip; the
 * day is told from the others by its letters, which each language keeps distinct.
 */
internal class ClockStyles(
    private val kit: WidgetKit,
    private val weekLetters: Array<String>,
) {
    private val twoDigits = Array(MINUTES) { if (it < TEN) "0$it" else "$it" }
    private val hours12 = Array(HOURS + 1) { "$it" }

    // The look being drawn, unpacked once per draw so every style reads the same facts.
    private val ink = IntArray(PARTS)
    private var black: Typeface = Type.black
    private var bold: Typeface = Type.bold
    private var regular: Typeface = Type.face
    private var stacked = true
    private var h12 = false
    private var showDay = true
    private var showDate = true
    private var fs = 1f

    private val any get() = showDay || showDate

    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        ink[0] = kit.partColour(look, 0, kit.primaryInk)
        ink[1] = kit.partColour(look, 1, kit.secondaryInk)
        ink[2] = kit.partColour(look, 2, kit.secondaryInk)
        ink[3] = kit.partColour(look, 3, kit.lineInk)
        black = kit.face(look, Weight.BLACK)
        bold = kit.face(look, Weight.BOLD)
        regular = kit.face(look, Weight.REGULAR)
        stacked = look.layout == OverlayLayout.STACKED
        h12 = look.hours == ClockHours.H12
        showDay = look.shows(OverlayPart.DAY)
        showDate = look.shows(OverlayPart.DATE)
        fs = look.fontSize
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, ClockTiles.bounds(look))
        when (look.style) {
            0 -> {
                digital(canvas, slot)
            }

            1 -> {
                analog(canvas, slot)
            }

            2 -> {
                hoursOverMinutes(canvas, slot)
            }

            3 -> {
                pill(canvas, slot)
            }

            4 -> {
                separated(canvas, slot)
            }

            5 -> {
                outline(canvas, slot)
            }

            6 -> {
                minuteRing(canvas, slot)
            }

            7 -> {
                smallDial(canvas, slot)
            }

            8 -> {
                tiles(canvas, slot)
            }

            9 -> {
                weekStrip(canvas, slot)
            }

            else -> {
                dayFirst(canvas, slot)
            }
        }
        kit.endTile(canvas)
        canvas.restore()
    }

    private fun digital(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        when {
            !any -> {
                timeRun(canvas, slot, 150f, 98f, 52f, 152f, Paint.Align.CENTER)
            }

            stacked -> {
                timeRun(canvas, slot, 150f, 86f, 52f, 152f, Paint.Align.CENTER)
                pair(canvas, 150f, 110f, 21f, 152f, Paint.Align.CENTER, slot.dayShort, slot.dateShort, regular)
            }

            else -> {
                timeRun(canvas, slot, 156f, 98f, 52f, 130f, Paint.Align.RIGHT)
                pair(canvas, 166f, 88f, 21f, 106f, Paint.Align.LEFT, slot.dayShort, slot.dateShort, regular)
            }
        }
    }

    /** The dial with the day's letters and dd/MM/yy inside it. A dial has no 12 or 24 hours. */
    private fun analog(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.tStroke.color = kit.trackInk
        kit.tStroke.strokeWidth = 2f
        canvas.drawCircle(150f, 78f, 54f, kit.tStroke)
        dialFace(canvas, slot, 150f, 78f, 54f, true)
        if (!stacked) {
            pair(canvas, 150f, 106f, 15f, 80f, Paint.Align.CENTER, slot.dayTwo, slot.dateDmy, bold, regular)
            return
        }
        val both = showDay && showDate
        if (showDay) {
            val y = if (both) 100f else 104f
            kit.fitText(canvas, slot.dayTwo, 150f, y, sz(18f), 70f, bold, ink[1], Paint.Align.CENTER)
        }
        if (showDate) {
            val y = if (both) 113f else 106f
            kit.fitText(canvas, slot.dateDmy, 150f, y, sz(15f), 70f, regular, ink[2], Paint.Align.CENTER)
        }
    }

    /** Hours over minutes (side by side on one line), the hours in the time colour and the minutes in the accent. */
    private fun hoursOverMinutes(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val hh = hourText(slot)
        val mm = twoDigits[slot.minute]
        if (stacked) {
            kit.fitText(canvas, hh, 150f, 62f, sz(52f), 80f, black, ink[0], Paint.Align.CENTER)
            kit.fitText(canvas, mm, 150f, 112f, sz(52f), 80f, black, ink[3], Paint.Align.CENTER)
            if (h12) {
                val p = kit.tText
                p.typeface = black
                p.textSize = sz(52f)
                val w = minOf(p.measureText(mm), 80f)
                kit.fitText(canvas, slot.ampm, 150f + w / 2 + 4f, 86f, sz(16f), 30f, black, ink[3], Paint.Align.LEFT)
            }
            pair(canvas, 150f, 138f, 18f, 120f, Paint.Align.CENTER, slot.dayShort, slot.dateShort, regular)
        } else {
            kit.fitText(canvas, hh, 90f, 92f, sz(40f), 48f, black, ink[0], Paint.Align.RIGHT)
            kit.fitText(canvas, mm, 98f, 92f, sz(40f), 48f, black, ink[3], Paint.Align.LEFT)
            if (h12) {
                kit.fitText(canvas, slot.ampm, 148f, 72f, sz(13f), 24f, black, ink[3], Paint.Align.LEFT)
            }
            pair(canvas, 174f, 86f, 18f, 100f, Paint.Align.LEFT, slot.dayShort, slot.dateShort, regular)
        }
    }

    /** The time on a soft pill; with the day and date it grows to hold them, beside the time or under it. */
    private fun pill(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.tFill.color = kit.cardInk
        when {
            !any -> {
                kit.rect.set(66f, 44f, 234f, 116f)
                canvas.drawRoundRect(kit.rect, 36f, 36f, kit.tFill)
                timeRun(canvas, slot, 150f, 95f, 40f, 140f, Paint.Align.CENTER)
            }

            stacked -> {
                kit.rect.set(70f, 34f, 230f, 118f)
                canvas.drawRoundRect(kit.rect, 30f, 30f, kit.tFill)
                timeRun(canvas, slot, 150f, 76f, 40f, 130f, Paint.Align.CENTER)
                pair(canvas, 150f, 100f, 16f, 130f, Paint.Align.CENTER, slot.dayShort, slot.dateShort, regular)
            }

            else -> {
                kit.rect.set(31f, 47f, 269f, 113f)
                canvas.drawRoundRect(kit.rect, 33f, 33f, kit.tFill)
                timeRun(canvas, slot, 146f, 91f, 40f, 100f, Paint.Align.RIGHT)
                pair(canvas, 158f, 85f, 16f, 92f, Paint.Align.LEFT, slot.dayShort, slot.dateShort, regular)
            }
        }
    }

    /** The day in capitals and the date to the left of the time with a divider, or above it with a rule. */
    private fun separated(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        when {
            !any -> {
                timeRun(canvas, slot, 150f, 98f, 46f, 123f, Paint.Align.CENTER)
            }

            stacked -> {
                pair(canvas, 150f, 62f, 16f, 150f, Paint.Align.CENTER, slot.dayUpper, slot.dateShort, bold)
                line(canvas, 105f, 72f, 195f, 72f, kit.outlineInk, 2f)
                timeRun(canvas, slot, 150f, 112f, 46f, 150f, Paint.Align.CENTER)
            }

            else -> {
                if (showDay) {
                    val y = if (showDate) 74f else 85f
                    kit.fitText(canvas, slot.dayUpper, 118f, y, sz(16f), 50f, bold, ink[1], Paint.Align.RIGHT)
                }
                if (showDate) {
                    val y = if (showDay) 98f else 87f
                    kit.fitText(canvas, slot.dateShort, 118f, y, sz(18f), 50f, bold, ink[2], Paint.Align.RIGHT)
                }
                line(canvas, 134f, 54f, 134f, 106f, kit.outlineInk, 2f)
                timeRun(canvas, slot, 148f, 99f, 46f, 123f, Paint.Align.LEFT)
            }
        }
    }

    private fun outline(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        when {
            !any -> {
                timeRun(canvas, slot, 150f, 100f, 60f, 166f, Paint.Align.CENTER, outline = true)
            }

            stacked -> {
                timeRun(canvas, slot, 150f, 92f, 60f, 166f, Paint.Align.CENTER, outline = true)
                pair(canvas, 150f, 118f, 18f, 150f, Paint.Align.CENTER, slot.dayShort, slot.dateShort, regular)
            }

            else -> {
                timeRun(canvas, slot, 160f, 94f, 44f, 140f, Paint.Align.RIGHT, outline = true)
                pair(canvas, 170f, 88f, 18f, 100f, Paint.Align.LEFT, slot.dayShort, slot.dateShort, regular)
            }
        }
    }

    /** The time in the ring, which fills with the minutes; the date under it, or on one line beside the ring. */
    private fun minuteRing(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val side = !stacked && any
        val cx = if (side) 96f else 150f
        val p = kit.tStroke
        p.strokeWidth = 4f
        p.color = kit.trackInk
        canvas.drawCircle(cx, 80f, 58f, p)
        p.color = ink[3]
        kit.rect.set(cx - 58f, 22f, cx + 58f, 138f)
        canvas.drawArc(kit.rect, -90f, FULL_TURN * slot.minute / MINUTES, false, p)
        val below = !side && any
        val y =
            when {
                below -> if (h12) 76f else 82f
                else -> if (h12) 85f else 92f
            }
        timeRun(canvas, slot, cx, y, 34f, 90f, Paint.Align.CENTER, withAp = false)
        if (h12) {
            kit.fitText(canvas, slot.ampm, cx, y + 14f, sz(13f), 40f, black, ink[3], Paint.Align.CENTER)
        }
        if (below) {
            val dateY = if (h12) 108f else 102f
            pair(canvas, cx, dateY, 16f, 88f, Paint.Align.CENTER, slot.dayShort, slot.dateShort, regular)
        } else if (side) {
            pair(canvas, 164f, 86f, 21f, 110f, Paint.Align.LEFT, slot.dayShort, slot.dateShort, regular)
        }
    }

    /** A small dial with the short day and date beside it, or under it when stacked. */
    private fun smallDial(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        kit.tFill.color = kit.cardInk
        when {
            !any -> {
                canvas.drawCircle(150f, 80f, 42f, kit.tFill)
                dialFace(canvas, slot, 150f, 80f, 42f, false)
            }

            stacked -> {
                canvas.drawCircle(150f, 60f, 38f, kit.tFill)
                dialFace(canvas, slot, 150f, 60f, 38f, false)
                pair(canvas, 150f, 128f, 20f, 130f, Paint.Align.CENTER, slot.dayShort, slot.dateShort, bold, regular)
            }

            else -> {
                canvas.drawCircle(104f, 80f, 42f, kit.tFill)
                dialFace(canvas, slot, 104f, 80f, 42f, false)
                if (showDay) {
                    val y = if (showDate) 76f else 88f
                    kit.fitText(canvas, slot.dayShort, 164f, y, sz(22f), 66f, bold, ink[1], Paint.Align.LEFT)
                }
                if (showDate) {
                    val y = if (showDay) 102f else 86f
                    kit.fitText(canvas, slot.dateShort, 164f, y, sz(20f), 66f, regular, ink[2], Paint.Align.LEFT)
                }
            }
        }
    }

    /** Hours and minutes on two soft tiles with an accent colon, the date under them or, on one line, beside. */
    private fun tiles(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val oneLineDate = !stacked && any
        val width =
            ClockTiles.TILES_WIDTH + (if (h12) ClockTiles.TILES_AP else 0f) +
                (if (oneLineDate) ClockTiles.TILES_DATE else 0f)
        val x0 = 150f - width / 2
        val top = if (stacked && any) 38f else 48f
        val base = top + 49f
        kit.tFill.color = kit.cardInk
        kit.rect.set(x0, top, x0 + TILE_W, top + TILE_H)
        canvas.drawRoundRect(kit.rect, 16f, 16f, kit.tFill)
        val x1 = x0 + TILE_W + COLON_W
        kit.rect.set(x1, top, x1 + TILE_W, top + TILE_H)
        canvas.drawRoundRect(kit.rect, 16f, 16f, kit.tFill)
        kit.tFill.color = ink[3]
        canvas.drawCircle(x0 + TILE_W + COLON_W / 2, top + 22f, 3f, kit.tFill)
        canvas.drawCircle(x0 + TILE_W + COLON_W / 2, top + 42f, 3f, kit.tFill)
        kit.fitText(canvas, hourText(slot), x0 + TILE_W / 2, base, sz(48f), 66f, black, ink[0], Paint.Align.CENTER)
        val mm = twoDigits[slot.minute]
        kit.fitText(canvas, mm, x1 + TILE_W / 2, base, sz(48f), 66f, black, ink[0], Paint.Align.CENTER)
        var end = x1 + TILE_W
        if (h12) {
            kit.fitText(canvas, slot.ampm, end + 4f, base - 24f, sz(16f), 24f, black, ink[3], Paint.Align.LEFT)
            end += ClockTiles.TILES_AP - 2f
        }
        if (stacked && any) {
            pair(canvas, 150f, 128f, 18f, 160f, Paint.Align.CENTER, slot.dayShort, slot.dateShort, regular)
        } else if (oneLineDate) {
            val room = ClockTiles.TILES_DATE - 14f
            pair(canvas, end + 14f, 86f, 18f, room, Paint.Align.LEFT, slot.dayShort, slot.dateShort, regular)
        }
    }

    /** The time with the seven days of the week, today underlined in the accent. */
    private fun weekStrip(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        when {
            !showDay -> {
                timeRun(canvas, slot, 150f, 98f, 48f, 140f, Paint.Align.CENTER)
            }

            stacked -> {
                timeRun(canvas, slot, 150f, 70f, 48f, 140f, Paint.Align.CENTER)
                week(canvas, slot, 150f, 104f, 148f, Paint.Align.CENTER)
            }

            else -> {
                timeRun(canvas, slot, 130f, 97f, 48f, 110f, Paint.Align.RIGHT)
                week(canvas, slot, 142f, 86f, 138f, Paint.Align.LEFT)
            }
        }
    }

    private fun week(
        canvas: Canvas,
        slot: WidgetSlot,
        x: Float,
        y: Float,
        room: Float,
        align: Paint.Align,
    ) {
        val p = kit.tText
        p.typeface = bold
        p.textSize = sz(14f)
        var total = WEEK_GAP * (weekLetters.size - 1)
        for (letter in weekLetters) total += p.measureText(letter)
        val k = minOf(1f, room / total.coerceAtLeast(1f))
        var at = start(x, total * k, align)
        p.textSize = sz(14f) * k
        p.textAlign = Paint.Align.LEFT
        for (letter in weekLetters) {
            val w = p.measureText(letter)
            val today = letter == slot.dayTwo
            p.color = if (today) ink[3] else ink[1]
            canvas.drawText(letter, at, y, p)
            if (today) line(canvas, at, y + 4f, at + w, y + 4f, ink[3], 2.5f)
            at += w + WEEK_GAP * k
        }
    }

    /** The day in the accent, the big time and the full date, left-aligned for a corner. */
    private fun dayFirst(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        if (stacked) {
            val h =
                (if (showDay) ClockTiles.DAY_ROW else 0f) + ClockTiles.TIME_ROW +
                    (if (showDate) ClockTiles.DATE_ROW else 0f)
            var y = 80f - h / 2
            if (showDay) {
                kit.fitText(canvas, slot.dayLong, 70f, y + 18f, sz(24f), 165f, black, ink[1], Paint.Align.LEFT)
                y += ClockTiles.DAY_ROW
            }
            timeRun(canvas, slot, 70f, y + ClockTiles.TIME_ROW, 58f, 165f, Paint.Align.LEFT)
            y += ClockTiles.TIME_ROW
            if (showDate) {
                kit.fitText(canvas, slot.dateLong, 70f, y + 19f, sz(18f), 165f, regular, ink[2], Paint.Align.LEFT)
            }
        } else {
            timeRun(canvas, slot, 30f, 97f, 46f, 130f, Paint.Align.LEFT)
            if (showDay) {
                val y = if (showDate) 74f else 85f
                kit.fitText(canvas, slot.dayLong, 174f, y, sz(22f), 96f, black, ink[1], Paint.Align.LEFT)
            }
            if (showDate) {
                val y = if (showDay) 98f else 89f
                kit.fitText(canvas, slot.dateLong, 174f, y, sz(18f), 96f, regular, ink[2], Paint.Align.LEFT)
            }
        }
    }

    /** The hours in the look's form: two digits on 24 h, 1 to 12 on 12 h. */
    private fun hourText(slot: WidgetSlot): String =
        if (h12) hours12[if (slot.hour % HOURS == 0) HOURS else slot.hour % HOURS] else twoDigits[slot.hour]

    /**
     * The time at [size] with its AM or PM small and in the accent at its top right on 12 h, the pair shrunk to [room].
     */
    private fun timeRun(
        canvas: Canvas,
        slot: WidgetSlot,
        x: Float,
        y: Float,
        size: Float,
        room: Float,
        align: Paint.Align,
        outline: Boolean = false,
        withAp: Boolean = true,
    ) {
        val p = kit.tText
        val s = sz(size)
        val ap = if (h12 && withAp) slot.ampm else ""
        p.typeface = black
        p.textSize = s
        val timeW = p.measureText(slot.time)
        p.textSize = s * AP_RATIO
        val apW = if (ap.isEmpty()) 0f else p.measureText(ap)
        val gap = if (ap.isEmpty()) 0f else GAP
        val total = timeW + gap + apW
        val k = minOf(1f, room / total.coerceAtLeast(1f))
        val left = start(x, total * k, align)
        val t = if (outline) kit.tStroke else p
        t.typeface = black
        t.textSize = s * k
        t.textAlign = Paint.Align.LEFT
        t.color = ink[0]
        if (outline) t.strokeWidth = OUTLINE_WIDTH
        canvas.drawText(slot.time, left, y, t)
        if (apW > 0f) {
            p.typeface = black
            p.textSize = s * AP_RATIO * k
            p.textAlign = Paint.Align.LEFT
            p.color = ink[3]
            canvas.drawText(ap, left + (timeW + gap) * k, y - CAP * s * k + CAP * s * AP_RATIO * k, p)
        }
    }

    /** The day and the date side by side as one run in their own colours, shrunk together to [room]. */
    private fun pair(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        room: Float,
        align: Paint.Align,
        dayText: String,
        dateText: String,
        dayFace: Typeface,
        dateFace: Typeface = dayFace,
    ) {
        val p = kit.tText
        val s = sz(size)
        p.textSize = s
        p.typeface = dayFace
        val dayW = if (showDay) p.measureText(dayText) else 0f
        p.typeface = dateFace
        val dateW = if (showDate) p.measureText(dateText) else 0f
        val gap = if (showDay && showDate) GAP else 0f
        val total = dayW + gap + dateW
        if (total <= 0f) return
        val k = minOf(1f, room / total)
        var at = start(x, total * k, align)
        p.textSize = s * k
        p.textAlign = Paint.Align.LEFT
        if (showDay) {
            p.typeface = dayFace
            p.color = ink[1]
            canvas.drawText(dayText, at, y, p)
            at += (dayW + gap) * k
        }
        if (showDate) {
            p.typeface = dateFace
            p.color = ink[2]
            canvas.drawText(dateText, at, y, p)
        }
    }

    /** Where a run [width] wide starts when [x] is its left, centre or right. */
    private fun start(
        x: Float,
        width: Float,
        align: Paint.Align,
    ): Float =
        when (align) {
            Paint.Align.CENTER -> x - width / 2
            Paint.Align.RIGHT -> x - width
            else -> x
        }

    /** [units] of text at the look's font size, before any fit-shrink. */
    private fun sz(units: Float): Float = units * fs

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
                    if (major) ink[0] else kit.secondaryInk,
                    if (major) 2.5f else 1.5f,
                )
            }
        }
        hand(canvas, cx, cy, 30f * (slot.hour % HOURS) + slot.minute / 2f, r * 0.5f, 4f)
        hand(canvas, cx, cy, 6f * slot.minute, r * 0.72f, 2.5f)
        kit.tFill.color = ink[3]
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
        line(canvas, cx, cy, cx + cos(a) * length, cy + sin(a) * length, ink[0], width)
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

    private companion object {
        const val MINUTES = 60
        const val HOURS = 12
        const val TEN = 10
        const val PARTS = 4
        const val FULL_TURN = 360f
        const val HALF_TURN = 180f
        const val GAP = 4f
        const val WEEK_GAP = 8f
        const val AP_RATIO = 0.32f
        const val CAP = 0.72f
        const val OUTLINE_WIDTH = 1.6f
        const val TILE_W = 80f
        const val TILE_H = 64f
        const val COLON_W = 27f
    }
}
