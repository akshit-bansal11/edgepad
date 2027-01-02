package me.akshitbansal.edgepad.link.net

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One data channel presented as a [Socket] so EDGL1 and the frame streams run unchanged over WebRTC.
 * One reader and one writer at a time; [close] never waits on either and wakes a blocked read or write.
 */
internal class ChannelSocket(
    private val channel: DataChannel,
    private val onClose: () -> Unit = {},
    private val clockNs: () -> Long = System::nanoTime,
) : Socket() {
    private val closed = AtomicBoolean(false)

    @Volatile private var readTimeoutMs = 0

    private val input = ChannelInput()
    private val output = ChannelOutput()

    override fun getInputStream(): InputStream = input

    override fun getOutputStream(): OutputStream = output

    override fun setSoTimeout(timeout: Int) {
        require(timeout >= 0) { "Read timeout must not be negative" }
        readTimeoutMs = timeout
    }

    override fun getSoTimeout(): Int = readTimeoutMs

    // SCTP data channels have no Nagle or TCP keep-alive switches; ICE/DTLS manages liveness.
    override fun setTcpNoDelay(on: Boolean) = Unit

    override fun setKeepAlive(on: Boolean) = Unit

    override fun isClosed(): Boolean = closed.get()

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                channel.close()
            } finally {
                onClose()
            }
        }
    }

    private inner class ChannelInput : InputStream() {
        private val readLock = Any()
        private val message = ByteArray(Rtc.MAX_MESSAGE)
        private val one = ByteArray(1)
        private var at = 0
        private var length = 0

        override fun read(): Int = if (read(one, 0, 1) == 1) one[0].toInt() and 0xFF else -1

        override fun read(
            buffer: ByteArray,
            offset: Int,
            count: Int,
        ): Int {
            checkBounds(buffer, offset, count)
            if (count == 0) return 0
            synchronized(readLock) {
                val start = clockNs()
                while (at == length) {
                    if (closed.get()) return -1
                    val timeout = readTimeoutMs
                    val step = nextWaitMs(timeout, start)
                    val got = channel.recv(message, 0, message.size, step)
                    if (got == Rtc.TIMEOUT) {
                        if (timeout > 0 && elapsedMs(start) >= timeout) {
                            throw SocketTimeoutException("Read timed out")
                        }
                        continue
                    }
                    if (got == Rtc.TOO_BIG) throw IOException("The direct connection sent a message that was too big")
                    if (got <= 0) return -1
                    at = 0
                    length = got
                }
                val take = minOf(count, length - at)
                message.copyInto(buffer, offset, at, at + take)
                at += take
                return take
            }
        }

        override fun close() = this@ChannelSocket.close()

        private fun nextWaitMs(
            timeout: Int,
            start: Long,
        ): Int {
            if (timeout == 0) return POLL_MS
            val left = timeout - elapsedMs(start)
            if (left <= 0) throw SocketTimeoutException("Read timed out")
            return minOf(left, POLL_MS.toLong()).toInt()
        }

        private fun elapsedMs(start: Long): Long = (clockNs() - start) / NANOS_PER_MS
    }

    private inner class ChannelOutput : OutputStream() {
        private val writeLock = Any()

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(
            buffer: ByteArray,
            offset: Int,
            count: Int,
        ) {
            checkBounds(buffer, offset, count)
            synchronized(writeLock) {
                if (closed.get()) throw IOException("The direct connection is closed")
                var pos = offset
                var left = count
                while (left > 0) {
                    val size = minOf(left, SEND_CHUNK)
                    if (channel.send(buffer, pos, size) != size) {
                        throw IOException("The direct connection is closed")
                    }
                    pos += size
                    left -= size
                }
            }
        }

        override fun flush() = Unit

        override fun close() = this@ChannelSocket.close()
    }

    companion object {
        const val SEND_CHUNK = 16_384

        // Polled in 1 s slices so the native 60 s cap never clips an infinite wait and close/timeout stay responsive.
        private const val POLL_MS = 1_000
        private const val NANOS_PER_MS = 1_000_000L

        private fun checkBounds(
            buffer: ByteArray,
            offset: Int,
            count: Int,
        ) {
            if (offset < 0 || count < 0 || count > buffer.size - offset) {
                throw IndexOutOfBoundsException("Buffer range out of bounds")
            }
        }
    }
}
