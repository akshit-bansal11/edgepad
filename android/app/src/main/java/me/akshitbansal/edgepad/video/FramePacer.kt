package me.akshitbansal.edgepad.video

/**
 * When to show each decoded picture, so that two which decode close together get a refresh each instead of the newer
 * replacing the older inside one. A time is never more than one refresh period ahead, so no delay builds up.
 */
class FramePacer {
    private var last = NEVER

    /** The time for a picture that is ready at [nowNs], on a display refreshing every [periodNs]; 0 is unknown. */
    fun showAt(
        nowNs: Long,
        periodNs: Long,
    ): Long {
        val next = if (last == NEVER) nowNs else maxOf(nowNs, last + periodNs)
        last = if (next - nowNs > periodNs) nowNs else next
        return last
    }

    fun reset() {
        last = NEVER
    }

    private companion object {
        const val NEVER = Long.MIN_VALUE
    }
}
