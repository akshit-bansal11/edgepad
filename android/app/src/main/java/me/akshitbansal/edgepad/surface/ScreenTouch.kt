package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.Frame
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min

/**
 * Fingers on the picture of the laptop's screen, as the frames that do the same there, the way remote desktop apps do
 * it. A finger that moves only takes the pointer along. A tap clicks, and a second one beside it double-clicks. A
 * finger held still right-clicks when it lifts and drags when it moves instead, as does a finger that moves right
 * after a tap. Pinching zooms, and two fingers move the picture while it is zoomed; otherwise two fingers moving
 * scroll, and lifted while moving they let the scroll run out. The left button is down only during a drag. Pure: the
 * view feeds it pointers and times.
 */
class ScreenTouch(
    private val slopPx: Float,
    private val longPressMs: Long,
    /** How soon after a tap, and how near to it, the next touch belongs to it. */
    private val tapAgainMs: Long,
    private val tapAgainPx: Float,
    private val scrollUnitsPerPx: Float,
    private val send: (Frame) -> Unit,
    /** A finger has been still long enough: the person is told before lifting it. */
    private val onHeld: () -> Unit = {},
    private val zoomed: () -> Boolean = { false },
    private val onPinch: (factor: Float, focusX: Float, focusY: Float, dx: Float, dy: Float) -> Unit =
        { _, _, _, _, _ -> },
) {
    private enum class Mode {
        IDLE,
        PENDING,
        HELD,
        MOVE,
        DRAG,
        TWO,
        SCROLL,
        ZOOM,

        /** The gesture is over; nothing more happens until every finger is up. */
        SPENT,
    }

    private class Tap(
        val x: Float,
        val y: Float,
        val at: Long,
    )

    /** Wheel units one move turned, for the speed at the lift. */
    private class Turn(
        val at: Long,
        val x: Float,
        val y: Float,
    )

    private class Finger {
        var id = NONE
        var x = 0f
        var y = 0f
    }

    /** Where the picture is in the view's own pixels; null until its size is known, and no touch starts then. */
    var box: Letterbox? = null

    private val first = Finger()
    private val second = Finger()
    private var mode = Mode.IDLE
    private var startX = 0f
    private var startY = 0f
    private var startSpan = 0f
    private var startedAt = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var lastSpan = 0f
    private var restX = 0f
    private var restY = 0f
    private var lastTap: Tap? = null

    /** The tap this touch follows closely enough to be its second, or null. */
    private var follows: Tap? = null

    private val turns = ArrayDeque<Turn>()

    // Wheel units a millisecond while a lifted scroll runs out, and when it was last stepped.
    private var speedX = 0f
    private var speedY = 0f
    private var coastedAt = 0L

    /** This touch stopped a running scroll, so lifting it clicks nothing. */
    private var caught = false

    /** A lifted scroll is still running: [coast] is to be called each time the screen refreshes. */
    val coasting: Boolean get() = speedX != 0f || speedY != 0f

    fun down(
        pointer: Int,
        x: Float,
        y: Float,
        t: Long,
    ) {
        if (mode == Mode.IDLE) {
            // The black around the picture starts nothing. A gesture begun inside may use it, clamped to the edge.
            val area = box ?: return
            if (x !in area.left..area.left + area.width || y !in area.top..area.top + area.height) return
            first.set(pointer, x, y)
            startX = x
            startY = y
            startedAt = t
            follows = lastTap?.takeIf { t - it.at <= tapAgainMs && hypot(x - it.x, y - it.y) <= tapAgainPx }
            lastTap = null
            mode = Mode.PENDING
        } else if (mode == Mode.PENDING || mode == Mode.HELD || mode == Mode.MOVE) {
            second.set(pointer, x, y)
            startX = midX()
            startY = midY()
            startSpan = span()
            mode = Mode.TWO
        }
    }

    fun move(
        pointer: Int,
        x: Float,
        y: Float,
        t: Long = 0,
        last: Boolean = true,
    ) {
        val finger =
            when (pointer) {
                first.id -> first
                second.id -> second
                else -> null
            }
        if (finger != null) {
            finger.x = x
            finger.y = y
        }
        when (mode) {
            Mode.PENDING -> {
                if (finger == null || hypot(x - startX, y - startY) <= slopPx) return
                if (follows == null) {
                    point(x, y)
                    mode = Mode.MOVE
                } else {
                    drag()
                }
            }

            Mode.HELD -> {
                if (finger != null && hypot(x - startX, y - startY) > slopPx) drag()
            }

            Mode.MOVE, Mode.DRAG -> {
                if (finger === first) point(x, y)
            }

            Mode.TWO -> {
                if (!last) return
                val spanChange = abs(span() - startSpan)
                val moved = hypot(midX() - startX, midY() - startY)
                if (spanChange > slopPx && spanChange > moved) {
                    startZoom()
                } else if (moved > slopPx) {
                    if (zoomed()) {
                        startZoom()
                    } else {
                        // The wheel turns the window under the pointer, so the pointer goes under the fingers first.
                        point(startX, startY)
                        lastX = startX
                        lastY = startY
                        restX = 0f
                        restY = 0f
                        turns.clear()
                        mode = Mode.SCROLL
                        scroll(t)
                    }
                }
            }

            Mode.SCROLL -> {
                if (last) scroll(t)
            }

            Mode.ZOOM -> {
                if (last) pinch()
            }

            Mode.IDLE, Mode.SPENT -> {}
        }
    }

    fun up(
        pointer: Int,
        x: Float,
        y: Float,
        t: Long,
    ) {
        if (pointer != first.id && pointer != second.id) return
        val primary = pointer == first.id
        when (mode) {
            Mode.PENDING -> {
                // A second tap lands where the first did, or the laptop would not take the two for a double click.
                val earlier = follows
                if (caught) return reset()
                point(earlier?.x ?: startX, earlier?.y ?: startY)
                click(LEFT)
                if (earlier == null) lastTap = Tap(startX, startY, t)
                reset()
            }

            Mode.HELD -> {
                point(startX, startY)
                click(RIGHT)
                reset()
            }

            Mode.MOVE, Mode.DRAG -> {
                if (primary) {
                    point(x, y)
                    if (mode == Mode.DRAG) button(LEFT, false)
                    reset()
                }
            }

            Mode.TWO, Mode.SCROLL, Mode.ZOOM -> {
                if (mode == Mode.SCROLL) letGo(t)
                mode = Mode.SPENT
            }

            Mode.IDLE, Mode.SPENT -> {}
        }
    }

    // The speed over the last moments; a finger that rested before lifting leaves none.
    private fun letGo(t: Long) {
        val from = turns.firstOrNull()?.at ?: return
        val over = turns.last().at - from
        if (over <= 0 || t - turns.last().at > RESTED_MS) return
        // The first turn was made before the time counted began.
        val moved = turns.filter { it.at > from }
        val x = moved.sumOf { it.x.toDouble() }.toFloat() / over
        val y = moved.sumOf { it.y.toDouble() }.toFloat() / over
        val speed = hypot(x, y)
        if (speed < FLING_FROM) return
        val held = min(1f, FLING_MOST / speed)
        speedX = x * held
        speedY = y * held
        coastedAt = t
    }

    /** One step of a lifted scroll, slower each time; false once it has ended, and then there is nothing left to do. */
    fun coast(t: Long): Boolean {
        if (!coasting) return false
        val left = exp(-(t - coastedAt) / SLOWING_MS)
        coastedAt = t
        wheel(speedX * SLOWING_MS * (1 - left), speedY * SLOWING_MS * (1 - left))
        speedX *= left
        speedY *= left
        if (hypot(speedX, speedY) < FLING_END) {
            speedX = 0f
            speedY = 0f
        }
        return coasting
    }

    /** Call [longPressMs] after a finger lands: one still waiting there is held. */
    fun tick(t: Long) {
        if (mode != Mode.PENDING || t - startedAt < longPressMs) return
        mode = Mode.HELD
        onHeld()
    }

    // Pressed where the finger landed, and nothing moves the pointer on in the same breath: an app reads where the
    // pointer is when it gets to the press, and moved along at once it would take hold of the wrong place.
    private fun drag() {
        point(startX, startY)
        button(LEFT, true)
        mode = Mode.DRAG
    }

    /** A new touch, or the view is gone: a held button is let go and a running scroll stops. */
    fun cancel() {
        caught = coasting
        speedX = 0f
        speedY = 0f
        if (mode == Mode.DRAG) button(LEFT, false)
        reset()
    }

    private fun reset() {
        mode = Mode.IDLE
        first.id = NONE
        second.id = NONE
    }

    private fun Finger.set(
        pointer: Int,
        atX: Float,
        atY: Float,
    ) {
        id = pointer
        x = atX
        y = atY
    }

    private fun midX(): Float = (first.x + second.x) / 2f

    private fun midY(): Float = (first.y + second.y) / 2f

    private fun span(): Float = hypot(first.x - second.x, first.y - second.y)

    private fun startZoom() {
        lastX = startX
        lastY = startY
        lastSpan = startSpan
        mode = Mode.ZOOM
        pinch()
    }

    private fun pinch() {
        val nowSpan = span()
        val nowX = midX()
        val nowY = midY()
        val factor = if (lastSpan < 1f) 1f else nowSpan / lastSpan
        val dx = nowX - lastX
        val dy = nowY - lastY
        lastSpan = nowSpan
        lastX = nowX
        lastY = nowY
        onPinch(factor, nowX, nowY, dx, dy)
    }

    // Content follows the fingers, as on any touch screen: down turns the wheel forward, right turns it left.
    private fun scroll(t: Long) {
        val turn = Turn(t, -(midX() - lastX) * scrollUnitsPerPx, (midY() - lastY) * scrollUnitsPerPx)
        turns.addLast(turn)
        while (t - turns.first().at > SPEED_OVER_MS) turns.removeFirst()
        lastX = midX()
        lastY = midY()
        wheel(turn.x, turn.y)
    }

    // What does not make a whole unit is carried to the next step, so nothing small is lost.
    private fun wheel(
        x: Float,
        y: Float,
    ) {
        restX += x
        restY += y
        val dx = restX.toInt()
        val dy = restY.toInt()
        restX -= dx
        restY -= dy
        if (dx != 0 || dy != 0) send(Frame.Scroll(dx, dy))
    }

    private fun point(
        x: Float,
        y: Float,
    ) {
        val (wx, wy) = box?.toWire(x, y) ?: return
        send(Frame.PointAt(wx, wy))
    }

    private fun button(
        id: Int,
        down: Boolean,
    ) = send(Frame.PointerButton(id, down))

    private fun click(id: Int) {
        button(id, true)
        button(id, false)
    }

    private companion object {
        const val NONE = -1
        const val LEFT = 0
        const val RIGHT = 1

        const val SPEED_OVER_MS = 80L
        const val RESTED_MS = 50L

        // Wheel units a millisecond: what starts a fling, its most, and where it ends.
        const val FLING_FROM = 0.3f
        const val FLING_MOST = 15f
        const val FLING_END = 0.03f

        /** The speed falls to a third in this long. */
        const val SLOWING_MS = 325f
    }
}
