package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeLink
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeScheduler
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.Recorder
import me.akshitbansal.edgepad.protocol.StreamKind
import me.akshitbansal.edgepad.protocol.StreamState
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamAsksTest {
    private class Phone : StreamAsks.Host {
        val answers = HashMap<String, Boolean>()
        var isLocked = false
        var isVisible = true
        var inBackground = false
        var hasPermission = true
        var opens = true
        var shareOwner: String? = null
        val done = ArrayList<String>()
        val said = ArrayList<String>()
        val timers = ArrayList<() -> Unit>()

        override fun consent(id: String) = answers[id]

        override fun remember(
            id: String,
            name: String,
            allow: Boolean,
        ) {
            answers[id] = allow
        }

        override fun forget(id: String) {
            answers.remove(id)
        }

        override fun locked() = isLocked

        override fun visible() = isVisible

        override fun background() = inBackground

        override fun permitted() = hasPermission

        override fun askConsent(peer: StreamAsks.Peer) {
            done.add("consent?")
        }

        override fun dismissConsent() = Unit

        override fun askPermission() {
            done.add("permission?")
        }

        override fun askCapture(id: String) {
            done.add("capture?")
        }

        override fun sharingWith() = shareOwner

        override fun stopShare() {
            done.add("unshare")
            shareOwner = null
        }

        override fun notify(
            peer: StreamAsks.Peer,
            kind: StreamKind,
        ) {
            done.add("notice")
        }

        override fun clearNotice(kind: StreamKind) = Unit

        override fun openCamera(
            id: String,
            front: Boolean,
        ): Boolean {
            done.add(if (front) "open front" else "open back")
            return opens
        }

        override fun flipCamera(front: Boolean) {
            done.add("flip")
        }

        override fun closeCamera() {
            done.add("close")
        }

        override fun after(
            ms: Long,
            block: () -> Unit,
        ) {
            timers.add(block)
        }

        override fun report(
            id: String,
            text: String,
        ) {
            said.add(text)
        }
    }

    private val phone = Phone()
    private val asks = StreamAsks(phone)
    private val laptop = StreamAsks.Peer("a", "Laptop", trusted = true)
    private val other = StreamAsks.Peer("b", "Other", trusted = true)

    private fun start(peer: StreamAsks.Peer = laptop) = asks.asked(peer, "camera/start/front")

    private fun live() {
        phone.answers[laptop.id] = true
        start()
        asks.cameraLive()
    }

    @Test
    fun theFirstRequestAsksAndAYesIsKept() {
        start()
        start()
        assertEquals(listOf("consent?"), phone.done)
        assertEquals("camera/asking", phone.said.last())
        asks.consented(laptop, true)
        asks.cameraLive()
        assertEquals(true, phone.answers[laptop.id])
        assertEquals(listOf("consent?", "open front"), phone.done)
        assertEquals("camera/live", phone.said.last())
    }

    @Test
    fun aNoIsNotAskedAgainUntilItIsChanged() {
        start()
        asks.consented(laptop, false)
        phone.done.clear()
        start()
        assertEquals("camera/denied", phone.said.last())
        assertEquals(emptyList<String>(), phone.done)
        asks.consentChanged(laptop.id, laptop.name, true)
        start()
        assertEquals(listOf("open front"), phone.done)
    }

    @Test
    fun takingTheYesBackStopsTheCamera() {
        live()
        asks.consentChanged(laptop.id, laptop.name, false)
        assertEquals("camera/denied", phone.said.last())
        assertEquals("close", phone.done.last())
    }

    @Test
    fun aForgottenLaptopIsAskedAboutAfresh() {
        live()
        asks.forgotten(laptop.id)
        assertNull(phone.answers[laptop.id])
        assertEquals("close", phone.done.last())
        phone.done.clear()
        start()
        assertEquals(listOf("consent?"), phone.done)
    }

    @Test
    fun anUntrustedLinkGetsNothing() {
        asks.asked(StreamAsks.Peer("a", "Laptop", trusted = false), "camera/start/back")
        asks.asked(StreamAsks.Peer("a", "Laptop", trusted = false), "screen/start")
        assertEquals(emptyList<String>(), phone.done)
        assertEquals(listOf("camera/denied", "screen/denied"), phone.said)
    }

    @Test
    fun aBluetoothLinkIsNotTrustedByTheManager() {
        val made = ArrayList<FakeLink>()
        val manager =
            LaptopConnections(
                { target, events -> FakeLink(target, events).also { made.add(it) } },
                FakeScheduler(),
                Recorder(),
                asks = asks,
            )
        val target = Target.Network(ByteArray(16) { 1 }, "Laptop", emptyList(), 47321)
        manager.connect(target, "Laptop", Transport.BLUETOOTH)
        made.last().accept()
        made.last().events.onFrame(TextKind.STREAM_ASK.frame("camera/start/front"))
        assertEquals(emptyList<String>(), phone.done)
    }

    @Test
    fun nothingStartsOnALockedPhoneAndALockStopsTheCamera() {
        phone.isLocked = true
        start()
        assertEquals(listOf("camera/locked"), phone.said)
        assertEquals(emptyList<String>(), phone.done)
        phone.isLocked = false
        live()
        asks.phoneLocked()
        assertEquals("camera/locked", phone.said.last())
        assertEquals("close", phone.done.last())
    }

    @Test
    fun theLaptopTheNotificationTheLinkAndLeavingEachStopIt() {
        live()
        asks.asked(laptop, "camera/stop")
        assertEquals("camera/off", phone.said.last())
        live()
        asks.stopCamera()
        assertEquals("camera/off", phone.said.last())
        live()
        val told = phone.said.size
        asks.gone(laptop.id)
        assertEquals(told, phone.said.size)
        live()
        asks.hidden()
        assertEquals("camera/off", phone.said.last())
        assertEquals(4, phone.done.count { it == "close" })
    }

    @Test
    fun aCameraAllowedInTheBackgroundOutlivesLeavingAndStartsFromThere() {
        phone.inBackground = true
        live()
        asks.hidden()
        assertEquals("camera/live", phone.said.last())
        asks.asked(laptop, "camera/stop")
        phone.isVisible = false
        start()
        assertEquals("camera/starting", phone.said.last())
    }

    @Test
    fun outOfSightItNotifiesOnceAndGivesUpAfterAMinute() {
        phone.answers[laptop.id] = true
        phone.isVisible = false
        start()
        start()
        assertEquals(listOf("notice"), phone.done)
        phone.timers.single()()
        assertEquals("camera/off", phone.said.last())
    }

    @Test
    fun theTappedNotificationStartsIt() {
        phone.answers[laptop.id] = true
        phone.isVisible = false
        start()
        phone.isVisible = true
        asks.shown()
        assertEquals("open front", phone.done.last())
    }

    @Test
    fun androidsRefusalOfTheCameraIsADenial() {
        phone.answers[laptop.id] = true
        phone.hasPermission = false
        start()
        asks.permissionAnswered(false)
        assertEquals("camera/denied", phone.said.last())
    }

    @Test
    fun fastRepeatsOpenOneCameraAndAnotherLaptopIsRefused() {
        phone.answers[laptop.id] = true
        phone.answers[other.id] = true
        start()
        start()
        asks.asked(laptop, "camera/start/back")
        start(other)
        assertEquals(listOf("open front", "flip"), phone.done)
        assertEquals("camera/error", phone.said.last())
        asks.asked(laptop, "camera/stop")
        start()
        assertEquals(listOf("open front", "flip", "close", "open front"), phone.done)
    }

    @Test
    fun aCameraThatWillNotOpenIsAnError() {
        phone.answers[laptop.id] = true
        phone.opens = false
        start()
        assertEquals("camera/error", phone.said.last())
    }

    @Test
    fun theScreenIsAskedEveryTime() {
        repeat(2) {
            asks.asked(laptop, "screen/start")
            asks.asked(laptop, "screen/start")
            asks.captureAnswered(laptop.id, true)
            phone.shareOwner = laptop.id
            asks.shareStarted(laptop.id)
            assertEquals("screen/live", phone.said.last())
            asks.asked(laptop, "screen/stop")
            assertEquals("screen/off", phone.said.last())
        }
        assertEquals(listOf("capture?", "unshare", "capture?", "unshare"), phone.done)
        assertEquals(StreamState.OFF.of(StreamKind.SCREEN), phone.said.last())
    }
}
