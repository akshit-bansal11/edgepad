package me.akshitbansal.edgepad.surface

/**
 * Keeps the Vertical and Horizontal dials, their rulers and their text, off whatever else the surface draws: the top
 * buttons, the battery strip, the media pieces, the widgets and the camera cutout. [blocks] holds each of those as
 * left, top, right, bottom in pixels. Each dial's text stays in its own quarter of the screen, so no two can meet.
 * Pure, so the promise is tested on the JVM beside the whole corner's ([WholeLabel]).
 */
internal object SideLabels {
    private const val LEAST_SHARE = 8

    /** Whether the box [left] to [bottom] comes within [gap] of any of [blocks]. */
    fun meets(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        gap: Float,
        blocks: FloatArray,
    ): Boolean {
        for (i in 0 until blocks.size / 4) {
            val l = blocks[4 * i]
            val t = blocks[4 * i + 1]
            val r = blocks[4 * i + 2]
            val b = blocks[4 * i + 3]
            if (r <= l || b <= t) continue
            if (left < r + gap && right > l - gap && top < b + gap && bottom > t - gap) return true
        }
        return false
    }

    /**
     * A free place for a [wide] by [tall] block inside [area] (left, top, right, bottom), as near to [wantX], [wantY]
     * (its own left and top) as there is. Writes left and top into [out]; false when there is none.
     */
    fun find(
        wantX: Float,
        wantY: Float,
        wide: Float,
        tall: Float,
        area: FloatArray,
        gap: Float,
        blocks: FloatArray,
        out: FloatArray,
    ): Boolean {
        val maxX = area[2] - wide
        val maxY = area[3] - tall
        if (maxX < area[0] || maxY < area[1]) return false
        // The nearest free place touches the wanted one, the area's side or a block's side, on each axis.
        val count = blocks.size / 4
        val xs = FloatArray(count * 2 + 3)
        val ys = FloatArray(count * 2 + 3)
        xs[0] = wantX
        xs[1] = area[0]
        xs[2] = maxX
        ys[0] = wantY
        ys[1] = area[1]
        ys[2] = maxY
        for (i in 0 until count) {
            xs[3 + 2 * i] = blocks[4 * i] - gap - wide
            xs[4 + 2 * i] = blocks[4 * i + 2] + gap
            ys[3 + 2 * i] = blocks[4 * i + 1] - gap - tall
            ys[4 + 2 * i] = blocks[4 * i + 3] + gap
        }
        var best = Float.MAX_VALUE
        for (rawX in xs) {
            val x = rawX.coerceIn(area[0], maxX)
            for (rawY in ys) {
                val y = rawY.coerceIn(area[1], maxY)
                val far = (x - wantX) * (x - wantX) + (y - wantY) * (y - wantY)
                if (far >= best || meets(x, y, x + wide, y + tall, gap, blocks)) continue
                best = far
                out[0] = x
                out[1] = y
            }
        }
        return best < Float.MAX_VALUE
    }

    /**
     * The quarter of a [width] by [height] screen on the [left] or right and at the [top] or bottom, [depth] in from
     * the edges, where the rulers are, and half a [gap] short of the middle lines. In from a side it is never more
     * than an eighth of the longer side: on the smallest screen held sideways a tall ruler would leave no room.
     */
    fun area(
        width: Float,
        height: Float,
        left: Boolean,
        top: Boolean,
        depth: Float,
        gap: Float,
        out: FloatArray,
    ) {
        val side = minOf(depth, maxOf(width, height) / LEAST_SHARE)
        out[0] = if (left) side else width / 2 + gap / 2
        out[1] = if (top) depth else height / 2 + gap / 2
        out[2] = if (left) width / 2 - gap / 2 else width - side
        out[3] = if (top) height / 2 - gap / 2 else height - depth
    }

    /**
     * How far of [reach] a ruler centred at [centre] may run, clockwise for a [way] of 1 and back for -1, before its
     * marks, [depth] deep, meet a block.
     */
    fun reach(
        perimeter: Perimeter,
        centre: Float,
        way: Float,
        reach: Float,
        depth: Float,
        step: Float,
        blocks: FloatArray,
        pt: FloatArray,
    ): Float {
        var run = 0f
        while (run < reach) {
            val next = minOf(reach, run + step)
            perimeter.point(centre + way * next, pt)
            val x = pt[0] + pt[2] * depth
            val y = pt[1] + pt[3] * depth
            if (meets(minOf(pt[0], x), minOf(pt[1], y), maxOf(pt[0], x), maxOf(pt[1], y), 0f, blocks)) break
            run = next
        }
        return run
    }
}

/** Where one Vertical or Horizontal dial's text stands; [wide] 0 when nowhere is free, and then none is drawn. */
internal class LabelSpot(
    val left: Float,
    val top: Float,
    val wide: Float,
    val tall: Float,
    val labelSize: Float,
    /** The number's size while the dial is held, and at rest. */
    val held: Float,
    val rest: Float,
    val speaker: SpeakerText?,
)
