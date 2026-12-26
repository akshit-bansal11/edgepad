package me.akshitbansal.edgepad.video

import kotlin.math.abs
import kotlin.math.sign

private const val TAP_MS = 10L
private const val MOVE_MS = 16L

/** How long a scroll holds still before it lifts, so that it does not fling. */
private const val REST_MS = 120L

/** The display a scroll stays on: [margin] keeps it clear of the edge gestures, [slop] is lost to Android's own. */
data class Area(
    val width: Int,
    val height: Int,
    val margin: Float,
    val slop: Float,
) {
    fun clamp(dot: Dot): Dot =
        Dot(
            dot.x.coerceIn(margin, maxOf(margin, width - margin)),
            dot.y.coerceIn(margin, maxOf(margin, height - margin)),
        )
}

/** Puts one piece of a stroke on the screen. */
fun interface Hand {
    /**
     * From [from] to [to] in [ms]; [first] touches down, [last] lifts, anything else stays down. False when it cannot
     * be sent. [Finger.done] or [Finger.lost] follows a true.
     */
    fun stroke(
        from: Dot,
        to: Dot,
        ms: Long,
        first: Boolean,
        last: Boolean,
    ): Boolean
}

/**
 * The one finger the laptop moves: its pointer, and scrolling as short drags. Android takes one piece of a stroke at a
 * time, so what arrives meanwhile waits, moves and scrolls joined into the newest. Main thread only.
 */
class Finger(
    private val hand: Hand,
) {
    private val waiting = ArrayDeque<Pair<Press, Dot>>()
    private var at = Dot(0f, 0f)
    private var down = false
    private var flying = false

    private var scrolling = false
    private var rested = false
    private var leftX = 0f
    private var leftY = 0f
    private var from = Dot(0f, 0f)
    private var area = Area(0, 0, 0f, 0f)

    fun pointer(
        press: Press,
        dot: Dot,
    ) {
        // A move or an up with no button held is nothing to the screen, and leaves a scroll alone.
        val held = waiting.isNotEmpty() || (down && !scrolling)
        if ((press == Press.MOVE || press == Press.UP) && !held) return
        leftX = 0f
        leftY = 0f
        if (press == Press.CANCEL) {
            release()
            return
        }
        if (press == Press.MOVE && waiting.lastOrNull()?.first == Press.MOVE) waiting.removeLast()
        waiting.addLast(press to dot)
        pump()
    }

    /** [dx] and [dy] are how far the finger should travel, in pixels. A held button scrolls nothing. */
    fun scroll(
        dot: Dot,
        dx: Float,
        dy: Float,
        on: Area,
    ) {
        if (waiting.isNotEmpty() || (down && !scrolling)) return
        leftX += dx
        leftY += dy
        from = dot
        area = on
        pump()
    }

    /** Ends what is running and forgets what waits. */
    fun release() {
        waiting.clear()
        leftX = 0f
        leftY = 0f
        if (down) waiting.addLast(Press.UP to at)
        pump()
    }

    /** The piece sent is on the screen. */
    fun done() {
        flying = false
        pump()
    }

    /** Android cancelled it, or would not take it: the finger is up, and nothing carries on. */
    fun lost() {
        waiting.clear()
        leftX = 0f
        leftY = 0f
        down = false
        flying = false
        scrolling = false
    }

    private fun pump() {
        while (!flying) {
            if (!step()) return
        }
    }

    private fun step(): Boolean {
        if (scrolling) return drag()
        val next = waiting.removeFirstOrNull()
        if (next == null) return !down && (leftX != 0f || leftY != 0f) && startDrag()
        val (press, dot) = next
        when {
            // A down with the finger already down: the up was lost, so it lifts first.
            press == Press.DOWN && down -> {
                waiting.addFirst(next)
                send(at, TAP_MS, last = true)
            }

            press == Press.DOWN -> {
                at = dot
                send(dot, TAP_MS, first = true)
            }

            press == Press.MOVE && down && dot != at -> {
                send(dot, MOVE_MS)
            }

            press == Press.UP && down -> {
                send(dot, TAP_MS, last = true)
            }
        }
        return true
    }

    // Starts where the pointer is, or as far back from the edge as the travel needs.
    private fun startDrag(): Boolean {
        if (area.width <= 0 || area.height <= 0) {
            lost()
            return false
        }

        fun start(
            at: Float,
            left: Float,
            size: Int,
        ): Float {
            val need = minOf(abs(left) + area.slop, size / 2f)
            return when {
                left > 0 -> minOf(at, size - area.margin - need)
                left < 0 -> maxOf(at, area.margin + need)
                else -> at
            }
        }
        at = area.clamp(Dot(start(from.x, leftX, area.width), start(from.y, leftY, area.height)))
        // The first stretch Android takes to tell a drag from a press is added, along the longer way.
        if (abs(leftX) > abs(leftY)) leftX += sign(leftX) * area.slop else leftY += sign(leftY) * area.slop
        scrolling = true
        rested = false
        send(at, TAP_MS, first = true)
        return true
    }

    private fun drag(): Boolean {
        val to = area.clamp(Dot(at.x + leftX, at.y + leftY))
        when {
            // The pointer has something to say: the scroll lifts first.
            waiting.isNotEmpty() -> {
                send(at, TAP_MS, last = true)
            }

            to != at -> {
                leftX -= to.x - at.x
                leftY -= to.y - at.y
                rested = false
                send(to, MOVE_MS)
            }

            !rested -> {
                rested = true
                send(at, REST_MS)
            }

            // At rest; travel left over at an edge starts a new drag after this.
            else -> {
                send(at, TAP_MS, last = true)
            }
        }
        return true
    }

    private fun send(
        to: Dot,
        ms: Long,
        first: Boolean = false,
        last: Boolean = false,
    ) {
        if (!hand.stroke(at, to, ms, first, last)) {
            lost()
            return
        }
        flying = true
        at = to
        down = !last
        if (last) scrolling = false
    }
}
