package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeLink
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeScheduler
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.Recorder
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/** CONTROL 15 AUTO_LOCK from the manager, and the ACTION 16 GOODBYE a link the phone ends writes before it closes. */
class AutoLockTest {
    private val made = ArrayList<FakeLink>()
    private val manager =
        LaptopConnections(
            { target, events, _ -> FakeLink(target, events).also { made.add(it) } },
            FakeScheduler(),
            Recorder(),
        ).apply {
            foreground = true
            reconnect = true
        }

    private fun up(n: Int): FakeLink {
        val target = Target.Network(ByteArray(16) { n.toByte() }, "Laptop $n", emptyList(), 47321)
        manager.connect(target, "Laptop $n", Transport.WIFI)
        return made.last().also { it.accept() }
    }

    private fun FakeLink.features(text: String) = events.onFrame(TextKind.FEATURES.frame(text))

    private fun FakeLink.autoLocks() = sent.filter { it is Frame.SetValue && it.control == ControlId.AUTO_LOCK.id }

    @Test
    fun switchOnSendsOneAfterTheLaptopNamesAutolock() {
        manager.autoLock = true
        val link = up(1)
        link.features("autolock")
        assertEquals(listOf(ControlId.AUTO_LOCK.set(1)), link.autoLocks())
    }

    @Test
    fun switchOffSendsZeroToALaptopThatNamesAutolock() {
        val link = up(1)
        link.features("autolock")
        manager.autoLock = true
        manager.autoLock = false
        val expected = listOf(0, 1, 0).map(ControlId.AUTO_LOCK::set)
        assertEquals(expected, link.autoLocks())
    }

    @Test
    fun aLaptopThatDoesNotNameAutolockHearsNothing() {
        manager.autoLock = true
        val link = up(1)
        link.features("wake")
        manager.autoLock = false
        assertTrue(link.autoLocks().isEmpty())
    }

    @Test
    fun everyEndThePhoneChoosesIsEndedAndALossIsNot() {
        val a = up(1)
        manager.disconnect(manager.laptops.first().id)
        assertEquals(LaptopLink.Cause.ENDED, a.closedWith)
        val b = up(2)
        val c = up(3)
        manager.disconnectAll()
        assertEquals(LaptopLink.Cause.ENDED, b.closedWith)
        assertEquals(LaptopLink.Cause.ENDED, c.closedWith)
        val d = up(4)
        manager.closeAll(LaptopLink.Cause.ENDED)
        assertEquals(LaptopLink.Cause.ENDED, d.closedWith)
        val e = up(5)
        manager.shutDown()
        assertEquals(LaptopLink.Cause.ENDED, e.closedWith)
        val lost = up(6)
        lost.drop()
        assertEquals(LaptopLink.Cause.LOST, lost.closedWith)
    }

    @Test
    fun goodbyeIsWrittenOnceTheWriterHasStopped() {
        val output = ByteArrayOutputStream()
        val writer = thread { output.write(1) }
        assertTrue(sayGoodbye(writer, output))
        val goodbye = FrameCodec.encode(ActionId.GOODBYE.frame())
        assertArrayEquals(byteArrayOf(1) + goodbye, output.toByteArray())
    }

    @Test
    fun aWriterStuckPastTheBoundGetsNoGoodbye() {
        val stuck = CountDownLatch(1)
        val writer = thread { stuck.await() }
        val output = ByteArrayOutputStream()
        assertFalse(sayGoodbye(writer, output))
        assertEquals(0, output.size())
        stuck.countDown()
    }
}
