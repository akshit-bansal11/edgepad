package me.akshitbansal.edgepad.link.xfer

/**
 * The wire status of an XFER_STATUS frame. [TIMED_OUT] and [SESSION_ENDED] are local answers, never sent; they sit at
 * 0xF0 and 0xF1, far above the wire range, so a new wire status can never collide with them.
 */
enum class XferCode(
    val value: Int,
) {
    READY(0),
    PROGRESS(1),
    SAVED(2),
    BAD_HASH(3),
    REJECTED(4),
    WRITE_FAILED(5),
    CANCELLED(6),
    BUSY(7),

    /** Either side: this end holds the transfer; the offset is the bytes it has sent or holds. */
    PAUSED(8),

    /** Either side: this end lets go of its hold. The receiver follows it with READY at the bytes it holds. */
    RESUME(9),
    TIMED_OUT(0xF0),
    SESSION_ENDED(0xF1),

    /** Local only: a person stopped it. */
    STOPPED(0xF2),
    ;

    companion object {
        /** The code a status number names on the wire, or null for one this build does not know (or a local one). */
        fun of(value: Int): XferCode? = entries.firstOrNull { it.value == value && it.value <= RESUME.value }
    }
}

/** The transfer id a TEXT XFER_STOP names: 1..255 in ASCII digits and nothing else, or null. */
internal fun stopId(value: String): Int? =
    value.takeIf { text -> text.all { it in '0'..'9' } }?.toIntOrNull()?.takeIf { it in 1..MAX_STOP_ID }

private const val MAX_STOP_ID = 255

/** The numbers both ends of a transfer hold to. D-XFER in the 5.0.0 plan; the same as the laptop's TransferLimits. */
object XferLimits {
    const val MAX_BYTES = 2L * 1024 * 1024 * 1024
    const val FREE_SPACE_MARGIN = 64L * 1024 * 1024

    /**
     * The most one file may be: [MAX_BYTES], unless `bigfiles` is in force on a network link, when only the receiver's
     * free space caps it, which it checks on BEGIN. Bluetooth keeps [MAX_BYTES].
     */
    fun capFor(
        bigFiles: Boolean,
        bluetooth: Boolean,
    ): Long = if (bigFiles && !bluetooth) Long.MAX_VALUE - FREE_SPACE_MARGIN else MAX_BYTES

    const val PROGRESS_EVERY_BYTES = 256L * 1024
    const val PARTIAL_KEPT_MS = 7L * 24 * 60 * 60 * 1000
    const val ANSWER_TIMEOUT_MS = 30_000L
    const val IDLE_MS = 30_000L

    /**
     * How much longer than [ANSWER_TIMEOUT_MS] the answer to END may take for a file of [size] bytes: the receiver
     * says nothing while it saves it. Slow storage, 10 MB/s, and never more than 30 minutes.
     */
    fun saveAllowanceMs(size: Long): Long = minOf(size / 10_000, 30L * 60 * 1000)

    /** How often a sender still hashing after its last chunk shows the receiver it is there, well inside [IDLE_MS]. */
    const val KEEP_ALIVE_MS = 10_000L

    /** A transfer held this long by either side ends as CANCELLED, the part kept. No other timeout runs while held. */
    const val PAUSE_CAP_MS = 10L * 60 * 1000
    const val MAX_NAME_BYTES = 120
    const val MAX_EXTENSION_BYTES = 20
    const val PARTIAL_EXTENSION = ".part"

    /** The size of each of the two buffers a transfer holds. */
    const val BUFFER_BYTES = 64 * 1024
}
