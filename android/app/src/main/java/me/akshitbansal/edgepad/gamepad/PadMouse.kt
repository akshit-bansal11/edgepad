package me.akshitbansal.edgepad.gamepad

import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.surface.TrackpadRecognizer
import kotlin.math.hypot

/**
 * The mouse half of the play surface: which mouse buttons are down, and which finger is turning the view.
 *
 * A drag and not a rate: the finger's travel since the last event becomes [Frame.Move], at [gain] laptop pixels
 * per phone pixel, the fraction carried. One finger turns at a time, so two never double the movement, and a
 * finger on a look stick takes over from one sliding off a button. Pure, and allocates only the frames it sends.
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
    private var remX = 0f
    private var remY = 0f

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
        sliding[pointer] = onStick
        lastX[pointer] = x
        lastY[pointer] = y
    }

    fun move(
        pointer: Int,
        x: Float,
        y: Float,
    ) {
        if (!tracked[pointer]) return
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
            if (turner != NONE && (stick[turner] || !stick[pointer])) return
            turner = pointer
        }
        remX += dx * gain
        remY += dy * gain
        val ix = remX.toInt()
        val iy = remY.toInt()
        remX -= ix
        remY -= iy
        if (ix != 0 || iy != 0) send(Frame.Move(ix, iy))
    }

    fun up(pointer: Int) {
        tracked[pointer] = false
        if (turner == pointer) turner = NONE
    }

    private companion object {
        const val POINTERS = 10
        const val NONE = -1
    }
}
