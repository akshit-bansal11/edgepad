package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.blob.BlobSender
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import me.akshitbansal.edgepad.protocol.TextKind
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * Sends one file to the laptop as XFER_BEGIN, XFER_CHUNKs and XFER_END, and blocks its caller until the laptop has
 * answered, so it is never called on the main thread or the link's reading thread. The statuses that answer come in
 * through [take] on the reading thread. One per link: a second call waits for the first.
 *
 * It starts where the laptop says (READY's offset), hashing the bytes before that without sending them. A PROGRESS
 * that reports a gap sends it back to that offset: the file is reopened, rehashed up to there and sent on from it.
 * On the transfer socket ([writeBulk] with [onBulkSocket]) chunks go [BATCH_CHUNKS] to a write, encoded into one
 * buffer, and a blocking write is the pace: nothing sleeps. While the phone is sending input it is [BUSY_BATCH_CHUNKS]
 * a tick. Anywhere else pacing is [BlobSender.budget]'s: each chunk is its own [write], a tick's budget by transport,
 * the smaller busy budget while the phone is sending input, and no more chunks while [backlog] is full.
 *
 * With `bigfiles` in force ([bigFiles]) END carries the [BlockDigest], taken on a thread of its own from its own read
 * of the file while the chunks go, so a resume sends from READY's offset at once and nothing is hashed on this thread.
 *
 * @param write Takes one frame; a throw ends the transfer and reaches the caller.
 * @param ended True once the link is gone.
 * @param pause Waits that long, and answers false when the link ended. For tests.
 * @param flush Pushes out chunks the writer has gathered; called before every wait, so none sits unsent.
 * @param onBulkSocket True while the frames go on the transfer socket of a network link.
 * @param writeBulk Writes that many bytes of whole frames to the transfer socket, blocking while it is full; on a
 * socket that broke it takes nothing and [onBulkSocket] turns false.
 * @param bigFiles True while `bigfiles` is in force with the laptop: both ends named it.
 * @param onDirect True while the transfer socket, broken or not, is the direct link's.
 * @param leaveDirect Moves off the direct link, to the router's transfer socket when one opens; `slow` when it is up
 * and under [DIRECT_FLOOR_BYTES_PER_MS], else it broke. True once it has, and [onDirect] is then false; false when a
 * slow link is kept because the laptop is sending on it. On the sending thread.
 * @param directReady True once a file going another way may move to the direct link.
 * @param moveDirect Puts the transfer socket on the direct link, when it can. Called only after the laptop has said
 * it holds every byte sent, on the sending thread.
 */
class XferSender(
    private val write: (Frame) -> Unit,
    private val transport: Transport,
    private val lastInputMs: () -> Long,
    private val ended: () -> Boolean,
    private val answerTimeoutMs: Long = XferLimits.ANSWER_TIMEOUT_MS,
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MS },
    private val pause: (Int) -> Boolean = { ms -> !ended() && sleep(ms) },
    private val backlog: () -> Int = { 0 },
    private val pausedChanged: (Boolean) -> Unit = {},
    private val flush: () -> Unit = {},
    private val onBulkSocket: () -> Boolean = { false },
    private val bigFiles: () -> Boolean = { false },
    private val blockBytes: Int = BlockDigest.BLOCK_BYTES,
    private val keepAliveMs: Long = XferLimits.KEEP_ALIVE_MS,
    private val writeBulk: ((ByteArray, Int) -> Unit)? = null,
    private val onDirect: () -> Boolean = { false },
    private val leaveDirect: (slow: Boolean) -> Boolean = { true },
    private val directReady: () -> Boolean = { false },
    private val moveDirect: () -> Unit = {},
    private val tellsStop: () -> Boolean = { false },
) {
    // The laptop said a person stopped the file going out. Under the guard, cleared by the next file.
    private var stoppedByLaptop = false

    // The unpaced batches sent on the direct link: their bytes and the time they took. The sending thread's own.
    private var directBytes = 0L
    private var directMs = 0L

    private val lane = Any()
    private val guard = ReentrantLock()
    private val changed = guard.newCondition()

    private var sending = false
    private var activeId = 0

    /**
     * After a [send]: every byte had gone when the link was lost, and the laptop remembers a file it saved (it takes
     * XFER_STOP, as new as that memory). Only its answer was missing: sending the file again asks for it.
     */
    @Volatile var unanswered = false
        private set

    // Every byte of the file running has been handed to the link.
    @Volatile private var allSent = false

    // A write that fails is the link gone, never a file that cannot be read.
    private class LinkCut(
        cause: IOException,
    ) : RuntimeException(cause)

    private inline fun cut(block: () -> Unit) {
        try {
            block()
        } catch (e: IOException) {
            throw LinkCut(e)
        }
    }

    private fun emit(frame: Frame) = cut { write(frame) }

    /** The id of the file going out now, or -1 when none is: the receiving end must not answer to it. */
    val sendingId: Int get() = guard.withLock { if (sending) activeId else -1 }
    private var readyAt = -1L
    private var final: XferCode? = null
    private var rewindTo = -1L
    private var lastProgress = -1L
    private var rewoundAt = -1L

    // The offset the laptop named last (READY's before any PROGRESS), for [behind].
    private var reported = 0L

    // The offset of the latest PROGRESS, for [drained]; and whether this file gave up waiting for one.
    private var confirmed = -1L
    private var staying = false
    private var ending = false

    // Pause, all under [guard]: this end's own hold, whether the laptop has been told of it, a RESUME still owed to it,
    // the laptop's hold, when either began (-1 when none), and a pause asked for between files (the next send is held).
    private var paused = false
    private var pausedSent = false
    private var resumeOwed = false
    private var peerPaused = false
    private var heldSince = -1L
    private var pausePending = false

    // The last state given to [pausedChanged]; read and delivered under [notify], so the owner sees changes in order.
    private val notify = Any()
    private var lastHeld = false

    @Volatile private var sentTo = 0L

    /**
     * Holds the file after the chunk in flight: the laptop is told with PAUSED and nothing more is sent, and the answer
     * timeout stops, until [resume]. Asked while no file is being sent it holds the next one. False when no file is
     * being sent, it is already held, or END has gone (the answer is then only waited for). Any thread; the frame
     * itself is written by the sending thread.
     */
    fun pause(): Boolean {
        val done =
            guard.withLock {
                if (!sending) {
                    pausePending = true
                    false
                } else if (ending || paused) {
                    false
                } else {
                    paused = true
                    touch()
                    changed.signalAll()
                    true
                }
            }
        notifyOwner()
        return done
    }

    /** Lets go of this end's hold: the laptop is told with RESUME and its READY names where to go on. */
    fun resume(): Boolean {
        val done =
            guard.withLock {
                if (!sending) {
                    pausePending = false
                    false
                } else if (!paused) {
                    false
                } else {
                    paused = false
                    resumeOwed = pausedSent
                    touch()
                    changed.signalAll()
                    true
                }
            }
        notifyOwner()
        return done
    }

    /**
     * Sends [name] (opened through [open], [size] bytes) as transfer [id] (1 to 255). [XferCode.SAVED] when the laptop
     * has the file whole and checked; any other code is how it ended: the laptop's own answer, [XferCode.CANCELLED]
     * when [cancelled] turned true, [XferCode.TIMED_OUT] or [XferCode.SESSION_ENDED]; the laptop is told of the first
     * two, so it is not left holding the file. A file that cannot be read throws;
     * a write that fails is [XferCode.SESSION_ENDED]. [progress] takes the bytes sent so
     * far after each chunk.
     */
    fun send(
        open: () -> InputStream,
        name: String,
        size: Long,
        id: Int,
        cancelled: () -> Boolean = { false },
        progress: (Long) -> Unit = {},
    ): XferCode =
        synchronized(lane) {
            // A "/" is a file of a folder, `Top/sub/file`: each segment made safe, as the receiver does.
            val clean = if ('/' in name) WirePath.clean(name) else SafeName.clean(name)
            val blocks = bigFiles()
            if (clean == null || size > XferLimits.capFor(blocks, transport == Transport.BLUETOOTH)) {
                return XferCode.REJECTED
            }
            guard.withLock {
                activeId = id
                sending = true
                readyAt = -1
                final = null
                rewindTo = -1
                lastProgress = -1
                rewoundAt = -1
                ending = false
                staying = false
                sentTo = 0
                allSent = false
                unanswered = false
                stoppedByLaptop = false
                resetPause()
                if (pausePending) {
                    pausePending = false
                    paused = true
                    touch()
                }
            }
            notifyOwner()
            var digest: BackgroundDigest? = null
            try {
                // ponytail: the background read hashes the whole file, a second read of every byte, not only the blocks
                // before a resume offset; a disk outruns the link many times over. Hash only the head blocks if DT3
                // shows the disk is the bottleneck.
                if (blocks) digest = BackgroundDigest(open, blockBytes, size)
                val code =
                    try {
                        Reader(open, hashing = !blocks).use { run(it, digest, clean, size, id, cancelled, progress) }
                    } catch (e: LinkCut) {
                        XferCode.SESSION_ENDED
                    }
                unanswered = code == XferCode.SESSION_ENDED && allSent && tellsStop()
                val stopped = guard.withLock { stoppedByLaptop }
                if (code == XferCode.CANCELLED && stopped) XferCode.STOPPED else code
            } finally {
                digest?.stop()
                guard.withLock {
                    sending = false
                    resetPause()
                }
                notifyOwner()
            }
        }

    // Under the guard: when a hold began, or -1 when none holds.
    private fun touch() {
        heldSince = if (paused || peerPaused) (if (heldSince >= 0) heldSince else clock()) else -1
    }

    // Under the guard.
    private fun resetPause() {
        paused = false
        pausedSent = false
        resumeOwed = false
        peerPaused = false
        heldSince = -1
    }

    // Outside the guard: tells the owner when the transfer starts or stops being held (a pause waiting for the next
    // file counts). State is read and delivered under one lock, so the owner sees the changes in the order they happened.
    private fun notifyOwner() {
        synchronized(notify) {
            val held = guard.withLock { paused || peerPaused || pausePending }
            if (held == lastHeld) return
            lastHeld = held
            pausedChanged(held)
        }
    }

    /** Drops a pause that waits for a next file that is not coming: the batch is over. */
    fun clearPending() {
        guard.withLock { pausePending = false }
        notifyOwner()
    }

    /** TEXT XFER_STOP from the laptop. False when [id] is not the file being sent. */
    fun takeStop(id: Int): Boolean =
        guard.withLock {
            if (!sending || id != activeId) return false
            stoppedByLaptop = true
            true
        }

    /**
     * The laptop's answer to the file being sent. A PROGRESS below what was sent is a gap when it repeats (every chunk
     * after a lost one is answered with the same offset) or when it answers the END; one that only trails the chunks
     * still in flight is not. False when it is not about that file, or not a known status.
     */
    fun take(status: Frame.XferStatus): Boolean {
        val code = XferCode.of(status.status)
        if (code == XferCode.PAUSED || code == XferCode.RESUME) return takePause(code == XferCode.PAUSED, status.id)
        return guard.withLock {
            if (!sending || status.id != activeId || code == null) return false
            when (code) {
                XferCode.READY -> {
                    readyAt = status.offset.toLong()
                    reported = readyAt
                }

                XferCode.PROGRESS -> {
                    val offset = status.offset.toLong()
                    confirmed = offset
                    // Answers to chunks sent before a rewind are still in flight: they must not rewind it again.
                    if (offset <= rewoundAt) return true
                    rewoundAt = -1
                    val gap = offset == lastProgress || (ending && !behind(offset))
                    reported = offset
                    if (offset < sentTo && gap) {
                        rewindTo = offset
                        rewoundAt = offset
                        lastProgress = -1
                    } else {
                        lastProgress = offset
                    }
                }

                else -> {
                    final = code
                }
            }
            changed.signalAll()
            true
        }
    }

    /**
     * Whether a short PROGRESS after END only trails bytes still queued on the transfer socket. The laptop's periodic
     * reports are each [XferLimits.PROGRESS_EVERY_BYTES] or more past the one before; its answer to a short END is
     * nearer. Off that socket every short answer to END is a gap, as it always was.
     */
    private fun behind(offset: Long): Boolean = onBulkSocket() && offset - reported >= XferLimits.PROGRESS_EVERY_BYTES

    // The laptop's PAUSED or RESUME for the file being sent.
    private fun takePause(
        holding: Boolean,
        id: Int,
    ): Boolean {
        val mine =
            guard.withLock {
                if (!sending || id != activeId) {
                    false
                } else {
                    peerPaused = holding
                    touch()
                    changed.signalAll()
                    true
                }
            }
        if (mine) notifyOwner()
        return mine
    }

    // With [digest] (the block scheme) END carries its result and [reader] hashes nothing.
    private fun run(
        reader: Reader,
        digest: BackgroundDigest?,
        name: String,
        size: Long,
        id: Int,
        cancelled: () -> Boolean,
        progress: (Long) -> Unit,
    ): XferCode {
        emit(Frame.XferBegin(id, size.toULong(), name))
        await({ readyAt >= 0 }, id, 0, cancelled)?.let { return it }
        val offset = readyAt
        if (offset > size) {
            emit(Frame.XferStatus(id, XferCode.CANCELLED.value, 0uL))
            return XferCode.REJECTED
        }
        if (!reader.seek(offset)) return XferCode.WRITE_FAILED
        val buffer = ByteArray(FrameCodec.MAX_XFER_CHUNK_BYTES)
        // Only a send on the transfer socket needs these: one read and one write of a batch, reused for the whole file.
        val block by lazy { ByteArray(BATCH_CHUNKS * FrameCodec.MAX_XFER_CHUNK_BYTES) }
        val batch by lazy { ByteArray(BATCH_CHUNKS * FrameCodec.MAX_FRAME_LENGTH) }
        var sent = 0
        var at = offset
        while (true) {
            while (at < size) {
                // A hold is honoured here, between chunks and never inside one.
                (hold(id, at, cancelled) ?: await({ true }, id, at, cancelled))?.let { return it }
                val back = takeRewind()
                if (back >= 0) {
                    if (!reader.seek(back)) return XferCode.WRITE_FAILED
                    at = back
                    continue
                }
                offDirectIfNeeded()
                // What ends or holds a file may have come while this waited, so round again.
                if (size - at >= MOVE_MIN_BYTES && !staying && directReady()) {
                    if (drained(id, at, cancelled)) moveDirect()
                    continue
                }
                val fast = writeBulk?.takeIf { onBulkSocket() }
                if (fast != null) {
                    val started = clock()
                    val busy = clock() - lastInputMs() < BlobSender.INPUT_QUIET_MS
                    val chunks = if (busy) BUSY_BATCH_CHUNKS else BATCH_CHUNKS
                    val want = minOf(chunks.toLong() * buffer.size, size - at).toInt()
                    if (!reader.fill(block, want)) {
                        emit(Frame.XferStatus(id, XferCode.CANCELLED.value, at.toULong()))
                        return XferCode.WRITE_FAILED
                    }
                    var out = 0
                    var from = 0
                    while (from < want) {
                        val count = minOf(buffer.size, want - from)
                        out = FrameCodec.putXferChunk(batch, out, id, at + from, block, from, count)
                        from += count
                    }
                    at += want
                    sentTo = at
                    // A socket that broke takes nothing: the next batch goes the other way and the laptop names the gap.
                    cut { fast(batch, out) }
                    // A batch paced for input says nothing about the link.
                    if (!busy && onDirect()) {
                        directBytes += want
                        directMs += clock() - started
                    }
                    progress(at)
                    if (busy && at < size && !pause(BlobSender.TICK_MS)) return XferCode.SESSION_ENDED
                    continue
                }
                val count = reader.read(buffer, minOf(buffer.size.toLong(), size - at).toInt())
                if (count <= 0) {
                    emit(Frame.XferStatus(id, XferCode.CANCELLED.value, at.toULong()))
                    return XferCode.WRITE_FAILED
                }
                emit(Frame.XferChunk(id, at.toULong(), buffer.copyOf(count)))
                at += count
                sentTo = at
                progress(at)
                if (++sent >= budget() && at < size) {
                    sent = 0
                    if (!tick(cancelled)) return XferCode.SESSION_ENDED
                }
            }
            allSent = true
            // A gap reported on the last chunk is resent now, not after an END the laptop would only answer with it.
            val pending = takeRewind()
            if (pending >= 0) {
                if (!reader.seek(pending)) return XferCode.WRITE_FAILED
                at = pending
                continue
            }
            // A resume near the end of a big file waits long for the background digest. Meanwhile a chunk at an offset
            // no part can hold goes every [keepAliveMs]: the laptop answers it with PROGRESS and counts it as a chunk,
            // so it never drops the file as idle. A cancel or a lost link ends the wait the way it ends any other.
            // Each is pushed out: the writer gathers chunks, and nothing else follows to carry these along.
            if (digest != null) cut(flush)
            while (digest != null && !digest.done(keepAliveMs)) {
                if (cancelled() || ended()) return await({ true }, id, size, cancelled) ?: XferCode.CANCELLED
                emit(Frame.XferChunk(id, ULong.MAX_VALUE, byteArrayOf(0)))
                cut(flush)
            }
            val sum = if (digest == null) reader.digest() else digest.await()
            if (sum == null) {
                // The background read failed: the file cannot be vouched for.
                emit(Frame.XferStatus(id, XferCode.CANCELLED.value, size.toULong()))
                return XferCode.WRITE_FAILED
            }
            offDirectIfNeeded()
            guard.withLock { ending = true }
            var overBulk = onBulkSocket()
            emit(Frame.XferEnd(id, sum))
            // Only the laptop's final answer, a gap it reports, or the timeout ends this wait. A transfer socket, the
            // router's or the direct link's, that breaks under it may have taken the END, the last chunks or the answer
            // along: ask on what is left where the file stands, and say END again. Once for each socket that broke.
            while (true) {
                val lost = { rewindTo >= 0 || (overBulk && !onBulkSocket()) }
                await(lost, id, size, cancelled, XferLimits.saveAllowanceMs(size))?.let { return it }
                if (guard.withLock { rewindTo >= 0 }) break
                offDirectIfNeeded()
                overBulk = onBulkSocket()
                emit(Frame.XferChunk(id, ULong.MAX_VALUE, byteArrayOf(0)))
                emit(Frame.XferEnd(id, sum))
                cut(flush)
            }
            at = takeRewind()
            guard.withLock { ending = false }
            if (!reader.seek(at)) return XferCode.WRITE_FAILED
        }
    }

    // At a safe point, between batches: off a direct link that broke, or that 5 s of sending showed slow.
    private fun offDirectIfNeeded() {
        if (!onDirect()) return
        val slow = directMs >= DIRECT_PROOF_MS && directBytes < directMs * DIRECT_FLOOR_BYTES_PER_MS
        if (!slow && onBulkSocket()) return
        val left = leaveDirect(slow)
        directBytes = 0
        directMs = 0
        if (!left) return
        // What the old socket held is gone: a short answer to END is a gap now, not bytes still queued.
        guard.withLock { reported = sentTo }
    }

    // True once the laptop holds every byte below [at]: a new transfer socket makes it drop the old one with whatever
    // it has not read. It is asked with the chunk no part can hold, behind the others on the same stream. A laptop
    // that does not answer in [DRAIN_MS] leaves this file where it is.
    private fun drained(
        id: Int,
        at: Long,
        cancelled: () -> Boolean,
    ): Boolean {
        guard.withLock { confirmed = -1 }
        emit(Frame.XferChunk(id, ULong.MAX_VALUE, byteArrayOf(0)))
        cut(flush)
        val deadline = clock() + DRAIN_MS
        guard.withLock {
            while (confirmed < at) {
                if (final != null || rewindTo >= 0 || paused || peerPaused || cancelled() || ended()) return false
                if (clock() >= deadline) {
                    staying = true
                    return false
                }
                changed.await(SLICE_MS, TimeUnit.MILLISECONDS)
            }
            return true
        }
    }

    private fun takeRewind(): Long =
        guard.withLock {
            val back = rewindTo
            if (back >= 0) {
                rewindTo = -1
                sentTo = back
            }
            back
        }

    /**
     * Null when no end holds the file, or when it was held and has been let go and the laptop's READY has named where
     * to go on (a READY below [at] is a rewind, taken like a lost chunk); otherwise how it ended. While held the answer
     * timeout does not run. A hold older than [XferLimits.PAUSE_CAP_MS] ends as [XferCode.CANCELLED] without telling
     * the laptop, which has the same cap and so keeps its part; a user's cancel tells it, as everywhere else.
     */
    private fun hold(
        id: Int,
        at: Long,
        cancelled: () -> Boolean,
    ): XferCode? {
        guard.withLock {
            if (!paused && !peerPaused && !resumeOwed) return null
            readyAt = -1
        }
        cut(flush)
        var cancel = false
        var release = false
        while (!cancel && !release) {
            var tell: Frame.XferStatus? = null
            guard.withLock {
                final?.let { return it }
                if (ended()) return XferCode.SESSION_ENDED
                if (cancelled()) {
                    cancel = true
                } else if (paused && !pausedSent) {
                    pausedSent = true
                    tell = Frame.XferStatus(id, XferCode.PAUSED.value, at.toULong())
                } else if (!paused && resumeOwed) {
                    resumeOwed = false
                    pausedSent = false
                    readyAt = -1
                    tell = Frame.XferStatus(id, XferCode.RESUME.value, at.toULong())
                } else if (!paused && !peerPaused) {
                    release = true
                } else if (heldSince >= 0 && clock() - heldSince >= XferLimits.PAUSE_CAP_MS) {
                    return XferCode.CANCELLED
                } else {
                    changed.await(HOLD_SLICE_MS, TimeUnit.MILLISECONDS)
                }
            }
            // Outside the lock: a queued write must not keep the reading thread from delivering statuses.
            tell?.let { emit(it) }
        }
        // Cancelled: a cancel goes the way a cancel always does, and tells the laptop.
        if (cancel) return await({ true }, id, at, cancelled)
        await({ readyAt >= 0 }, id, at, cancelled)?.let { return it }
        guard.withLock {
            if (readyAt in 0 until at) {
                rewindTo = readyAt
                rewoundAt = readyAt
                lastProgress = -1
            }
        }
        return null
    }

    // One tick, and more while the writer is behind. A cancelled transfer stops waiting and its next wait ends it.
    private fun tick(cancelled: () -> Boolean): Boolean {
        cut(flush)
        return BlobSender.tick(pause, backlog, cancelled)
    }

    /**
     * Null when [ready] holds and nothing has ended the transfer; otherwise how it ended. With a condition that never
     * holds this waits for the laptop's final answer, or the timeout. A timeout, like a cancel, tells the laptop.
     */
    private fun await(
        ready: () -> Boolean,
        id: Int,
        at: Long,
        cancelled: () -> Boolean,
        extraMs: Long = 0,
    ): XferCode? {
        val wait = answerTimeoutMs + extraMs
        var deadline = clock() + wait
        val late =
            guard.withLock {
                var timedOut = false
                while (!timedOut && !cancelled()) {
                    final?.let { return it }
                    if (ended()) return XferCode.SESSION_ENDED
                    if (ready()) return null
                    // Held by either end: the wait starts over, until the hold has run out its cap. Past it the send
                    // ends CANCELLED without telling the laptop, whose CANCELLED would delete the part.
                    if (heldSince >= 0) {
                        if (clock() - heldSince >= XferLimits.PAUSE_CAP_MS) return XferCode.CANCELLED
                        deadline = clock() + wait
                    }
                    timedOut = clock() >= deadline
                    if (!timedOut) changed.await(SLICE_MS, TimeUnit.MILLISECONDS)
                }
                // A link lost is said as that, never as a cancel or a timeout.
                if (ended()) return XferCode.SESSION_ENDED
                timedOut
            }
        // Outside the lock: a queued write must not keep the reading thread from delivering statuses.
        // Only the owner's Stop says so, just ahead of the CANCELLED and on the same stream.
        if (!late && cancelled() && tellsStop()) emit(TextKind.XFER_STOP.frame(id.toString()))
        emit(Frame.XferStatus(id, XferCode.CANCELLED.value, at.toULong()))
        return if (late) XferCode.TIMED_OUT else XferCode.CANCELLED
    }

    private fun budget(): Int = BlobSender.budget(transport, clock() - lastInputMs())

    /**
     * The file as the sender reads it. Going back reopens it; with [hashing] (the plain scheme) it rehashes from the
     * start, and without it (the block scheme) it skips to the offset, hashing nothing.
     */
    private class Reader(
        private val open: () -> InputStream,
        private val hashing: Boolean,
    ) : Closeable {
        private var input = BufferedInputStream(open(), XferLimits.BUFFER_BYTES)
        private var sha = MessageDigest.getInstance("SHA-256")
        private var position = 0L

        fun read(
            buffer: ByteArray,
            count: Int,
        ): Int {
            val read = input.read(buffer, 0, count)
            if (read > 0) {
                if (hashing) sha.update(buffer, 0, read)
                position += read
            }
            return read
        }

        /** Reads exactly [count] bytes into the start of [buffer]. False when the file ends first. */
        fun fill(
            buffer: ByteArray,
            count: Int,
        ): Boolean {
            var got = 0
            while (got < count) {
                val n = input.read(buffer, got, count - got)
                if (n <= 0) return false
                got += n
            }
            if (hashing) sha.update(buffer, 0, got)
            position += got
            return true
        }

        /** Positions at [to], hashing what is passed over when [hashing]. False when the file ends first. */
        fun seek(to: Long): Boolean {
            if (to < position) {
                input.close()
                input = BufferedInputStream(open(), XferLimits.BUFFER_BYTES)
                sha = MessageDigest.getInstance("SHA-256")
                position = 0
            }
            val skip = ByteArray(XferLimits.BUFFER_BYTES)
            while (position < to) {
                val skipped = if (hashing) 0L else input.skip(to - position)
                if (skipped > 0) {
                    position += skipped
                } else if (read(skip, minOf(skip.size.toLong(), to - position).toInt()) <= 0) {
                    return false
                }
            }
            return true
        }

        fun digest(): ByteArray = sha.digest()

        override fun close() = input.close()
    }

    /**
     * The [BlockDigest] of the file, taken on a thread of its own, at background priority, from its own read of [open],
     * while the chunks go, of the first [size] bytes, the ones sent. It runs only while one file is being sent, and
     * [stop] ends it.
     */
    private class BackgroundDigest(
        open: () -> InputStream,
        blockBytes: Int,
        size: Long,
    ) {
        @Volatile private var stopped = false

        @Volatile private var result: ByteArray? = null

        private val worker =
            thread(name = "edgepad-xfer-digest", priority = Thread.MIN_PRIORITY) {
                result =
                    try {
                        open().use { BlockDigest.of(it, blockBytes, size) { stopped } }
                    } catch (e: IOException) {
                        null
                    } catch (e: RuntimeException) {
                        // A revoked grant or a dead provider throws across binder: the file cannot be read.
                        null
                    }
            }

        /** Whether the read is over, after waiting up to [ms] for it. */
        fun done(ms: Long): Boolean {
            try {
                worker.join(ms)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return true
            }
            return !worker.isAlive
        }

        /** The digest once the whole file is read; null when it could not be, or [stop] came first. */
        fun await(): ByteArray? {
            try {
                worker.join()
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }
            return result
        }

        fun stop() {
            stopped = true
            await()
        }
    }

    companion object {
        /**
         * The least a direct link must carry, 3 MB/s: under the 4 MB/s of the slowest router Wi-Fi measured, and a
         * healthy direct link does several times that. Judged once [DIRECT_PROOF_MS] of sending have gone by.
         */
        const val DIRECT_FLOOR_BYTES_PER_MS = 3_000L
        private const val DIRECT_PROOF_MS = 5_000L

        /** The least left of a file that is worth moving to a direct link part way. */
        const val MOVE_MIN_BYTES = 30L * 1024 * 1024
        private const val DRAIN_MS = 5_000L

        // Chunks to a write on the transfer socket: 63 KiB, four records, about 16 ms of a 4 MB/s link.
        private const val BATCH_CHUNKS = 254

        // A tick while the phone sends input: one record, about 0.8 MB/s. A fifth of the slowest Wi-Fi measured, so
        // pointer frames find the air free four fifths of the time and the file still moves.
        private const val BUSY_BATCH_CHUNKS = 63

        private const val SLICE_MS = 50L

        // A hold is woken by every change to it; the slice only bounds how late a cancel or a lost link is seen.
        private const val HOLD_SLICE_MS = 250L
        private const val NANOS_PER_MS = 1_000_000L

        private fun sleep(ms: Int): Boolean =
            try {
                Thread.sleep(ms.toLong())
                true
            } catch (e: InterruptedException) {
                false
            }
    }
}
