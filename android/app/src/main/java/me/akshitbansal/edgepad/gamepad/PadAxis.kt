package me.akshitbansal.edgepad.gamepad

import kotlin.math.roundToInt

/**
 * What a finger on a stick or a trigger is worth as a controller axis.
 *
 * Pure and free of any Android type, the way [me.akshitbansal.edgepad.surface.Shapes] is, so the arithmetic
 * most likely to be wrong is tested on a JVM rather than living unreachable inside a View's touch handler.
 */
object PadAxis {
    /** XInput's own stick range, which [me.akshitbansal.edgepad.protocol.Frame.PadState] carries unchanged. */
    const val MAX = 32_767
    const val MIN = -32_768

    /** XINPUT_GAMEPAD_RIGHT_THUMB_DEADZONE: games ignore right-stick values up to this, so a push starts here. */
    const val RIGHT_STICK_FLOOR = 8_689

    /** A trigger is one byte of pull, 0 for released. */
    const val TRIGGER_MAX = 255

    private const val TRIGGER_TOUCH = 64

    /**
     * One axis of a stick. [offset] is that axis' part of the thumb's offset from the centre, [distance]
     * the whole offset's length, [travel] how far the thumb can be pushed at all, and [deadZone] how far
     * it may go while still meaning nothing. [floor] is the magnitude sent as soon as the thumb leaves it.
     *
     * The dead zone is taken out of the travel and what is left is stretched over [floor] to [MAX], so the
     * rim is exactly full deflection. With no floor the first pixel past the dead zone is a nudge; with one
     * it is [floor] at once, for a stick whose small values the game throws away. The magnitude is scaled
     * rather than each axis on its own, which is what keeps a diagonal pointing where the thumb does instead
     * of squaring the circle the thumb moves in.
     *
     * A thumb that has not moved sits at distance 0, which is inside any dead zone, so the division below
     * is never by zero — and it must not be, since [roundToInt] throws on a NaN rather than rounding it.
     */
    fun stick(
        offset: Float,
        distance: Float,
        travel: Float,
        deadZone: Float,
        floor: Int = 0,
    ): Int {
        if (distance <= deadZone || travel <= deadZone) return 0
        val magnitude = ((distance - deadZone) / (travel - deadZone)).coerceAtMost(1f)
        // Written so that a floor of 0 leaves the magnitude bit for bit as it was.
        val lifted = magnitude + (1f - magnitude) * floor / MAX
        return (offset / distance * lifted * MAX).roundToInt().coerceIn(MIN, MAX)
    }

    /**
     * How far a trigger is pulled. [offset] is how far below the control's centre the finger is and
     * [halfHeight] half the control's height. Any touch counts: the top edge is already past XInput's own
     * threshold of 30, which games ignore below, and it rises to all of it at the middle, so a thumb rolled
     * down the upper half squeezes it and the lower half holds it there.
     */
    fun trigger(
        offset: Float,
        halfHeight: Float,
    ): Int {
        if (halfHeight <= 0f) return 0
        val down = ((offset + halfHeight) / halfHeight).coerceIn(0f, 1f)
        return (TRIGGER_TOUCH + down * (TRIGGER_MAX - TRIGGER_TOUCH)).roundToInt()
    }
}
