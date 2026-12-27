package me.akshitbansal.edgepad.video

private const val EVERY_MS = 5_000L
private const val BITS = 8

/** What a screen share did, told every five seconds for the log: counts and rates only. The share thread's own. */
class ShareStats {
    private var since: Long? = null
    private var encoded = 0
    private var sent = 0
    private var over = 0
    private var dropped = 0
    private var bytes = 0L

    /** One picture from the encoder, of [size] bytes: whether it left, and whether it was [late], over the target. */
    fun picture(
        size: Int,
        left: Boolean,
        late: Boolean = false,
    ) {
        encoded++
        if (late) over++
        if (left) {
            sent++
            bytes += size
        } else {
            dropped++
        }
    }

    /** The line due at [now], or null before it is; the counts start over with each. */
    fun line(
        now: Long,
        step: Int,
        askedBits: Int,
        roundTripMs: Int,
    ): String? {
        val from = since ?: now.also { since = it }
        val ms = now - from
        if (ms < EVERY_MS) return null
        val line =
            "Share: ${encoded * 1000 / ms} encoded and ${sent * 1000 / ms} sent a second, $over over the target, " +
                "$dropped dropped, " +
                "step $step, ${askedBits / 1000} kbit/s asked and ${bytes * BITS / ms} used, " +
                "round trip ${if (roundTripMs == ShareWindow.UNKNOWN_DELAY) "unknown" else "$roundTripMs ms"}"
        since = now
        encoded = 0
        sent = 0
        over = 0
        dropped = 0
        bytes = 0
        return line
    }
}
