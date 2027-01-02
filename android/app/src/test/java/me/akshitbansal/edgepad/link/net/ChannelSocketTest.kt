package me.akshitbansal.edgepad.link.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Unit tests for [ChannelSocket] over a fake [DataChannel], with no native library needed. */
class ChannelSocketTest {
    @Test
    fun partialReadsReturnAllBytesAcrossMessageBoundaries() {
        val fake = FakeChannel()
        fake.push("hello".toByteArray())
        fake.push("world!".toByteArray())
        val socket = ChannelSocket(fake)
        val input = socket.getInputStream()

        val first = ByteArray(3)
        assertEquals(3, input.read(first))
        assertEquals("hel", String(first))
        assertEquals('l'.code, input.read())
        val rest = ByteArray(10)
        assertEquals(1, input.read(rest))
        assertEquals('o'.code, rest[0].toInt())
        assertEquals(6, input.read(rest, 2, 8))
        assertEquals("world!", String(rest, 2, 6))
        assertEquals(0, input.read(rest, 0, 0))
    }

    @Test
    fun writesSplitInto16384ByteChunks() {
        val fake = FakeChannel()
        val socket = ChannelSocket(fake)
        val payload = ByteArray(40_000) { (it * 31).toByte() }
        val padded = ByteArray(5) + payload

        socket.getOutputStream().write(padded, 5, payload.size)

        assertEquals(listOf(16_384, 16_384, 7_232), fake.sent.map { it.size })
        val joined = fake.sent.fold(ByteArray(0)) { acc, part -> acc + part }
        assertArrayEquals(payload, joined)
    }

    @Test
    fun readTimesOutWithSocketTimeoutException() {
        val clock = AtomicLong(0L)
        val fake = FakeChannel(stepClock = { clock.addAndGet(25_000_000L) })
        val socket = ChannelSocket(fake, clockNs = clock::get)
        socket.soTimeout = 60

        assertEquals(60, socket.soTimeout)
        assertThrows(SocketTimeoutException::class.java) {
            socket.getInputStream().read(ByteArray(16))
        }
        assertThrows(IllegalArgumentException::class.java) {
            socket.soTimeout = -1
        }
    }

    @Test
    fun closeUnblocksWaitingRead() {
        val fake = FakeChannel(blockOnEmpty = true)
        var onCloseCalled = false
        val socket = ChannelSocket(fake, onClose = { onCloseCalled = true })
        val result = LinkedBlockingQueue<Int>()

        val reader =
            thread {
                result.add(socket.getInputStream().read(ByteArray(32)))
            }
        assertTrue(fake.reading.await(2, TimeUnit.SECONDS))
        socket.close()

        assertEquals(-1, result.poll(2, TimeUnit.SECONDS))
        reader.join(2_000)
        assertFalse(reader.isAlive)
        assertTrue(socket.isClosed)
        assertTrue(onCloseCalled)
    }

    @Test
    fun closedSocketRejectsWritesAndNoOpOptionsSucceed() {
        val fake = FakeChannel()
        val socket = ChannelSocket(fake)
        socket.tcpNoDelay = true
        socket.keepAlive = true
        socket.close()

        assertEquals(-1, socket.getInputStream().read(ByteArray(8)))
        assertThrows(IOException::class.java) {
            socket.getOutputStream().write(byteArrayOf(1, 2, 3))
        }
    }

    @Test
    fun oversizedNativeMessageThrowsIoException() {
        val fake = FakeChannel(forcedRecvResult = Rtc.TOO_BIG)
        val socket = ChannelSocket(fake)

        assertThrows(IOException::class.java) {
            socket.getInputStream().read(ByteArray(8))
        }
    }

    private class FakeChannel(
        private val blockOnEmpty: Boolean = false,
        private val stepClock: (() -> Unit)? = null,
        private val forcedRecvResult: Int? = null,
    ) : DataChannel {
        private val queue = LinkedBlockingQueue<ByteArray>()
        private val closed = AtomicBoolean(false)
        val sent = mutableListOf<ByteArray>()
        val reading = CountDownLatch(1)

        fun push(bytes: ByteArray) {
            queue.add(bytes)
        }

        override fun send(
            data: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            if (closed.get()) return Rtc.ERROR
            sent.add(data.copyOfRange(offset, offset + length))
            return length
        }

        override fun recv(
            out: ByteArray,
            offset: Int,
            capacity: Int,
            timeoutMs: Int,
        ): Int {
            forcedRecvResult?.let { return it }
            if (closed.get()) return 0
            reading.countDown()
            val item =
                if (blockOnEmpty) {
                    queue.poll(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                } else {
                    queue.poll()
                }
            if (closed.get()) return 0
            if (item == null) {
                stepClock?.invoke()
                return Rtc.TIMEOUT
            }
            if (item.size > capacity) return Rtc.TOO_BIG
            item.copyInto(out, offset)
            return item.size
        }

        override fun close() {
            closed.set(true)
            // Wake poll() immediately just like ep_channel_close notifies the condition variable.
            queue.add(ByteArray(0))
        }
    }
}
