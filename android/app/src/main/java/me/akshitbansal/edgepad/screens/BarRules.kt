package me.akshitbansal.edgepad.screens

import kotlin.math.abs

/** When the controls over the picture go away and what brings them back, apart from the views so a test holds it. */
internal object BarRules {
    /** How long they stay without a touch. */
    const val HIDE_MS = 3_000L

    /** How many times the phone says how to bring them back. */
    const val HINTS = 2

    /** A swipe that starts this far below the top edge, in dp, is for the controls. */
    const val ZONE_DP = 32f

    /** Never with a screen reader, and never while there is something to answer or to read. */
    fun mayHide(
        screenReader: Boolean,
        panelOpen: Boolean,
        note: Boolean,
    ): Boolean = !screenReader && !panelOpen && !note

    enum class Swipe { WAIT, REVEAL, PASS }

    /** What a finger that went down at the top has turned out to be, [dx] and [dy] from where it went down. */
    fun swipe(
        dx: Float,
        dy: Float,
        slop: Float,
    ): Swipe =
        when {
            dy > slop && dy >= abs(dx) -> Swipe.REVEAL
            abs(dx) > slop || dy < -slop -> Swipe.PASS
            else -> Swipe.WAIT
        }
}
