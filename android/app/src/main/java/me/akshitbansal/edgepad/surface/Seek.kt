package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import kotlin.math.abs

/** The seek buttons' seconds, and the TEXT MEDIA_SEEK frame they send to a laptop that sent Feature.SEEK. */
object Seek {
    /** What a button may be set to in Media layout. */
    const val MIN_SECONDS = 5
    const val MAX_SECONDS = 120

    /** The sliders move in these steps, from [MIN_SECONDS] up. */
    const val STEP_SECONDS = 5
    const val DEFAULT_BACK = 10
    const val DEFAULT_FORWARD = 30

    /** [seconds] on the sliders' 5-second steps, inside the range: a value saved before 5.3.1 (21) reads as 20. */
    fun stepped(seconds: Int): Int =
        ((seconds + STEP_SECONDS / 2) / STEP_SECONDS * STEP_SECONDS).coerceIn(MIN_SECONDS, MAX_SECONDS)

    /** The wire's range: 1..600 seconds, the sign always written. */
    private const val WIRE_MAX = 600

    /** "+30" or "-10": [seconds] with its sign (zero counts as forward), its size held to 1..600. */
    fun text(seconds: Int): String = (if (seconds < 0) "-" else "+") + abs(seconds).coerceIn(1, WIRE_MAX)

    fun frame(seconds: Int): Frame = TextKind.MEDIA_SEEK.frame(text(seconds))

    /**
     * Whether the two seek buttons show beside previous and next: the user turned them on, the laptop sent
     * Feature.SEEK, and what plays has a [timeline] (TEXT 2) to move in. VLC 3 sends none, so it keeps the three
     * buttons. Previous and next always change track.
     */
    fun active(
        enabled: Boolean,
        laptopSeeks: Boolean,
        timeline: Boolean,
    ): Boolean = enabled && laptopSeeks && timeline
}
