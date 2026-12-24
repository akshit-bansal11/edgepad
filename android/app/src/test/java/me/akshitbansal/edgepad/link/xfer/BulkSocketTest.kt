package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class BulkSocketTest {
    @Test
    fun aSocketTheLaptopSendsOnIsNeverReplaced() {
        assertTrue(keepsSocket(open = true, fresh = false, sameHost = false, laptopSending = true))
        assertFalse(keepsSocket(open = false, fresh = true, sameHost = true, laptopSending = true))
        assertTrue(keepsSocket(open = true, fresh = true, sameHost = true, laptopSending = false))
        assertFalse(keepsSocket(open = true, fresh = true, sameHost = false, laptopSending = false))
        assertFalse(keepsSocket(open = true, fresh = false, sameHost = true, laptopSending = false))
    }

    @Test
    fun closeEndsAWriteThatIsStuckAndTheFrameGoesTheOtherWay() {
        val bulk =
            BulkSocket(
                host = InetAddress.getLoopbackAddress(),
                transport = Transport.WIFI,
                laptopId = ByteArray(0),
                keys = { error("never opened") },
                onFrame = {},
            )
        val open = Socket()
        val writing = CountDownLatch(1)
        // A laptop asleep: the write never returns until the socket is closed under it.
        val stuck =
            object : OutputStream() {
                override fun write(b: Int) {
                    writing.countDown()
                    while (!open.isClosed) Thread.sleep(5)
                    throw IOException("closed")
                }
            }
        bulk.adopt(open, stuck)
        val fallback = mutableListOf<Frame>()
        val frame = Frame.XferEnd(1, ByteArray(32))
        val sender = thread { bulk.writer { fallback += it }(frame) }
        writing.await(5, TimeUnit.SECONDS)

        bulk.close()
        sender.join(5_000)

        assertFalse(sender.isAlive)
        assertFalse(bulk.isOpen)
        assertEquals(listOf<Frame>(frame), fallback)
    }
}
