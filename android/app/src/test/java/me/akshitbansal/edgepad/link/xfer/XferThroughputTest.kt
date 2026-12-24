package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.net.SecureChannel
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import java.util.Random
import kotlin.concurrent.thread

/**
 * 200 MB from the phone's sender to its receiver through [BulkSocket] and the encrypted records over a loopback
 * socket. It logs MB/s (also into EDGEPAD_THROUGHPUT_LOG for CI) and asserts only a loose floor: machines vary.
 */
class XferThroughputTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun aFileCrossesTheEncryptedChannelAboveTheFloor() {
        val data = ByteArray(SIZE).also { Random(1).nextBytes(it) }
        val dest = folder.newFolder("dest")
        val store = Store(folder.newFolder("parts"), dest)
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val near = Socket(server.inetAddress, server.localPort)
        val far = server.accept()
        near.tcpNoDelay = true
        val prk = ByteArray(32) { it.toByte() }
        val phone = SecureChannel(near.getInputStream(), near.getOutputStream(), prk, isPhone = true)
        val laptop = SecureChannel(far.getInputStream(), far.getOutputStream(), prk, isPhone = false)

        val bulk =
            BulkSocket(
                host = InetAddress.getLoopbackAddress(),
                transport = Transport.WIFI,
                laptopId = ByteArray(0),
                keys = { error("never opened") },
                onFrame = {},
            )
        bulk.adopt(near, phone.output)
        val sender =
            XferSender(
                write = bulk.writer { error("the transfer socket broke") },
                transport = Transport.WIFI,
                lastInputMs = { Long.MIN_VALUE / 2 },
                ended = { false },
                flush = bulk::flush,
                onBulkSocket = { true },
                writeBulk = bulk::writeRaw,
            )
        val receiver = XferReceiver(store, { sender.take(it) }, runner = { it() })
        val reading =
            thread {
                val input = DataInputStream(laptop.input)
                try {
                    while (true) receiver.take(FrameCodec.read(input, "closed"))
                } catch (e: IOException) {
                    // The socket closed: the test is over.
                }
            }

        val began = System.nanoTime()
        val code = sender.send({ data.inputStream() }, "big.bin", SIZE.toLong(), 1)
        val seconds = (System.nanoTime() - began) / 1e9
        bulk.close()
        reading.join(10_000)
        far.close()
        server.close()

        assertEquals(XferCode.SAVED, code)
        assertEquals(SIZE.toLong(), File(dest, "big.bin").length())
        val speed = SIZE / 1e6 / seconds
        val line = String.format(Locale.ROOT, "throughput kotlin: %.1f MB/s", speed)
        println(line)
        System.getenv("EDGEPAD_THROUGHPUT_LOG")?.let { File(it).appendText(line + "\n") }
        assertTrue(line, speed > FLOOR_MB_PER_SECOND)
    }

    @Test
    fun anIdleSendOnTheTransferSocketNeverPauses() = assertEquals(0, pauses(lastInput = -10_000L))

    @Test
    fun freshInputPausesTheTransferSocketAfterEverySmallBatch() = assertEquals(1, pauses(lastInput = NOW))

    // The waits of a two-record file, the first of which ends the send.
    private fun pauses(lastInput: Long): Int {
        var waits = 0
        var replies: (Frame) -> Unit = {}
        val sender =
            XferSender(
                write = { replies(it) },
                transport = Transport.WIFI,
                lastInputMs = { lastInput },
                ended = { false },
                clock = { NOW },
                pause = {
                    waits++
                    false
                },
                onBulkSocket = { true },
                writeBulk = { _, _ -> },
            )
        replies = { frame ->
            if (frame is Frame.XferBegin) sender.take(Frame.XferStatus(frame.id, XferCode.READY.value, 0uL))
            if (frame is Frame.XferEnd) sender.take(Frame.XferStatus(frame.id, XferCode.SAVED.value, 0uL))
        }
        sender.send({ ByteArray(TWO_RECORDS).inputStream() }, "p.bin", TWO_RECORDS.toLong(), 1)
        return waits
    }

    @Test
    fun afterEndAPeriodicReportOfQueuedBytesDoesNotRewind() = assertEquals(1, ends(reported = PERIODIC))

    @Test
    fun afterEndAShortAnswerNearTheLastReportRewinds() = assertEquals(2, ends(reported = 1000L))

    // The ENDs sent for a file of 300 KiB whose first END is answered with PROGRESS at [reported].
    private fun ends(reported: Long): Int {
        var ends = 0
        var replies: (Frame) -> Unit = {}
        val sender =
            XferSender(
                write = { replies(it) },
                transport = Transport.WIFI,
                lastInputMs = { -10_000L },
                ended = { false },
                answerTimeoutMs = 200,
                clock = { NOW },
                onBulkSocket = { true },
                writeBulk = { _, _ -> },
            )
        replies = { frame ->
            if (frame is Frame.XferBegin) sender.take(Frame.XferStatus(frame.id, XferCode.READY.value, 0uL))
            if (frame is Frame.XferEnd) {
                ends++
                val code = if (ends == 1) XferCode.PROGRESS else XferCode.SAVED
                sender.take(Frame.XferStatus(frame.id, code.value, reported.toULong()))
            }
        }
        sender.send({ ByteArray(THREE_HUNDRED_KIB).inputStream() }, "p.bin", THREE_HUNDRED_KIB.toLong(), 1)
        return ends
    }

    private class Store(
        val parts: File,
        val dest: File,
    ) : XferStore {
        override fun freeBytes() = Long.MAX_VALUE

        override fun part(
            name: String,
            size: Long,
        ) = File(parts, "$name.$size.part")

        override fun purge(cutoffMs: Long) = Unit

        override fun publish(
            part: File,
            name: String,
            folder: String?,
        ): String {
            check(part.renameTo(File(dest, name)))
            return name
        }

        override fun folderTaken(name: String) = false
    }

    private companion object {
        const val SIZE = 200_000_000
        const val FLOOR_MB_PER_SECOND = 1.0
        const val NOW = 10_000L
        const val TWO_RECORDS = 32_000
        const val THREE_HUNDRED_KIB = 300 * 1024
        const val PERIODIC = 256L * 1024
    }
}
