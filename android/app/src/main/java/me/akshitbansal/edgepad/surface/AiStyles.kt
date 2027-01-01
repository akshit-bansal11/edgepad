package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.LimitEntry
import me.akshitbansal.edgepad.link.LimitWindow
import me.akshitbansal.edgepad.screens.LimitWindowLabel

/** The limits one agent contributes: its [short]est window and its [week] when that is a window of its own. */
internal class AiPick(
    val short: LimitEntry,
    val week: LimitEntry?,
    /** True when the shortest window is the week itself: the overlay then has one row, not the week twice. */
    val weekOnly: Boolean,
)

/** Picks the windows the AI overlay shows for one agent. */
internal object AiWindows {
    /** [own]'s shortest window and, if it is a different one, the [week]; null when [own] has nothing to show. */
    fun pick(
        own: List<LimitEntry>,
        week: LimitWindow,
    ): AiPick? =
        own.minWithOrNull(LimitWindowLabel.shortestFirst)?.let { short ->
            AiPick(short, own.firstOrNull { it !== short && it.window == week }, short.window == week)
        }
}

/**
 * The AI usage styles' content boxes, in design-tile units (1 unit = 1 px of the design board). Each of the first nine
 * styles draws a copy per window, the shortest and the week, each with its reset line under it: side by side in One
 * line, one over the other in Stacked. The last three draw both windows in one block.
 */
object AiTiles {
    const val UNIT_DP = 1f

    /** The ring's diameter in dp, which [WidgetPainter] still reads to size the words beside a ring. */
    const val RING_DP = 56f

    internal const val RING = 0
    internal const val BAR = 1
    internal const val HALF = 2
    internal const val BIG = 3
    internal const val BATTERY = 4
    internal const val DOTS = 5
    internal const val CARD = 6
    internal const val BOTH = 7
    internal const val THIN = 8
    internal const val RINGS = 9
    internal const val PILL = 10
    internal const val FIRST = 11
    internal const val STYLES = 12

    /** The padding round every style's content. */
    internal const val PAD = 6f

    private const val PILL_GROUP = 104f
    private const val PILL_NAME = 56f
    private const val PILL_SIDE = 32f
    private const val PILL_ROW = 15f
    private const val PILL_LN_H = 33f
    private const val PILL_ST_W = 136f
    private const val PILL_ST_PAD = 18f
    private const val PILL_ST_GAP = 6f
    private const val PILL_LN_GAP = 12f

    // Index = (style * 2 + One line) * 2 + agent line shown. Filled once, so drawing allocates nothing.
    private val BOUNDS =
        Array(STYLES * 4) { i ->
            val agent = i % 2 == 1
            val ln = i / 2 % 2 == 1
            val style = i / 4
            TileBounds(0f, 0f, totalW(style, ln, agent) + 2 * PAD, totalH(style, ln, agent) + 2 * PAD)
        }

    internal fun copyW(
        style: Int,
        ln: Boolean,
    ): Float =
        when (style) {
            RING -> 164f
            BAR -> if (ln) 104f else 220f
            HALF -> 130f
            BIG -> 124f
            BATTERY -> 166f
            else -> 170f
        }

    internal fun copyH(
        style: Int,
        ln: Boolean,
        agent: Boolean,
    ): Float =
        when (style) {
            RING -> 58f
            BAR -> if (ln) 134f else 52f
            HALF -> if (agent) 108f else 86f
            BIG -> if (agent) 96f else 74f
            BATTERY -> 88f
            DOTS -> 59f
            CARD -> 102f
            BOTH -> 82f
            else -> 46f
        }

    /** The gap between the two copies. */
    internal fun gap(
        style: Int,
        ln: Boolean,
    ): Float =
        when (style) {
            RING -> if (ln) 20f else 12f
            BAR -> if (ln) 28f else 12f
            HALF -> 12f
            BIG -> if (ln) 16f else 10f
            BATTERY, BOTH, THIN -> if (ln) 16f else 14f
            DOTS -> if (ln) 20f else 16f
            else -> if (ln) 12f else 10f
        }

    /** The pill's width and height with [rows] windows. */
    internal fun pillW(
        ln: Boolean,
        agent: Boolean,
        rows: Int,
    ): Float =
        if (ln) {
            PILL_SIDE + (if (agent) PILL_NAME else 0f) + PILL_GROUP * rows + PILL_LN_GAP * (rows - 1)
        } else {
            PILL_ST_W
        }

    internal fun pillH(
        ln: Boolean,
        agent: Boolean,
        rows: Int,
    ): Float {
        if (ln) return PILL_LN_H
        val lines = rows + if (agent) 1 else 0
        return PILL_ST_PAD + PILL_ROW * lines + PILL_ST_GAP * (lines - 1)
    }

    private fun totalW(
        style: Int,
        ln: Boolean,
        agent: Boolean,
    ): Float =
        when (style) {
            RINGS -> if (ln) 200f else 100f
            PILL -> pillW(ln, agent, 2)
            FIRST -> if (ln) 254f else 130f
            else -> if (ln) 2 * copyW(style, true) + gap(style, true) else copyW(style, false)
        }

    private fun totalH(
        style: Int,
        ln: Boolean,
        agent: Boolean,
    ): Float =
        when (style) {
            RINGS -> if (ln) 84f else 159f
            PILL -> pillH(ln, agent, 2)
            FIRST -> if (ln) 34f else 62f
            else -> copyH(style, ln, agent).let { if (ln) it else 2 * it + gap(style, false) }
        }

    /** How many windows [slot] shows: one when the laptop reports only a week, else two. */
    internal fun rows(slot: WidgetSlot): Int = if (slot.ai[WidgetSlot.AI_WEEK].secondary.isEmpty()) 1 else 2

    /** Both windows with their reset lines: the whole tile. */
    fun bounds(look: OverlayLook): TileBounds {
        val style = look.style.coerceIn(0, STYLES - 1)
        val ln = look.layout == OverlayLayout.ONE_LINE
        val agent = look.shows(OverlayPart.AGENT_LINE)
        return BOUNDS[(style * 2 + if (ln) 1 else 0) * 2 + if (agent) 1 else 0]
    }
}

/** How far past its drawn size the smallest type size may lift a reset line, so a tile made small stays whole. */
private const val FLOOR_MOST = 1.25f

/**
 * The one size both reset lines are drawn at: [want], or what fits the [widest] of them (measured at [want]) in
 * [room], but not under [floor].
 */
internal fun resetSize(
    want: Float,
    widest: Float,
    room: Float,
    floor: Float,
): Float {
    val fitted = if (widest > room) want * room / widest else want
    return maxOf(fitted, minOf(floor, want * FLOOR_MOST))
}

/** The sentence [full], [width] wide at [want], if it fits [room] at [size]; else its duration [left] alone. */
internal fun resetPhrase(
    full: String,
    left: String,
    width: Float,
    want: Float,
    size: Float,
    room: Float,
): String = if (width * size / want <= room) full else left

/** Draws the AI usage in its chosen style: the shortest window, then the week, each with when it resets. */
internal class AiStyles(
    private val kit: WidgetKit,
) {
    // The look being drawn, set at the top of [draw] so the style functions need no look argument.
    private var regular: Typeface = Type.face
    private var bold: Typeface = Type.bold
    private var black: Typeface = Type.black
    private var meter = 0
    private var percent = 0
    private var labels = 0
    private var second = 0
    private var fs = 1f
    private var agent = true
    private var ln = false
    private var rows = 2

    // The reset lines: the size they are wanted at, the size both are drawn at, and the room each has.
    private var resetWant = 0f
    private var resetAt = 0f
    private var resetRoom = 0f

    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        regular = kit.face(look, Weight.REGULAR)
        bold = kit.face(look, Weight.BOLD)
        black = kit.face(look, Weight.BLACK)
        meter = kit.partColour(look, PART_METER, kit.lineInk)
        percent = kit.partColour(look, PART_PERCENT, kit.primaryInk)
        labels = kit.partColour(look, PART_LABELS, kit.secondaryInk)
        second = kit.partColour(look, PART_SECOND, kit.upHue)
        fs = look.fontSize
        agent = look.shows(OverlayPart.AGENT_LINE)
        ln = look.layout == OverlayLayout.ONE_LINE
        rows = AiTiles.rows(slot)
        val style = look.style.coerceIn(0, AiTiles.STYLES - 1)
        val bounds = AiTiles.bounds(look)
        val scale = kit.beginTile(canvas, box, bounds)
        sizeResets(slot, style, kit.microPx / scale)
        canvas.translate(AiTiles.PAD, AiTiles.PAD)
        val inner = bounds.width - 2 * AiTiles.PAD
        val innerH = bounds.height - 2 * AiTiles.PAD
        when (style) {
            AiTiles.RINGS -> {
                rings(canvas, slot, inner, innerH)
            }

            AiTiles.PILL -> {
                pill(canvas, slot, inner, innerH)
            }

            AiTiles.FIRST -> {
                first(canvas, slot)
            }

            else -> {
                copies(canvas, slot, style)
            }
        }
        kit.endTile(canvas)
    }

    private fun sizeResets(
        slot: WidgetSlot,
        style: Int,
        floor: Float,
    ) {
        val base =
            when (style) {
                AiTiles.RINGS -> RINGS_RESET
                AiTiles.RING -> RING_RESET
                else -> RESET
            }
        resetRoom =
            when (style) {
                AiTiles.RINGS -> RINGS_TEXT
                AiTiles.RING -> TEXT_ROOM
                else -> AiTiles.copyW(style, ln) - RESET_PAD
            }
        resetWant = base * fs
        kit.tText.typeface = regular
        kit.tText.textSize = resetWant
        var widest = 0f
        for (i in 0 until rows) widest = maxOf(widest, kit.tText.measureText(slot.ai[i].reset))
        resetAt = resetSize(resetWant, widest, resetRoom, floor)
    }

    /** [row]'s reset line at the one size of them all. */
    private fun drawReset(
        canvas: Canvas,
        row: AiRow,
        x: Float,
        y: Float,
        align: Paint.Align,
    ) {
        if (row.reset.isEmpty()) return
        kit.tText.typeface = regular
        kit.tText.textSize = resetWant
        val width = kit.tText.measureText(row.reset)
        val words = resetPhrase(row.reset, row.left, width, resetWant, resetAt, resetRoom)
        kit.fitText(canvas, words, x, y, resetAt, resetRoom, regular, labels, align)
    }

    /** The two copies, side by side or one over the other; a lone copy sits where the pair's middle would. */
    private fun copies(
        canvas: Canvas,
        slot: WidgetSlot,
        style: Int,
    ) {
        val cw = AiTiles.copyW(style, ln)
        val ch = AiTiles.copyH(style, ln, agent)
        val gap = AiTiles.gap(style, ln)
        val lone = if (rows == 1) (if (ln) cw + gap else ch + gap) / 2 else 0f
        for (i in 0 until rows) {
            canvas.save()
            if (ln) canvas.translate(i * (cw + gap) + lone, 0f) else canvas.translate(0f, i * (ch + gap) + lone)
            val row = slot.ai[i]
            val f = row.pct.coerceIn(0, FULL) / FULL.toFloat()
            when (style) {
                AiTiles.RING -> {
                    ring(canvas, row, f, ch)
                }

                AiTiles.BAR -> {
                    if (ln) upright(canvas, row, f, cw) else bar(canvas, row, f, cw)
                }

                AiTiles.HALF -> {
                    half(canvas, row, f, cw)
                }

                AiTiles.BIG -> {
                    big(canvas, row, cw)
                }

                AiTiles.BATTERY -> {
                    battery(canvas, row, f, cw)
                }

                AiTiles.DOTS -> {
                    dots(canvas, row, cw)
                }

                AiTiles.CARD -> {
                    card(canvas, row, f, cw)
                }

                AiTiles.BOTH -> {
                    both(canvas, row, f, cw)
                }

                else -> {
                    thin(canvas, row, f, cw)
                }
            }
            canvas.restore()
        }
    }

    private fun ring(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        ch: Float,
    ) {
        arc(canvas, 24f, ch / 2, 21f, 4.5f, ARC_START, ARC_SWEEP, f, meter)
        val reset = row.reset.isNotEmpty()
        val height = TITLE_LINE + (if (agent) SMALL_LINE else 0f) + if (reset) SMALL_LINE else 0f
        var y = (ch - height) / 2
        text(canvas, row.primary, 60f, y + 22f, 24f, black, percent, LEFT, TEXT_ROOM)
        y += TITLE_LINE
        if (agent) {
            text(canvas, row.secondary, 60f, y + 11f, 13f, regular, labels, LEFT, TEXT_ROOM)
            y += SMALL_LINE
        }
        drawReset(canvas, row, 60f, y + 11f, LEFT)
    }

    /** Level bar: the agent and window left, the percent right, the bar, then the reset line. */
    private fun bar(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        cw: Float,
    ) {
        if (agent) text(canvas, row.secondary, 0f, 11f, 13f, regular, labels, LEFT, cw - PERCENT_ROOM)
        text(canvas, row.primary, cw, 11f, 13f, black, percent, RIGHT, PERCENT_ROOM)
        track(canvas, 0f, 22f, cw, 10f, f, meter)
        resetLine(canvas, row, cw, 48f)
    }

    /** Upright bar: the bar left, the percent with the agent and window beside it, the reset line under both. */
    private fun upright(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        cw: Float,
    ) {
        kit.tFill.color = kit.trackInk
        kit.rect.set(0f, 0f, 22f, 112f)
        canvas.drawRoundRect(kit.rect, 11f, 11f, kit.tFill)
        kit.edgeBar(canvas, kit.rect, 11f)
        if (f > 0f) {
            kit.tFill.color = meter
            kit.rect.set(0f, 112f - maxOf(112f * f, 22f), 22f, 112f)
            canvas.drawRoundRect(kit.rect, 11f, 11f, kit.tFill)
        }
        val room = cw - 34f
        if (agent) {
            val at = row.secondary.indexOf(SEP)
            val end = if (at < 0) row.secondary.length else at
            text(canvas, row.primary, 34f, 48f, 26f, black, percent, LEFT, room)
            span(canvas, row.secondary, 0, end, 34f, 67f, 12f, labels, room)
            if (at >= 0) span(canvas, row.secondary, at + SEP.length, row.secondary.length, 34f, 83f, 12f, labels, room)
        } else {
            text(canvas, row.primary, 34f, 65f, 26f, black, percent, LEFT, room)
        }
        resetLine(canvas, row, cw, 130f)
    }

    private fun half(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        cw: Float,
    ) {
        kit.rect.set(cw / 2 - 56f, 6f, cw / 2 + 56f, 118f)
        kit.tStroke.strokeWidth = 9f
        kit.tStroke.color = kit.trackInk
        canvas.drawArc(kit.rect, 180f, 180f, false, kit.tStroke)
        kit.tStroke.color = meter
        if (f > 0f) canvas.drawArc(kit.rect, 180f, 180f * f, false, kit.tStroke)
        text(canvas, row.primary, cw / 2, 62f, 24f, black, percent, CENTER, HALF_INNER)
        var y = 68f
        if (agent) {
            text(canvas, row.secondary, cw / 2, y + 17f, 13f, regular, labels, CENTER, cw)
            y += SMALL_LINE
        }
        resetLine(canvas, row, cw, y + 15f)
    }

    private fun big(
        canvas: Canvas,
        row: AiRow,
        cw: Float,
    ) {
        text(canvas, row.primary, cw / 2, 48f, 56f, black, meter, CENTER, cw)
        var y = 56f
        if (agent) {
            text(canvas, row.secondary, cw / 2, y + 20f, 14f, regular, labels, CENTER, cw)
            y += 22f
        }
        resetLine(canvas, row, cw, y + 14f)
    }

    private fun battery(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        cw: Float,
    ) {
        val left = (cw - BATTERY_W) / 2
        kit.rect.set(left + 1.25f, 1.25f, left + 148.75f, 46.75f)
        kit.tStroke.strokeWidth = 2.5f
        kit.tStroke.color = percent
        canvas.drawRoundRect(kit.rect, 10f, 10f, kit.tStroke)
        kit.tFill.color = percent
        kit.rect.set(left + 152f, 14f, left + BATTERY_W, 34f)
        canvas.drawRoundRect(kit.rect, 2f, 2f, kit.tFill)
        if (f > 0f) {
            kit.tFill.color = meter
            kit.rect.set(left + 7.5f, 7.5f, left + 7.5f + maxOf(135f * f, 12f), 40.5f)
            canvas.drawRoundRect(kit.rect, 6f, 6f, kit.tFill)
        }
        pair(canvas, row, cw / 2, 65f, 13f, cw)
        resetLine(canvas, row, cw, 82f)
    }

    private fun dots(
        canvas: Canvas,
        row: AiRow,
        cw: Float,
    ) {
        val lit = (row.pct.coerceIn(0, FULL) + DOT_STEP / 2) / DOT_STEP
        val left = (cw - DOTS_W) / 2
        for (k in 0 until DOTS) {
            kit.tFill.color = if (k < lit) meter else kit.trackInk
            canvas.drawCircle(left + 6f + k * 17f, 6f, 6f, kit.tFill)
        }
        pair(canvas, row, cw / 2, 32f, 14f, cw)
        resetLine(canvas, row, cw, 55f)
    }

    private fun card(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        cw: Float,
    ) {
        kit.tFill.color = kit.cardInk
        kit.rect.set(0f, 0f, cw, 84f)
        canvas.drawRoundRect(kit.rect, 16f, 16f, kit.tFill)
        arc(canvas, 40f, 42f, 22f, 6f, -90f, 360f, f, meter)
        val room = cw - 90f - 14f
        if (agent) {
            text(canvas, row.primary, 76f, 39f, 22f, black, percent, LEFT, room)
            text(canvas, row.secondary, 76f, 59f, 12f, regular, labels, LEFT, room)
        } else {
            text(canvas, row.primary, 76f, 50f, 22f, black, percent, LEFT, room)
        }
        resetLine(canvas, row, cw, 100f)
    }

    /** The first agent's bar over the second's, both at the same strength; a lone agent is one bar. */
    private fun both(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        cw: Float,
    ) {
        val room = cw - PERCENT_ROOM
        text(canvas, row.primary, cw, 11f, 13f, black, percent, RIGHT, PERCENT_ROOM)
        if (agent) text(canvas, row.secondary, 0f, 11f, 13f, bold, labels, LEFT, room)
        track(canvas, 0f, 20f, cw, 8f, f, meter)
        if (row.pct2 < 0) {
            resetLine(canvas, row, cw, 42f)
            return
        }
        val f2 = row.pct2.coerceIn(0, FULL)
        text(canvas, PERCENTS[f2], cw, 45f, 13f, black, percent, RIGHT, PERCENT_ROOM)
        if (agent) {
            // The second agent's name, separator and window are one run, shrunk together to the room left.
            kit.tText.typeface = bold
            kit.tText.textSize = 13f * fs
            val name = kit.tText.measureText(row.name2)
            val sep = kit.tText.measureText(SEP)
            val total = name + sep + kit.tText.measureText(row.label2)
            val k = if (total > room) room / total else 1f
            val size = 13f * k
            fixed(canvas, row.name2, 0f, 45f, size, bold, labels)
            fixed(canvas, SEP, name * k, 45f, size, bold, labels)
            fixed(canvas, row.label2, (name + sep) * k, 45f, size, bold, labels)
        }
        track(canvas, 0f, 55f, cw, 8f, f2 / FULL.toFloat(), second)
        resetLine(canvas, row, cw, 77f)
    }

    private fun thin(
        canvas: Canvas,
        row: AiRow,
        f: Float,
        cw: Float,
    ) {
        if (agent) text(canvas, row.secondary, 0f, 12f, 14f, regular, labels, LEFT, cw - PERCENT_ROOM)
        text(canvas, row.primary, cw, 12f, 14f, black, percent, RIGHT, PERCENT_ROOM)
        kit.tStroke.strokeWidth = 2f
        kit.tStroke.color = kit.outlineInk
        canvas.drawLine(1f, 25f, cw - 1f, 25f, kit.tStroke)
        kit.tStroke.color = meter
        if (f > 0f) canvas.drawLine(1f, 25f, 1f + (cw - 2f) * f, 25f, kit.tStroke)
        resetLine(canvas, row, cw, 41f)
    }

    /** The 5 hours as the outer ring and the week as the inner one, with a line of words for each. */
    private fun rings(
        canvas: Canvas,
        slot: WidgetSlot,
        w: Float,
        h: Float,
    ) {
        val x = if (ln) 0f else (w - RINGS_DISC) / 2
        arc(canvas, x + 42f, 42f, 38f, 6f, -90f, 360f, slot.ai[0].pct.coerceIn(0, FULL) / FULL.toFloat(), meter)
        if (rows == 2) {
            val inner = slot.ai[1].pct.coerceIn(0, FULL) / FULL.toFloat()
            arc(canvas, x + 42f, 42f, 28f, 6f, -90f, 360f, inner, kit.faded(meter, (meter ushr ALPHA_SHIFT) * 11 / 20))
        }
        text(canvas, slot.ai[0].primary, x + 42f, 48f, 18f, black, percent, CENTER, 48f)
        val left = if (ln) RINGS_DISC + 16f else 0f
        val tall = rows * RINGS_LINES + (rows - 1) * 8f
        var y = if (ln) (h - tall) / 2 else RINGS_DISC + 10f
        for (i in 0 until rows) {
            val row = slot.ai[i]
            labelThenPercent(canvas, row, left, y + 11f, 13f, bold, percent, RINGS_TEXT)
            drawReset(canvas, row, left, y + 24f, LEFT)
            y += RINGS_LINES + 8f
        }
    }

    /** Both windows in one rounded pill: the agent, then each window's name, a small bar and its percent. */
    private fun pill(
        canvas: Canvas,
        slot: WidgetSlot,
        w: Float,
        h: Float,
    ) {
        val pw = AiTiles.pillW(ln, agent, rows)
        val ph = AiTiles.pillH(ln, agent, rows)
        val left = (w - pw) / 2
        val top = (h - ph) / 2
        kit.tFill.color = kit.cardInk
        kit.rect.set(left, top, left + pw, top + ph)
        canvas.drawRoundRect(kit.rect, minOf(ph / 2, PILL_RADIUS), minOf(ph / 2, PILL_RADIUS), kit.tFill)
        var x = left + 16f
        var y = top + ph / 2 + 4f
        if (!ln) y = top + 9f + 11f
        if (agent) {
            val row = slot.ai[0]
            val at = row.secondary.indexOf(SEP)
            val end = if (at < 0) row.secondary.length else at
            if (ln) {
                span(canvas, row.secondary, 0, end, x, y, 12f, labels, 44f, bold)
                x += 56f
            } else {
                span(canvas, row.secondary, 0, end, left + pw / 2, y, 12f, labels, pw - 32f, bold, CENTER)
                y += 21f
            }
        }
        for (i in 0 until rows) {
            val row = slot.ai[i]
            val gx = if (ln) x else left + (pw - 104f) / 2
            val at = row.secondary.indexOf(SEP)
            if (at >= 0) span(canvas, row.secondary, at + SEP.length, row.secondary.length, gx, y, 12f, labels, 26f)
            track(canvas, gx + 32f, y - 7f, 36f, 4f, row.pct.coerceIn(0, FULL) / FULL.toFloat(), meter)
            text(canvas, row.primary, gx + 104f, y, 12f, black, percent, RIGHT, 30f)
            if (ln) x += 116f else y += 21f
        }
    }

    /** The time to the reset big, and under it the percent used with its window and the other window's. */
    private fun first(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val row = slot.ai[0]
        val by = if (ln) 22f else 17f
        // The sentence if it fits at full size, else the time alone.
        kit.tText.typeface = black
        kit.tText.textSize = FIRST_SIZE * fs
        val width = kit.tText.measureText(row.reset)
        val big =
            if (row.reset.isEmpty()) {
                row.primary
            } else {
                resetPhrase(row.reset, row.left, width, FIRST_SIZE, FIRST_SIZE, FIRST_BIG)
            }
        text(canvas, big, FIRST_BIG / 2, by, FIRST_SIZE, black, percent, CENTER, FIRST_BIG)
        val left = if (ln) FIRST_BIG + 14f else 10f
        val top = if (ln) 0f else 28f
        labelThenPercent(canvas, row, left, top + 12f, 13f, bold, meter, FIRST_SIDE)
        if (rows == 2) labelThenPercent(canvas, slot.ai[1], left, top + 28f, 11f, regular, labels, FIRST_SIDE)
    }

    /** "5 h · 24%" left-aligned at [x], shrunk as one run to [room]. */
    private fun labelThenPercent(
        canvas: Canvas,
        row: AiRow,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        room: Float,
    ) {
        val s = row.secondary
        val from = if (s.indexOf(SEP) < 0) 0 else s.indexOf(SEP) + SEP.length
        kit.tText.typeface = face
        kit.tText.textSize = size * fs
        val first = kit.tText.measureText(s, from, s.length)
        val sep = kit.tText.measureText(SEP)
        val total = first + sep + kit.tText.measureText(row.primary)
        val k = if (total > room) room / total else 1f
        kit.tText.color = color
        kit.tText.textAlign = LEFT
        kit.tText.textSize = size * fs * k
        canvas.drawText(s, from, s.length, x, y, kit.tText)
        canvas.drawText(SEP, x + first * k, y, kit.tText)
        canvas.drawText(row.primary, x + (first + sep) * k, y, kit.tText)
    }

    /** "62% · Claude · 5 h" centred on [cx], shrunk to [room]; just the percent without the agent line. */
    private fun pair(
        canvas: Canvas,
        row: AiRow,
        cx: Float,
        y: Float,
        size: Float,
        room: Float,
    ) {
        if (!agent) {
            text(canvas, row.primary, cx, y, size, black, percent, CENTER, room)
            return
        }
        kit.tText.textSize = size * fs
        kit.tText.typeface = black
        val first = kit.tText.measureText(row.primary)
        kit.tText.typeface = regular
        val sep = kit.tText.measureText(SEP)
        val total = first + sep + kit.tText.measureText(row.secondary)
        val k = if (total > room) room / total else 1f
        val x = cx - total * k / 2
        fixed(canvas, row.primary, x, y, size * k, black, percent)
        fixed(canvas, SEP, x + first * k, y, size * k, regular, labels)
        fixed(canvas, row.secondary, x + (first + sep) * k, y, size * k, regular, labels)
    }

    /** The reset line, centred in [cw], when the reset time is known. */
    private fun resetLine(
        canvas: Canvas,
        row: AiRow,
        cw: Float,
        y: Float,
    ) {
        drawReset(canvas, row, cw / 2, y, CENTER)
    }

    /** A track with [f] of it filled in [color]. */
    private fun track(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        f: Float,
        color: Int,
    ) {
        kit.tFill.color = kit.trackInk
        kit.rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(kit.rect, h / 2, h / 2, kit.tFill)
        kit.edgeBar(canvas, kit.rect, h / 2)
        if (f <= 0f) return
        kit.tFill.color = color
        kit.rect.set(x, y, x + maxOf(w * f, h), y + h)
        canvas.drawRoundRect(kit.rect, h / 2, h / 2, kit.tFill)
    }

    /** A ring of radius [r] about ([cx], [cy]) from [start] over [sweep] degrees, [f] of it filled in [color]. */
    private fun arc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        width: Float,
        start: Float,
        sweep: Float,
        f: Float,
        color: Int,
    ) {
        kit.rect.set(cx - r, cy - r, cx + r, cy + r)
        kit.tStroke.strokeWidth = width
        kit.tStroke.color = kit.trackInk
        canvas.drawArc(kit.rect, start, sweep, false, kit.tStroke)
        kit.tStroke.color = color
        if (f > 0f) canvas.drawArc(kit.rect, start, sweep * f, false, kit.tStroke)
    }

    /** [s] at [size] tile units times the look's font size, shrunk to [room] if wider. */
    private fun text(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
        room: Float,
    ) = kit.fitText(canvas, s, x, y, size * fs, room, face, color, align)

    /** Characters [from] to [to] of [s], shrunk to [room] if wider. */
    private fun span(
        canvas: Canvas,
        s: String,
        from: Int,
        to: Int,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        room: Float,
        face: Typeface = regular,
        align: Paint.Align = LEFT,
    ) {
        kit.tText.typeface = face
        kit.tText.textSize = size * fs
        val width = kit.tText.measureText(s, from, to)
        if (width > room) kit.tText.textSize = size * fs * room / width
        kit.tText.color = color
        kit.tText.textAlign = align
        canvas.drawText(s, from, to, x, y, kit.tText)
    }

    /** [s] at exactly [size] tile units: the caller has already shrunk it. */
    private fun fixed(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
    ) {
        kit.tText.typeface = face
        kit.tText.textSize = size * fs
        kit.tText.color = color
        kit.tText.textAlign = LEFT
        canvas.drawText(s, x, y, kit.tText)
    }

    private companion object {
        const val FULL = 100
        const val DOTS = 10
        const val DOT_STEP = 10
        const val SEP = " · "
        val PERCENTS = Array(FULL + 1) { "$it%" }
        const val ARC_START = 135f
        const val ARC_SWEEP = 270f

        val LEFT = Paint.Align.LEFT
        val CENTER = Paint.Align.CENTER
        val RIGHT = Paint.Align.RIGHT

        // The colour parts' indices, as OverlayCatalogue lists them.
        const val PART_METER = 0
        const val PART_PERCENT = 1
        const val PART_LABELS = 2
        const val PART_SECOND = 3

        const val TITLE_LINE = 27.6f
        const val SMALL_LINE = 15f
        const val TEXT_ROOM = 104f
        const val PERCENT_ROOM = 56f
        const val HALF_INNER = 96f
        const val BATTERY_W = 159f
        const val DOTS_W = 165f
        const val RESET_PAD = 8f
        const val RESET = 12f
        const val RING_RESET = 13f
        const val RINGS_RESET = 11f
        const val RINGS_DISC = 84f
        const val RINGS_TEXT = 100f
        const val RINGS_LINES = 29f
        const val PILL_RADIUS = 20f
        const val FIRST_BIG = 130f
        const val FIRST_SIZE = 20f
        const val FIRST_SIDE = 110f
    }
}
