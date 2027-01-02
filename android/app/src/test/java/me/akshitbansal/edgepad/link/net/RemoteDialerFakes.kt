package me.akshitbansal.edgepad.link.net

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** In-memory fakes for [RemoteDialerTest]: no Android Keystore, no native library, and no network. */
internal class FakeDeviceKeys : DeviceKeys {
    var lastSigned: ByteArray? = null

    override fun publicKey(laptopId: ByteArray): ByteArray = ByteArray(65) { 4 }

    override fun sign(
        laptopId: ByteArray,
        data: ByteArray,
    ): ByteArray {
        lastSigned = data.copyOf()
        return ByteArray(64) { 0x11 }
    }

    override fun delete(laptopId: ByteArray) = Unit
}

internal class FakeSignal(
    override val host: String,
    private val blockAfter: Int = Int.MAX_VALUE,
) : SignalConnection {
    private val queue = LinkedBlockingQueue<String>()
    private val reads = AtomicInteger()
    val sent = mutableListOf<String>()
    val waiting = CountDownLatch(1)

    @Volatile var closed = false

    @Volatile override var closeCode: Int? = null

    fun enqueue(text: String) {
        queue.add(text)
    }

    override fun readText(): String? {
        if (closed) return null
        if (reads.incrementAndGet() > blockAfter) {
            waiting.countDown()
            val next = queue.poll(5, TimeUnit.SECONDS)
            if (closed || next == END_SENTINEL) return null
            return next
        }
        val next = queue.poll()
        return if (next == END_SENTINEL) null else next
    }

    override fun sendText(text: String) {
        if (closed) throw IOException("closed")
        sent.add(text)
    }

    override fun close() {
        closed = true
        queue.add(END_SENTINEL)
    }

    companion object {
        private const val END_SENTINEL = "\u0000END"
    }
}

internal class FakePeer(
    private val offerSdp: String,
    private val failWaitOpen: Boolean = false,
) : RtcPeerHandle {
    val createdLabels = mutableListOf<String>()
    val pending = HashMap<String, FakePendingChannel>()
    val channels = HashMap<String, FakeDataChannel>()
    var acceptedAnswer: String? = null

    @Volatile var closed = false

    override fun createChannel(
        label: String,
        lifetimeMs: Int,
    ): PendingChannel {
        createdLabels.add(label)
        val channel = FakeDataChannel()
        val pendingChannel = FakePendingChannel(channel, failWaitOpen)
        channels[label] = channel
        pending[label] = pendingChannel
        return pendingChannel
    }

    override fun offer(timeoutMs: Int): String = offerSdp

    override fun acceptAnswer(sdp: String) {
        acceptedAnswer = sdp
    }

    override fun close() {
        closed = true
    }
}

internal class FakePendingChannel(
    private val channel: FakeDataChannel,
    private val fail: Boolean,
) : PendingChannel {
    @Volatile var closed = false

    override fun waitOpen(timeoutMs: Int): DataChannel {
        if (fail || closed) throw NoDirectPath()
        return channel
    }

    override fun close() {
        closed = true
    }
}

internal class FakeDataChannel : DataChannel {
    @Volatile var closed = false

    override fun send(
        data: ByteArray,
        offset: Int,
        length: Int,
    ): Int = if (closed) Rtc.ERROR else length

    override fun recv(
        out: ByteArray,
        offset: Int,
        capacity: Int,
        timeoutMs: Int,
    ): Int = if (closed) 0 else Rtc.TIMEOUT

    override fun close() {
        closed = true
    }
}
