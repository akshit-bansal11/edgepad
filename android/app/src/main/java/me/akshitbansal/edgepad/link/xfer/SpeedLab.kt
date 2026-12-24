package me.akshitbansal.edgepad.link.xfer

import java.io.IOException
import java.io.OutputStream
import java.net.Socket
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * The transfer speed lab: never merged. Each file sent on the transfer socket takes the next [Variant] and is timed.
 * No names, addresses or contents are kept.
 */
object SpeedLab {
    /** Each variant keeps everything the one before it changed. F is D's socket with bytes from memory. */
    enum class Variant {
        A,
        B,
        C,
        D,
        E,
        F,
    }

    const val TAG = "EdgepadLab"
    const val MARK = "lab:"
    const val DONE = "lab:done"
    const val SOCKET_BYTES = 1024 * 1024
    private const val PING_EVERY_NS = 300_000_000L
    private const val NANOS_PER_MS = 1_000_000L

    private val files = AtomicInteger()

    /** The phone-to-laptop variants: off, so every file sent stays on A while the other direction is measured. */
    private const val SEND_VARIANTS = false

    /**
     * The receiving variants, the next one for each file the laptop sends on a new socket; nobody is told. R1 is today.
     * R2: the reading thread (and the save thread it starts) at normal priority. R3: also a large receive buffer, set
     * before connecting. R4: also hashes on a thread of its own. R5: as R4 here; the laptop changes its sender. R6: as
     * R5, but a file named edgepad-bench-* is decrypted, dropped and answered as not saved.
     */
    enum class Receiving {
        R1,
        R2,
        R3,
        R4,
        R5,
        R6,
    }

    const val RECEIVE_BYTES = 4 * 1024 * 1024
    private val received = AtomicInteger()

    /** Only a file with such a name is ever dropped instead of kept. */
    private const val BENCH_PREFIX = "edgepad-bench-"

    // All per thread, so two links or two files never share one file's state. A link's reading thread holds [pending]
    // from the socket's opening to the BEGIN it was opened for.
    private val pending = ThreadLocal<Rx>()
    private val reader = ThreadLocal<Rx>()

    /** The file being saved on this thread. */
    val saving = ThreadLocal<Rx>()

    /** Each file's last answer, by the very frame, until it has been sent. */
    val answers: MutableMap<Any, Rx> = Collections.synchronizedMap(IdentityHashMap())

    /** Before a new transfer socket is opened for the file whose BEGIN this thread is about to take. */
    fun beginReceive() {
        val n = received.getAndIncrement()
        pending.set(Rx(Receiving.entries[n % Receiving.entries.size], n + 1))
    }

    fun forget() = pending.remove()

    /** The state of the socket this thread is opening. */
    fun opening(): Rx? = pending.get()

    /** The state for the file [name], accepted now on this thread: handed out once. */
    fun claim(name: String): Rx? =
        pending.get()?.also {
            pending.remove()
            it.discards = it.variant == Receiving.R6 && name.startsWith(BENCH_PREFIX)
        }

    /** Called on a socket's reading thread, which then counts its records for [rx]. */
    fun readingFor(rx: Rx?) {
        if (rx != null) reader.set(rx)
    }

    /** The socket's state on its reading thread, null on every other, so the control link's records are not counted. */
    fun reading(): Rx? = reader.get()

    class Rx(
        val variant: Receiving,
        private val n: Int,
    ) {
        private val started = System.nanoTime()

        @Volatile private var socket: Socket? = null
        var opened = 0L
        var socketWait = 0L
        var decrypt = 0L
        var write = 0L

        @Volatile var hash = 0L
        var hashWait = 0L
        var card = 0L
        var copy = 0L
        var publish = 0L
        var bytes = 0L
        private var firstAt = 0L
        private var lastAt = 0L
        private var endAt = 0L
        private var answeredAt = 0L
        private var waited = 0L
        private var opening = 0L
        private var hashing: ExecutorService? = null
        private val room = Semaphore(HASH_QUEUE)

        var discards = false

        fun priority(): Int = if (variant == Receiving.R1) Thread.MIN_PRIORITY else Thread.NORM_PRIORITY

        /** Before the connect, so the window scale offered fits the buffer. */
        fun prepare(s: Socket) {
            socket = s
            if (variant >= Receiving.R3) s.receiveBufferSize = RECEIVE_BYTES
        }

        fun connected() {
            opened = System.nanoTime() - started
        }

        /** Before each chunk is taken: the first one starts the clock and drops the waits for READY's round trip. */
        fun chunk(size: Int) {
            if (bytes == 0L) {
                firstAt = System.nanoTime()
                socketWait = 0
                decrypt = 0
            }
            bytes += size
            lastAt = System.nanoTime()
        }

        /** The waits up to END; what the socket does after it is not this file's. */
        fun ended() {
            endAt = System.nanoTime()
            waited = socketWait
            opening = decrypt
        }

        /** Runs [block] here, or from R4 on the hashing thread, waiting only when it is [HASH_QUEUE] chunks behind. */
        fun hashed(block: () -> Unit) {
            val timedBlock = {
                val from = System.nanoTime()
                block()
                hash += System.nanoTime() - from
            }
            if (variant < Receiving.R4) {
                timedBlock()
                return
            }
            val worker =
                hashing
                    ?: Executors
                        .newSingleThreadExecutor { task ->
                            thread(start = false, name = "edgepad-lab-hash") { task.run() }
                        }.also { hashing = it }
            val from = System.nanoTime()
            room.acquireUninterruptibly()
            hashWait += System.nanoTime() - from
            worker.execute {
                try {
                    timedBlock()
                } finally {
                    room.release()
                }
            }
        }

        /** Waits for the hashing thread, before the digest is read or the part is closed. */
        fun drain() {
            val worker = hashing ?: return
            val from = System.nanoTime()
            room.acquireUninterruptibly(HASH_QUEUE)
            room.release(HASH_QUEUE)
            hashWait += System.nanoTime() - from
            worker.shutdown()
            hashing = null
        }

        /** The answer is about to be handed to whatever sends it. */
        fun answering() {
            answeredAt = System.nanoTime()
        }

        fun line(code: Int): String {
            val now = System.nanoTime()
            val data = lastAt - firstAt
            val kBps = if (data <= 0) 0 else bytes * 1_000_000L / data
            val rcvbuf =
                try {
                    socket?.receiveBufferSize ?: -1
                } catch (e: IOException) {
                    -1
                }
            return "recv v=$variant n=$n code=$code bytes=$bytes kBps=$kBps total=${ms(now - started)} " +
                "open=${ms(opened)} data=${ms(data)} socketWait=${ms(waited)} decrypt=${ms(opening)} " +
                "write=${ms(write)} hash=${ms(hash)} hashWait=${ms(hashWait)} card=${ms(card)} " +
                "endToAnswer=${if (endAt == 0L) 0 else ms(now - endAt)} copy=${ms(copy)} " +
                "publish=${ms(publish)} sendAnswer=${if (answeredAt == 0L) 0 else ms(now - answeredAt)} " +
                "rcvbuf=$rcvbuf"
        }

        private fun ms(ns: Long) = ns / NANOS_PER_MS

        private companion object {
            // Chunks of up to 16 KiB: 1 MB in flight at most.
            const val HASH_QUEUE = 64
        }
    }

    /**
     * One file's steps in order, each the time since the one before, so they add up to the total. Set [out] to log it.
     */
    object Trace {
        @Volatile var out: (String) -> Unit = {}
        private val steps = StringBuilder()
        private var from = 0L
        private var last = 0L

        /** Starts a line; nothing while one is open. */
        @Synchronized
        fun start() {
            if (from != 0L) return
            from = System.nanoTime()
            last = from
            steps.setLength(0)
        }

        @Synchronized
        fun lap(name: String) {
            if (from == 0L) return
            val now = System.nanoTime()
            val ms = (now - from) / NANOS_PER_MS - (last - from) / NANOS_PER_MS
            steps.append(" $name=$ms")
            last = now
        }

        @Synchronized
        fun end() {
            if (from == 0L) return
            out("steps total=${(last - from) / NANOS_PER_MS}$steps")
            from = 0L
        }
    }

    /** The file being timed, or null. */
    @Volatile var times: Times? = null
        private set

    /** The kind of the frame that last counted as input, for the busy rule's log. */
    @Volatile var lastInput = "none"

    @Volatile var enqueuedAt = 0L

    /** The laptop's word that it has read all of F. */
    @Volatile var done = CountDownLatch(1)
        private set

    fun begin(): Times {
        val variant = if (SEND_VARIANTS) Variant.entries[files.getAndIncrement() % Variant.entries.size] else Variant.A
        done = CountDownLatch(1)
        return Times(variant, Thread.currentThread()).also { times = it }
    }

    fun end() {
        times = null
    }

    /** [times] on the sending thread, null on every other, so another thread's work is never counted. */
    fun mine(): Times? = times?.takeIf { it.sender === Thread.currentThread() }

    /** The priority of a transfer's own threads under the variant now running. */
    fun priority(): Int = if ((times?.variant ?: Variant.A) == Variant.A) Thread.MIN_PRIORITY else Thread.NORM_PRIORITY

    /** Adds what [block] takes to [add] when a file is being timed on this thread. */
    inline fun <T> timed(
        add: (Times, Long) -> Unit,
        block: () -> T,
    ): T {
        val t = mine() ?: return block()
        val from = System.nanoTime()
        try {
            return block()
        } finally {
            add(t, System.nanoTime() - from)
        }
    }

    class Times(
        val variant: Variant,
        val sender: Thread,
    ) {
        val started = System.nanoTime()
        var open = 0L
        var ready = 0L
        var read = 0L
        var encode = 0L
        var encrypt = 0L
        var queued = 0L
        var progress = 0L
        var pause = 0L
        var digest = 0L
        var endAt = 0L
        var batches = 0
        var busy = 0
        var sndbuf = 0
        val busyBy = LinkedHashSet<String>()

        // The socket writes: the sender's thread, or the writer thread from D on.
        @Volatile var write = 0L

        @Volatile private var pingedAt = 0L
        private var rtts = 0
        private var rttSum = 0.0
        private var rttMax = 0.0

        val batchFactor: Int get() = if (variant >= Variant.C) 4 else 1

        /** True at most every 300 ms: time for another ping, so the latency under this file is sampled. */
        fun pingDue(): Boolean {
            val now = System.nanoTime()
            if (now - pingedAt < PING_EVERY_NS) return false
            pingedAt = now
            return true
        }

        @Synchronized
        fun rtt(ms: Double) {
            rtts++
            rttSum += ms
            rttMax = maxOf(rttMax, ms)
        }

        @Synchronized
        fun line(
            code: XferCode?,
            bytes: Long,
        ): String {
            val now = System.nanoTime()
            val total = now - started
            val rate = bytes * 1000 / total.coerceAtLeast(1)
            val tail = if (endAt == 0L) 0L else now - endAt
            val avg = if (rtts == 0) 0 else (rttSum / rtts).toInt()
            return "file v=$variant code=$code bytes=$bytes total=${ms(total)} kBps=${rate * 1000} " +
                "open=${ms(open)} ready=${ms(ready)} read=${ms(read)} encode=${ms(encode)} " +
                "encrypt=${ms(encrypt)} write=${ms(write)} queued=${ms(queued)} progress=${ms(progress)} " +
                "pause=${ms(pause)} digest=${ms(digest)} endToSaved=${ms(tail)} batches=$batches busy=$busy " +
                "busyBy=$busyBy sndbuf=$sndbuf rtt=$rtts/$avg/${rttMax.toInt()}"
        }

        private fun ms(ns: Long) = ns / NANOS_PER_MS
    }

    /**
     * The socket's output under the encryption: passes through until [gather] or [ahead]. Gathering, it writes once per
     * flush, in pieces of up to [PIECE_BYTES]; ahead, a thread of its own does the writes from a pool of
     * [PIECES] such pieces, so the next ones are read and sealed meanwhile. One producer: the channel's write lock.
     */
    class Out(
        private val inner: OutputStream,
    ) : OutputStream() {
        private var times: Times? = null
        private var piece: ByteArray? = null
        private var filled = 0
        private val free = ArrayBlockingQueue<ByteArray>(PIECES)
        private val full = ArrayBlockingQueue<Pair<ByteArray, Int>>(PIECES + 1)
        private var writer: Thread? = null

        @Volatile private var broken: IOException? = null

        @Volatile private var closed = false

        /** Times the socket writes of [into] from here on; D and later also gather and write ahead. */
        fun use(into: Times) {
            times = into
            if (into.variant < Variant.C) return
            piece = ByteArray(PIECE_BYTES)
            if (into.variant < Variant.D) return
            repeat(PIECES - 1) { free.add(ByteArray(PIECE_BYTES)) }
            writer = thread(name = "edgepad-lab-write", priority = Thread.NORM_PRIORITY) { drain() }
        }

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(
            b: ByteArray,
            off: Int,
            len: Int,
        ) {
            if (piece == null) {
                put(b, off, len)
                return
            }
            var at = off
            while (at < off + len) {
                val into = piece ?: return
                val take = minOf(off + len - at, into.size - filled)
                b.copyInto(into, filled, at, at + take)
                filled += take
                at += take
                if (filled == into.size) hand()
            }
        }

        override fun flush() {
            hand()
            if (writer == null) inner.flush()
        }

        override fun close() {
            closed = true
            full.offer(ByteArray(0) to 0)
            inner.close()
        }

        private fun hand() {
            val from = piece ?: return
            if (filled == 0) return
            val length = filled
            filled = 0
            if (writer == null) {
                put(from, 0, length)
                return
            }
            broken?.let { throw IOException("The write ahead failed", it) }
            full.put(from to length)
            val started = System.nanoTime()
            var next: ByteArray? = null
            while (next == null) {
                if (closed) throw IOException("The transfer socket is closed")
                next = free.poll(POLL_MS, TimeUnit.MILLISECONDS)
            }
            piece = next
            times?.let { it.queued += System.nanoTime() - started }
        }

        private fun put(
            b: ByteArray,
            off: Int,
            len: Int,
        ) {
            val started = System.nanoTime()
            inner.write(b, off, len)
            times?.let { it.write += System.nanoTime() - started }
        }

        // Buffers go back to the pool even after a failure, so the producer is never left waiting.
        private fun drain() {
            while (!closed) {
                val (bytes, length) = full.take()
                if (length == 0) break
                try {
                    if (broken == null) {
                        put(bytes, 0, length)
                        inner.flush()
                    }
                } catch (e: IOException) {
                    broken = e
                }
                free.offer(bytes)
            }
        }

        private companion object {
            // Four of these, 768 KB in all.
            const val PIECE_BYTES = 192 * 1024
            const val PIECES = 4
            const val POLL_MS = 100L
        }
    }

    /** Variant E: hands the newest progress to a thread of its own, one post waiting at most. */
    class Progress(
        private val report: (Long) -> Unit,
    ) {
        private val worker = Executors.newSingleThreadExecutor()
        private val latest = AtomicLong()
        private val waiting = AtomicBoolean()

        fun post(sent: Long) {
            latest.set(sent)
            if (!waiting.compareAndSet(false, true)) return
            worker.execute {
                waiting.set(false)
                report(latest.get())
            }
        }

        /** Waits for what is posted, so nothing lands after the file has ended. */
        fun stop() {
            worker.shutdown()
            worker.awaitTermination(1, TimeUnit.SECONDS)
        }
    }
}
