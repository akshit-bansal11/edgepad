package me.akshitbansal.edgepad.link.xfer

/** The least time between two posts of the transfer notification: at most about three a second. */
internal const val POST_GAP_MS = 350L

/**
 * One post every [POST_GAP_MS], whichever file it is about. Android drops the posts of an app that sends many, the last
 * one included, so a progress post that is too early is left out, and an outcome waits for its turn.
 */
internal class PaceGate(
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private var last: Long? = null

    /** How long until a post may go; 0 lets it go now and counts it. */
    fun wait(): Long {
        val now = clock()
        val left = last?.let { it + POST_GAP_MS - now } ?: 0L
        if (left > 0) return left
        last = now
        return 0L
    }

    fun pass(): Boolean = wait() == 0L

    /** A post that waited its turn has gone. */
    fun mark() {
        last = clock()
    }

    /** The notification was taken down: the next post goes at once. */
    fun open() {
        last = null
    }
}
