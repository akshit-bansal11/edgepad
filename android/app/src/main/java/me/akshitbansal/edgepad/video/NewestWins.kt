package me.akshitbansal.edgepad.video

import java.util.concurrent.atomic.AtomicInteger

/**
 * Says, when a queued record's turn comes, whether it still counts: one with a newer one of its kind behind it does
 * not, except one that hides the picture, which always does.
 */
class NewestWins {
    private val received = AtomicInteger()

    /** Call on arrival; the result is asked on the thread that acts. */
    fun arrived(always: Boolean = false): () -> Boolean {
        val mine = received.incrementAndGet()
        return { always || mine == received.get() }
    }
}
