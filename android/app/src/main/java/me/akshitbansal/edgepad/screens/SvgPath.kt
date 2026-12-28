package me.akshitbansal.edgepad.screens

import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

// The part of SVG path data the icons use: M, L, H, V, C, A and Z, absolute or relative, with circular arcs only.
// Android has no public parser for it, and free of Android types a JVM test can run it.

/** Where a parsed path goes. */
internal interface PathSink {
    fun move(
        x: Float,
        y: Float,
    )

    fun line(
        x: Float,
        y: Float,
    )

    fun cubic(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        x: Float,
        y: Float,
    )

    /** Part of the circle about ([cx], [cy]) of radius [r], from [start] degrees through [sweep] degrees. */
    fun arc(
        cx: Float,
        cy: Float,
        r: Float,
        start: Float,
        sweep: Float,
    )

    fun close()
}

private val TOKENS = Regex("[A-Za-z]|-?(\\d*\\.\\d+|\\d+)")
private const val HALF_TURN = 180.0
private const val TURN = 360f

internal fun svgPath(
    data: String,
    sink: PathSink,
) = SvgReader(TOKENS.findAll(data).map { it.value }.toList(), sink).read()

private class SvgReader(
    private val tokens: List<String>,
    private val sink: PathSink,
) {
    private var next = 0
    private var x = 0f
    private var y = 0f
    private var startX = 0f
    private var startY = 0f
    private var command = ' '

    fun read() {
        while (next < tokens.size) {
            if (tokens[next][0].isLetter()) command = tokens[next++][0]
            step()
        }
    }

    private fun number(): Float = tokens[next++].toFloat()

    private fun step() {
        val relative = command.isLowerCase()
        val fromX = if (relative) x else 0f
        val fromY = if (relative) y else 0f
        when (command.uppercaseChar()) {
            'M' -> {
                x = fromX + number()
                y = fromY + number()
                startX = x
                startY = y
                sink.move(x, y)
                // Pairs after the first are lines.
                command = if (relative) 'l' else 'L'
            }

            'L' -> {
                lineTo(fromX + number(), fromY + number())
            }

            'H' -> {
                lineTo(fromX + number(), y)
            }

            'V' -> {
                lineTo(x, fromY + number())
            }

            'C' -> {
                val x1 = fromX + number()
                val y1 = fromY + number()
                val x2 = fromX + number()
                val y2 = fromY + number()
                x = fromX + number()
                y = fromY + number()
                sink.cubic(x1, y1, x2, y2, x, y)
            }

            'A' -> {
                val r = number()
                // The second radius and the turn of the axes mean nothing to a circle.
                next += 2
                val large = number() != 0f
                val clockwise = number() != 0f
                arcTo(r, large, clockwise, fromX + number(), fromY + number())
            }

            else -> {
                x = startX
                y = startY
                sink.close()
            }
        }
    }

    private fun lineTo(
        toX: Float,
        toY: Float,
    ) {
        x = toX
        y = toY
        sink.line(x, y)
    }

    /** SVG's end-point arc as a centre and two angles (SVG 1.1, F.6.5, for a circle). */
    private fun arcTo(
        radius: Float,
        large: Boolean,
        clockwise: Boolean,
        toX: Float,
        toY: Float,
    ) {
        val dx = (x - toX) / 2
        val dy = (y - toY) / 2
        val half = dx * dx + dy * dy
        val r = max(radius, sqrt(half))
        val k = sqrt(max(0f, r * r - half) / half) * if (large == clockwise) -1f else 1f
        val cx = (x + toX) / 2 + k * dy
        val cy = (y + toY) / 2 - k * dx
        val start = degrees(y - cy, x - cx)
        var sweep = degrees(toY - cy, toX - cx) - start
        if (clockwise && sweep < 0) sweep += TURN
        if (!clockwise && sweep > 0) sweep -= TURN
        sink.arc(cx, cy, r, start, sweep)
        x = toX
        y = toY
    }

    private fun degrees(
        dy: Float,
        dx: Float,
    ): Float = (atan2(dy, dx) * HALF_TURN / Math.PI).toFloat()
}
