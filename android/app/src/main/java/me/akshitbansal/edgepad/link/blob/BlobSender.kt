package me.akshitbansal.edgepad.link.blob

import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.protocol.BlobKind
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import java.security.MessageDigest

/**
 * Sends blobs to the laptop as BLOB_BEGIN, BLOB_CHUNKs and BLOB_END, one at a time, because the far end holds one
 * transfer and a second BEGIN would abort the first. One per link. It blocks its caller for the whole transfer, so it
 * is never called on the main thread or the link's reading thread.
 *
 * Paced as the laptop paces a capture: each chunk is its own [write], so input gets between any two, and a tick's
 * budget drops to [BUSY_CHUNKS_PER_TICK] while the phone is sending input. Unlike a laptop's send, this [write] only
 * queues and a full queue ends the link, so the pace alone is not enough: a Bluetooth link slower than the budget would
 * fill the queue during an image. [backlog] is the frames still queued, and no more chunks go while it is [MAX_BACKLOG]
 * or over.
 *
 * @param write Takes one frame; a throw ends the transfer and reaches the caller.
 * @param transport What carries the link, which sets the budget.
 * @param lastInputMs When this link last sent input, on [clock].
 * @param ended True once the link is gone.
 * @param clock Milliseconds, for tests.
 * @param pause Waits that long, and answers false when the link ended. For tests.
 * @param backlog The frames [write] has queued and not written yet.
 * @param lock Held for a whole blob. Senders on one link share the link's, so the chunks of two blobs never mix.
 */
class BlobSender(
    private val write: (Frame) -> Unit,
    private val transport: Transport,
    private val lastInputMs: () -> Long,
    ended: () -> Boolean,
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MS },
    private val pause: (Int) -> Boolean = { ms -> pauseUnless(ended, ms) },
    private val backlog: () -> Int = { 0 },
    private val lock: Any = Any(),
) {
    /**
     * Sends one blob. False when the link ended or [abandoned] said so part way: no BLOB_END goes, and the next
     * BLOB_BEGIN clears what the far end was holding.
     */
    fun send(
        kind: BlobKind,
        label: String,
        data: ByteArray,
        abandoned: () -> Boolean = { false },
    ): Boolean {
        synchronized(lock) {
            write(Frame.BlobBegin(kind.id, data.size.toLong(), label))
            var seq = 0
            var sent = 0
            for (at in data.indices step FrameCodec.MAX_CHUNK_BYTES) {
                if (abandoned()) return false
                val next = at + FrameCodec.MAX_CHUNK_BYTES
                write(Frame.BlobChunk(seq, data.copyOfRange(at, minOf(next, data.size))))
                seq = (seq + 1) and SEQ_MASK
                if (++sent >= budget() && next < data.size) {
                    sent = 0
                    if (!tick(abandoned)) return false
                }
            }
            write(Frame.BlobEnd(sha256(data)))
            return true
        }
    }

    // One tick, and more while the writer is behind. An abandoned transfer stops waiting and its next chunk stops it.
    private fun tick(abandoned: () -> Boolean): Boolean = tick(pause, backlog, abandoned)

    private fun budget(): Int = budget(transport, clock() - lastInputMs())

    companion object {
        const val TICK_MS = 20
        const val BLUETOOTH_CHUNKS_PER_TICK = 16
        const val NETWORK_CHUNKS_PER_TICK = 128

        // ponytail: about 12 MB/s (1024 chunks of about 250 bytes every 20 ms) is the ceiling without a larger chunk
        // frame, which would be a new frame type and a protocol bump. DT3 on real devices checks it reaches half the
        // link's rate.
        const val BULK_CHUNKS_PER_TICK = 1024
        const val BUSY_CHUNKS_PER_TICK = 2
        const val INPUT_QUIET_MS = 250L

        /** One Bluetooth tick's worth: a key press queued behind this goes out soon after a working link catches up. */
        const val MAX_BACKLOG = BLUETOOTH_CHUNKS_PER_TICK

        /**
         * How many chunks one tick may send: few while the phone is sending input, on every link and socket, so input
         * never competes with more than it did; then by what carries the link. Only the transfer socket of a network
         * link ([bulk]) gets [BULK_CHUNKS_PER_TICK]; Bluetooth and the control link keep theirs.
         */
        fun budget(
            transport: Transport,
            sinceInputMs: Long,
            bulk: Boolean = false,
        ): Int =
            when {
                sinceInputMs < INPUT_QUIET_MS -> BUSY_CHUNKS_PER_TICK
                transport == Transport.BLUETOOTH -> BLUETOOTH_CHUNKS_PER_TICK
                bulk -> BULK_CHUNKS_PER_TICK
                else -> NETWORK_CHUNKS_PER_TICK
            }

        /**
         * Waits one tick, and on while [backlog] holds a full tick's worth of frames and [abandoned] is false. False
         * when [pause] says the link ended, which ends the send.
         */
        fun tick(
            pause: (Int) -> Boolean,
            backlog: () -> Int,
            abandoned: () -> Boolean,
        ): Boolean {
            do {
                if (!pause(TICK_MS)) return false
            } while (backlog() >= MAX_BACKLOG && !abandoned())
            return true
        }

        private const val NANOS_PER_MS = 1_000_000L
        private const val SEQ_MASK = 0xFF
    }
}

/** The SHA-256 a BLOB_END carries. */
internal fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

private fun pauseUnless(
    ended: () -> Boolean,
    ms: Int,
): Boolean {
    if (ended()) return false
    return try {
        Thread.sleep(ms.toLong())
        !ended()
    } catch (e: InterruptedException) {
        false
    }
}
