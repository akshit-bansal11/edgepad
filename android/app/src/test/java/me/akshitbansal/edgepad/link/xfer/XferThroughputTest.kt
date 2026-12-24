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
                lastInputMs = { -10_000L },
                ended = { false },
                flush = bulk::flush,
                onBulkSocket = { true },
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
    }
}
