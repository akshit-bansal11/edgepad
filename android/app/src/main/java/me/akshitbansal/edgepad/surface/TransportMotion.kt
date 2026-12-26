package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.ActionId

/**
 * Where the transport's buttons are in their motion, worked out from the time of each press. There is no animator:
 * the surface asks while it draws and draws again while [running]. A second press starts over, nothing queues.
 * Buttons go by their place in [TransportTiles.centres]' order.
 */
internal class TransportMotion {
    private val pressedAt = LongArray(TransportTiles.BUTTONS) { NEVER }
    private var morphAt = NEVER
    private var from = 0f
    private var to = 0f
    private var seen = false
    private var held = NO_BUTTON

    /** False under Remove animations: every picture changes at once. */
    var animate = true

    fun press(
        button: Int,
        now: Long,
    ) {
        pressedAt[button] = now
        held = button
    }

    /** The finger is up, or the touch was taken away. */
    fun release() {
        held = NO_BUTTON
    }

    /** How strongly [button]'s icon is drawn: under Remove animations it fades while the finger is down. */
    fun opacity(button: Int): Float = if (!animate && button == held) HELD_OPACITY else 1f

    /** The play glyph, 0 for play and 1 for pause, on its way to the one [playing] asks for. */
    fun shape(
        playing: Boolean,
        now: Long,
    ): Float {
        val target = if (playing) 1f else 0f
        if (!seen || !animate) {
            seen = true
            from = target
            to = target
            morphAt = NEVER
        } else if (target != to) {
            from = between(now)
            to = target
            morphAt = now
        }
        return between(now)
    }

    /** How large [button] is drawn: it dips and comes back. */
    fun dip(
        button: Int,
        now: Long,
    ): Float {
        val at = pressedAt[button]
        return 1f - DIP * peak(if (within(at, now, Timing.PRESS)) eased(at, now, Timing.PRESS) else 0f, DIP_AT)
    }

    /** How far [button]'s own motion has come, eased; 0 while it has none. */
    fun move(
        button: Int,
        now: Long,
    ): Float {
        val at = pressedAt[button]
        return if (within(at, now, Timing.MOVE)) eased(at, now, Timing.MOVE) else 0f
    }

    /** Whether another frame is needed. */
    fun running(now: Long): Boolean =
        animate && (within(morphAt, now, Timing.MOVE) || pressedAt.any { within(it, now, Timing.MOVE) })

    private fun between(now: Long): Float =
        if (within(morphAt, now, Timing.MOVE)) from + (to - from) * eased(morphAt, now, Timing.MOVE) else to

    private fun within(
        at: Long,
        now: Long,
        length: Long,
    ): Boolean = animate && at != NEVER && now - at < length

    /** The two lengths, in milliseconds. */
    object Timing {
        const val PRESS = 160L
        const val MOVE = 240L
    }

    companion object {
        /** The floats [points] writes: two four-cornered halves, x and y each. */
        const val POINTS = 16

        private const val NEVER = Long.MIN_VALUE
        private const val NO_BUTTON = -1
        private const val HELD_OPACITY = 0.6f
        private const val DIP = 0.1f
        private const val DIP_AT = 0.4f

        // Play and pause as two four-cornered halves, so one can turn into the other. The bars stand 5 apart,
        // which leaves 3.5 to be seen between them after their 1.5 stroke.
        private val PLAY_POINTS =
            floatArrayOf(-5f, -9f, 1.5f, -4.5f, 1.5f, 4.5f, -5f, 9f, 1.5f, -4.5f, 8f, 0f, 8f, 0f, 1.5f, 4.5f)
        private val PAUSE_POINTS =
            floatArrayOf(-7f, -9f, -2.5f, -9f, -2.5f, 9f, -7f, 9f, 2.5f, -9f, 7f, -9f, 7f, 9f, 2.5f, 9f)

        /** The glyph's corners [fraction] of the way from play to pause, into [out]. */
        fun points(
            fraction: Float,
            out: FloatArray,
        ) {
            for (i in 0 until POINTS) out[i] = PLAY_POINTS[i] + (PAUSE_POINTS[i] - PLAY_POINTS[i]) * fraction
        }

        /** 0 up to 1 at [at] and back to 0 at 1. */
        fun peak(
            progress: Float,
            at: Float,
        ): Float = if (progress < at) progress / at else (1f - progress) / (1f - at)

        /** The transport button that sends [action]. */
        fun buttonOf(action: ActionId): Int =
            when (action) {
                ActionId.PREVIOUS_TRACK -> 1
                ActionId.NEXT_TRACK -> 3
                else -> TransportTiles.PLAY
            }

        /** Ease-out, as the design draws it. */
        private fun eased(
            at: Long,
            now: Long,
            length: Long,
        ): Float {
            val left = 1f - ((now - at).toFloat() / length).coerceIn(0f, 1f)
            return 1f - left * left * left
        }
    }
}
