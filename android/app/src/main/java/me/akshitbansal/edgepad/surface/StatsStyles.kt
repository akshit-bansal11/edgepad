package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.StatsRing
import kotlin.math.roundToInt

/** The stats' styles' content boxes, in design-tile units. Style 1 (index 0) is the classic row of cards: null. */
object StatsTiles {
    const val UNIT_DP = 1f

    private const val STYLES = 12
    private const val MASKS = 32
    private val METRIC_PARTS = listOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM)

    // Every (style, hidden) pair, worked out once: index = style * 32 + hidden.
    private val BOUNDS =
        Array<TileBounds?>(STYLES * MASKS) { at ->
            val style = at / MASKS
            val hidden = at % MASKS
            val shown = METRIC_PARTS.count { OverlayRules.shows(Overlay.STATS, hidden, it) }
            val graph = OverlayRules.shows(Overlay.STATS, hidden, OverlayPart.GRAPH)
            if (style == 0) null else extent(style, maxOf(1, shown), graph)
        }

    /** The padded tile bounds of [style] with the [hidden] parts closed up. */
    fun bounds(
        style: Int,
        hidden: Int = 0,
    ): TileBounds? = if (style in 0 until STYLES) BOUNDS[style * MASKS + (hidden and (MASKS - 1))] else null

    /** The extent of [n] shown metrics, from the style's own slots; [graph] says whether the plot is shown. */
    private fun extent(
        style: Int,
        n: Int,
        graph: Boolean,
    ): TileBounds {
        val k = n - 1
        val left = (4 - n) * 34f
        return when (style) {
            1 -> TileBounds(35f, 61f - 13f * k, 266f, 84f + 13f * k)

            2 -> TileBounds(121f - 34f * k, 44f, 179f + 34f * k, 126f)

            3 -> TileBounds(18f + left, 68f, 18f + left + k * 68f + 75f, 93f)

            4 -> TileBounds(134f - 30f * k, 8f, 172f + 30f * k, 138f)

            5 -> grid(n)

            6 -> TileBounds(84f, 61f - 13f * k, 212f, 86f + 13f * k)

            7 -> TileBounds(48f, 37f, if (n == 1) 160f else 272f, 124f)

            8 -> lines(n, graph)

            9 -> TileBounds(25f, 62f - 13f * k, 274f, 85f + 13f * k)

            10 -> TileBounds(19f + (4 - n) * 33f, 41f, 19f + (4 - n) * 33f + k * 66f + 66f, 115f)

            else -> TileBounds(119f - 34f * k, 57f, 181f + 34f * k, 118f)
        }
    }

    private fun grid(n: Int): TileBounds {
        val cols = minOf(n, 2)
        val rows = (n + 1) / 2
        val width = cols * 74f + (cols - 1) * 6f
        val height = rows * 54f + (rows - 1) * 8f
        val left = 149f - width / 2f
        val top = 80f - height / 2f
        return TileBounds(left - 5f, top - 5f, left + width + 5f, top + height + 5f)
    }

    /** The plot spans 30..270 and the labels sit under it; without the graph only the labels count. */
    private fun lines(
        n: Int,
        graph: Boolean,
    ): TileBounds {
        val first = 30f + (4 - n) * 33f
        val last = first + (n - 1) * 66f + 62f
        val left = if (graph) minOf(first - 1f, 30f) else first - 1f
        val right = if (graph) maxOf(last, 270f) else last
        return TileBounds(left - 4f, if (graph) 30f else 123f, right + 4f, 142f)
    }
}

/** Draws the stats in their chosen style. */
internal class StatsStyles(
    private val kit: WidgetKit,
) {
    private val cell = RectF()
    private val metrics = StatMetric.entries

    // The metrics drawn this time, as indices into [metrics], and what the style being drawn needs of the slot.
    private val order = IntArray(metrics.size)
    private var count = 0
    private var alpha = 0
    private var ready = false
    private var mono = false
    private var showGraph = false

    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        style: Int,
        look: OverlayLook,
    ) {
        val bounds = StatsTiles.bounds(style, look.hidden)
        if (bounds == null) {
            style1(canvas, box, slot, look)
            return
        }
        count = 0
        for (m in metrics.indices) {
            if (drawn(slot, look, metrics[m])) {
                order[count] = m
                count++
            }
        }
        if (count == 0) return
        ready = slot.ready
        // The same strength as style 1's cards; one state while the first sample is on its way (UX-49).
        alpha = if (ready) kit.cardAlpha else kit.cardAlpha / 2
        mono = style == ONE_COLOUR
        showGraph = look.shows(OverlayPart.GRAPH)
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, bounds)
        when (style) {
            1 -> bars(canvas, slot)
            2 -> rings(canvas, slot)
            3 -> oneLine(canvas, slot)
            4 -> columns(canvas, slot)
            5 -> grid(canvas, slot)
            6 -> list(canvas, slot)
            7 -> biggest(canvas, slot)
            8 -> lines(canvas, slot)
            9 -> dots(canvas, slot)
            10 -> oneColour(canvas, slot)
            11 -> halves(canvas, slot)
        }
        kit.endTile(canvas)
        canvas.restore()
    }

    /** The metrics the laptop reports and the owner shows, as square cards in a row, the row centred in the box. */
    private fun style1(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        val count = StatMetric.entries.count { drawn(slot, look, it) }
        if (count == 0) return
        val gap = kit.cardGap
        val side = minOf(box.height(), (box.width() - (count - 1) * gap) / count)
        var x = box.centerX() - (count * side + (count - 1) * gap) / 2
        val top = box.centerY() - side / 2
        val ring = if (look.shows(OverlayPart.GRAPH)) kit.stats else null
        for (metric in StatMetric.entries) {
            if (!drawn(slot, look, metric)) continue
            val at = metric.ordinal
            cell.set(x, top, x + side, top + side)
            // One state while the first sample is on its way: every card quiet and empty, none half filled (UX-49).
            if (slot.ready) {
                kit.cards.card(canvas, cell, metric, kit.metricNames[at], slot.percents[at], ring, kit.cardAlpha)
            } else {
                kit.cards.card(canvas, cell, metric, kit.metricNames[at], "", null, kit.cardAlpha / 2)
            }
            x += side + gap
        }
    }

    private fun bars(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val metric = metrics[at]
            val y = 73f + spread(k, 26f)
            val tone = tone(metric)
            put(canvas, kit.metricNames[at], 40f, y + 5f, 13f, Type.bold, tone, Paint.Align.LEFT)
            round(canvas, 94f, y - 4f, 244f, y + 4f, 4f, kit.trackInk)
            if (ready) {
                round(canvas, 94f, y - 4f, 94f + maxOf(8f, 150f * fraction(metric)), y + 4f, 4f, tone)
            }
            kit.fitText(canvas, value(slot, at), 262f, y + 5f, 13f, 28f, Type.bold, kit.primaryInk, Paint.Align.RIGHT)
        }
    }

    private fun rings(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val metric = metrics[at]
            val x = 150f + spread(k, 68f)
            val tone = tone(metric)
            kit.rect.set(x - 22f, 50f, x + 22f, 94f)
            arc(canvas, 0f, 360f, 5f, kit.trackInk)
            if (ready) arc(canvas, -90f, 360f * fraction(metric), 5f, tone)
            kit.fitText(canvas, value(slot, at), x, 77f, 13f, 32f, Type.bold, kit.primaryInk, Paint.Align.CENTER)
            put(canvas, kit.metricNames[at], x, 120f, 12f, Type.bold, tone, Paint.Align.CENTER)
        }
    }

    private fun oneLine(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val x = 22f + (metrics.size - count) * 34f + k * 68f
            put(canvas, kit.metricNames[at], x, 86f, 14f, Type.black, tone(metrics[at]), Paint.Align.LEFT)
            val gap = kit.tText.measureText(kit.metricNames[at]) + 4f
            kit.fitText(
                canvas,
                value(slot, at),
                x + gap,
                86f,
                14f,
                maxOf(12f, 64f - gap),
                Type.face,
                kit.primaryInk,
                Paint.Align.LEFT,
            )
        }
    }

    private fun columns(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val metric = metrics[at]
            val x = 150f + spread(k, 60f)
            val tone = tone(metric)
            kit.fitText(canvas, value(slot, at), x, 24f, 12f, 56f, Type.bold, kit.primaryInk, Paint.Align.CENTER)
            round(canvas, x - 10f, 32f, x + 10f, 112f, 6f, kit.trackInk)
            if (ready) round(canvas, x - 10f, 112f - maxOf(6f, 80f * fraction(metric)), x + 10f, 112f, 6f, tone)
            put(canvas, kit.metricNames[at], x, 132f, 12f, Type.bold, tone, Paint.Align.CENTER)
        }
    }

    /** Two cards across, as many rows as the shown metrics need, the block centred. */
    private fun grid(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val cols = minOf(count, 2)
        val rows = (count + 1) / 2
        val left = 149f - (cols * 74f + (cols - 1) * 6f) / 2f
        val top = 80f - (rows * 54f + (rows - 1) * 8f) / 2f
        for (k in 0 until count) {
            val at = order[k]
            val x = left + (k % 2) * 80f
            val y = top + (k / 2) * 62f
            val tone = tone(metrics[at])
            frame(canvas, x, y, x + 74f, y + 54f, 10f, tone)
            put(canvas, kit.metricNames[at], x + 10f, y + 22f, 13f, Type.bold, tone, Paint.Align.LEFT)
            kit.fitText(
                canvas,
                value(slot, at),
                x + 10f,
                y + 42f,
                15f,
                54f,
                Type.bold,
                kit.primaryInk,
                Paint.Align.LEFT,
            )
        }
    }

    private fun list(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val y = 79f + spread(k, 26f)
            disc(canvas, 92f, y - 5f, 4f, tone(metrics[at]))
            put(canvas, kit.metricNames[at], 104f, y, 14f, Type.bold, kit.primaryInk, Paint.Align.LEFT)
            kit.fitText(canvas, value(slot, at), 208f, y, 14f, 60f, Type.face, kit.secondaryInk, Paint.Align.RIGHT)
        }
    }

    /** The shown metric with the highest percent leads, large; the others list beside it in their usual order. */
    private fun biggest(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        var lead = 0
        for (k in 1 until count) {
            if (percent(metrics[order[k]]) > percent(metrics[order[lead]])) lead = k
        }
        val top = order[lead]
        kit.fitText(canvas, value(slot, top), 104f, 92f, 52f, 112f, Type.black, tone(metrics[top]), Paint.Align.CENTER)
        put(canvas, kit.metricNames[top], 104f, 118f, 13f, Type.bold, kit.secondaryInk, Paint.Align.CENTER)
        val rows = count - 1
        var row = 0
        for (k in 0 until count) {
            if (k == lead) continue
            val at = order[k]
            val y = 86f + (row - (rows - 1) / 2f) * 24f
            row++
            put(canvas, kit.metricNames[at], 196f, y, 13f, Type.bold, tone(metrics[at]), Paint.Align.LEFT)
            kit.fitText(canvas, value(slot, at), 268f, y, 13f, 34f, Type.face, kit.primaryInk, Paint.Align.RIGHT)
        }
    }

    /** Every history on one plot, each metric's name and percent under it. Hiding the graph hides only the plot. */
    private fun lines(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val metric = metrics[order[k]]
            spark(canvas, 30f, 34f, 240f, 70f, metric.series, kit.faded(tone(metric), alpha * 4 / 5))
        }
        for (k in 0 until count) {
            val at = order[k]
            val x = 30f + (metrics.size - count) * 33f + k * 66f
            val tone = tone(metrics[at])
            put(canvas, kit.metricNames[at], x, 136f, 12f, Type.bold, tone, Paint.Align.LEFT)
            val gap = kit.tText.measureText(kit.metricNames[at]) + 4f
            kit.fitText(
                canvas,
                value(slot, at),
                x + gap,
                136f,
                12f,
                maxOf(12f, 64f - gap),
                Type.bold,
                tone,
                Paint.Align.LEFT,
            )
        }
    }

    private fun dots(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val metric = metrics[at]
            val y = 79f + spread(k, 26f)
            val tone = tone(metric)
            put(canvas, kit.metricNames[at], 30f, y, 13f, Type.bold, tone, Paint.Align.LEFT)
            val lit = if (ready) maxOf(1, (fraction(metric) * 10f).roundToInt()) else 0
            for (d in 0 until 10) {
                disc(canvas, 92f + d * 15f, y - 5f, 4.5f, if (d < lit) tone else kit.trackInk)
            }
            kit.fitText(canvas, value(slot, at), 270f, y, 13f, 34f, Type.bold, kit.primaryInk, Paint.Align.RIGHT)
        }
    }

    /** Style 1's cards in the accent alone. */
    private fun oneColour(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val x = 24f + (metrics.size - count) * 33f + k * 66f
            val tone = tone(metrics[at])
            frame(canvas, x, 46f, x + 56f, 110f, 10f, tone)
            put(canvas, kit.metricNames[at], x + 8f, 66f, 13f, Type.bold, tone, Paint.Align.LEFT)
            kit.fitText(canvas, value(slot, at), x + 8f, 84f, 13f, 40f, Type.face, kit.primaryInk, Paint.Align.LEFT)
            spark(canvas, x + 8f, 90f, 40f, 12f, metrics[at].series, kit.faded(tone, alpha * 4 / 5))
        }
    }

    private fun halves(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        for (k in 0 until count) {
            val at = order[k]
            val metric = metrics[at]
            val x = 150f + spread(k, 68f)
            val tone = tone(metric)
            kit.rect.set(x - 24f, 64f, x + 24f, 112f)
            arc(canvas, 180f, 180f, 6f, kit.trackInk)
            if (ready) arc(canvas, 180f, 180f * fraction(metric), 6f, tone)
            kit.fitText(canvas, value(slot, at), x, 86f, 13f, 34f, Type.bold, kit.primaryInk, Paint.Align.CENTER)
            put(canvas, kit.metricNames[at], x, 112f, 12f, Type.bold, tone, Paint.Align.CENTER)
        }
    }

    /** The offset of the [k]-th shown item from the middle of the shown ones, [pitch] apart. */
    private fun spread(
        k: Int,
        pitch: Float,
    ): Float = (k - (count - 1) / 2f) * pitch

    private fun tone(metric: StatMetric): Int = kit.faded(if (mono) kit.lineInk else kit.cards.hue(metric), alpha)

    /** The newest percent, 0 while the first sample is on its way. */
    private fun percent(metric: StatMetric): Int {
        if (!ready) return 0
        return (kit.stats?.latest(metric.series) ?: 0).coerceIn(0, FULL)
    }

    private fun fraction(metric: StatMetric): Float = percent(metric) / FULL.toFloat()

    private fun value(
        slot: WidgetSlot,
        at: Int,
    ): String = if (ready) slot.percents[at] else ""

    private fun put(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
    ) {
        val paint = kit.tText
        paint.typeface = face
        paint.textSize = size
        paint.color = color
        paint.textAlign = align
        canvas.drawText(text, x, y, paint)
    }

    private fun round(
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

    private fun frame(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        color: Int,
    ) {
        kit.rect.set(left, top, right, bottom)
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = 2f
        canvas.drawRoundRect(kit.rect, radius, radius, kit.tStroke)
    }

    private fun disc(
        canvas: Canvas,
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
    ) {
        kit.tFill.color = color
        canvas.drawCircle(x, y, radius, kit.tFill)
    }

    /** An arc of the kit's rect in a stroke of [width]. */
    private fun arc(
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

    /** The history as a line, over a 0..100 scale in the box, newest on the right. Nothing without a graph or data. */
    private fun spark(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        series: Int,
        color: Int,
    ) {
        val ring = kit.stats
        if (!showGraph || !ready || ring == null || ring.size < 2) return
        val step = width / (StatsRing.CAPACITY - 1)
        val line = kit.path
        line.reset()
        var first = true
        for (i in 0 until ring.size) {
            val v = ring.value(series, i)
            if (v < 0) continue
            val x = left + width - (ring.size - 1 - i) * step
            val y = top + height - height * minOf(v, FULL) / FULL
            if (first) {
                line.moveTo(x, y)
                first = false
            } else {
                line.lineTo(x, y)
            }
        }
        if (first) return
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = 1.6f
        canvas.drawPath(line, kit.tStroke)
    }

    private fun drawn(
        slot: WidgetSlot,
        look: OverlayLook,
        metric: StatMetric,
    ): Boolean = slot.reported[metric.ordinal] && look.shows(part(metric))

    private fun part(metric: StatMetric): OverlayPart =
        when (metric) {
            StatMetric.CPU -> OverlayPart.CPU
            StatMetric.GPU -> OverlayPart.GPU
            StatMetric.RAM -> OverlayPart.RAM
            StatMetric.VRAM -> OverlayPart.VRAM
        }

    private companion object {
        const val FULL = 100
        const val ONE_COLOUR = 10
    }
}
