package me.akshitbansal.edgepad.link.xfer

/** The least time between two progress posts of the transfer notification: at most about three a second. */
internal const val POST_GAP_MS = 350L

/**
 * Lets one progress post through every [POST_GAP_MS], whichever file it is about: the percent gate alone lets a fast
 * transfer post a hundred times in a second, and Android then drops posts, the last one included.
 */
internal class PaceGate(
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private var last: Long? = null

    fun pass(): Boolean {
        val now = clock()
        if (last?.let { now - it < POST_GAP_MS } == true) return false
        last = now
        return true
    }

    /** The batch ended: the next post goes at once. */
    fun open() {
        last = null
    }
}
