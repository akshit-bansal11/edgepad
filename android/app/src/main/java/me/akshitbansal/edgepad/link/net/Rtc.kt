package me.akshitbansal.edgepad.link.net

import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/** The channel operations [ChannelSocket] uses; JVM tests pass a fake without the native library. */
internal interface DataChannel : Closeable {
    fun send(
        data: ByteArray,
        offset: Int,
        length: Int,
    ): Int

    fun recv(
        out: ByteArray,
        offset: Int,
        capacity: Int,
        timeoutMs: Int,
    ): Int
}

/** One channel handle from [Rtc.channelNew] or [Rtc.channelAccept]. Closing it twice is harmless. */
internal class RtcDataChannel(
    private val handle: Int,
) : DataChannel {
    private val closed = AtomicBoolean(false)

    override fun send(
        data: ByteArray,
        offset: Int,
        length: Int,
    ): Int = Rtc.send(handle, data, offset, length)

    override fun recv(
        out: ByteArray,
        offset: Int,
        capacity: Int,
        timeoutMs: Int,
    ): Int = Rtc.recv(handle, out, offset, capacity, timeoutMs)

    override fun close() {
        if (closed.compareAndSet(false, true)) Rtc.channelClose(handle)
    }
}

/**
 * JNI binding to `native/shim/edgepad_rtc.h`. The library is loaded only when [available] is called, so nothing of it
 * is touched while remote access is off. Kept whole by ProGuard for JNI symbol lookup.
 */
object Rtc {
    const val TIMEOUT = -1
    const val ERROR = -2
    const val TOO_BIG = -3

    const val MAX_MESSAGE = 65_536
    const val MAX_SDP = 4_096
    const val MAX_LABEL = 32
    const val MAX_CHANNELS = 16

    // Loaded at most once, thread-safely; a missing library reports false instead of crashing the app.
    private val loaded: Boolean by lazy {
        try {
            System.loadLibrary("edgepad_rtc")
            true
        } catch (e: UnsatisfiedLinkError) {
            false
        }
    }

    /** True when `libedgepad_rtc.so` is packaged and loaded. */
    fun available(): Boolean = loaded

    /** Returns the SDP offer once ICE gathering finishes, or throws [IOException] carrying only the status code. */
    fun offer(
        peer: Int,
        timeoutMs: Int,
    ): String {
        val buf = ByteArray(MAX_SDP)
        val length = check(peerOffer(peer, buf, timeoutMs))
        return String(buf, 0, length, Charsets.UTF_8)
    }

    /** Returns the SDP answer for [offer] once ICE gathering finishes, or throws [IOException] with the status code. */
    fun answer(
        peer: Int,
        offer: String,
        timeoutMs: Int,
    ): String {
        val buf = ByteArray(MAX_SDP)
        val length = check(peerAnswer(peer, offer, buf, timeoutMs))
        return String(buf, 0, length, Charsets.UTF_8)
    }

    /** Returns the channel's label, or throws [IOException] with the status code. */
    fun label(channel: Int): String {
        val buf = ByteArray(MAX_LABEL)
        val length = check(channelLabel(channel, buf))
        return String(buf, 0, length, Charsets.UTF_8)
    }

    /** Throws [IOException] naming only the native code so no SDP or address ever enters an error message. */
    fun check(result: Int): Int =
        if (result >= 0) result else throw IOException("The direct connection failed ($result)")

    external fun peerNew(stunUrl: String): Int

    external fun peerOffer(
        peer: Int,
        sdp: ByteArray,
        timeoutMs: Int,
    ): Int

    external fun peerAnswer(
        peer: Int,
        offer: String,
        sdp: ByteArray,
        timeoutMs: Int,
    ): Int

    external fun peerAcceptAnswer(
        peer: Int,
        sdp: String,
    ): Int

    external fun peerFailed(peer: Int): Int

    external fun peerClose(peer: Int)

    external fun handles(): Int

    external fun channelNew(
        peer: Int,
        label: String,
        lifetimeMs: Int,
    ): Int

    external fun channelAccept(
        peer: Int,
        timeoutMs: Int,
    ): Int

    external fun channelLabel(
        channel: Int,
        out: ByteArray,
    ): Int

    external fun channelWaitOpen(
        channel: Int,
        timeoutMs: Int,
    ): Int

    external fun send(
        channel: Int,
        data: ByteArray,
        offset: Int,
        length: Int,
    ): Int

    external fun recv(
        channel: Int,
        out: ByteArray,
        offset: Int,
        capacity: Int,
        timeoutMs: Int,
    ): Int

    external fun channelClose(channel: Int)
}
