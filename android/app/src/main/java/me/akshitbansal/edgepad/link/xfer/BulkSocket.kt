package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.LINK_PORT
import me.akshitbansal.edgepad.link.TcpTransport
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.net.LinkInitiator
import me.akshitbansal.edgepad.link.net.LinkWire
import me.akshitbansal.edgepad.link.net.PairingKeys
import me.akshitbansal.edgepad.link.net.SecureChannel
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import me.akshitbansal.edgepad.protocol.ProtocolConstants
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.GeneralSecurityException
import kotlin.concurrent.thread

/**
 * The second socket of a transfer (D-BULK): an EDGL1 resume to [host], the address the control link is connected to,
 * on [port], then BULK_HELLO as the first frame. It only ever attaches to a session the laptop already admitted, so
 * it asks for no trust and no PIN. It exists, with its reading thread, only between [open] and [close], so the phone
 * keeps neither while nothing is sent.
 *
 * [open] answers false, and the caller sends on the control link, on Bluetooth, on a missing pairing key, and on any
 * failure or refusal. A write that fails later closes the socket and hands that frame and every later one to the
 * fallback of [writer]; chunks carry their offset, so the laptop takes them from either stream.
 *
 * @param onFrame Takes what the laptop sends on this socket (any XFER frame), on the reading thread.
 */
class BulkSocket(
    private val host: InetAddress,
    private val transport: Transport,
    private val laptopId: ByteArray,
    private val keys: () -> PairingKeys,
    private val onFrame: (Frame) -> Unit,
    private val port: Int = LINK_PORT,
    private val initiator: LinkInitiator = LinkInitiator(),
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val ackTimeoutMs: Int = ACK_TIMEOUT_MS,
    // Told on the reading thread once the socket has ended, however it did.
    private val onClosed: () -> Unit = {},
) : Closeable {
    private val lock = Any()

    @Volatile private var socket: Socket? = null

    // The speed lab's hold on the raw output.
    private var lab: SpeedLab.Out? = null

    @Volatile private var wroteAt = 0L

    // What [writer] writes through: chunks gather here and go out in one record of up to [WRITE_BUFFER_BYTES], not one
    // record and one system call each. Anything else flushes it, and so does [flush], which the sender calls before it
    // waits, so nothing sits here while the laptop is waiting for it.
    @Volatile private var buffered: BufferedOutputStream? = null

    // When the raw write now running began, by System.nanoTime; 0 between writes.
    @Volatile private var writingSince = 0L

    /** Whether the running write has been blocked longer than [ms]: a link that vanished fails nothing by itself. */
    fun stalled(ms: Long): Boolean = writingSince.let { it != 0L && System.nanoTime() - it > ms * NANOS_PER_MS }

    /** True between an [open] that worked and the socket closing or breaking: [writer] then sends on this socket. */
    val isOpen: Boolean get() = buffered != null

    /** Open, and written to lately enough that the laptop, which closes a silent socket after 30 s, still has it. */
    val isFresh: Boolean get() = isOpen && System.nanoTime() - wroteAt < FRESH_NANOS

    /** Opens the socket and waits up to [ackTimeoutMs] for HELLO_ACK. Blocks: never on the main thread. */
    fun open(): Boolean {
        if (transport == Transport.BLUETOOTH) return false
        val stored = keys()
        val key = stored.pairingKey(laptopId) ?: return false
        SpeedLab.Trace.lap("pairingKey")
        val s = Socket()
        try {
            socket = s
            val receiving = SpeedLab.rx
            receiving?.prepare(s)
            s.connect(InetSocketAddress(host, port), connectTimeoutMs)
            SpeedLab.Trace.lap("connect")
            s.tcpNoDelay = true
            // As on the control link, so a laptop that sleeps fails a blocked write instead of holding it for minutes.
            s.keepAlive = true
            TcpTransport.shortenKeepAlive(s)
            s.soTimeout = ackTimeoutMs
            val input = s.getInputStream()
            val output = SpeedLab.Out(s.getOutputStream())
            lab = output
            val result =
                try {
                    initiator.resume(input, output, stored.phoneId, laptopId, key)
                } finally {
                    key.fill(0)
                }
            val opened = result.channel
            if (result.status != LinkWire.STATUS_OK || opened == null) return fail()
            SpeedLab.Trace.lap("handshake")
            opened.output.write(FrameCodec.encode(Frame.BulkHello(ProtocolConstants.VERSION)))
            opened.output.flush()
            val answer = FrameCodec.read(DataInputStream(opened.input), CLOSED)
            if (answer !is Frame.HelloAck) return fail()
            SpeedLab.Trace.lap("helloAck")
            s.soTimeout = 0
            wroteAt = System.nanoTime()
            buffered = BufferedOutputStream(opened.output, WRITE_BUFFER_BYTES)
            val reader = ChunkReader(opened.input, CLOSED)
            receiving?.connected()
            thread(name = "edgepad-bulk", priority = receiving?.priority() ?: SpeedLab.priority()) {
                receiving?.reader = Thread.currentThread()
                readLoop(reader)
            }
            SpeedLab.Trace.lap("readThread")
            return true
        } catch (e: IOException) {
            return fail()
        } catch (e: GeneralSecurityException) {
            return fail()
        }
    }

    /**
     * A writer that sends on this socket while it is up and on [fallback] otherwise, so a transfer finishes on the
     * control link when the socket was never opened or broke.
     */
    fun writer(fallback: (Frame) -> Unit): (Frame) -> Unit =
        { frame ->
            val out = synchronized(lock) { buffered }
            val sent =
                out != null &&
                    try {
                        synchronized(lock) {
                            out.write(FrameCodec.encode(frame))
                            // A chunk waits for the next one; every other frame, and every wait, pushes the lot out.
                            if (frame !is Frame.XferChunk) out.flush()
                            wroteAt = System.nanoTime()
                        }
                        true
                    } catch (e: IOException) {
                        close()
                        false
                    }
            if (!sent) fallback(frame)
        }

    /**
     * Writes [length] bytes of whole frames, built by the caller, and pushes them out; blocks while the socket is full,
     * which paces the sender. Nothing is written when the socket is not up, and a failed write closes it.
     */
    fun writeRaw(
        frames: ByteArray,
        length: Int,
    ) {
        val out = synchronized(lock) { buffered } ?: return
        try {
            synchronized(lock) {
                writingSince = System.nanoTime()
                out.write(frames, 0, length)
                out.flush()
                wroteAt = System.nanoTime()
            }
        } catch (e: IOException) {
            close()
        } finally {
            writingSince = 0
        }
    }

    /** Sets this socket up as the variant of [times] has it, and times its writes. Once, before a file. */
    fun tune(times: SpeedLab.Times) {
        val s = socket ?: return
        try {
            if (times.variant >= SpeedLab.Variant.C) s.sendBufferSize = SpeedLab.SOCKET_BYTES
            times.sndbuf = s.sendBufferSize
        } catch (e: IOException) {
            close()
        }
        lab?.use(times)
    }

    /** Sends what [writer] has gathered. Safe when nothing is open or nothing waits. */
    fun flush() {
        val out = synchronized(lock) { buffered } ?: return
        try {
            synchronized(lock) { out.flush() }
        } catch (e: IOException) {
            close()
        }
    }

    /** Runs [block] at background priority on the calling thread, which gets its own priority back after. */
    fun <T> background(block: () -> T): T {
        val now = Thread.currentThread()
        val before = now.priority
        now.priority = Thread.MIN_PRIORITY
        try {
            return block()
        } finally {
            now.priority = before
        }
    }

    /** Takes a socket already open, for tests. */
    internal fun adopt(
        open: Socket,
        output: OutputStream,
    ) {
        socket = open
        wroteAt = System.nanoTime()
        buffered = BufferedOutputStream(output, WRITE_BUFFER_BYTES)
    }

    // Never under [lock]: a blocked write holds it, and closing the socket is what ends that write.
    override fun close() {
        buffered = null
        // Ends the lab's writer thread, when it has one.
        lab?.close()
        lab = null
        socket?.let {
            try {
                it.close()
            } catch (e: IOException) {
                // Already broken; closing is all that was asked for.
            }
        }
        socket = null
    }

    private fun fail(): Boolean {
        close()
        return false
    }

    private fun readLoop(reader: ChunkReader) {
        try {
            while (true) onFrame(reader.read())
        } catch (e: IOException) {
            // The transfer's end, or a socket that broke: the next write falls back to the control link.
            close()
        } catch (e: RuntimeException) {
            // A frame the handler could not take: this socket ends, and the control link carries on, rather than the
            // process dying on a thread nothing watches.
            close()
        }
        onClosed()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 3_000
        const val ACK_TIMEOUT_MS = 10_000
        const val WRITE_BUFFER_BYTES = 16 * 1024
        const val NANOS_PER_MS = 1_000_000L
        const val FRESH_NANOS = 25_000_000_000L
        const val CLOSED = "The laptop closed the transfer socket"
    }
}
