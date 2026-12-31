package me.akshitbansal.edgepad.video

/**
 * Which frames are still unacknowledged. The source stops after three, and a decoder may hold pictures back or skip
 * them, so a picture coming out answers for every frame before it, and a decoder that gives nothing is answered for
 * after [timeoutMs]. A decoder that then turns out to have been holding a window's worth of pictures is answered on
 * arrival from then on, still watched by the same timer. No frame is acknowledged twice. Not thread-safe: the video
 * thread alone uses it.
 */
class AckLedger(
    private val ack: (Int) -> Unit,
    private val timeoutMs: Long = TIMEOUT_MS,
) {
    enum class Stall {
        NONE,
        ASK_KEYFRAME,
        GIVE_UP,
    }

    private val waiting = ArrayDeque<Int>()
    private var since: Long? = null
    private var stalls = 0
    private var tooBig = 0
    private var timedOutFull = false
    private var onArrival = false

    /** When [tick] is next due, or null while nothing has gone in without something coming out. */
    val deadline: Long? get() = since?.let { it + timeoutMs }

    fun arrived(
        seq: Int,
        now: Long,
    ) {
        if (onArrival) ack(seq) else waiting.addLast(seq)
        if (since == null) since = now
    }

    /** A frame that will not be decoded. */
    fun dropped(seq: Int) {
        if (waiting.remove(seq)) ack(seq)
    }

    /** The picture of [seq] came out; one already answered for says only that the decoder is alive. */
    fun output(
        seq: Int,
        now: Long,
    ) {
        val through = waiting.indexOf(seq)
        repeat(through + 1) { ack(waiting.removeFirst()) }
        // Late, after a full window went unanswered: the decoder holds that many, and waiting for it stalls the source.
        if (through < 0 && timedOutFull) {
            onArrival = true
            flush()
        }
        stalls = 0
        tooBig = 0
        since = if (waiting.isEmpty()) null else now
    }

    fun tick(now: Long): Stall {
        val due = deadline ?: return Stall.NONE
        if (now < due) return Stall.NONE
        if (waiting.size >= WINDOW) timedOutFull = true
        flush()
        stalls++
        return if (stalls > MAX_STALLS) Stall.GIVE_UP else Stall.ASK_KEYFRAME
    }

    /** A keyframe did not fit the decoder's input; true once asking for another has stopped being worth it. */
    fun keyframeTooBig(): Boolean = ++tooBig >= MAX_TOO_BIG

    /** The codec is going: everything waiting is answered for. */
    fun flush() {
        while (waiting.isNotEmpty()) ack(waiting.removeFirst())
        since = null
    }

    /** As [flush], and the next codec starts waiting for its pictures again. */
    fun reset() {
        flush()
        timedOutFull = false
        onArrival = false
    }

    private companion object {
        const val TIMEOUT_MS = 500L
        const val MAX_STALLS = 4
        const val MAX_TOO_BIG = 3

        /** The frames the source sends before it waits. */
        const val WINDOW = 3
    }
}
