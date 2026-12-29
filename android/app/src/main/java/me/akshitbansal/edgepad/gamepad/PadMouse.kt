package me.akshitbansal.edgepad.gamepad

import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.surface.TrackpadRecognizer
import kotlin.math.hypot

/**
 * The mouse half of the play surface: which mouse buttons are down, and which finger is turning the view.
 *
 * Two ways to turn, both sent as [Frame.Move] at [gain] laptop pixels per phone pixel, the fraction carried. A finger
 * sliding off a mouse button drags: its travel since the last event is the movement. A finger on a look stick holds a
 * speed, as a controller's stick does: [push] says how far it is over and [tick] moves by the time that has passed.
 * One finger turns at a time, so two never double the movement, and a look stick takes over from a sliding button.
 * Pure, and allocates only the frames it sends.
 */
internal class PadMouse(
    private val gain: Float,
    private val slopPx: Float,
    private val send: (Frame) -> Unit,
) {
    private val tracked = BooleanArray(POINTERS)
    private val stick = BooleanArray(POINTERS)
    private val sliding = BooleanArray(POINTERS)
    private val lastX = FloatArray(POINTERS)
    private val lastY = FloatArray(POINTERS)
    private val held = BooleanArray(Binding.Side.entries.size)
    private var turner = NONE
    private var speedX = 0f
    private var speedY = 0f
    private var remX = 0f
    private var remY = 0f

    /** Whether a look stick is pushed over, so [tick] has something to do. */
    val turning: Boolean get() = speedX != 0f || speedY != 0f

    /** Sends the button's press or release, only when [down] is news. */
    fun button(
        side: Binding.Side,
        down: Boolean,
    ) {
        if (held[side.ordinal] == down) return
        held[side.ordinal] = down
        val id = if (side == Binding.Side.LEFT) TrackpadRecognizer.LEFT else TrackpadRecognizer.RIGHT
        send(Frame.PointerButton(id, down))
    }

    /** A finger landed on a control that turns the view: a look stick ([onStick]) or a mouse button. */
    fun down(
        pointer: Int,
        x: Float,
        y: Float,
        onStick: Boolean,
    ) {
        tracked[pointer] = true
        stick[pointer] = onStick
        // A button waits for a slop, so a plain tap does not move the view.
        sliding[pointer] = false
        lastX[pointer] = x
        lastY[pointer] = y
    }

    /** A finger on a mouse button moved. A look stick's finger is [push]'s. */
    fun move(
        pointer: Int,
        x: Float,
        y: Float,
    ) {
        if (!tracked[pointer] || stick[pointer]) return
        val dx = x - lastX[pointer]
        val dy = y - lastY[pointer]
        if (!sliding[pointer] && hypot(dx, dy) <= slopPx) return
        lastX[pointer] = x
        lastY[pointer] = y
        if (!sliding[pointer]) {
            sliding[pointer] = true
            return
        }
        if (dx == 0f && dy == 0f) return
        if (turner != pointer) {
            if (turner != NONE) return
            turner = pointer
        }
        travel(dx * gain, dy * gain)
    }

    /**
     * How far a look stick's finger is over, each axis in [PadAxis]'s units with the dead zone already taken out,
     * y growing downwards. Both zero is a thumb at rest.
     */
    fun push(
        pointer: Int,
        axisX: Int,
        axisY: Int,
    ) {
        if (!tracked[pointer]) return
        if (turner != pointer) {
            if ((axisX == 0 && axisY == 0) || (turner != NONE && stick[turner])) return
            turner = pointer
        }
        val full = LOOK_REACH * gain / PadAxis.MAX
        speedX = axisX * full
        speedY = axisY * full
    }

    /** Moves by the held speed over [elapsedNanos], capped so that a stalled frame does not jump the view. */
    fun tick(elapsedNanos: Long) {
        val seconds = elapsedNanos.coerceIn(0L, MAX_STEP_NANOS) / NANOS_PER_SECOND
        travel(speedX * seconds, speedY * seconds)
    }

    fun up(pointer: Int) {
        tracked[pointer] = false
        if (turner != pointer) return
        turner = NONE
        speedX = 0f
        speedY = 0f
    }

    /** Forgets every turning finger, so nothing moves until one lands again. Mouse buttons stay as they are. */
    fun stop() {
        for (pointer in 0 until POINTERS) up(pointer)
    }

    /** Sends [dx] and [dy] laptop pixels, the fraction kept for next time. */
    private fun travel(
        dx: Float,
        dy: Float,
    ) {
        remX += dx
        remY += dy
        val ix = remX.toInt()
        val iy = remY.toInt()
        remX -= ix
        remY -= iy
        if (ix != 0 || iy != 0) send(Frame.Move(ix, iy))
    }

    private companion object {
        const val POINTERS = 10
        const val NONE = -1

        /** Phone pixels per second that a full push is worth, about a brisk swipe held. A tuning value. */
        const val LOOK_REACH = 1000f
        const val MAX_STEP_NANOS = 50_000_000L
        const val NANOS_PER_SECOND = 1e9f
    }
}
