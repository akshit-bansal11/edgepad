package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import kotlin.math.abs

/** The skip buttons' seconds, and the TEXT MEDIA_SEEK frame they send to a laptop that sent Feature.SEEK. */
object Seek {
    /** What a button may be set to in Media layout. */
    const val MIN_SECONDS = 5
    const val MAX_SECONDS = 120
    const val DEFAULT_BACK = 10
    const val DEFAULT_FORWARD = 30

    /** The wire's range: 1..600 seconds, the sign always written. */
    private const val WIRE_MAX = 600

    /** "+30" or "-10": [seconds] with its sign (zero counts as forward), its size held to 1..600. */
    fun text(seconds: Int): String = (if (seconds < 0) "-" else "+") + abs(seconds).coerceIn(1, WIRE_MAX)

    fun frame(seconds: Int): Frame = TextKind.MEDIA_SEEK.frame(text(seconds))

    /**
     * Whether the skip buttons jump by seconds: the user turned it on, the laptop sent Feature.SEEK, and what plays
     * has a [timeline] (TEXT 2) to move in. VLC 3 sends none, so its skip buttons stay previous and next.
     */
    fun active(
        enabled: Boolean,
        laptopSeeks: Boolean,
        timeline: Boolean,
    ): Boolean = enabled && laptopSeeks && timeline

    /** What a skip button sends: a seek by seconds when [active], else its own previous or next track action. */
    fun route(
        action: ActionId,
        active: Boolean,
        back: Int,
        forward: Int,
    ): Frame =
        when {
            !active -> action.frame()
            action == ActionId.PREVIOUS_TRACK -> frame(-back)
            action == ActionId.NEXT_TRACK -> frame(forward)
            else -> action.frame()
        }
}
