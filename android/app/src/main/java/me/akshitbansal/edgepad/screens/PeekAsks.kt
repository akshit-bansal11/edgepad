package me.akshitbansal.edgepad.screens

/**
 * When Annotate may ask the laptop for another picture of its screen: never while one is in flight, so the asks
 * cannot queue up behind a slow link. An ask the laptop never answers (it dropped it, or it cannot capture) stops
 * blocking after [timeoutMs]. Pure, so it is tested on the JVM.
 */
class PeekAsks(
    private val timeoutMs: Long = TIMEOUT_MS,
) {
    private var askedAt = NONE

    /** True, and the ask counted as sent at [now], when none is in flight; false otherwise. */
    fun ask(now: Long): Boolean {
        if (askedAt != NONE && now - askedAt < timeoutMs) return false
        askedAt = now
        return true
    }

    /** The picture came, or the asking stopped: the next ask may go at once. */
    fun answered() {
        askedAt = NONE
    }

    companion object {
        /** While the picture is on, one is asked for this often. */
        const val EVERY_MS = 2_000L

        /** An ask still unanswered after this long no longer holds the next one back. */
        const val TIMEOUT_MS = 10_000L

        private const val NONE = -1L

        /**
         * The largest power of two a [width] x [height] picture can be divided by and still cover a [targetWidth] x
         * [targetHeight] view, for BitmapFactory's inSampleSize: no larger picture than the pad shows is kept.
         */
        fun sampleSize(
            width: Int,
            height: Int,
            targetWidth: Int,
            targetHeight: Int,
        ): Int {
            if (targetWidth <= 0 || targetHeight <= 0) return 1
            var size = 1
            while (width / (size * 2) >= targetWidth && height / (size * 2) >= targetHeight) size *= 2
            return size
        }
    }
}
