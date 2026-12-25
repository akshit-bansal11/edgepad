package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.Frame
import kotlin.math.hypot

/**
 * Fingers on the picture of the laptop's screen, as the frames that do the same there. A tap clicks, a drag drags, a
 * finger held still right-clicks and two fingers moving scroll. The left button goes down only once a finger has
 * passed the slop or lifted, so a second finger never clicks. Pure: the view feeds it pointers and times.
 */
class ScreenTouch(
    private val slopPx: Float,
    private val longPressMs: Long,
    private val scrollUnitsPerPx: Float,
    private val send: (Frame) -> Unit,
) {
    private enum class Mode {
        IDLE,
        PENDING,
        DRAG,
        TWO,
        SCROLL,

        /** The gesture is over; nothing more happens until every finger is up. */
        SPENT,
    }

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
    private var startedAt = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var restX = 0f
    private var restY = 0f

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
            mode = Mode.PENDING
        } else if (mode == Mode.PENDING) {
            second.set(pointer, x, y)
            startX = midX()
            startY = midY()
            mode = Mode.TWO
        }
    }

    fun move(
        pointer: Int,
        x: Float,
        y: Float,
    ) {
        val finger =
            when (pointer) {
                first.id -> first
                second.id -> second
                else -> return
            }
        finger.x = x
        finger.y = y
        when (mode) {
            Mode.PENDING -> {
                if (hypot(x - startX, y - startY) > slopPx) {
                    point(startX, startY)
                    button(LEFT, true)
                    mode = Mode.DRAG
                    // The pointer stays on the landing point until the next move: an app reads where the pointer is
                    // when it gets to the press, and moved along at once it would take hold of the wrong place.
                }
            }

            Mode.DRAG -> {
                if (finger === first) point(x, y)
            }

            Mode.TWO -> {
                if (hypot(midX() - startX, midY() - startY) > slopPx) {
                    // The wheel turns the window under the pointer, so the pointer goes under the fingers first.
                    point(startX, startY)
                    lastX = startX
                    lastY = startY
                    restX = 0f
                    restY = 0f
                    mode = Mode.SCROLL
                    scroll()
                }
            }

            Mode.SCROLL -> {
                scroll()
            }

            Mode.IDLE, Mode.SPENT -> {}
        }
    }

    fun up(
        pointer: Int,
        x: Float,
        y: Float,
    ) {
        if (pointer != first.id && pointer != second.id) return
        val primary = pointer == first.id
        when (mode) {
            Mode.PENDING -> {
                point(startX, startY)
                click(LEFT)
                reset()
            }

            Mode.DRAG -> {
                if (primary) {
                    point(x, y)
                    button(LEFT, false)
                    reset()
                }
            }

            Mode.TWO, Mode.SCROLL -> {
                mode = Mode.SPENT
            }

            Mode.IDLE, Mode.SPENT -> {}
        }
    }

    /** Call [longPressMs] after a finger lands: one still waiting there right-clicks. */
    fun tick(t: Long) {
        if (mode != Mode.PENDING || t - startedAt < longPressMs) return
        point(startX, startY)
        click(RIGHT)
        mode = Mode.SPENT
    }

    /** Every finger is gone, or the view is: a held button is let go. */
    fun cancel() {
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

    // Content follows the fingers, as on any touch screen: down turns the wheel forward, right turns it left.
    private fun scroll() {
        restX -= (midX() - lastX) * scrollUnitsPerPx
        restY += (midY() - lastY) * scrollUnitsPerPx
        lastX = midX()
        lastY = midY()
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
    }
}
