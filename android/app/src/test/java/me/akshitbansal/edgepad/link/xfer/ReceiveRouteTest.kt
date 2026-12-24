package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.net.SecureChannel
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** A file arriving at the phone over the second socket: what goes where, in what order, and the reader's merging. */
class ReceiveRouteTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val sent = CopyOnWriteArrayList<String>()
    private var open = false
    private var opens = 0
    private val secondWriter: (Frame) -> Unit = { sent += "second " + code(it) }

    // Statuses run in place, as the one status thread would run them: in order.
    private fun route(opening: Boolean = true) =
        ReceiveRoute(
            control = { sent += "control " + code(it) },
            second = { secondWriter.takeIf { open } },
            open = {
                opens++
                open = opening
                sent += "open"
            },
            post = { it.run() },
        )

    private fun code(frame: Frame) = XferCode.entries.first { it.value == (frame as Frame.XferStatus).status }.name

    private fun receiver(route: ReceiveRoute) =
        XferReceiver(
            XferThroughputTest.Store(folder.newFolder("parts"), folder.newFolder("dest")),
            route::reply,
            runner = { it() },
        )

    private fun take(
        route: ReceiveRoute,
        receiver: XferReceiver,
        frame: Frame,
    ) {
        route.beforeBegin(frame)
        receiver.take(frame)
    }

    @Test
    fun theSocketOpensBeforeReadyAndCarriesEveryLaterStatus() {
        val route = route()
        val receiver = receiver(route)
        take(route, receiver, Frame.XferBegin(1, 3uL, "a.txt"))
        receiver.pause()
        receiver.resume()
        take(route, receiver, Frame.XferChunk(1, 0uL, byteArrayOf(1, 2, 3)))
        take(route, receiver, Frame.XferEnd(1, sha(byteArrayOf(1, 2, 3))))

        // SAVED is on the control link: a second socket that dies with it undelivered loses nothing.
        val expected = listOf("open", "second READY", "second PAUSED", "second RESUME", "second READY", "control SAVED")
        assertEquals(expected, sent)
        assertEquals(1, opens)
    }

    @Test
    fun aSocketThatWillNotOpenLeavesTheTransferOnTheControlLink() {
        val route = route(opening = false)
        val receiver = receiver(route)
        take(route, receiver, Frame.XferBegin(1, 3uL, "a.txt"))
        receiver.cancel()

        assertEquals(listOf("open", "control READY", "control CANCELLED"), sent)
    }

    @Test
    fun aSocketThatBreaksSaysWhereItStandsOnTheControlLinkAndTheFileStillArrives() {
        val route = route()
        val receiver = receiver(route)
        take(route, receiver, Frame.XferBegin(1, 4uL, "a.bin"))
        take(route, receiver, Frame.XferChunk(1, 0uL, byteArrayOf(1, 2)))
        open = false
        receiver.report()
        take(route, receiver, Frame.XferChunk(1, 2uL, byteArrayOf(3, 4)))
        take(route, receiver, Frame.XferEnd(1, sha(byteArrayOf(1, 2, 3, 4))))

        assertEquals(listOf("open", "second READY", "control PROGRESS", "control SAVED"), sent)
    }

    @Test
    fun aBlockedSocketNeverHoldsTheThreadThatSaysAStatus() {
        val release = CountDownLatch(1)
        val written = CopyOnWriteArrayList<Int>()
        val done = CountDownLatch(2)
        val route =
            ReceiveRoute(
                control = {},
                second = {
                    { frame ->
                        release.await()
                        written += (frame as Frame.XferStatus).status
                        done.countDown()
                    }
                },
                open = {},
            )
        val said =
            thread {
                route.reply(Frame.XferStatus(1, XferCode.READY.value, 0uL))
                route.reply(Frame.XferStatus(1, XferCode.PROGRESS.value, 1uL))
            }
        said.join(WAIT_MS)
        assertTrue(!said.isAlive)
        release.countDown()
        assertTrue(done.await(WAIT_MS, TimeUnit.MILLISECONDS))
        assertEquals(listOf(XferCode.READY.value, XferCode.PROGRESS.value), written)
    }

    @Test
    fun consecutiveChunksComeOutAsOneHoweverTheBytesArrive() {
        val data = ByteArray(1_000) { it.toByte() }
        val bytes = ByteArrayOutputStream()
        for (at in data.indices step 247) {
            val part = data.copyOfRange(at, minOf(at + 247, data.size))
            bytes.write(FrameCodec.encode(Frame.XferChunk(1, at.toULong(), part)))
        }
        // A gap ends the run, and any other frame comes through as it is.
        bytes.write(FrameCodec.encode(Frame.XferChunk(1, 5_000uL, byteArrayOf(9))))
        bytes.write(FrameCodec.encode(Frame.XferEnd(1, ByteArray(32))))

        val whole = ChunkReader(ByteArrayInputStream(bytes.toByteArray()))
        val first = whole.read() as Frame.XferChunk
        assertArrayEquals(data, first.data)
        assertEquals(5_000uL, (whole.read() as Frame.XferChunk).offset)
        assertTrue(whole.read() is Frame.XferEnd)

        // Seven bytes a read: every frame is split, and nothing is lost or reordered.
        val slow = ChunkReader(trickle(ByteArrayInputStream(bytes.toByteArray())))
        val got = ByteArrayOutputStream()
        while (got.size() < data.size) got.write((slow.read() as Frame.XferChunk).data)
        assertArrayEquals(data, got.toByteArray())
    }

    /**
     * 100 MB of 247-byte chunks from the laptop's end of the encrypted records into the phone's receiver, read a frame
     * at a time (what the control link does, without its 1.6 MB/s pace) and by [ChunkReader].
     */
    @Test
    fun theReceiveSideIsFasterReadBig() {
        val each = measure(::byFrame)
        val big = measure(::readBig)
        val format = "throughput kotlin receive: %.1f MB/s by frame, %.1f MB/s read big"
        val line = String.format(Locale.ROOT, format, each, big)
        println(line)
        System.getenv("EDGEPAD_THROUGHPUT_LOG")?.let { File(it).appendText(line + "\n") }
        assertTrue(line, big > 1.0)
    }

    private fun byFrame(input: InputStream): () -> Frame {
        val data = DataInputStream(input)
        return { FrameCodec.read(data, "closed") }
    }

    private fun readBig(input: InputStream): () -> Frame = ChunkReader(input)::read

    private fun measure(reading: (InputStream) -> () -> Frame): Double {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val near = Socket(server.inetAddress, server.localPort)
        val far = server.accept()
        // A writer that died fails the test instead of hanging it.
        near.soTimeout = WAIT_MS.toInt()
        val prk = ByteArray(32) { it.toByte() }
        val laptop = SecureChannel(far.getInputStream(), far.getOutputStream(), prk, isPhone = false)
        val phone = SecureChannel(near.getInputStream(), near.getOutputStream(), prk, isPhone = true)
        val data = ByteArray(SIZE)
        var saved = false
        val receiver =
            XferReceiver(
                XferThroughputTest.Store(folder.newFolder(), folder.newFolder()),
                { saved = saved || it.status == XferCode.SAVED.value },
                runner = { it() },
            )
        receiver.take(Frame.XferBegin(1, SIZE.toULong(), "big.bin"))
        val writing =
            thread {
                val batch = ByteArray(BATCH * FrameCodec.MAX_FRAME_LENGTH)
                var at = 0
                while (at < SIZE) {
                    var length = 0
                    var chunk = 0
                    while (chunk < BATCH && at < SIZE) {
                        val count = minOf(FrameCodec.MAX_XFER_CHUNK_BYTES, SIZE - at)
                        length = FrameCodec.putXferChunk(batch, length, 1, at.toLong(), data, at, count)
                        at += count
                        chunk++
                    }
                    laptop.output.write(batch, 0, length)
                }
                laptop.output.write(FrameCodec.encode(Frame.XferEnd(1, sha(data))))
                laptop.output.flush()
            }
        val next = reading(phone.input)
        val began = System.nanoTime()
        try {
            while (!saved) receiver.take(next())
        } catch (e: EOFException) {
            // The connection ended first; the assert below says whether the file was whole.
        }
        val seconds = (System.nanoTime() - began) / 1e9
        writing.join(WAIT_MS)
        near.close()
        far.close()
        server.close()
        assertTrue(saved)
        return SIZE / 1e6 / seconds
    }

    private fun trickle(input: InputStream): InputStream =
        object : FilterInputStream(input) {
            override fun read(
                b: ByteArray,
                off: Int,
                len: Int,
            ) = super.read(b, off, minOf(len, 7))
        }

    private fun sha(data: ByteArray) = MessageDigest.getInstance("SHA-256").digest(data)

    private companion object {
        const val SIZE = 100_000_000
        const val BATCH = 254
        const val WAIT_MS = 30_000L
    }
}
