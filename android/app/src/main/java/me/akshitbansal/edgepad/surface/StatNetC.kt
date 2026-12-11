package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.link.StatsRing
import kotlin.math.roundToInt

/**
 * Stats and Network styles 16 to 20: Rings inside rings, Heat tiles, Big four, Ticker pill, Corner tag. Both overlays
 * share them. Cells flow in a [ONE_LINE][OverlayLayout.ONE_LINE] row or a [STACKED][OverlayLayout.STACKED] column,
 * centred on the tile's middle. Text is fitted to its slot after [OverlayLook.fontSize] is applied, so a long rate
 * shrinks instead of overflowing, and every value sits in a fixed-width slot so a changing number never moves its
 * neighbours. Extents for [StatNetTiles.bounds] are worked out in StatNetStyles.kt from the same constants.
 */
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
        val m = shown(items, n)
        if (m == 0) return
        // Network has no first sample to wait for; Stats waits until every reported metric has one (UX-49).
        val ready = look.overlay != Overlay.STATS || slot.ready
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, StatNetTiles.bounds(look))
        when (look.style) {
            RINGS_INSIDE -> rings(kit, canvas, look, items, n, m, ready)
            HEAT_TILES -> heat(kit, canvas, look, items, n, m, ready)
            BIG_FOUR -> bigFour(kit, canvas, look, items, n, m, ready)
            TICKER_PILL -> ticker(kit, canvas, look, items, n, m, ready)
            else -> corner(kit, canvas, look, items, n, m, ready)
        }
        kit.endTile(canvas)
        canvas.restore()
    }

    /** One ring per value, nested, with each label and value in a column or row beside (or under) them. */
    private fun rings(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        m: Int,
        ready: Boolean,
    ) {
        val net = isNet(look)
        val one = oneLine(look)
        val labW = if (net) NET_RING_LAB else STAT_RING_LAB
        val valW = if (net) NET_RING_VALUE else STAT_RING_VALUE
        val gridW = labW + RING_TEXT_GAP + valW
        val gridH = m * RING_ROW_H + (m - 1) * RING_ROW_GAP
        val w = if (one) RING_D + RING_BLOCK_GAP + gridW else maxOf(RING_D, gridW)
        val h = if (one) maxOf(RING_D, gridH) else RING_D + RING_STACK_GAP + gridH
        val ringX = if (one) CX - w / 2 + RING_D / 2 else CX
        val ringY = if (one) CY else CY - h / 2 + RING_D / 2
        val gridLeft = if (one) CX - w / 2 + RING_D + RING_BLOCK_GAP else CX - gridW / 2
        val gridTop = if (one) CY - gridH / 2 else CY - h / 2 + RING_D + RING_STACK_GAP
        val peak = peak(kit.stats)
        val bold = kit.face(look, Weight.BOLD)
        val regular = kit.face(look, Weight.REGULAR)
        val size = kit.size(look, 12f)
        each(items, n) { item, j ->
            val hue = hue(kit, look, item, ready)
            val r = RING_R - RING_STEP * j
            kit.rect.set(ringX - r, ringY - r, ringX + r, ringY + r)
            arc(kit, canvas, 0f, FULL_TURN, RING_STROKE, kit.trackInk)
            val f = fraction(kit, item, peak, ready)
            if (f > 0f) arc(kit, canvas, QUARTER_TURN_BACK, FULL_TURN * f, RING_STROKE, hue)
            val y = mid(gridTop + j * (RING_ROW_H + RING_ROW_GAP) + RING_ROW_H / 2, size)
            kit.fitText(canvas, item.lab, gridLeft, y, size, labW, bold, hue, Paint.Align.LEFT)
            val x = gridLeft + labW + RING_TEXT_GAP
            val ink = kit.secondaryInk
            kit.fitText(canvas, text(item.valueText, ready), x, y, size, valW, regular, ink, Paint.Align.LEFT)
        }
    }

    /** A rounded tile per value that fills stronger as it rises, its number on it and its name beside or under. */
    private fun heat(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        m: Int,
        ready: Boolean,
    ) {
        val one = oneLine(look)
        val nameW = if (isNet(look)) NET_HEAT_NAME else STAT_HEAT_NAME
        val cw = if (one) HEAT_W else HEAT_W + HEAT_GAP + nameW
        val ch = if (one) HEAT_H + HEAT_NAME_GAP + HEAT_NAME_H else HEAT_H
        val perRow = if (one) m else 1
        val peak = peak(kit.stats)
        val black = kit.face(look, Weight.BLACK)
        val bold = kit.face(look, Weight.BOLD)
        val number = kit.size(look, 14f)
        val name = kit.size(look, 10f)
        each(items, n) { item, j ->
            val l = left(j, m, perRow, cw, HEAT_GAP, CX)
            val t = top(j, m, perRow, ch, HEAT_GAP, CY)
            val hue = hue(kit, look, item, ready)
            val strength = HEAT_BASE + HEAT_SLOPE * fraction(kit, item, peak, ready)
            kit.tFill.color = kit.faded(hue, (strength * OPAQUE).roundToInt())
            kit.rect.set(l, t, l + HEAT_W, t + HEAT_H)
            canvas.drawRoundRect(kit.rect, HEAT_RADIUS, HEAT_RADIUS, kit.tFill)
            val shortText = text(item.shortText, ready)
            val numY = mid(t + HEAT_H / 2, number)
            val ink = kit.primaryInk
            kit.fitText(canvas, shortText, l + HEAT_W / 2, numY, number, HEAT_W - HEAT_PAD, black, ink, CENTRE)
            if (one) {
                val y = mid(t + HEAT_H + HEAT_NAME_GAP + HEAT_NAME_H / 2, name)
                kit.fitText(canvas, item.name, l + HEAT_W / 2, y, name, cw, bold, kit.secondaryInk, CENTRE)
            } else {
                val x = l + HEAT_W + HEAT_GAP
                kit.fitText(canvas, item.name, x, mid(t + HEAT_H / 2, name), name, nameW, bold, kit.secondaryInk, LEFT)
            }
        }
    }

    /** Big numbers in their colours with no frames, each with its small capital name under it, in a grid. */
    private fun bigFour(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        m: Int,
        ready: Boolean,
    ) {
        val cols = if (oneLine(look)) m else minOf(m, 2)
        val rows = (m + cols - 1) / cols
        val cw = if (isNet(look)) NET_BIG_W else STAT_BIG_W
        val gridW = cols * cw + (cols - 1) * BIG_COL_GAP
        val gridH = rows * BIG_CELL_H + (rows - 1) * BIG_ROW_GAP
        val black = kit.face(look, Weight.BLACK)
        val bold = kit.face(look, Weight.BOLD)
        val number = kit.size(look, 26f)
        val cap = kit.size(look, 10f)
        each(items, n) { item, j ->
            val x = CX - gridW / 2 + j % cols * (cw + BIG_COL_GAP)
            val y = CY - gridH / 2 + j / cols * (BIG_CELL_H + BIG_ROW_GAP)
            val hue = hue(kit, look, item, ready)
            val y0 = mid(y + number / 2, number)
            kit.fitText(canvas, text(item.valueText, ready), x, y0, number, cw, black, hue, LEFT)
            kit.tText.letterSpacing = BIG_CAP_SPACING
            val capY = mid(y + number + BIG_CAP_GAP + cap / 2, cap)
            kit.fitText(canvas, item.cap, x, capY, cap, cw, bold, kit.secondaryInk, LEFT)
            kit.tText.letterSpacing = 0f
        }
    }

    /** Every value on one soft pill, small enough to sit under the clock. */
    private fun ticker(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        m: Int,
        ready: Boolean,
    ) {
        val one = oneLine(look)
        val iw = if (isNet(look)) NET_TICK_W else STAT_TICK_W
        val w = if (one) m * iw + (m - 1) * TICK_COL_GAP + 2 * TICK_PAD_X else iw + 2 * TICK_PAD_X
        val h = if (one) TICK_LINE_H + 2 * TICK_PAD_Y else m * TICK_LINE_H + (m - 1) * TICK_ROW_GAP + 2 * TICK_PAD_Y
        val left = CX - w / 2
        val top = CY - h / 2
        kit.rect.set(left, top, left + w, top + h)
        kit.tFill.color = kit.faded(kit.primaryInk, PILL_ALPHA)
        canvas.drawRoundRect(kit.rect, minOf(TICK_RADIUS, h / 2), minOf(TICK_RADIUS, h / 2), kit.tFill)
        val bold = kit.face(look, Weight.BOLD)
        val size = kit.size(look, 14f)
        each(items, n) { item, j ->
            val hue = hue(kit, look, item, ready)
            if (one) {
                val x = left + TICK_PAD_X + j * (iw + TICK_COL_GAP) + iw / 2
                pair(kit, canvas, item, x, mid(CY, size), size, iw, bold, hue, ready)
            } else {
                val y = mid(top + TICK_PAD_Y + j * (TICK_LINE_H + TICK_ROW_GAP) + TICK_LINE_H / 2, size)
                pair(kit, canvas, item, CX, y, size, iw, bold, hue, ready)
            }
        }
    }

    /** Right-aligned values with a small capital name at their left, made for a corner; the number never moves. */
    private fun corner(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        m: Int,
        ready: Boolean,
    ) {
        val net = isNet(look)
        val capW = if (net) NET_CORNER_CAP else STAT_CORNER_CAP
        val valW = if (net) NET_CORNER_VALUE else STAT_CORNER_VALUE
        val iw = capW + CORNER_GAP + valW
        val one = oneLine(look)
        val w = if (one) m * iw + (m - 1) * CORNER_COL_GAP else iw
        val h = if (one) CORNER_H else m * CORNER_H + (m - 1) * CORNER_ROW_GAP
        val bold = kit.face(look, Weight.BOLD)
        val number = kit.size(look, 17f)
        val cap = kit.size(look, 10f)
        each(items, n) { item, j ->
            val right = if (one) CX - w / 2 + j * (iw + CORNER_COL_GAP) + iw else CX + iw / 2
            val cy = if (one) CY else CY - h / 2 + j * (CORNER_H + CORNER_ROW_GAP) + CORNER_H / 2
            val baseline = mid(cy, number)
            val hue = hue(kit, look, item, ready)
            kit.fitText(canvas, text(item.valueText, ready), right, baseline, number, valW, bold, hue, RIGHT)
            kit.tText.letterSpacing = CORNER_CAP_SPACING
            kit.fitText(canvas, item.cap, right - valW - CORNER_GAP, baseline, cap, capW, bold, kit.secondaryInk, RIGHT)
            kit.tText.letterSpacing = 0f
        }
    }

    /** Runs [block] for each reported item of the first [n], with its position among them. */
    private inline fun each(
        items: Array<StatItem>,
        n: Int,
        block: (StatItem, Int) -> Unit,
    ) {
        var j = 0
        for (i in 0 until n) {
            val item = items[i]
            if (!item.reported) continue
            block(item, j)
            j++
        }
    }

    private fun shown(
        items: Array<StatItem>,
        n: Int,
    ): Int {
        var count = 0
        for (i in 0 until n) {
            if (items[i].reported) count++
        }
        return count
    }

    private fun isNet(look: OverlayLook): Boolean = look.overlay == Overlay.NETWORK

    private fun oneLine(look: OverlayLook): Boolean = look.layout == OverlayLayout.ONE_LINE

    /** [s], empty while a Stats look waits for its first sample. */
    private fun text(
        s: String,
        ready: Boolean,
    ): String = if (ready) s else ""

    /** The left of cell [i] of [m], [perRow] to a row of [cw] wide cells [gap] apart, each row centred on [cx]. */
    private fun left(
        i: Int,
        m: Int,
        perRow: Int,
        cw: Float,
        gap: Float,
        cx: Float,
    ): Float {
        val inRow = minOf(perRow, m - i / perRow * perRow)
        return cx - (inRow * cw + (inRow - 1) * gap) / 2 + i % perRow * (cw + gap)
    }

    /** The top of cell [i] of [m], rows of [ch] tall cells [gap] apart, all centred on [cy]. */
    private fun top(
        i: Int,
        m: Int,
        perRow: Int,
        ch: Float,
        gap: Float,
        cy: Float,
    ): Float {
        val rows = (m + perRow - 1) / perRow
        return cy - (rows * ch + (rows - 1) * gap) / 2 + i / perRow * (ch + gap)
    }

    /** The baseline that puts the middle of a line of [size] text at [y]. */
    private fun mid(
        y: Float,
        size: Float,
    ): Float = y + size * MID_SHARE

    /** [item]'s colour: the picked one, else its theme hue, dimmer until the first sample. */
    private fun hue(
        kit: WidgetKit,
        look: OverlayLook,
        item: StatItem,
        ready: Boolean,
    ): Int {
        val base =
            when {
                !isNet(look) -> kit.cards.hue(StatMetric.entries[item.colourIndex])
                item.colourIndex == 1 -> kit.upHue
                else -> kit.downHue
            }
        return kit.partColour(look, item.colourIndex, kit.faded(base, if (ready) kit.cardAlpha else kit.cardAlpha / 2))
    }

    /** The larger of the two rate series' highest values, so a download and an upload share one scale. At least 1. */
    private fun peak(ring: StatsRing?): Int {
        var most = 1
        if (ring == null) return most
        for (i in 0 until ring.size) {
            most = maxOf(most, ring.value(StatsRing.DOWN, i), ring.value(StatsRing.UP, i))
        }
        return most
    }

    /** How full [item] is, 0..1: its percent, or a rate against the shared [peak]. A real 0 is 0. */
    private fun fraction(
        kit: WidgetKit,
        item: StatItem,
        peak: Int,
        ready: Boolean,
    ): Float {
        if (!ready) return 0f
        if (item.pct >= 0) return item.pct.coerceIn(0, FULL) / FULL.toFloat()
        val latest = kit.stats?.latest(item.series) ?: -1
        return if (latest <= 0) 0f else minOf(1f, latest.toFloat() / peak)
    }

    /** An arc of the kit's rect in a stroke of [width]. */
    private fun arc(
        kit: WidgetKit,
        canvas: Canvas,
        start: Float,
        sweep: Float,
        width: Float,
        color: Int,
    ) {
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = width
        canvas.drawArc(kit.rect, start, sweep, false, kit.tStroke)
    }

    /** [item]'s label, a space and its value as one centred run, shrunk evenly to [maxWidth]. Allocates nothing. */
    private fun pair(
        kit: WidgetKit,
        canvas: Canvas,
        item: StatItem,
        x: Float,
        y: Float,
        size: Float,
        maxWidth: Float,
        face: Typeface,
        color: Int,
        ready: Boolean,
    ) {
        val paint = kit.tText
        val value = text(item.valueText, ready)
        paint.typeface = face
        paint.textSize = size
        val natural = paint.measureText(item.lab) + size * SPACE_SHARE + paint.measureText(value)
        val fit = if (natural > maxWidth && natural > 0f) size * maxWidth / natural else size
        paint.textSize = fit
        val labWidth = paint.measureText(item.lab)
        val gap = fit * SPACE_SHARE
        val start = x - (labWidth + gap + paint.measureText(value)) / 2
        paint.color = color
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(item.lab, start, y, paint)
        canvas.drawText(value, start + labWidth + gap, y, paint)
    }

    private val LEFT = Paint.Align.LEFT
    private val RIGHT = Paint.Align.RIGHT
    private val CENTRE = Paint.Align.CENTER

    private const val RINGS_INSIDE = 16
    private const val HEAT_TILES = 17
    private const val BIG_FOUR = 18
    private const val TICKER_PILL = 19
    private const val FULL = 100
    private const val OPAQUE = 255
    private const val CX = 150f
    private const val CY = 80f
    private const val MID_SHARE = 0.35f
    private const val SPACE_SHARE = 0.28f
    private const val FULL_TURN = 360f
    private const val QUARTER_TURN_BACK = -90f

    private const val RING_D = 92f
    private const val RING_R = 42f
    private const val RING_STEP = 8f
    private const val RING_STROKE = 5f
    private const val RING_ROW_H = 14f
    private const val RING_ROW_GAP = 3f
    private const val RING_TEXT_GAP = 10f
    private const val RING_BLOCK_GAP = 16f
    private const val RING_STACK_GAP = 10f
    private const val STAT_RING_LAB = 34f
    private const val NET_RING_LAB = 14f
    private const val STAT_RING_VALUE = 36f
    private const val NET_RING_VALUE = 56f

    private const val HEAT_W = 48f
    private const val HEAT_H = 48f
    private const val HEAT_PAD = 12f
    private const val HEAT_RADIUS = 12f
    private const val HEAT_GAP = 8f
    private const val HEAT_NAME_GAP = 5f
    private const val HEAT_NAME_H = 12f
    private const val HEAT_BASE = 0.2f
    private const val HEAT_SLOPE = 0.7f
    private const val STAT_HEAT_NAME = 30f
    private const val NET_HEAT_NAME = 48f

    private const val BIG_CELL_H = 39f
    private const val BIG_CAP_GAP = 3f
    private const val BIG_COL_GAP = 26f
    private const val BIG_ROW_GAP = 10f
    private const val BIG_CAP_SPACING = 0.06f
    private const val STAT_BIG_W = 70f
    private const val NET_BIG_W = 100f

    private const val PILL_ALPHA = 0x1A
    private const val TICK_RADIUS = 20f
    private const val TICK_PAD_X = 16f
    private const val TICK_PAD_Y = 9f
    private const val TICK_LINE_H = 14f
    private const val TICK_COL_GAP = 12f
    private const val TICK_ROW_GAP = 6f
    private const val STAT_TICK_W = 58f
    private const val NET_TICK_W = 78f

    private const val CORNER_H = 17f
    private const val CORNER_GAP = 8f
    private const val CORNER_COL_GAP = 14f
    private const val CORNER_ROW_GAP = 4f
    private const val CORNER_CAP_SPACING = 0.08f
    private const val STAT_CORNER_CAP = 32f
    private const val NET_CORNER_CAP = 56f
    private const val STAT_CORNER_VALUE = 44f
    private const val NET_CORNER_VALUE = 70f
}
