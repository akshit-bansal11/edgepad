package me.akshitbansal.edgepad.surface

import kotlin.math.abs

/** TEXT MEDIA_SWITCH: the next open player on the laptop. */
internal const val NEXT_PLAYER = "+"

/** TEXT MEDIA_SWITCH: the previous open player on the laptop. */
internal const val PREVIOUS_PLAYER = "-"

/**
 * What a finger that went down on the now-playing card asks for when it lifts [dx] and [dy] pixels from there:
 * [NEXT_PLAYER] for a slide left, [PREVIOUS_PLAYER] for a slide right, or null for a tap, a short slide or a mostly
 * vertical move. [threshold] is how far sideways counts as a swipe.
 */
internal fun playerSwipe(
    dx: Float,
    dy: Float,
    threshold: Float,
): String? =
    when {
        abs(dx) < threshold || abs(dx) <= abs(dy) -> null
        dx < 0 -> NEXT_PLAYER
        else -> PREVIOUS_PLAYER
    }
