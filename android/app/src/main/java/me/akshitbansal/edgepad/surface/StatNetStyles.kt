package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.RectF

/**
 * One figure the Stats and Network styles draw: a metric (CPU, GPU, RAM, VRAM) or a rate (down, up). [WidgetPainter]
 * refills a fixed array of these in place when the laptop sends something or the look changes, never while drawing.
 */
internal class StatItem {
    /** The short label drawn beside the value. */
    var lab = ""
    var name = ""
        set(value) {
            field = value
            cap = value.uppercase()
        }

    /** [name] in capitals, made when the name is set so drawing never builds a string. */
    var cap = ""
        private set
    var valueText = ""
    var shortText = ""

    /** The percent, -1 when unknown or not a percent (a rate). */
    var pct = -1

    /** The [me.akshitbansal.edgepad.link.StatsRing] series its history is read from. */
    var series = 0

    /** Its index in [OverlayCatalogue.colours] of its overlay. */
    var colourIndex = 0
    var reported = false
}

/** The Stats and Network styles' tiles; both overlays share one style list. */
object StatNetTiles {
    const val UNIT_DP = 1f

    /** True while [look]'s style still draws in the classic box, which [WidgetPainter] sizes itself. Never now. */
    fun classic(look: OverlayLook): Boolean = false

    private const val STYLES = 21
    private const val MAX_ITEMS = 4
    private const val PAD = 4f
    private const val CENTRE_X = 150f
    private const val CENTRE_Y = 80f

    // Index = ((((style * 2 + network) * 2 + oneLine) * 2 + graph) * MAX_ITEMS) + shown items - 1. Built once.
    private val BOUNDS =
        Array(STYLES * 2 * 2 * 2 * MAX_ITEMS) { key ->
            val out = FloatArray(2)
            val m = key % MAX_ITEMS + 1
            val graph = key / MAX_ITEMS % 2 == 1
            val one = key / (MAX_ITEMS * 2) % 2 == 1
            val net = key / (MAX_ITEMS * 4) % 2 == 1
            StatNetExtent.measure(key / (MAX_ITEMS * 8), net, one, graph, m, out)
            val halfW = out[0] / 2 + PAD
            val halfH = out[1] / 2 + PAD
            TileBounds(CENTRE_X - halfW, CENTRE_Y - halfH, CENTRE_X + halfW, CENTRE_Y + halfH)
        }

    /** [look]'s tile in design units: what its style draws for its layout and shown items, plus [PAD] each side. */
    fun bounds(look: OverlayLook): TileBounds {
        val net = look.overlay == Overlay.NETWORK
        var m = 0
        if (net) {
            if (look.shows(OverlayPart.DOWNLOAD)) m++
            if (look.shows(OverlayPart.UPLOAD)) m++
        } else {
            if (look.shows(OverlayPart.CPU)) m++
            if (look.shows(OverlayPart.GPU)) m++
            if (look.shows(OverlayPart.RAM)) m++
            if (look.shows(OverlayPart.VRAM)) m++
        }
        val one = look.layout == OverlayLayout.ONE_LINE
        val graph = look.shows(OverlayPart.GRAPH)
        val style = look.style.coerceIn(0, STYLES - 1)
        val flags = (if (net) 4 else 0) + (if (one) 2 else 0) + (if (graph) 1 else 0)
        return BOUNDS[(style * 8 + flags) * MAX_ITEMS + m.coerceIn(1, MAX_ITEMS) - 1]
    }
}

/**
 * The unpadded width and height each style draws, in tile units, for an overlay, layout, graph and shown item count.
 * Styles 0 to 15 are the extents their painters recorded; styles 16 to 20 follow the spec board.
 */
private object StatNetExtent {
    fun measure(
        style: Int,
        net: Boolean,
        one: Boolean,
        graph: Boolean,
        m: Int,
        out: FloatArray,
    ) {
        when (style) {
            0 -> grid(out, m, if (one) m else 1, 62f, if (graph) 62f else 44f, 6f, 6f)
            1 -> if (one) grid(out, m, m, 50f, 124f, 22f, 0f) else size(out, 270f, 26f * (m - 1) + 16f)
            2 -> if (one) grid(out, m, m, 48f, 68f, 20f, 0f) else grid(out, m, 1, 102f, 48f, 0f, 8f)
            3 -> if (one) grid(out, m, m, 72f, 17f, 14f, 0f) else size(out, 122f, 27f * (m - 1) + 17f)
            4 -> if (one) grid(out, m, m, 74f, 54f, 6f, 0f) else grid(out, m, 2, 74f, 54f, 6f, 8f)
            5 -> biggest(out, m, one)
            6 -> lines(out, m, one, graph)
            7 -> if (one) grid(out, m, m, 44f, 192f, 18f, 0f) else size(out, 248f, 28f * (m - 1) + 16f)
            8 -> gauges(out, m, net, one)
            9 -> arrowBoxes(out, m, net, one)
            10 -> grid(out, m, if (one) m else 1, if (one) 70f else 240f, if (one) 57f else 39f, 14f, 8f)
            11 -> bigDownload(out, m, net, one)
            12 -> grid(out, m, if (one) (if (m > 3) 2 else m) else 1, if (net) 112f else 92f, 36f, 8f, 8f)
            13 -> twoColours(out, m, net, one)
            14 -> mirror(out, m, net, one)
            15 -> grid(out, m, if (one) minOf(m, 2) else 1, if (net) 120f else 100f, 28f, 20f, 8f)
            16 -> rings(out, m, net, one)
            17 -> heat(out, m, net, one)
            18 -> bigFour(out, m, net, one)
            19 -> ticker(out, m, net, one)
            else -> corner(out, m, net, one)
        }
    }

    private fun size(
        out: FloatArray,
        w: Float,
        h: Float,
    ) {
        out[0] = w
        out[1] = h
    }

    /** [m] cells of [cw] by [ch], [perRow] to a row, [gx] apart across and [gy] apart down. */
    private fun grid(
        out: FloatArray,
        m: Int,
        perRow: Int,
        cw: Float,
        ch: Float,
        gx: Float,
        gy: Float,
    ) {
        val cols = minOf(m, perRow)
        val rows = (m + perRow - 1) / perRow
        size(out, cols * cw + (cols - 1) * gx, rows * ch + (rows - 1) * gy)
    }

    private fun biggest(
        out: FloatArray,
        m: Int,
        one: Boolean,
    ) {
        val rest = m - 1
        val block = if (rest > 0) 25f * (rest - 1) + 16f else 0f
        if (one) {
            size(out, if (rest == 0) 120f else 248f, maxOf(65f, block))
        } else {
            size(out, 120f, if (rest == 0) 65f else 65f + 12f + block)
        }
    }

    private fun lines(
        out: FloatArray,
        m: Int,
        one: Boolean,
        graph: Boolean,
    ) {
        val labels = 21f * (m - 1) + 15f
        when {
            graph && one -> size(out, 320f, maxOf(70f, labels))
            graph -> size(out, 240f, 100f)
            one -> size(out, 64f, labels)
            else -> size(out, 240f, 16f)
        }
    }

    private fun gauges(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        if (one) {
            grid(out, m, m, 60f, 54f, 14f, 8f)
        } else {
            grid(out, m, 1, 60f + 10f + (if (net) 14f else 34f), 36f, 14f, 8f)
        }
    }

    private fun arrowBoxes(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val cw = if (net) 28f + 8f + 66f else 40f + 8f + 36f
        grid(out, m, if (one) m else 1, cw, 28f, 14f, 14f)
    }

    private fun bigDownload(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val rest = m - 1
        val restW = if (net) 90f else 74f
        val block = if (one) rest * 18f + maxOf(0, rest - 1) * 4f else rest * restW + maxOf(0, rest - 1) * 12f
        val w =
            when {
                !one -> maxOf(190f, block)
                rest > 0 -> 190f + 16f + restW
                else -> 190f
            }
        val h =
            when {
                one -> maxOf(40f, block)
                rest > 0 -> 40f + 8f + 18f
                else -> 40f
            }
        size(out, w, h)
    }

    private fun twoColours(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val lab = if (net) 28f else 64f
        val value = if (net) 70f else 40f
        if (one) {
            grid(out, m, m, maxOf(lab, value), 56f, 22f, 14f)
        } else {
            grid(out, m, 1, lab + 12f + value, 28f, 22f, 14f)
        }
        out[0] += 12f
    }

    private fun mirror(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val lw = if (net) 77f else 64f
        val legendH = m * 14f + maxOf(0, m - 1) * 4f
        val legendW = m * lw + maxOf(0, m - 1) * 12f
        if (one) {
            size(out, 240f + 14f + lw, maxOf(80f, legendH))
        } else {
            size(out, maxOf(240f, legendW), 80f + 6f + 14f)
        }
    }

    private fun rings(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val gridW = (if (net) 14f else 34f) + 10f + (if (net) 56f else 36f)
        val gridH = m * 14f + (m - 1) * 3f
        if (one) {
            size(out, 92f + 16f + gridW, maxOf(92f, gridH))
        } else {
            size(out, maxOf(92f, gridW), 92f + 10f + gridH)
        }
    }

    private fun heat(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        if (one) {
            grid(out, m, m, 48f, 65f, 8f, 0f)
        } else {
            grid(out, m, 1, 48f + 8f + (if (net) 48f else 30f), 48f, 0f, 8f)
        }
    }

    private fun bigFour(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val cols = if (one) m else minOf(m, 2)
        val rows = (m + cols - 1) / cols
        val cw = if (net) 100f else 70f
        size(out, cols * cw + (cols - 1) * 26f, rows * 39f + (rows - 1) * 10f)
    }

    private fun ticker(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val iw = if (net) 78f else 58f
        if (one) {
            size(out, m * iw + (m - 1) * 12f + 32f, 32f)
        } else {
            size(out, iw + 32f, m * 14f + (m - 1) * 6f + 18f)
        }
    }

    private fun corner(
        out: FloatArray,
        m: Int,
        net: Boolean,
        one: Boolean,
    ) {
        val iw = (if (net) 56f else 32f) + 8f + (if (net) 70f else 44f)
        if (one) grid(out, m, m, iw, 17f, 14f, 0f) else grid(out, m, 1, iw, 17f, 0f, 4f)
    }
}

/** One group of the shared Stats and Network styles; each group lives in its own file. */
internal fun interface StatNetGroup {
    /** Draws the first [n] of [items] in [look]'s style into [box]. */
    fun draw(
        kit: WidgetKit,
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    )
}

/** Draws Stats or Network in its style, handing each style to its group. */
internal class StatNetStyles(
    private val kit: WidgetKit,
) {
    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
        items: Array<StatItem>,
        n: Int,
    ) {
        val group: StatNetGroup =
            when {
                look.style < GROUP_B -> StatNetA
                look.style < GROUP_C -> StatNetB
                else -> StatNetC
            }
        group.draw(kit, canvas, box, slot, look, items, n)
    }

    private companion object {
        /** The first style of group B (Half gauges) and of group C (Rings inside rings). */
        const val GROUP_B = 8
        const val GROUP_C = 16
    }
}
