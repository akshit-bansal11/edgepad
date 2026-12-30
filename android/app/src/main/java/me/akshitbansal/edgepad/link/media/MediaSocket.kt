package me.akshitbansal.edgepad.link.media

import me.akshitbansal.edgepad.link.net.LinkInitiator
import me.akshitbansal.edgepad.link.net.LinkWire
import me.akshitbansal.edgepad.link.net.PairingKeys
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import me.akshitbansal.edgepad.protocol.MediaWire
import me.akshitbansal.edgepad.protocol.ProtocolConstants
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.Socket
import java.security.GeneralSecurityException

/**
 * One stream's socket: an EDGL1 resume with [laptopId], MEDIA_HELLO for [kind] as the first frame, then media records.
 * It only attaches to a session the laptop already admitted, so it asks for no trust and no PIN. Nothing exists before
 * [open] or after [close].
 *
 * @param connect Returns a connected socket, with whatever keep-alive the caller wants on it.
 */
class MediaSocket(
    private val laptopId: ByteArray,
    private val keys: () -> PairingKeys,
    private val kind: Int,
    private val connect: () -> Socket,
    private val initiator: LinkInitiator = LinkInitiator(),
) : Closeable {
    private val writeLock = Any()

    @Volatile private var closed = false

    @Volatile private var socket: Socket? = null

    @Volatile private var input: DataInputStream? = null

    @Volatile private var output: OutputStream? = null

    /** Opens the socket and waits for HELLO_ACK; false on any failure or refusal. Blocks: never on the main thread. */
    fun open(): Boolean {
        val stored = keys()
        val key = stored.pairingKey(laptopId) ?: return false
        return try {
            handshake(stored.phoneId, key) || fail()
        } catch (e: IOException) {
            fail()
        } catch (e: GeneralSecurityException) {
            fail()
        } finally {
            key.fill(0)
        }
    }

    /** Writes one record and pushes it out. */
    fun send(
        type: Int,
        payload: ByteArray = ByteArray(0),
    ) = write(MediaWire.encode(type, payload))

    /** Writes bytes that are already one whole record, and pushes them out. */
    fun write(record: ByteArray) {
        synchronized(writeLock) {
            val out = output ?: throw IOException(CLOSED)
            out.write(record)
            out.flush()
        }
    }

    /**
     * The next record; [fromSink] is true when the peer is the sink. A source that says nothing for 5 s is gone, while a
     * sink may be silent as long as it likes.
     */
    fun read(
        fromSink: Boolean,
        spare: ByteArray? = null,
    ): MediaWire.Record {
        val from = input ?: throw IOException(CLOSED)
        socket?.soTimeout = if (fromSink) 0 else SILENCE_LIMIT_MS
        return MediaWire.read(from, fromSink, spare, kind)
    }

    // Never under writeLock: a blocked write holds it, and closing the socket is what ends that write.
    override fun close() {
        closed = true
        input = null
        output = null
        try {
            socket?.close()
        } catch (e: IOException) {
            // Already broken; closing is all that was asked for.
        }
        socket = null
    }

    private fun handshake(
        phoneId: ByteArray,
        key: ByteArray,
    ): Boolean {
        val s = connect()
        socket = s
        // Closed while connecting, when there was no socket for close() to end.
        if (closed) return false
        s.tcpNoDelay = true
        s.soTimeout = ACK_TIMEOUT_MS
        val result = initiator.resume(s.getInputStream(), s.getOutputStream(), phoneId, laptopId, key)
        val channel = result.channel
        if (result.status != LinkWire.STATUS_OK || channel == null) return false
        channel.output.write(FrameCodec.encode(Frame.MediaHello(ProtocolConstants.VERSION, kind)))
        channel.output.flush()
        val from = DataInputStream(channel.input)
        val answer = FrameCodec.read(from, CLOSED)
        if (answer != Frame.HelloAck(ProtocolConstants.VERSION)) return false
        input = from
        output = channel.output
        return true
    }

    private fun fail(): Boolean {
        close()
        return false
    }

    private companion object {
        const val ACK_TIMEOUT_MS = 10_000
        const val SILENCE_LIMIT_MS = 5_000
        const val CLOSED = "The media socket is closed"
    }
}
