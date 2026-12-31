package me.akshitbansal.edgepad.video

private const val EVERY_MS = 5_000L
private const val BITS = 8
private const val US_PER_MS = 1_000L

/** How far apart a still screen's repeats are stamped, and how near that a gap has to be to count as one. */
private const val REPEAT_US = 100_000L
private const val NEAR_US = 1_000L

/** Older than this is another clock, not a delay. */
private const val MOST_US = 5_000_000L

/** What a screen share did, told every five seconds for the log: counts and rates only. The share thread's own. */
class ShareStats {
    private var since: Long? = null
    private var encoded = 0
    private var sent = 0
    private var over = 0
    private var dropped = 0
    private var bytes = 0L
    private var picturedLast: Long? = null
    private var ages = 0
    private var ageSum = 0L
    private var ageWorst = 0L

    /**
     * The encoder gave at [nowUs] the picture the display made at [picturedUs], on one clock. A still screen's repeat,
     * stamped a whole number of [REPEAT_US] after the picture before, says nothing of the delay and is left out.
     */
    fun captured(
        picturedUs: Long,
        nowUs: Long,
    ) {
        val gap = picturedLast?.let { picturedUs - it }
        picturedLast = picturedUs
        if (gap != null && repeat(gap)) return
        val age = nowUs - picturedUs
        if (age !in 0..MOST_US) return
        ages++
        ageSum += age
        ageWorst = maxOf(ageWorst, age)
    }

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

    // The same time again, or whole repeats after it.
    private fun repeat(gap: Long): Boolean =
        gap == 0L || (gap > REPEAT_US - NEAR_US && (gap + NEAR_US) % REPEAT_US < 2 * NEAR_US)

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
                "round trip ${if (roundTripMs == ShareWindow.UNKNOWN_DELAY) "unknown" else "$roundTripMs ms"}, " +
                "picture to encoded " +
                if (ages == 0) "unknown" else "${ageSum / ages / US_PER_MS} ms, at worst ${ageWorst / US_PER_MS} ms"
        ages = 0
        ageSum = 0
        ageWorst = 0
        since = now
        encoded = 0
        sent = 0
        over = 0
        dropped = 0
        bytes = 0
        return line
    }
}
