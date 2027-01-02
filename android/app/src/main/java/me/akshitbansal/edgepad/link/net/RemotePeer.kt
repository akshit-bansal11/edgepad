package me.akshitbansal.edgepad.link.net

import java.io.Closeable
import java.io.IOException
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** Tracks resources owned by one in-flight dial so caller `close()` tears down WebSocket, channel, and peer. */
internal class DialCancel : Socket() {
    private val lock = Any()
    private val resources = ArrayList<Closeable>(4)

    @Volatile var cancelled = false
        private set

    fun track(resource: Closeable) {
        val closeNow =
            synchronized(lock) {
                if (cancelled) true else false.also { resources.add(resource) }
            }
        if (closeNow) closeQuietly(resource)
    }

    // Drops references once ownership transfers to the returned ChannelSocket.
    fun release() = synchronized(lock) { resources.clear() }

    override fun isClosed(): Boolean = cancelled

    override fun close() {
        val toClose =
            synchronized(lock) {
                if (cancelled) return
                cancelled = true
                resources.toList().also { resources.clear() }
            }
        for (resource in toClose.asReversed()) closeQuietly(resource)
    }
}

/** Owns one peer connection and all data channels opened over it; closing `main` closes the entire session. */
internal class PeerSession(
    val laptopId: ByteArray,
) : Closeable {
    private val lock = Any()
    private val channels = ArrayList<DataChannel>(4)
    private var peer: RtcPeerHandle? = null
    private var closed = false

    fun attachMain(
        rtcPeer: RtcPeerHandle,
        main: DataChannel,
    ): Boolean =
        synchronized(lock) {
            if (closed) return false
            peer = rtcPeer
            channels.add(main)
            true
        }

    fun activePeer(): RtcPeerHandle? = synchronized(lock) { if (closed) null else peer }

    fun addChannel(channel: DataChannel): Boolean =
        synchronized(lock) {
            if (closed || peer == null) return false
            channels.add(channel)
            true
        }

    fun removeChannel(channel: DataChannel) {
        synchronized(lock) { channels.remove(channel) }
    }

    override fun close() {
        val toClosePeer: RtcPeerHandle?
        val toCloseChannels: List<DataChannel>
        synchronized(lock) {
            if (closed) return
            closed = true
            toClosePeer = peer
            peer = null
            toCloseChannels = channels.toList()
            channels.clear()
        }
        for (channel in toCloseChannels) closeQuietly(channel)
        toClosePeer?.let(::closeQuietly)
    }
}

internal fun closeQuietly(closeable: Closeable) {
    try {
        closeable.close()
    } catch (e: IOException) {
        // Closing best effort on teardown.
    }
}

/** The WebSocket operations [RemoteDialer] uses; JVM tests inject a fake with no network. */
internal interface SignalConnection : Closeable {
    val host: String
    val closeCode: Int?

    fun readText(): String?

    fun sendText(text: String)
}

/** A newly created data channel that waits to open once the SDP answer is accepted. */
internal interface PendingChannel : Closeable {
    fun waitOpen(timeoutMs: Int): DataChannel
}

/** One WebRTC peer connection; JVM tests inject a fake with no native library. */
internal interface RtcPeerHandle : Closeable {
    fun createChannel(
        label: String,
        lifetimeMs: Int = 0,
    ): PendingChannel

    fun offer(timeoutMs: Int): String

    fun acceptAnswer(sdp: String)
}

internal class SignalSocketConnection(
    private val socket: SignalSocket,
) : SignalConnection {
    override val host: String get() = socket.host
    override val closeCode: Int? get() = socket.closeCode

    override fun readText(): String? = socket.readText()

    override fun sendText(text: String) = socket.sendText(text)

    override fun close() = socket.close()
}

internal class NativeRtcPeerHandle(
    private val handle: Int,
) : RtcPeerHandle {
    private val closed = AtomicBoolean(false)

    override fun createChannel(
        label: String,
        lifetimeMs: Int,
    ): PendingChannel = NativePendingChannel(Rtc.check(Rtc.channelNew(handle, label, lifetimeMs)))

    override fun offer(timeoutMs: Int): String = Rtc.offer(handle, timeoutMs)

    override fun acceptAnswer(sdp: String) {
        Rtc.check(Rtc.peerAcceptAnswer(handle, sdp))
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) Rtc.peerClose(handle)
    }
}

private class NativePendingChannel(
    private val handle: Int,
) : PendingChannel {
    private val closed = AtomicBoolean(false)

    override fun waitOpen(timeoutMs: Int): DataChannel =
        try {
            Rtc.check(Rtc.channelWaitOpen(handle, timeoutMs))
            if (closed.compareAndSet(false, true)) {
                RtcDataChannel(handle)
            } else {
                Rtc.channelClose(handle)
                throw IOException("Channel cancelled")
            }
        } catch (e: IOException) {
            close()
            throw e
        }

    override fun close() {
        if (closed.compareAndSet(false, true)) Rtc.channelClose(handle)
    }
}
