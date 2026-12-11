package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.link.StatsRing

// bounds: left top right bottom per layout, in tile units, every style centred on (150, 80). m = items shown.
// Cells flow in rows of `perRow`: W = min(m, perRow) * cw + (min(m, perRow) - 1) * gx,
// H = rows * ch + (rows - 1) * gy, rows = ceil(m / perRow); left = 150 - W / 2, top = 80 - H / 2.
// Stats (4 items) first, Network (2 items) second; ONE_LINE is the row form, STACKED the column form.
//  8 Half gauges   ONE_LINE  9 53 291 107  | 83 53 217 107   (cw 60, ch 54, gx 14, perRow m)
//                  STACKED   98 -4 202 164 | 108 40 192 120  (cw 70 + label 34 / 14, ch 36, gy 8, perRow 1)
//  9 Arrow boxes   ONE_LINE  -39 66 339 94 | 41 66 259 94    (cw 84 / 102, ch 28, gx 14, perRow m)
//                  STACKED   108 3 192 157 | 99 45 201 115   (gy 14, perRow 1)
// 10 Graph         ONE_LINE  -11 51.5 311 108.5 | 73 51.5 227 108.5  (cw 70, ch 57, gx 14, perRow m)
//                  STACKED   30 -10 270 170 | 30 37 270 123  (cw 240, ch 39, gy 8, perRow 1)
// 11 Big download  ONE_LINE  10 49 290 111 | 2 60 298 100    (big 190 x 40, 16, rest 74 / 90 wide, 18 tall, gap 4)
//                  STACKED   27 47 273 113 | 55 47 245 113   (big 190 x 40, 8, a row of rest, gap 12)
// 12 Chips         ONE_LINE  54 40 246 120 | 34 62 266 98    (cw 92 / 112, ch 36, gap 8, perRow 2 above 3 chips)
//                  STACKED   104 -4 196 164 | 94 40 206 120  (perRow 1)
// 13 Two colours   ONE_LINE  -17 52 317 108 | 63 52 237 108  (cw 64 / 70, ch 56, gx 22, plus 6 each side)
//                  STACKED   86 3 214 157 | 89 45 211 115    (cw 116 / 110, ch 28, gy 14, plus 6 each side)
// 14 Mirror graph  ONE_LINE  -9 40 309 120 | -15.5 40 315.5 120  (graph 240 x 80, 14, legend 64 / 77 wide)
//                  STACKED   4 30 296 130 | 30 30 270 130   (graph 240 x 80, 6, legend row 14 tall, gap 12)
// 15 Thin text     ONE_LINE  40 48 260 112 | 20 66 280 94    (cw 100 / 120, ch 28, gx 20, gy 8, perRow 2 above 2)
//                  STACKED   100 12 200 148 | 90 48 210 112  (perRow 1)

/**
 * Stats and Network styles 8 to 15: Half gauges, Arrow boxes, Graph, Big download, Chips, Two colours, Mirror graph,
 * Thin text. Both overlays share them; a Network look draws its two rates through the same code. Cells flow in
 * [ONE_LINE][OverlayLayout.ONE_LINE] rows or a [STACKED][OverlayLayout.STACKED] column, centred on the tile's middle.
 * Text is fitted to its slot after [OverlayLook.fontSize] is applied, so a long rate shrinks instead of overflowing.
 */
internal object StatNetB : StatNetGroup {
    override fun draw(
        kit: WidgetKit,
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        if (shown(items, n) == 0) return
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, StatNetTiles.bounds(look))
        when (look.style) {
            HALF_GAUGES -> halves(kit, canvas, look, items, n)
            ARROW_BOXES -> arrowBoxes(kit, canvas, look, items, n)
            GRAPH -> graphs(kit, canvas, look, items, n)
            BIG_DOWNLOAD -> bigFirst(kit, canvas, look, items, n)
            CHIPS -> chips(kit, canvas, look, items, n)
            TWO_COLOURS -> twoColours(kit, canvas, look, items, n)
            MIRROR_GRAPH -> mirror(kit, canvas, look, items, n)
            else -> thin(kit, canvas, look, items, n)
        }
        kit.endTile(canvas)
        canvas.restore()
    }

    private fun halves(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val labW = if (isNet(look)) NET_GAUGE_LAB else STAT_GAUGE_LAB
        val one = oneLine(look)
        val m = shown(items, n)
        val cw = if (one) GAUGE_W else GAUGE_W + GAUGE_GAP + labW
        val ch = if (one) GAUGE_H + LAB_GAP + LAB_H else GAUGE_H
        val perRow = if (one) m else 1
        val peak = peak(kit.stats)
        val bold = kit.face(look, Weight.BOLD)
        val value = kit.size(look, 11f)
        val name = kit.size(look, 12f)
        each(items, n) { item, j ->
            val l = left(j, m, perRow, cw, COL_GAP, CX)
            val t = top(j, m, perRow, ch, ROW_GAP, CY)
            val hue = hue(kit, look, item)
            kit.rect.set(l + 6f, t + 8f, l + 54f, t + 56f)
            arc(kit, canvas, 180f, 180f, GAUGE_STROKE, kit.trackInk)
            val f = fraction(kit, item, peak)
            if (f > 0f) arc(kit, canvas, 180f, 180f * f, GAUGE_STROKE, hue)
            kit.fitText(canvas, item.valueText, l + 30f, t + 35f, value, 34f, bold, kit.primaryInk, Paint.Align.CENTER)
            if (one) {
                val y = mid(t + GAUGE_H + LAB_GAP + LAB_H / 2, name)
                kit.fitText(canvas, item.lab, l + 30f, y, name, GAUGE_W, bold, hue, Paint.Align.CENTER)
            } else {
                val y = mid(t + GAUGE_H / 2, name)
                kit.fitText(canvas, item.lab, l + GAUGE_W + GAUGE_GAP, y, name, labW, bold, hue, Paint.Align.LEFT)
            }
        }
    }

    private fun arrowBoxes(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val net = isNet(look)
        val boxW = if (net) NET_BOX else STAT_BOX
        val valW = if (net) NET_BOX_VALUE else STAT_BOX_VALUE
        val m = shown(items, n)
        val cw = boxW + BOX_GAP + valW
        val perRow = if (oneLine(look)) m else 1
        val bold = kit.face(look, Weight.BOLD)
        val small = kit.size(look, 11f)
        val big = kit.size(look, 13f)
        each(items, n) { item, j ->
            val l = left(j, m, perRow, cw, ARROW_GAP, CX)
            val t = top(j, m, perRow, BOX_H, ARROW_GAP, CY)
            val hue = hue(kit, look, item)
            kit.tStroke.color = hue
            kit.tStroke.strokeWidth = 1.5f
            kit.rect.set(l, t, l + boxW, t + BOX_H)
            canvas.drawRoundRect(kit.rect, 8f, 8f, kit.tStroke)
            val y = t + BOX_H / 2
            kit.fitText(canvas, item.lab, l + boxW / 2, mid(y, small), small, boxW - 8f, bold, hue, Paint.Align.CENTER)
            kit.fitText(canvas, item.valueText, l + boxW + BOX_GAP, mid(y, big), big, valW, bold, hue, Paint.Align.LEFT)
        }
    }

    private fun graphs(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val one = oneLine(look)
        val m = shown(items, n)
        val cw = if (one) GRAPH_NARROW else GRAPH_WIDE
        val gh = if (one) GRAPH_TALL else GRAPH_FLAT
        val ch = LAB_H + LAB_GAP_SMALL + gh
        val perRow = if (one) m else 1
        val peak = peak(kit.stats)
        val bold = kit.face(look, Weight.BOLD)
        val size = kit.size(look, 12f)
        each(items, n) { item, j ->
            val l = left(j, m, perRow, cw, COL_GAP, CX)
            val t = top(j, m, perRow, ch, ROW_GAP, CY)
            val hue = hue(kit, look, item)
            pair(kit, canvas, item, l, mid(t + LAB_H / 2, size), size, cw, bold, hue, Paint.Align.LEFT)
            line(kit, canvas, item, peak, l, t + LAB_H + LAB_GAP_SMALL, cw, gh, hue)
        }
    }

    private fun bigFirst(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val one = oneLine(look)
        val rest = shown(items, n) - 1
        val restW = if (isNet(look)) NET_REST else STAT_REST
        val block =
            if (one) {
                rest * REST_H + maxOf(0, rest - 1) * REST_GAP_COLUMN
            } else {
                rest * restW + maxOf(0, rest - 1) * REST_GAP_ROW
            }
        val w =
            when {
                !one -> maxOf(BIG_W, block)
                rest > 0 -> BIG_W + BIG_GAP + restW
                else -> BIG_W
            }
        val h =
            when {
                one -> maxOf(BIG_H, block)
                rest > 0 -> BIG_H + BIG_STACK_GAP + REST_H
                else -> BIG_H
            }
        val left = CX - w / 2
        val top = CY - h / 2
        val bigSize = kit.size(look, 40f)
        val restSize = kit.size(look, 14f)
        val black = kit.face(look, Weight.BLACK)
        val bold = kit.face(look, Weight.BOLD)
        each(items, n) { item, j ->
            val hue = hue(kit, look, item)
            if (j == 0) {
                if (one) {
                    pair(kit, canvas, item, left, mid(CY, bigSize), bigSize, BIG_W, black, hue, Paint.Align.LEFT)
                } else {
                    val y = mid(top + BIG_H / 2, bigSize)
                    pair(kit, canvas, item, CX, y, bigSize, BIG_W, black, hue, Paint.Align.CENTER)
                }
            } else if (one) {
                val y = mid(CY - block / 2 + REST_H / 2 + (j - 1) * (REST_H + REST_GAP_COLUMN), restSize)
                pair(kit, canvas, item, left + BIG_W + BIG_GAP, y, restSize, restW, bold, hue, Paint.Align.LEFT)
            } else {
                val x = CX - block / 2 + (j - 1) * (restW + REST_GAP_ROW) + restW / 2
                val y = mid(top + BIG_H + BIG_STACK_GAP + REST_H / 2, restSize)
                pair(kit, canvas, item, x, y, restSize, restW, bold, hue, Paint.Align.CENTER)
            }
        }
    }

    private fun chips(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val m = shown(items, n)
        val cw = if (isNet(look)) NET_CHIP else STAT_CHIP
        val perRow = if (oneLine(look)) (if (m > CHIPS_PER_ROW) 2 else m) else 1
        val bold = kit.face(look, Weight.BOLD)
        val size = kit.size(look, 15f)
        each(items, n) { item, j ->
            val l = left(j, m, perRow, cw, CHIP_GAP, CX)
            val t = top(j, m, perRow, CHIP_H, CHIP_GAP, CY)
            val hue = hue(kit, look, item)
            kit.tFill.color = kit.faded(hue, CHIP_ALPHA)
            kit.rect.set(l, t, l + cw, t + CHIP_H)
            canvas.drawRoundRect(kit.rect, CHIP_H / 2, CHIP_H / 2, kit.tFill)
            val y = mid(t + CHIP_H / 2, size)
            pair(kit, canvas, item, l + cw / 2, y, size, cw - CHIP_PAD, bold, hue, Paint.Align.CENTER)
        }
    }

    private fun twoColours(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val net = isNet(look)
        val labW = if (net) NET_TWO_LAB else STAT_TWO_LAB
        val valW = if (net) NET_TWO_VALUE else STAT_TWO_VALUE
        val one = oneLine(look)
        val m = shown(items, n)
        val cw = if (one) maxOf(labW, valW) else labW + TWO_GAP + valW
        val ch = if (one) TWO_LAB_H + TWO_STACK_GAP + TWO_VALUE_H else TWO_LAB_H
        val perRow = if (one) m else 1
        val big = kit.size(look, 28f)
        val small = kit.size(look, 15f)
        val black = kit.face(look, Weight.BLACK)
        val bold = kit.face(look, Weight.BOLD)
        each(items, n) { item, j ->
            val l = left(j, m, perRow, cw, TWO_COLUMN_GAP, CX)
            val t = top(j, m, perRow, ch, TWO_ROW_GAP, CY)
            val hue = hue(kit, look, item)
            val labY = mid(t + TWO_LAB_H / 2, big)
            if (one) {
                val valueY = mid(t + TWO_LAB_H + TWO_STACK_GAP + TWO_VALUE_H / 2, small)
                kit.fitText(canvas, item.lab, l + cw / 2, labY, big, cw, black, hue, Paint.Align.CENTER)
                val x = l + cw / 2
                kit.fitText(canvas, item.valueText, x, valueY, small, cw, bold, kit.primaryInk, Paint.Align.CENTER)
            } else {
                val valueY = mid(t + TWO_LAB_H / 2, small)
                kit.fitText(canvas, item.lab, l, labY, big, labW, black, hue, Paint.Align.LEFT)
                val x = l + labW + TWO_GAP
                kit.fitText(canvas, item.valueText, x, valueY, small, valW, bold, kit.primaryInk, Paint.Align.LEFT)
            }
        }
    }

    private fun mirror(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val one = oneLine(look)
        val m = shown(items, n)
        val lw = if (isNet(look)) NET_LEGEND else STAT_LEGEND
        val legendH = m * LEGEND_H + maxOf(0, m - 1) * LEGEND_GAP_COLUMN
        val legendW = m * lw + maxOf(0, m - 1) * LEGEND_GAP_ROW
        val w = if (one) MIRROR_W + MIRROR_GAP + lw else maxOf(MIRROR_W, legendW)
        val h = if (one) maxOf(MIRROR_H, legendH) else MIRROR_H + MIRROR_STACK_GAP + LEGEND_H
        val left = CX - w / 2
        val top = CY - h / 2
        val graphLeft = if (one) left else CX - MIRROR_W / 2
        val graphTop = if (one) CY - MIRROR_H / 2 else top
        val axis = graphTop + MIRROR_H / 2
        val peak = peak(kit.stats)
        each(items, n) { item, j ->
            val tone = kit.faded(hue(kit, look, item), MIRROR_ALPHA)
            area(kit, canvas, item, peak, graphLeft, axis, MIRROR_W, MIRROR_H / 2 - 4f, j % 2 == 1, tone)
        }
        kit.tStroke.color = kit.outlineInk
        kit.tStroke.strokeWidth = 1f
        canvas.drawLine(graphLeft, axis, graphLeft + MIRROR_W, axis, kit.tStroke)
        val bold = kit.face(look, Weight.BOLD)
        val size = kit.size(look, 12f)
        each(items, n) { item, j ->
            val hue = hue(kit, look, item)
            if (one) {
                val y = mid(CY - legendH / 2 + LEGEND_H / 2 + j * (LEGEND_H + LEGEND_GAP_COLUMN), size)
                pair(kit, canvas, item, left + MIRROR_W + MIRROR_GAP, y, size, lw, bold, hue, Paint.Align.LEFT)
            } else {
                val x = CX - legendW / 2 + j * (lw + LEGEND_GAP_ROW)
                val y = mid(top + MIRROR_H + MIRROR_STACK_GAP + LEGEND_H / 2, size)
                pair(kit, canvas, item, x, y, size, lw, bold, hue, Paint.Align.LEFT)
            }
        }
    }

    private fun thin(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val m = shown(items, n)
        val cw = if (isNet(look)) NET_THIN else STAT_THIN
        val perRow = if (oneLine(look)) (if (m > 2) 2 else m) else 1
        val regular = kit.face(look, Weight.REGULAR)
        val size = kit.size(look, 24f)
        each(items, n) { item, j ->
            val l = left(j, m, perRow, cw, THIN_COLUMN_GAP, CX)
            val t = top(j, m, perRow, THIN_H, THIN_ROW_GAP, CY)
            val hue = hue(kit, look, item)
            pair(kit, canvas, item, l + cw / 2, mid(t + THIN_H / 2, size), size, cw, regular, hue, Paint.Align.CENTER)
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

    /** [item]'s colour: the picked one, else its theme hue (stat cards' or the rate's). */
    private fun hue(
        kit: WidgetKit,
        look: OverlayLook,
        item: StatItem,
    ): Int {
        val base =
            when {
                !isNet(look) -> kit.cards.hue(StatMetric.entries[item.colourIndex])
                item.colourIndex == 1 -> kit.upHue
                else -> kit.downHue
            }
        return kit.partColour(look, item.colourIndex, kit.faded(base, kit.cardAlpha))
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

    /** The top of [item]'s scale: 100 for a percent, the shared [peak] for a rate. */
    private fun scale(
        item: StatItem,
        peak: Int,
    ): Int = if (item.pct >= 0) FULL else peak

    /** How full [item] is, 0..1. A real 0 is 0. */
    private fun fraction(
        kit: WidgetKit,
        item: StatItem,
        peak: Int,
    ): Float {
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

    /**
     * [item]'s label, a space and its value as one run, shrunk evenly to [maxWidth]. [x] is the run's left, middle or
     * right by [align]. Measures two strings and allocates none.
     */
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
        align: Paint.Align,
    ) {
        val paint = kit.tText
        paint.typeface = face
        paint.textSize = size
        val natural = paint.measureText(item.lab) + size * SPACE_SHARE + paint.measureText(item.valueText)
        val fit = if (natural > maxWidth && natural > 0f) size * maxWidth / natural else size
        paint.textSize = fit
        val labWidth = paint.measureText(item.lab)
        val gap = fit * SPACE_SHARE
        val total = labWidth + gap + paint.measureText(item.valueText)
        val start =
            when (align) {
                Paint.Align.CENTER -> x - total / 2
                Paint.Align.RIGHT -> x - total
                else -> x
            }
        paint.color = color
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(item.lab, start, y, paint)
        canvas.drawText(item.valueText, start + labWidth + gap, y, paint)
    }

    /** [item]'s history as a line over [left]..[left]+[width], newest on the right. Nothing without data. */
    private fun line(
        kit: WidgetKit,
        canvas: Canvas,
        item: StatItem,
        peak: Int,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        color: Int,
    ) {
        val ring = kit.stats
        if (ring == null || ring.size < 2) return
        val scale = scale(item, peak)
        val step = width / (StatsRing.CAPACITY - 1)
        val right = left + width
        var started = false
        kit.path.reset()
        for (i in 0 until ring.size) {
            val v = ring.value(item.series, i)
            if (v < 0) continue
            val x = right - (ring.size - 1 - i) * step
            val y = top + height - height * minOf(v, scale) / scale
            if (started) {
                kit.path.lineTo(x, y)
            } else {
                kit.path.moveTo(x, y)
                started = true
            }
        }
        if (!started) return
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = 1.6f
        canvas.drawPath(kit.path, kit.tStroke)
    }

    /** [item]'s history as a filled shape off the [axis] line, [height] at most: up, or down when [below]. */
    private fun area(
        kit: WidgetKit,
        canvas: Canvas,
        item: StatItem,
        peak: Int,
        left: Float,
        axis: Float,
        width: Float,
        height: Float,
        below: Boolean,
        color: Int,
    ) {
        val ring = kit.stats
        if (ring == null || ring.size < 2) return
        val scale = scale(item, peak)
        val step = width / (StatsRing.CAPACITY - 1)
        val right = left + width
        var firstX = right
        var lastX = right
        var started = false
        kit.path.reset()
        for (i in 0 until ring.size) {
            val v = ring.value(item.series, i)
            if (v < 0) continue
            val x = right - (ring.size - 1 - i) * step
            val reach = height * minOf(v, scale) / scale
            if (!started) {
                kit.path.moveTo(x, axis)
                firstX = x
                started = true
            }
            kit.path.lineTo(x, if (below) axis + reach else axis - reach)
            lastX = x
        }
        if (!started) return
        kit.path.lineTo(lastX, axis)
        kit.path.lineTo(firstX, axis)
        kit.path.close()
        kit.tFill.color = color
        canvas.drawPath(kit.path, kit.tFill)
    }

    private const val HALF_GAUGES = 8
    private const val ARROW_BOXES = 9
    private const val GRAPH = 10
    private const val BIG_DOWNLOAD = 11
    private const val CHIPS = 12
    private const val TWO_COLOURS = 13
    private const val MIRROR_GRAPH = 14
    private const val FULL = 100
    private const val CX = 150f
    private const val CY = 80f
    private const val MID_SHARE = 0.35f
    private const val SPACE_SHARE = 0.28f
    private const val COL_GAP = 14f
    private const val ROW_GAP = 8f

    private const val GAUGE_W = 60f
    private const val GAUGE_H = 36f
    private const val GAUGE_GAP = 10f
    private const val GAUGE_STROKE = 6f
    private const val STAT_GAUGE_LAB = 34f
    private const val NET_GAUGE_LAB = 14f
    private const val LAB_GAP = 4f
    private const val LAB_GAP_SMALL = 3f
    private const val LAB_H = 14f

    private const val BOX_H = 28f
    private const val BOX_GAP = 8f
    private const val ARROW_GAP = 14f
    private const val STAT_BOX = 40f
    private const val NET_BOX = 28f
    private const val STAT_BOX_VALUE = 36f
    private const val NET_BOX_VALUE = 66f

    private const val GRAPH_NARROW = 70f
    private const val GRAPH_WIDE = 240f
    private const val GRAPH_TALL = 40f
    private const val GRAPH_FLAT = 22f

    private const val BIG_W = 190f
    private const val BIG_H = 40f
    private const val BIG_GAP = 16f
    private const val BIG_STACK_GAP = 8f
    private const val REST_H = 18f
    private const val REST_GAP_COLUMN = 4f
    private const val REST_GAP_ROW = 12f
    private const val STAT_REST = 74f
    private const val NET_REST = 90f

    private const val CHIP_H = 36f
    private const val CHIP_GAP = 8f
    private const val CHIP_ALPHA = 56
    private const val CHIP_PAD = 28f
    private const val CHIPS_PER_ROW = 3
    private const val STAT_CHIP = 92f
    private const val NET_CHIP = 112f

    private const val TWO_LAB_H = 28f
    private const val TWO_VALUE_H = 18f
    private const val TWO_STACK_GAP = 10f
    private const val TWO_GAP = 12f
    private const val TWO_COLUMN_GAP = 22f
    private const val TWO_ROW_GAP = 14f
    private const val STAT_TWO_LAB = 64f
    private const val NET_TWO_LAB = 28f
    private const val STAT_TWO_VALUE = 40f
    private const val NET_TWO_VALUE = 70f

    private const val MIRROR_W = 240f
    private const val MIRROR_H = 80f
    private const val MIRROR_GAP = 14f
    private const val MIRROR_STACK_GAP = 6f
    private const val MIRROR_ALPHA = 128
    private const val LEGEND_H = 14f
    private const val LEGEND_GAP_COLUMN = 4f
    private const val LEGEND_GAP_ROW = 12f
    private const val STAT_LEGEND = 64f
    private const val NET_LEGEND = 77f

    private const val THIN_H = 28f
    private const val THIN_COLUMN_GAP = 20f
    private const val THIN_ROW_GAP = 8f
    private const val STAT_THIN = 100f
    private const val NET_THIN = 120f
}
