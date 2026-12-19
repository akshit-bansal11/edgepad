package me.akshitbansal.edgepad.hid

import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidProfileTest {
    private class FakePort : HidProfile.Port {
        var events: HidProfile.Events? = null
        val sent = mutableListOf<Pair<String, Int>>()
        val disconnected = mutableListOf<String>()
        var unregistered = false
        var closed = false

        override fun register(events: HidProfile.Events): Boolean {
            this.events = events
            return true
        }

        override fun connect(host: String) = Unit

        override fun disconnect(host: String) {
            disconnected += host
        }

        override fun send(
            host: String,
            id: Int,
            report: ByteArray,
        ) {
            sent += host to id
        }

        override fun name(host: String): String? = null

        override fun unregister() {
            unregistered = true
        }

        override fun close() {
            closed = true
        }
    }

    private fun connected(port: FakePort): HidProfile {
        val profile = HidProfile(port) {}
        assertTrue(profile.start())
        port.events?.onRegistered(true)
        port.events?.onConnection("A", true)
        return profile
    }

    @Test
    fun leavingThePageUnregistersAndLetsGoOfTheProfile() {
        val port = FakePort()
        connected(port).close()
        assertTrue(port.unregistered)
        assertTrue(port.closed)
    }

    @Test
    fun nothingIsSentAfterClose() {
        val port = FakePort()
        val profile = connected(port)
        profile.close()
        profile.pointer(Frame.Move(5, 5))
        profile.media(HidReports.MUTE)
        assertEquals(emptyList<Pair<String, Int>>(), port.sent)
    }

    @Test
    fun nothingIsSentBeforeAHostConnects() {
        val port = FakePort()
        val profile = HidProfile(port) {}
        profile.start()
        profile.pointer(Frame.Move(5, 5))
        assertEquals(emptyList<Pair<String, Int>>(), port.sent)
    }

    @Test
    fun aSecondHostIsDisconnectedAndGetsNothing() {
        val port = FakePort()
        val profile = connected(port)
        port.events?.onConnection("B", true)
        assertEquals(listOf("B"), port.disconnected)
        profile.media(HidReports.PLAY_PAUSE)
        assertEquals(listOf("A" to HidReports.CONSUMER, "A" to HidReports.CONSUMER), port.sent)
    }

    @Test
    fun aBigMoveIsSplitIntoReports() {
        val port = FakePort()
        connected(port).pointer(Frame.Move(300, 0))
        assertEquals(3, port.sent.size)
    }
}
