package me.akshitbansal.edgepad.surface

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The screen's edge as one clockwise path: a rounded rectangle whose corners follow the display's own
 * rounding, so a ruler bends round a corner instead of being clipped by it. A position on the path is a
 * length from the left end of the top edge. [lengthAt] maps the corner scale (0 top-left,
 * 1 top-right, 2 bottom-right, 3 bottom-left) onto those lengths.
 *
 * Pure arithmetic, and allocation-free after construction, so it is tested on the JVM and safe to call
 * while drawing.
 */
class Perimeter(
    val width: Float,
    val height: Float,
    radius: Float,
) {
    // Never an empty range: a 1 by 1 placeholder before layout must not throw.
    val radius = radius.coerceIn(MIN_RADIUS, maxOf(MIN_RADIUS, minOf(width, height) / 2))
    private val top = width - 2 * this.radius
    private val side = height - 2 * this.radius
    private val arc = HALF_PI * this.radius

    /** The whole way round. */
    val length = 2 * top + 2 * side + 4 * arc

    /** Where each corner's arc is halfway round, by corner index; index 4 is corner 0 again, a lap on. */
    private val cornerMid =
        floatArrayOf(
            -arc / 2,
            top + arc / 2,
            top + arc + side + arc / 2,
            2 * top + 2 * arc + side + arc / 2,
            length - arc / 2,
        )

    /**
     * Which edge a position on the path is on: 0 top, 1 right, 2 bottom, 3 left. A corner's arc belongs to the edge
     * its first half runs into, split at the arc's middle, so a dial in a corner has one edge to follow.
     */
    fun edgeAt(position: Float): Int =
        when {
            position >= cornerMid[4] || position < cornerMid[1] -> 0
            position < cornerMid[2] -> 1
            position < cornerMid[3] -> 2
            else -> 3
        }

    // The eight pieces of the path, clockwise from the left end of the top edge.
    private val pieces: Array<Piece>

    init {
        val r = this.radius
        var start = 0f
        val list = ArrayList<Piece>(PIECES)

        fun line(
            x: Float,
            y: Float,
            ux: Float,
            uy: Float,
            length: Float,
        ) {
            list.add(Line(start, length, x, y, ux, uy))
            start += length
        }

        fun corner(
            cx: Float,
            cy: Float,
            from: Float,
        ) {
            list.add(Arc(start, arc, cx, cy, r, from))
            start += arc
        }
        line(r, 0f, 1f, 0f, top)
        corner(width - r, r, -HALF_PI)
        line(width, r, 0f, 1f, side)
        corner(width - r, height - r, 0f)
        line(width - r, height, -1f, 0f, top)
        corner(r, height - r, HALF_PI)
        line(0f, height - r, 0f, -1f, side)
        corner(r, r, PI.toFloat())
        pieces = list.toTypedArray()
    }

    /** Wraps any length into [0, length). */
    fun wrap(s: Float): Float = ((s % length) + length) % length

    /** The shortest signed way from [from] to [to], so a move across the path's start is not a lap. */
    fun delta(
        from: Float,
        to: Float,
    ): Float {
        val d = wrap(to - from)
        return if (d > length / 2) d - length else d
    }

    /** The length along the path of corner position [at] (0 to 4, clockwise from the top-left corner). */
    fun lengthAt(at: Float): Float {
        val wrapped = ((at % CORNERS) + CORNERS) % CORNERS
        val k = floor(wrapped).toInt()
        val f = wrapped - k
        return wrap(cornerMid[k] + f * (cornerMid[k + 1] - cornerMid[k]))
    }

    /**
     * The length along the path of one half of a split corner. A corner holds two slots, one on each edge
     * it joins: even [slot] 2c is the edge the clockwise path arrives on, odd 2c + 1 the edge it leaves on.
     * [offset] is how far past the arc's end the slot's centre sits, along that edge, so 0 puts it where
     * the straight edge begins.
     */
    fun lengthAtSlot(
        slot: Int,
        offset: Float,
    ): Float {
        val sign = if (slot % 2 == 0) -1f else 1f
        return wrap(cornerMid[slot / 2] + sign * (arc / 2 + offset))
    }

    /** Writes the point at length [s] and its inward unit normal into [out] as x, y, nx, ny. */
    fun point(
        s: Float,
        out: FloatArray,
    ) {
        val d = wrap(s)
        for (piece in pieces) {
            if (d < piece.start + piece.length) {
                piece.at(d - piece.start, out)
                return
            }
        }
        pieces.last().at(pieces.last().length, out)
    }

    /**
     * How far along the path length [s] is from the nearest corner's arc: 0 on an arc, else the distance to
     * the nearer end of its straight edge.
     */
    fun fromBend(s: Float): Float {
        val d = wrap(s)
        val piece = pieces.firstOrNull { d < it.start + it.length } ?: pieces.last()
        if (piece !is Line) return 0f
        val along = d - piece.start
        return minOf(along, piece.length - along)
    }

    /** Writes the nearest length along the path to ([x], [y]) and the distance to it into [out] as s, distance. */
    fun project(
        x: Float,
        y: Float,
        out: FloatArray,
    ) {
        var bestS = 0f
        var bestDistance = Float.MAX_VALUE
        for (piece in pieces) {
            piece.nearest(x, y, out)
            if (out[1] < bestDistance) {
                bestDistance = out[1]
                bestS = piece.start + out[0]
            }
        }
        out[0] = wrap(bestS)
        out[1] = bestDistance
    }

    private sealed interface Piece {
        val start: Float
        val length: Float

        fun at(
            d: Float,
            out: FloatArray,
        )

        /** Writes the offset along this piece of the nearest point, and the distance to it. */
        fun nearest(
            x: Float,
            y: Float,
            out: FloatArray,
        )
    }

    private class Line(
        override val start: Float,
        override val length: Float,
        val x: Float,
        val y: Float,
        val ux: Float,
        val uy: Float,
    ) : Piece {
        override fun at(
            d: Float,
            out: FloatArray,
        ) {
            out[0] = x + ux * d
            out[1] = y + uy * d
            // Clockwise travel, so inward is the direction turned a quarter clockwise on screen.
            out[2] = -uy
            out[3] = ux
        }

        override fun nearest(
            x: Float,
            y: Float,
            out: FloatArray,
        ) {
            val t = ((x - this.x) * ux + (y - this.y) * uy).coerceIn(0f, length)
            out[0] = t
            out[1] = hypot(x - (this.x + ux * t), y - (this.y + uy * t))
        }
    }

    private class Arc(
        override val start: Float,
        override val length: Float,
        val cx: Float,
        val cy: Float,
        val r: Float,
        val from: Float,
    ) : Piece {
        override fun at(
            d: Float,
            out: FloatArray,
        ) {
            val angle = from + d / r
            val c = cos(angle)
            val s = sin(angle)
            out[0] = cx + r * c
            out[1] = cy + r * s
            out[2] = -c
            out[3] = -s
        }

        override fun nearest(
            x: Float,
            y: Float,
            out: FloatArray,
        ) {
            var rel = atan2(y - cy, x - cx) - from
            while (rel < -PI) rel += (2 * PI).toFloat()
            while (rel >= PI) rel -= (2 * PI).toFloat()
            val clamped = rel.coerceIn(0f, HALF_PI)
            val angle = from + clamped
            out[0] = clamped * r
            out[1] = hypot(x - (cx + r * cos(angle)), y - (cy + r * sin(angle)))
        }
    }

    companion object {
        /**
         * How many corners the path has, and so how far the corner scale runs before it laps. Every
         * consumer of that scale counts with this rather than its own 4: a dial's corner index, a
         * settings key, the surface's loop over them.
         */
        const val CORNERS = 4

        /** Two slots a corner, one on each edge it joins, numbered clockwise: slot / 2 is its corner. */
        const val SLOTS = CORNERS * 2

        private const val PIECES = 8
        private const val MIN_RADIUS = 1f
        private const val HALF_PI = (PI / 2).toFloat()
    }
}
