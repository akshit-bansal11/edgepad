// bounds: tile units, every style centred on (150, 80); P2c adds 4 units of padding on each side.
// n = shown items (1..4). graph = OverlayPart.GRAPH shown. width x height per layout:
//  0 Cards         ONE_LINE 68n-6 x (graph 62, else 44)   STACKED 62 x (graph 62, else 44)*n + 6(n-1)
//  1 Bars          ONE_LINE 72n-22 x 124                  STACKED 270 x 26(n-1)+16
//  2 Rings         ONE_LINE 68n-20 x 68                   STACKED 102 x 56n-8
//  3 List          ONE_LINE 86n-14 x 17                   STACKED 122 x 27(n-1)+17
//  4 Grid of four  ONE_LINE 80n-6 x 54                    STACKED (n=1: 74, else 154) x 62*ceil(n/2)-8
//  5 Biggest first r = n-1, rest = 25(r-1)+16, big = 65
//                  ONE_LINE (r=0: 120, else 248) x max(65, rest)
//                  STACKED 120 x (r=0: 65, else 65+12+rest)
//  6 Lines         graph ONE_LINE 320 x max(70, 21(n-1)+15)   STACKED 240 x 100
//                  no graph ONE_LINE 64 x 21(n-1)+15          STACKED 240 x 16
//  7 Dots          ONE_LINE 62n-18 x 192                  STACKED 248 x 28(n-1)+16
package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import me.akshitbansal.edgepad.link.StatsRing
import kotlin.math.roundToInt

/** Stats and Network styles 0 to 7: Cards, Bars, Rings, List, Grid of four, Biggest first, Lines, Dots. */
internal object StatNetA : StatNetGroup {
    override fun draw(
        kit: WidgetKit,
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        if (n == 0) return
        // Network has no first sample to wait for; Stats waits until every reported metric has one (UX-49).
        val ready = look.overlay != Overlay.STATS || slot.ready
        val stacked = look.layout == OverlayLayout.STACKED
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, StatNetTiles.bounds(look))
        when (look.style) {
            STYLE_CARDS -> cards(kit, canvas, look, items, n, ready, stacked)
            STYLE_BARS -> bars(kit, canvas, look, items, n, ready, stacked)
            STYLE_RINGS -> rings(kit, canvas, look, items, n, ready, stacked)
            STYLE_LIST -> list(kit, canvas, look, items, n, ready, stacked)
            STYLE_GRID -> grid(kit, canvas, look, items, n, ready, stacked)
            STYLE_BIGGEST -> biggest(kit, canvas, look, items, n, ready, stacked)
            STYLE_LINES -> lines(kit, canvas, look, items, n, ready, stacked)
            STYLE_DOTS -> dots(kit, canvas, look, items, n, ready, stacked)
        }
        kit.endTile(canvas)
        canvas.restore()
    }

    /** One bordered card per item, each with its name, value and (when the graph shows) its history. */
    private fun cards(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        val graph = look.shows(OverlayPart.GRAPH)
        val h = if (graph) CARD_H else CARD_H_FLAT
        val left = if (stacked) CX - CARD_W / 2 else CX - (n * CARD_W + (n - 1) * CARD_GAP) / 2
        val top = if (stacked) CY - (n * h + (n - 1) * CARD_GAP) / 2 else CY - h / 2
        for (i in 0 until n) {
            val item = items[i]
            val x = if (stacked) left else left + i * (CARD_W + CARD_GAP)
            val y = if (stacked) top + i * (h + CARD_GAP) else top
            val tone = tone(kit, look, item, ready)
            kit.rect.set(x, y, x + CARD_W, y + h)
            kit.tStroke.color = tone
            kit.tStroke.strokeWidth = CARD_STROKE
            canvas.drawRoundRect(kit.rect, CARD_RADIUS, CARD_RADIUS, kit.tStroke)
            val inner = CARD_W - 2 * CARD_PAD
            kit.put(canvas, look, item.lab, x + CARD_PAD, y + 13f, 12f, inner, BOLD, tone, A_LEFT)
            kit.put(canvas, look, text(item, ready), x + CARD_PAD, y + 27f, 12f, inner, REG, tone, A_LEFT)
            if (graph) {
                val plotTop = y + h - CARD_PAD - CARD_PLOT_H
                val area = kit.faded(tone, SOFT_FILL)
                spark(kit, canvas, look, item, x + CARD_PAD, plotTop, inner, CARD_PLOT_H, tone, area)
            }
        }
    }

    /** Rows of horizontal bars when stacked, columns of vertical ones in one line. A real 0 shows an empty bar. */
    private fun bars(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        if (stacked) {
            val left = CX - BAR_ROW_W / 2
            val track = left + BAR_LABEL_W + BAR_GAP
            for (i in 0 until n) {
                val item = items[i]
                val cy = CY + (i - (n - 1) / 2f) * BAR_PITCH
                val tone = tone(kit, look, item, ready)
                kit.put(canvas, look, item.lab, left, cy, 13f, BAR_LABEL_W, BOLD, tone, A_LEFT)
                round(kit, canvas, track, cy - 4f, track + BAR_LEN, cy + 4f, 4f, kit.trackInk)
                val f = fraction(kit, look, item, ready)
                if (f > 0f) round(kit, canvas, track, cy - 4f, track + BAR_LEN * f, cy + 4f, 4f, tone)
                val value = text(item, ready)
                kit.put(canvas, look, value, left + BAR_ROW_W, cy, 13f, BAR_VALUE_W, BOLD, kit.primaryInk, A_RIGHT)
            }
        } else {
            val left = CX - (n * COL_W + (n - 1) * COL_GAP) / 2
            val top = CY - COL_H / 2
            for (i in 0 until n) {
                val item = items[i]
                val x = left + COL_W / 2 + i * (COL_W + COL_GAP)
                val tone = tone(kit, look, item, ready)
                val base = top + COL_BAR_TOP + COL_BAR_H
                kit.put(canvas, look, text(item, ready), x, top + 8f, 13f, COL_W, BOLD, kit.primaryInk, A_CENTRE)
                round(kit, canvas, x - 10f, top + COL_BAR_TOP, x + 10f, base, 6f, kit.trackInk)
                val f = fraction(kit, look, item, ready)
                if (f > 0f) round(kit, canvas, x - 10f, base - COL_BAR_H * f, x + 10f, base, 6f, tone)
                kit.put(canvas, look, item.lab, x, top + COL_H - 8f, 13f, COL_W, BOLD, tone, A_CENTRE)
            }
        }
    }

    /** One ring per item with its short value inside and its name beside (stacked) or under it (one line). */
    private fun rings(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        if (stacked) {
            val left = CX - RING_ROW_W / 2
            val top = CY - (n * RING_D + (n - 1) * RING_ROW_GAP) / 2
            for (i in 0 until n) {
                val item = items[i]
                val cy = top + RING_D / 2 + i * (RING_D + RING_ROW_GAP)
                val tone = tone(kit, look, item, ready)
                ring(kit, canvas, look, item, left + RING_D / 2, cy, ready, tone)
                val x = left + RING_D + RING_NAME_GAP
                kit.put(canvas, look, item.lab, x, cy, 12f, RING_NAME_W, BOLD, tone, A_LEFT)
            }
        } else {
            val left = CX - (n * RING_D + (n - 1) * RING_COL_GAP) / 2
            val top = CY - RING_COL_H / 2
            for (i in 0 until n) {
                val item = items[i]
                val x = left + RING_D / 2 + i * (RING_D + RING_COL_GAP)
                val tone = tone(kit, look, item, ready)
                ring(kit, canvas, look, item, x, top + RING_D / 2, ready, tone)
                kit.put(canvas, look, item.lab, x, top + RING_COL_H - 7f, 12f, RING_D, BOLD, tone, A_CENTRE)
            }
        }
    }

    private fun ring(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        item: StatItem,
        cx: Float,
        cy: Float,
        ready: Boolean,
        tone: Int,
    ) {
        kit.rect.set(cx - RING_R, cy - RING_R, cx + RING_R, cy + RING_R)
        arc(kit, canvas, 0f, FULL_TURN, kit.trackInk)
        val f = fraction(kit, look, item, ready)
        if (f > 0f) arc(kit, canvas, -QUARTER_TURN, FULL_TURN * f, tone)
        kit.put(canvas, look, short(item, ready), cx, cy, 11f, RING_INNER_W, BOLD, kit.primaryInk, A_CENTRE)
    }

    /** Dot, name and value per row (stacked); the coloured name and its value side by side (one line). */
    private fun list(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        if (stacked) {
            val left = CX - LIST_ROW_W / 2
            for (i in 0 until n) {
                val item = items[i]
                val cy = CY + (i - (n - 1) / 2f) * LIST_PITCH
                kit.tFill.color = tone(kit, look, item, ready)
                canvas.drawCircle(left + 4f, cy, 4f, kit.tFill)
                kit.put(canvas, look, item.lab, left + 14f, cy, 14f, LIST_LABEL_W, BOLD, kit.primaryInk, A_LEFT)
                val x = left + 14f + LIST_LABEL_W + 6f
                kit.put(canvas, look, text(item, ready), x, cy, 14f, LIST_VALUE_W, REG, kit.secondaryInk, A_LEFT)
            }
        } else {
            val left = CX - (n * LIST_ITEM_W + (n - 1) * LIST_ITEM_GAP) / 2
            for (i in 0 until n) {
                val item = items[i]
                val x = left + i * (LIST_ITEM_W + LIST_ITEM_GAP)
                val tone = tone(kit, look, item, ready)
                val used = minOf(kit.widthOf(look, item.lab, 14f, HEAVY), LIST_ONE_LABEL_W)
                kit.put(canvas, look, item.lab, x, CY, 14f, LIST_ONE_LABEL_W, HEAVY, tone, A_LEFT)
                val at = x + used + 6f
                val room = x + LIST_ITEM_W - at
                kit.put(canvas, look, text(item, ready), at, CY, 14f, room, REG, kit.secondaryInk, A_LEFT)
            }
        }
    }

    /** Framed cards, two across when stacked (a third is centred), all in a row in one line. */
    private fun grid(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        val cols = if (stacked) minOf(n, 2) else n
        val rows = if (stacked) (n + 1) / 2 else 1
        val left = CX - (cols * GRID_W + (cols - 1) * GRID_COL_GAP) / 2
        val top = CY - (rows * GRID_H + (rows - 1) * GRID_ROW_GAP) / 2
        for (i in 0 until n) {
            val item = items[i]
            val centred = stacked && n == 3 && i == 2
            val x = if (centred) CX - GRID_W / 2 else left + (i % cols) * (GRID_W + GRID_COL_GAP)
            val y = top + (i / cols) * (GRID_H + GRID_ROW_GAP)
            val tone = tone(kit, look, item, ready)
            kit.rect.set(x, y, x + GRID_W, y + GRID_H)
            kit.tStroke.color = tone
            kit.tStroke.strokeWidth = GRID_STROKE
            canvas.drawRoundRect(kit.rect, CARD_RADIUS, CARD_RADIUS, kit.tStroke)
            val inner = GRID_W - 2 * GRID_PAD
            kit.put(canvas, look, item.lab, x + GRID_PAD, y + 18f, 13f, inner, BOLD, tone, A_LEFT)
            kit.put(canvas, look, text(item, ready), x + GRID_PAD, y + 37f, 15f, inner, BOLD, kit.primaryInk, A_LEFT)
        }
    }

    /** The item with the biggest value leads, large and centred; the others list in their usual order beside it. */
    private fun biggest(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        var lead = 0
        for (i in 1 until n) {
            if (rank(kit, items[i]) > rank(kit, items[lead])) lead = i
        }
        val rest = n - 1
        val restH = if (rest > 0) (rest - 1) * BIG_ROW_PITCH + BIG_ROW_H else 0f
        val bigCx: Float
        val bigTop: Float
        val restLeft: Float
        val restTop: Float
        if (stacked) {
            val height = BIG_H + if (rest > 0) BIG_STACK_GAP + restH else 0f
            bigCx = CX
            bigTop = CY - height / 2
            restLeft = CX - BIG_REST_W / 2
            restTop = bigTop + BIG_H + BIG_STACK_GAP
        } else {
            val width = if (rest > 0) BIG_W + BIG_LINE_GAP + BIG_REST_W else BIG_W
            val left = CX - width / 2
            bigCx = left + BIG_W / 2
            bigTop = CY - BIG_H / 2
            restLeft = left + BIG_W + BIG_LINE_GAP
            restTop = CY - restH / 2
        }
        val leader = items[lead]
        val big = tone(kit, look, leader, ready)
        kit.put(canvas, look, text(leader, ready), bigCx, bigTop + 22f, 44f, BIG_W, HEAVY, big, A_CENTRE)
        kit.put(canvas, look, leader.name, bigCx, bigTop + BIG_H - 7f, 13f, BIG_W, BOLD, kit.secondaryInk, A_CENTRE)
        var row = 0
        for (i in 0 until n) {
            if (i == lead) continue
            val item = items[i]
            val cy = restTop + BIG_ROW_H / 2 + row * BIG_ROW_PITCH
            row++
            val tone = tone(kit, look, item, ready)
            kit.put(canvas, look, item.lab, restLeft, cy, 13f, BIG_REST_LABEL_W, BOLD, tone, A_LEFT)
            val right = restLeft + BIG_REST_W
            kit.put(canvas, look, text(item, ready), right, cy, 13f, BIG_REST_VALUE_W, REG, kit.primaryInk, A_RIGHT)
        }
    }

    /** Every history on one plot, each name and value labelled to line up with it. */
    private fun lines(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        val graph = look.shows(OverlayPart.GRAPH)
        val plotH = if (graph) PLOT_H else 0f
        val left: Float
        val plotTop: Float
        if (stacked) {
            val height = if (graph) PLOT_H + PLOT_GAP + LABEL_H else LABEL_H
            left = CX - PLOT_W / 2
            plotTop = CY - height / 2
            val slotW = (PLOT_W - (n - 1) * LABEL_GAP) / n
            val cy = plotTop + height - LABEL_H / 2
            for (i in 0 until n) {
                label(kit, canvas, look, items[i], left + i * (slotW + LABEL_GAP), cy, slotW, ready)
            }
        } else {
            val width = if (graph) PLOT_W + PLOT_LABEL_GAP + LABEL_COL_W else LABEL_COL_W
            val column = (n - 1) * LABEL_PITCH + LABEL_H
            val height = maxOf(plotH, column)
            left = CX - width / 2
            plotTop = CY - height / 2
            val labelsLeft = if (graph) left + PLOT_W + PLOT_LABEL_GAP else left
            val labelsTop = CY - column / 2
            for (i in 0 until n) {
                val cy = labelsTop + LABEL_H / 2 + i * LABEL_PITCH
                label(kit, canvas, look, items[i], labelsLeft, cy, LABEL_COL_W, ready)
            }
        }
        if (!graph) return
        for (i in 0 until n) {
            val item = items[i]
            spark(kit, canvas, look, item, left, plotTop, PLOT_W, PLOT_H, tone(kit, look, item, ready), 0)
        }
    }

    /** The item's name, then its value after it, both in its colour, fitted to [width]. */
    private fun label(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        item: StatItem,
        x: Float,
        cy: Float,
        width: Float,
        ready: Boolean,
    ) {
        val tone = tone(kit, look, item, ready)
        val used = minOf(kit.widthOf(look, item.lab, 12f, Weight.BOLD), width / 2)
        kit.put(canvas, look, item.lab, x, cy, 12f, used, BOLD, tone, A_LEFT)
        val at = x + used + 4f
        kit.put(canvas, look, text(item, ready), at, cy, 12f, x + width - at, BOLD, tone, A_LEFT)
    }

    /** Ten dots per item, lit by its fraction. A real 0 lights none. */
    private fun dots(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
        ready: Boolean,
        stacked: Boolean,
    ) {
        if (stacked) {
            val left = CX - DOT_ROW_W / 2
            for (i in 0 until n) {
                val item = items[i]
                val cy = CY + (i - (n - 1) / 2f) * DOT_ROW_PITCH
                val tone = tone(kit, look, item, ready)
                kit.put(canvas, look, item.lab, left, cy, 13f, DOT_LABEL_W, BOLD, tone, A_LEFT)
                val first = left + DOT_LABEL_W + DOT_GAP + DOT_R
                val on = litCount(kit, look, item, ready)
                for (d in 0 until DOT_COUNT) {
                    kit.tFill.color = if (d < on) tone else kit.trackInk
                    canvas.drawCircle(first + d * DOT_STEP, cy, DOT_R, kit.tFill)
                }
                val value = short(item, ready)
                kit.put(canvas, look, value, left + DOT_ROW_W, cy, 13f, DOT_VALUE_W, BOLD, kit.primaryInk, A_RIGHT)
            }
        } else {
            val left = CX - (n * DOT_COL_W + (n - 1) * DOT_COL_GAP) / 2
            val top = CY - DOT_COL_H / 2
            for (i in 0 until n) {
                val item = items[i]
                val x = left + DOT_COL_W / 2 + i * (DOT_COL_W + DOT_COL_GAP)
                val tone = tone(kit, look, item, ready)
                kit.put(canvas, look, short(item, ready), x, top + 8f, 13f, DOT_COL_W, BOLD, kit.primaryInk, A_CENTRE)
                kit.put(canvas, look, item.lab, x, top + 32f, 13f, DOT_COL_W, BOLD, tone, A_CENTRE)
                val on = litCount(kit, look, item, ready)
                val bottom = top + DOT_COL_H - DOT_R
                for (d in 0 until DOT_COUNT) {
                    kit.tFill.color = if (d < on) tone else kit.trackInk
                    canvas.drawCircle(x, bottom - d * DOT_STEP, DOT_R, kit.tFill)
                }
            }
        }
    }

    private fun litCount(
        kit: WidgetKit,
        look: OverlayLook,
        item: StatItem,
        ready: Boolean,
    ): Int = (fraction(kit, look, item, ready) * DOT_COUNT).roundToInt()

    /** [item]'s colour: the picked one, else today's hue (Stats cards' own, Network's download and upload). */
    private fun tone(
        kit: WidgetKit,
        look: OverlayLook,
        item: StatItem,
        ready: Boolean,
    ): Int {
        val hue =
            when {
                look.overlay == Overlay.STATS -> kit.cards.hue(StatMetric.entries[item.colourIndex])
                item.colourIndex == 0 -> kit.downHue
                else -> kit.upHue
            }
        return kit.partColour(look, item.colourIndex, kit.faded(hue, if (ready) kit.cardAlpha else kit.cardAlpha / 2))
    }

    /** The full value, empty while the first sample is on its way. */
    private fun text(
        item: StatItem,
        ready: Boolean,
    ): String = if (ready) item.valueText else ""

    private fun short(
        item: StatItem,
        ready: Boolean,
    ): String = if (ready) item.shortText else ""

    /** How full [item] is, 0..1: its percent, or a rate against the largest in the history. */
    private fun fraction(
        kit: WidgetKit,
        look: OverlayLook,
        item: StatItem,
        ready: Boolean,
    ): Float {
        if (!ready || !item.reported) return 0f
        if (look.overlay == Overlay.STATS) return item.pct.coerceIn(0, FULL) / FULL.toFloat()
        val peak = peak(kit, look, item)
        val now = kit.stats?.latest(item.series) ?: 0
        return if (peak <= 0 || now <= 0) 0f else minOf(now, peak) / peak.toFloat()
    }

    /** The top of [item]'s scale: 100 for a percent, the largest value held for a rate. */
    private fun peak(
        kit: WidgetKit,
        look: OverlayLook,
        item: StatItem,
    ): Int {
        if (look.overlay == Overlay.STATS) return FULL
        val ring = kit.stats ?: return 0
        var peak = 0
        for (i in 0 until ring.size) peak = maxOf(peak, ring.value(item.series, i))
        return peak
    }

    /** What [item] is worth when ranking: its percent, or its newest rate. */
    private fun rank(
        kit: WidgetKit,
        item: StatItem,
    ): Int = if (item.pct >= 0) item.pct else kit.stats?.latest(item.series) ?: 0

    /** The history as a line (and, when [fill] is not 0, an area under it) in the box, newest on the right. */
    private fun spark(
        kit: WidgetKit,
        canvas: Canvas,
        look: OverlayLook,
        item: StatItem,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        line: Int,
        fill: Int,
    ) {
        val ring = kit.stats ?: return
        val peak = peak(kit, look, item)
        if (ring.size < 2 || peak <= 0) return
        val step = width / (StatsRing.CAPACITY - 1)
        val path = kit.path
        path.reset()
        var firstX = 0f
        var lastX = 0f
        var started = false
        for (i in 0 until ring.size) {
            val v = ring.value(item.series, i)
            if (v < 0) continue
            val x = left + width - (ring.size - 1 - i) * step
            val y = top + height - height * minOf(v, peak) / peak
            if (started) {
                path.lineTo(x, y)
            } else {
                path.moveTo(x, y)
                firstX = x
                started = true
            }
            lastX = x
        }
        if (!started) return
        kit.tStroke.color = line
        kit.tStroke.strokeWidth = LINE_WIDTH
        canvas.drawPath(path, kit.tStroke)
        if (fill == 0) return
        path.lineTo(lastX, top + height)
        path.lineTo(firstX, top + height)
        path.close()
        kit.tFill.color = fill
        canvas.drawPath(path, kit.tFill)
    }

    private fun round(
        kit: WidgetKit,
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        color: Int,
    ) {
        kit.rect.set(left, top, right, bottom)
        kit.tFill.color = color
        canvas.drawRoundRect(kit.rect, radius, radius, kit.tFill)
    }

    /** An arc of the kit's rect, in a stroke of [RING_STROKE]. */
    private fun arc(
        kit: WidgetKit,
        canvas: Canvas,
        start: Float,
        sweep: Float,
        color: Int,
    ) {
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = RING_STROKE
        canvas.drawArc(kit.rect, start, sweep, false, kit.tStroke)
    }

    /** Draws [text] of [units] tile units in [look]'s font with its vertical middle at [cy], fitted to [maxWidth]. */
    private fun WidgetKit.put(
        canvas: Canvas,
        look: OverlayLook,
        text: String,
        x: Float,
        cy: Float,
        units: Float,
        maxWidth: Float,
        weight: Weight,
        color: Int,
        align: Paint.Align,
    ) {
        val px = size(look, units)
        fitText(canvas, text, x, cy + px * MIDDLE, px, maxWidth, face(look, weight), color, align)
    }

    /** The width [text] would take at [units] in [look]'s font, before any fit. */
    private fun WidgetKit.widthOf(
        look: OverlayLook,
        text: String,
        units: Float,
        weight: Weight,
    ): Float {
        tText.typeface = face(look, weight)
        tText.textSize = size(look, units)
        return tText.measureText(text)
    }

    private val BOLD = Weight.BOLD
    private val REG = Weight.REGULAR
    private val HEAVY = Weight.BLACK
    private val A_LEFT = Paint.Align.LEFT
    private val A_RIGHT = Paint.Align.RIGHT
    private val A_CENTRE = Paint.Align.CENTER

    private const val STYLE_CARDS = 0
    private const val STYLE_BARS = 1
    private const val STYLE_RINGS = 2
    private const val STYLE_LIST = 3
    private const val STYLE_GRID = 4
    private const val STYLE_BIGGEST = 5
    private const val STYLE_LINES = 6
    private const val STYLE_DOTS = 7

    private const val FULL = 100
    private const val CX = 150f
    private const val CY = 80f

    // Where a line's visual middle sits against its baseline, as a share of the text size.
    private const val MIDDLE = 0.35f
    private const val FULL_TURN = 360f
    private const val QUARTER_TURN = 90f
    private const val LINE_WIDTH = 1.6f
    private const val SOFT_FILL = 0x38

    private const val CARD_W = 62f
    private const val CARD_H = 62f
    private const val CARD_H_FLAT = 44f
    private const val CARD_GAP = 6f
    private const val CARD_PAD = 7f
    private const val CARD_STROKE = 1.5f
    private const val CARD_RADIUS = 10f
    private const val CARD_PLOT_H = 14f

    private const val BAR_ROW_W = 270f
    private const val BAR_LABEL_W = 44f
    private const val BAR_GAP = 10f
    private const val BAR_LEN = 150f
    private const val BAR_VALUE_W = 56f
    private const val BAR_PITCH = 26f
    private const val COL_W = 50f
    private const val COL_GAP = 22f
    private const val COL_H = 124f
    private const val COL_BAR_TOP = 22f
    private const val COL_BAR_H = 80f

    private const val RING_D = 48f
    private const val RING_R = 21f
    private const val RING_STROKE = 5f
    private const val RING_INNER_W = 32f
    private const val RING_ROW_W = 102f
    private const val RING_ROW_GAP = 8f
    private const val RING_NAME_GAP = 10f
    private const val RING_NAME_W = 44f
    private const val RING_COL_GAP = 20f
    private const val RING_COL_H = 68f

    private const val LIST_ROW_W = 122f
    private const val LIST_PITCH = 27f
    private const val LIST_LABEL_W = 42f
    private const val LIST_VALUE_W = 60f
    private const val LIST_ITEM_W = 72f
    private const val LIST_ITEM_GAP = 14f
    private const val LIST_ONE_LABEL_W = 34f

    private const val GRID_W = 74f
    private const val GRID_H = 54f
    private const val GRID_PAD = 8f
    private const val GRID_STROKE = 2f
    private const val GRID_COL_GAP = 6f
    private const val GRID_ROW_GAP = 8f

    private const val BIG_W = 120f
    private const val BIG_H = 65f
    private const val BIG_REST_W = 110f
    private const val BIG_REST_LABEL_W = 40f
    private const val BIG_REST_VALUE_W = 56f
    private const val BIG_ROW_H = 16f
    private const val BIG_ROW_PITCH = 25f
    private const val BIG_LINE_GAP = 18f
    private const val BIG_STACK_GAP = 12f

    private const val PLOT_W = 240f
    private const val PLOT_H = 70f
    private const val PLOT_GAP = 14f
    private const val PLOT_LABEL_GAP = 16f
    private const val LABEL_H = 16f
    private const val LABEL_GAP = 10f
    private const val LABEL_COL_W = 64f
    private const val LABEL_PITCH = 21f

    private const val DOT_COUNT = 10
    private const val DOT_R = 4.5f
    private const val DOT_STEP = 15f
    private const val DOT_ROW_W = 248f
    private const val DOT_ROW_PITCH = 28f
    private const val DOT_LABEL_W = 44f
    private const val DOT_GAP = 10f
    private const val DOT_VALUE_W = 40f
    private const val DOT_COL_W = 44f
    private const val DOT_COL_GAP = 18f
    private const val DOT_COL_H = 192f
}
