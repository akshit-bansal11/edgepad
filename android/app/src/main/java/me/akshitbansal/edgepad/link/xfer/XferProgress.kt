package me.akshitbansal.edgepad.link.xfer

import java.util.concurrent.CopyOnWriteArrayList

/** Why one file of a batch did not arrive. The last four are local: the laptop never sends them. */
enum class XferFailure {
    REFUSED,
    DAMAGED,
    WRITE_FAILED,
    BUSY,
    TIMED_OUT,
    LINK_LOST,
    UNREADABLE,
    TOO_BIG,
    CANCELLED,
    NOT_SENT,

    /** A person stopped it. */
    STOPPED,
}

/** How a transfer that ended with [code] failed, or null when it was saved. READY and PROGRESS are never final. */
fun failureOf(code: XferCode): XferFailure? =
    when (code) {
        XferCode.SAVED -> null
        XferCode.REJECTED -> XferFailure.REFUSED
        XferCode.BAD_HASH -> XferFailure.DAMAGED
        XferCode.WRITE_FAILED -> XferFailure.WRITE_FAILED
        XferCode.CANCELLED -> XferFailure.CANCELLED
        XferCode.BUSY -> XferFailure.BUSY
        XferCode.TIMED_OUT -> XferFailure.TIMED_OUT
        XferCode.SESSION_ENDED -> XferFailure.LINK_LOST
        XferCode.STOPPED -> XferFailure.STOPPED
        XferCode.READY, XferCode.PROGRESS, XferCode.PAUSED, XferCode.RESUME -> XferFailure.NOT_SENT
    }

/** Whether a batch goes on to its next file after one failed for [failure]: only a fault of that one file does. */
fun continuesAfter(failure: XferFailure): Boolean =
    when (failure) {
        XferFailure.REFUSED,
        XferFailure.DAMAGED,
        XferFailure.WRITE_FAILED,
        XferFailure.UNREADABLE,
        XferFailure.TOO_BIG,
        -> true

        XferFailure.BUSY,
        XferFailure.TIMED_OUT,
        XferFailure.LINK_LOST,
        XferFailure.CANCELLED,
        XferFailure.NOT_SENT,
        XferFailure.STOPPED,
        -> false
    }

/**
 * Whether a batch that ended with [failed] ended only because a person stopped it, on this phone ([here]) or on the
 * laptop: then it says nothing. Any other failure in it keeps the card.
 */
fun stoppedByPerson(
    failed: List<XferFailed>,
    here: Boolean,
): Boolean =
    failed.isNotEmpty() &&
        (here || failed.any { it.why == XferFailure.STOPPED }) &&
        failed.all {
            it.why == XferFailure.STOPPED ||
                it.why == XferFailure.NOT_SENT ||
                (here && it.why == XferFailure.CANCELLED)
        }

/** A file of a batch that did not arrive, and why. */
data class XferFailed(
    val name: String,
    val why: XferFailure,
)

/** Whether a batch has not started, is moving, or has ended, however it ended. */
enum class XferPhase { IDLE, RUNNING, FINISHED }

/**
 * Where a batch of transfers stands, as the card shows it. Immutable; one is made per publish. [index] counts from 1
 * and is 0 before the first file; [total] is 0 when unknown (a receiving batch: the laptop never says how many).
 */
data class XferSnapshot(
    val phase: XferPhase,
    val sending: Boolean,
    val index: Int,
    val total: Int,
    val name: String,
    val sent: Long,
    val size: Long,
    val bytesPerSecond: Long,
    val done: Int,
    val failed: List<XferFailed>,
    val cancelling: Boolean,
    /** Either end holds the current file (or a hold waits for the next one). */
    val paused: Boolean = false,
    /** This phone's own hold is among them: only then does a Resume here do anything. */
    val heldHere: Boolean = false,
    /** The bytes of every file of the batch (0 = not known), and of those already behind it. */
    val batchBytes: Long = 0,
    val batchDone: Long = 0,
    /** The folder every file of the batch comes from; empty for loose files or more than one folder. */
    val folder: String = "",
    /** The highest percent shown since the batch's total last changed, so the bar does not go back. */
    val floor: Int = 0,
    /** Where a receive saved, for "Open folder": its top folder, "" for the save folder itself, null before a save. */
    val savedTop: String? = null,
    /** A file has ended and the next has not started. */
    val between: Boolean = false,
) {
    /**
     * Whether the card says how it ended. A receive is still RUNNING for a few seconds after its last file, so that a
     * file following closely joins the batch; once everything announced is in, the card does not wait for that.
     */
    val settled: Boolean
        get() =
            phase == XferPhase.FINISHED ||
                (phase == XferPhase.RUNNING && !sending && between && total <= done + failed.size)

    /** Whether this is shown as one batch of several files, under one title and one bar. */
    val several: Boolean get() = total > 1 || folder.isNotEmpty()

    /** 0-100: of the batch when it is one, else of the current file; an empty single file is whole. */
    val percent: Int
        get() =
            when {
                several -> maxOf(floor, batchPercent(batchBytes, batchDone, sent, size, index, total))
                size <= 0 -> 100
                else -> batchPercent(0, 0, sent, size, 1, 1)
            }

    /** Bytes moved and to move, for the figures: the batch's when known, else the file's. */
    val figures: Pair<Long, Long>
        get() =
            if (several && batchBytes > 0) {
                minOf(batchDone + minOf(sent, size), batchBytes) to batchBytes
            } else {
                sent to size
            }

    companion object {
        val IDLE = XferSnapshot(XferPhase.IDLE, false, 0, 0, "", 0, 0, 0, 0, emptyList(), false)
    }
}

/**
 * One percent for a whole batch: bytes done over [batchBytes]; with that unknown, files done over [count]; with
 * neither, the current file alone. 0-100. The totals may be a peer's promise, so the answer is clamped.
 */
internal fun batchPercent(
    batchBytes: Long,
    batchDone: Long,
    sent: Long,
    size: Long,
    index: Int,
    count: Int,
): Int {
    val moved = sent.coerceIn(0, maxOf(size, 0))
    val file = if (size <= 0) 0.0 else moved.toDouble() / size
    val share =
        when {
            batchBytes > 0 -> (batchDone.toDouble() + moved) / batchBytes
            count > 1 -> (maxOf(index, 1) - 1 + file) / count
            else -> file
        }
    return (share * 100).toInt().coerceIn(0, 100)
}

/**
 * Bytes a second, from the last two samples at least [SAMPLE_MS] apart; a sample sooner than that is ignored, so a
 * burst of chunks does not swing the figure. Not thread-safe: [XferProgress] holds its lock around it.
 */
class SpeedMeter(
    private val clock: () -> Long,
) {
    private var lastAt = -1L
    private var lastBytes = 0L

    /** The last rate measured, 0 before two samples. */
    var bytesPerSecond = 0L
        private set

    /** Takes [totalBytes] moved so far in the current file, at [now]. */
    fun add(
        totalBytes: Long,
        now: Long = clock(),
    ) {
        if (lastAt < 0) {
            lastAt = now
            lastBytes = totalBytes
            return
        }
        val elapsed = now - lastAt
        if (elapsed < SAMPLE_MS) return
        bytesPerSecond = (totalBytes - lastBytes).coerceAtLeast(0) * 1000 / elapsed
        lastAt = now
        lastBytes = totalBytes
    }

    fun reset() {
        lastAt = -1L
        lastBytes = 0L
        bytesPerSecond = 0L
    }
}

/**
 * The progress of the one batch of transfers running, for the card. Any thread may feed it; every listener is called on
 * the thread [post] runs work on (the main one), at most every [SAMPLE_MS] while bytes move and at once when the state
 * changes. No timer or thread of its own, and no post at all while no listener is added. Pure: no Android type, so a
 * JVM test runs it.
 */
class XferProgress(
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val post: (() -> Unit) -> Unit,
    private val later: (Long, () -> Unit) -> Unit = { _, _ -> },
) {
    private val lock = Any()
    private val speed = SpeedMeter(clock)
    private var state = XferSnapshot.IDLE

    // Kept apart from [state] so a chunk costs no allocation.
    private var sent = 0L
    private var lastPublish = Long.MIN_VALUE / 2

    // When a byte last moved, and whether a look for a stall is waiting to run.
    private var movedAt = 0L
    private var watching = false

    // Whether the file just ended counts into the batch's bytes, once the next one starts.
    private var counted = false

    // Copy on write: a listener removed while the others are told is safe, and each activity owns only its own.
    private val listeners = CopyOnWriteArrayList<(XferSnapshot) -> Unit>()

    /** Adds [heard]; adding the same one again keeps one. */
    fun addListener(heard: (XferSnapshot) -> Unit) {
        if (listeners.none { it === heard }) listeners += heard
    }

    /** Removes [heard] alone, by identity; the others stay. */
    fun removeListener(heard: (XferSnapshot) -> Unit) {
        listeners.removeIf { it === heard }
    }

    /** The state now. Safe on any thread. */
    val snapshot: XferSnapshot get() = synchronized(lock) { view() }

    /** Counts the batches begun, so a thread left over from an earlier one can tell. */
    @Volatile var batch = 0
        private set

    /** Tells the listeners the state again, for what they draw from elsewhere. */
    fun republish() = change { it }

    fun beginBatch(
        sending: Boolean,
        total: Int,
        folder: String = "",
    ) {
        change {
            batch++
            speed.reset()
            sent = 0
            counted = false
            XferSnapshot.IDLE.copy(phase = XferPhase.RUNNING, sending = sending, total = total, folder = folder)
        }
    }

    /** Grows a running batch by [more] files from [folder]. A batch of unknown size stays unknown. */
    fun addToBatch(
        more: Int,
        folder: String = "",
    ) = change {
        if (it.total > 0) {
            it.copy(total = it.total + more, folder = if (it.folder == folder) folder else "", floor = 0)
        } else {
            it
        }
    }

    /** The bytes of files of the running batch, told once their sizes are read. */
    fun addBytes(bytes: Long) =
        change { it.copy(batchBytes = added(it.batchBytes, bytes), floor = if (bytes > 0) 0 else it.floor) }

    /**
     * A running receive learns from TEXT 50 that a folder of [files] and [bytes], named [folder], comes next: counted
     * on from its totals, or from the files already begun while it had none.
     */
    fun expect(
        files: Int,
        bytes: Long = 0,
        folder: String = "",
    ) = change {
        if (it.phase != XferPhase.RUNNING || it.sending) {
            it
        } else {
            val before = if (it.batchBytes > 0) it.batchBytes else added(it.batchDone, if (counted) it.size else 0)
            it.copy(
                total = maxOf(it.total, it.index) + files,
                batchBytes = added(before, bytes),
                folder = if (it.total == 0 && it.index == 0) folder else "",
                floor = 0,
            )
        }
    }

    private fun added(
        a: Long,
        b: Long,
    ): Long = if (b > Long.MAX_VALUE - a) Long.MAX_VALUE else a + maxOf(b, 0)

    fun startFile(
        name: String,
        size: Long,
    ) {
        change {
            speed.reset()
            sent = 0
            movedAt = clock()
            val done = if (counted) added(it.batchDone, it.size) else it.batchDone
            counted = false
            it.copy(index = it.index + 1, name = name, size = size, batchDone = done, between = false)
        }
    }

    /** Takes the bytes of the current file moved so far: one clock read, and nothing more unless a publish is due. */
    fun bytes(sent: Long) {
        synchronized(lock) {
            val now = clock()
            if (sent != this.sent) {
                // After a stall the meter starts over: the silence is no part of the speed.
                if (now - movedAt >= STALL_MS) speed.reset()
                movedAt = now
                if (!watching) watchStall(STALL_MS)
            }
            this.sent = sent
            if (now - lastPublish < SAMPLE_MS) return
            speed.add(sent, now)
            publish(now)
        }
    }

    // Under the lock. The card redraws only when told, so with bytes moving one look is always waiting to take the
    // speed off a batch that stopped. It changes what is shown, never when a transfer is given up.
    private fun watchStall(ms: Long) {
        watching = true
        later(ms) {
            synchronized(lock) {
                watching = false
                if (state.phase != XferPhase.RUNNING) return@synchronized
                val idle = clock() - movedAt
                if (idle < STALL_MS) {
                    watchStall(STALL_MS - idle)
                } else if (speed.bytesPerSecond > 0) {
                    speed.reset()
                    publish(clock())
                }
            }
        }
    }

    /** A file of the running receive was saved in [top]; two different folders open the save folder itself. */
    fun savedIn(top: String) = change { it.copy(savedTop = if (it.savedTop == null || it.savedTop == top) top else "") }

    /** The end of file [name]: arrived when [failure] is null. */
    fun fileDone(
        name: String,
        failure: XferFailure?,
    ) {
        change {
            // Its bytes are behind the batch, saved or passed over; a failure that stops the batch leaves the bar.
            counted = failure == null || continuesAfter(failure)
            if (counted && it.several) sent = it.size
            if (failure == null) {
                // The name it was saved under, which a numbered copy changes.
                it.copy(done = it.done + 1, name = name, between = true)
            } else {
                it.copy(failed = it.failed + XferFailed(name, failure), between = true)
            }
        }
    }

    fun requestCancel() = change { if (it.phase == XferPhase.RUNNING) it.copy(cancelling = true) else it }

    fun setHeldHere(held: Boolean) = change { it.copy(heldHere = held) }

    /** Whether either end holds the transfer now. Called in the order the holds changed; only a running batch shows it. */
    fun setPaused(held: Boolean) = change { if (it.phase == XferPhase.RUNNING) it.copy(paused = held) else it }

    fun endBatch() =
        change {
            when {
                it.phase != XferPhase.RUNNING -> it

                // Stopped by a person: no card to read, so it closes.
                stoppedByPerson(it.failed, it.cancelling) -> XferSnapshot.IDLE

                else -> it.copy(phase = XferPhase.FINISHED, paused = false)
            }
        }

    /** Whether the card shows a send batch that ended with failures, which a receive must not replace. */
    fun holdsFailedSend(): Boolean =
        synchronized(lock) { state.phase == XferPhase.FINISHED && state.sending && state.failed.isNotEmpty() }

    /** The card was closed: back to nothing. */
    fun dismiss() {
        change {
            speed.reset()
            sent = 0
            XferSnapshot.IDLE
        }
    }

    private fun change(next: (XferSnapshot) -> XferSnapshot) {
        synchronized(lock) {
            state = next(state)
            publish(clock())
        }
    }

    // Under the lock.
    private fun publish(now: Long) {
        lastPublish = now
        if (listeners.isEmpty()) return
        val shown = view()
        post { for (heard in listeners) heard(shown) }
    }

    private fun view(): XferSnapshot {
        val now = state.copy(sent = sent, bytesPerSecond = speed.bytesPerSecond)
        if (!now.several) return now
        state = state.copy(floor = now.percent)
        return now.copy(floor = state.floor)
    }
}

/** The least time between two publishes, and between two speed samples. */
private const val SAMPLE_MS = 250L

/** With no byte moved for this long the speed is no longer true. */
private const val STALL_MS = 3_000L
