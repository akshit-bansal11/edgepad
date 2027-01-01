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
        var displayOn = true
        var notices = true
        var switchOn = true
        val peers = HashMap<String, StreamAsks.Peer>()
        var onShowCamera: () -> Unit = {}
        var code = 0
        var resumed = false
        var clock: Scheduler? = null
        var lookUp: ((String) -> StreamAsks.Peer?)? = null
        var isVisible = true
        var inBackground = false
        var hasPermission = true
        var opens = true
        var shareOwner: String? = null
        val done = ArrayList<String>()
        val said = ArrayList<String>()
        val timers = ArrayList<() -> Unit>()

        override fun cameraOn() = switchOn

        override fun allowed(id: String) = answers[id] == true

        override fun remember(
            id: String,
            name: String,
        ) {
            answers[id] = true
        }

        override fun forget(id: String) {
            answers.remove(id)
        }

        override fun peer(id: String) = lookUp?.invoke(id) ?: peers[id]

        override fun ready() = !isLocked && displayOn

        override fun askShow(peer: StreamAsks.Peer) {
            done.add("show?")
        }

        override fun dismissShow() = Unit

        override fun canShowCamera() = notices

        override fun showCamera(name: String) {
            done.add("notify use")
            onShowCamera()
        }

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

        override fun askCapture(code: Int) {
            this.code = code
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
            resumed: Boolean,
        ): Boolean {
            this.resumed = resumed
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
            val clock = clock
            if (clock == null) timers.add(block) else clock.after(ms, block)
        }

        var awake = false
        var changes = 0

        override fun stayAwake(ms: Long) {
            awake = true
        }

        override fun sleep() {
            awake = false
        }

        override fun cameraChanged() {
            changes++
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
    private val link = Any()
    private val laptop = StreamAsks.Peer("a", "Laptop", trusted = true, link = link)
    private val other = StreamAsks.Peer("b", "Other", trusted = true, link = Any())

    init {
        phone.peers[laptop.id] = laptop
        phone.peers[other.id] = other
    }

    private fun opened() = phone.done.filter { it.startsWith("open") || it == "close" || it == "flip" }

    private fun screenAsked(peer: StreamAsks.Peer = laptop): Int {
        asks.asked(peer, "screen/start")
        asks.showAnswered(peer.id, true)
        return phone.code
    }

    private fun start(peer: StreamAsks.Peer = laptop) = asks.asked(peer, "camera/start/front")

    private fun live() {
        phone.answers[laptop.id] = true
        start()
        asks.cameraLive()
    }

    @Test
    fun withTheCameraSwitchOffEveryLaptopIsTurnedDownUnasked() {
        phone.switchOn = false
        phone.answers[laptop.id] = true
        start()
        assertEquals("camera/denied", phone.said.last())
        start(other)
        assertEquals("camera/denied", phone.said.last())
        assertEquals(emptyList<String>(), phone.done)
    }

    @Test
    fun switchingTheCameraOffStopsARunningOneAndTellsTheLaptop() {
        live()
        phone.switchOn = false
        asks.switchedOff()
        assertEquals("close", phone.done.last())
        assertEquals("camera/denied", phone.said.last())
        assertEquals(false, asks.holdsLink)
        assertEquals(true, phone.answers[laptop.id])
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
        assertEquals(listOf("consent?", "notify use", "open front"), phone.done)
        assertEquals("camera/live", phone.said.last())
    }

    @Test
    fun aNoStoresNothingAndTheNextRequestAsksAgain() {
        start()
        asks.consented(laptop, false)
        assertEquals("camera/denied", phone.said.last())
        assertNull(phone.answers[laptop.id])
        val timer = phone.timers[0]
        timer()
        phone.done.clear()
        start()
        assertEquals(listOf("consent?"), phone.done)
    }

    @Test
    fun closingTheQuestionIsANo() {
        start()
        asks.consentDismissed()
        assertEquals("camera/denied", phone.said.last())
        assertNull(phone.answers[laptop.id])
    }

    @Test
    fun rightAfterANoThatLaptopAloneIsTurnedDownUnasked() {
        start()
        asks.consented(laptop, false)
        phone.done.clear()
        start()
        assertEquals("camera/denied", phone.said.last())
        assertEquals(emptyList<String>(), phone.done)
        start(other)
        assertEquals(listOf("consent?"), phone.done)
    }

    @Test
    fun switchedOffInTheSettingsItAsksNextTimeAndOnAgainItAllows() {
        phone.answers[laptop.id] = true
        asks.consentChanged(laptop.id, laptop.name, false)
        assertNull(phone.answers[laptop.id])
        start()
        assertEquals(listOf("consent?"), phone.done)
        asks.consentChanged(laptop.id, laptop.name, true)
        assertEquals(true, phone.answers[laptop.id])
    }

    @Test
    fun outOfSightTheNotificationComesFirstTimeAndAfterANoAndItsTapAsks() {
        repeat(2) {
            phone.isVisible = false
            phone.done.clear()
            start()
            assertEquals(listOf("notice"), phone.done)
            phone.isVisible = true
            asks.shown()
            assertEquals(listOf("notice", "consent?"), phone.done)
            asks.consented(laptop, false)
            val timer = phone.timers[phone.timers.lastIndex]
            timer()
        }
    }

    @Test
    fun takingTheYesBackStopsTheCamera() {
        live()
        asks.consentChanged(laptop.id, laptop.name, false)
        assertEquals("camera/denied", phone.said.last())
        assertEquals("close", phone.done.last())
    }

    @Test
    fun stopOnThePhoneTakesTheYesBackAndTheNextRequestAsks() {
        live()
        asks.stopCamera()
        assertNull(phone.answers[laptop.id])
        phone.done.clear()
        // Straight back, as a video program restarting its stream makes the laptop ask.
        start()
        assertEquals("camera/denied", phone.said.last())
        assertEquals(emptyList<String>(), phone.done)
        val timer = phone.timers[phone.timers.lastIndex]
        timer()
        start()
        assertEquals(listOf("consent?"), phone.done)
    }

    @Test
    fun stopWhileTheLinkIsDownHoldsWhenTheLaptopComesBack() {
        live()
        asks.lost(laptop.id)
        asks.stopCamera()
        phone.done.clear()
        asks.back(laptop.id)
        start()
        assertEquals("camera/denied", phone.said.last())
        assertEquals(emptyList<String>(), phone.done)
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
                { target, events, _ -> FakeLink(target, events).also { made.add(it) } },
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
        val timer = phone.timers.single()
        timer()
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
        assertEquals(listOf("open front", "flip"), opened())
        assertEquals("camera/error", phone.said.last())
        asks.asked(laptop, "camera/stop")
        start()
        assertEquals(listOf("open front", "flip", "close", "open front"), opened())
    }

    @Test
    fun aCameraThatWillNotOpenIsAnError() {
        phone.answers[laptop.id] = true
        phone.opens = false
        start()
        assertEquals("camera/error", phone.said.last())
    }

    @Test
    fun nothingStartsOnALockedPhoneOrWithTheDisplayOff() {
        phone.isLocked = true
        start()
        phone.isLocked = false
        // Off, and the keyguard not yet up.
        phone.displayOn = false
        start()
        asks.asked(laptop, "screen/start")
        assertEquals(listOf("camera/locked", "camera/locked", "screen/locked"), phone.said)
        assertEquals(emptyList<String>(), phone.done)
    }

    @Test
    fun theDisplayGoingOffBetweenTheCheckAndTheOpeningOpensNothing() {
        phone.answers[laptop.id] = true
        phone.onShowCamera = { phone.displayOn = false }
        start()
        assertEquals("camera/locked", phone.said.last())
        assertEquals(listOf("close"), opened())
    }

    @Test
    fun aRunningCameraGoesOnBehindTheLockButCannotBeTurnedOrRestarted() {
        live()
        phone.displayOn = false
        phone.isLocked = true
        asks.displayOff()
        asks.hidden()
        assertEquals("camera/off", phone.said.last())
        phone.displayOn = true
        phone.isLocked = false
        phone.inBackground = true
        live()
        phone.isLocked = true
        asks.displayOff()
        asks.hidden()
        asks.asked(laptop, "camera/start/back")
        assertEquals("camera/live", phone.said.last())
        assertEquals("open front", opened().last())
        asks.asked(laptop, "camera/stop")
        start()
        assertEquals("camera/locked", phone.said.last())
    }

    @Test
    fun theDisplayGoingOffStopsACameraStillStarting() {
        phone.answers[laptop.id] = true
        start()
        asks.displayOff()
        assertEquals("camera/locked", phone.said.last())
    }

    @Test
    fun aLostLinkKeepsTheCameraTenSecondsWithItClosed() {
        live()
        asks.lost(laptop.id)
        assertEquals("close", opened().last())
        phone.isLocked = true
        asks.back(laptop.id)
        asks.cameraLive()
        assertEquals(true, phone.resumed)
        assertEquals("camera/live", phone.said.last())
        asks.lost(laptop.id)
        val timer = phone.timers[phone.timers.lastIndex]
        timer()
        phone.done.clear()
        asks.back(laptop.id)
        assertEquals(emptyList<String>(), phone.done)
    }

    @Test
    fun aCameraNeverLiveDoesNotWaitForALostLink() {
        phone.answers[laptop.id] = true
        start()
        asks.lost(laptop.id)
        phone.done.clear()
        asks.back(laptop.id)
        assertEquals(emptyList<String>(), phone.done)
    }

    @Test
    fun noCameraWithoutItsNotification() {
        phone.answers[laptop.id] = true
        phone.notices = false
        start()
        assertEquals(listOf("camera/error"), phone.said)
        assertEquals(listOf("close"), phone.done)
    }

    @Test
    fun blockingTheNotificationStopsTheCamera() {
        live()
        asks.noticesChanged()
        assertEquals("camera/live", phone.said.last())
        phone.notices = false
        asks.noticesChanged()
        assertEquals("camera/off", phone.said.last())
        assertEquals("close", phone.done.last())
    }

    @Test
    fun aSwipedNotificationComesBackWhileTheCameraRuns() {
        live()
        phone.done.clear()
        asks.noticeSwiped()
        assertEquals(listOf("notify use"), phone.done)
        asks.stopCamera()
        phone.done.clear()
        asks.noticeSwiped()
        assertEquals(emptyList<String>(), phone.done)
    }

    @Test
    fun theScreenIsShownAndThenAskedByAndroidEveryTime() {
        repeat(2) {
            val code = screenAsked()
            assertEquals(laptop, asks.captured(code, true))
            phone.shareOwner = laptop.id
            asks.shareStarted(laptop.id)
            assertEquals("screen/live", phone.said.last())
            asks.asked(laptop, "screen/stop")
            assertEquals("screen/off", phone.said.last())
        }
        assertEquals(listOf("show?", "capture?", "unshare", "show?", "capture?", "unshare"), phone.done)
    }

    @Test
    fun dontShowNeverReachesAndroidsQuestion() {
        asks.asked(laptop, "screen/start")
        asks.showAnswered(laptop.id, false)
        assertEquals("screen/denied", phone.said.last())
        assertEquals(listOf("show?"), phone.done)
    }

    @Test
    fun dontShowHoldsTheScreenOffForAWhileAndNotTheCamera() {
        asks.asked(laptop, "screen/start")
        asks.showAnswered(laptop.id, false)
        asks.asked(laptop, "screen/start")
        assertEquals("screen/denied", phone.said.last())
        start()
        assertEquals(listOf("show?", "consent?"), phone.done)
        phone.timers.toList().forEach { it() }
        asks.asked(laptop, "screen/start")
        assertEquals(listOf("show?", "consent?", "show?"), phone.done)
    }

    @Test
    fun aSecondLaptopIsRefusedAndTheAnswerStaysWithTheFirst() {
        val code = screenAsked()
        asks.asked(other, "screen/start")
        assertEquals("screen/error", phone.said.last())
        assertEquals(laptop, asks.captured(code, true))
    }

    @Test
    fun anAnswerNeverMovesToTheNextLaptopThatAsks() {
        val first = screenAsked()
        asks.asked(laptop, "screen/stop")
        val second = screenAsked(other)
        assertNull(asks.captured(first, true))
        assertEquals(other, asks.captured(second, true))
        assertNull(asks.captured(second, true))
    }

    @Test
    fun thePhonesOwnButtonAndALaptopsRequestTakeTurns() {
        assertEquals(true, asks.shareTapped(laptop))
        val code = phone.code
        assertEquals(listOf("capture?"), phone.done)
        asks.asked(other, "screen/start")
        assertEquals(listOf("screen/error"), phone.said)
        assertEquals(laptop, asks.captured(code, true))
        screenAsked(other)
        assertEquals(false, asks.shareTapped(laptop))
    }

    @Test
    fun aLateAnswerIsThrownAway() {
        val code = screenAsked()
        val timer = phone.timers[0]
        timer()
        assertEquals("screen/off", phone.said.last())
        assertNull(asks.captured(code, true))
    }

    @Test
    fun forgettingOrLosingTheLaptopDuringTheQuestionThrowsTheAnswerAway() {
        val forgotten = screenAsked()
        asks.forgotten(laptop.id)
        assertNull(asks.captured(forgotten, true))
        val dropped = screenAsked()
        asks.lost(laptop.id)
        assertNull(asks.captured(dropped, true))
        val replaced = screenAsked()
        phone.peers[laptop.id] = laptop.copy(link = Any())
        assertNull(asks.captured(replaced, true))
        assertEquals("screen/off", phone.said.last())
    }

    @Test
    fun aRebuiltScreenKeepsTheRequestWithItsOwnLaptop() {
        val code = screenAsked()
        asks.rebuilt()
        asks.shown()
        assertEquals(code, phone.code)
        assertEquals(laptop, asks.captured(code, true))
    }

    /** The manager and the controller together, with a camera already live over the network. */
    private inner class Rig {
        val made = ArrayList<FakeLink>()
        val clock = FakeScheduler()
        val manager =
            LaptopConnections(
                { target, events, _ -> FakeLink(target, events).also { made.add(it) } },
                clock,
                Recorder(),
                asks = asks,
            )
        val target = Target.Network(ByteArray(16) { 1 }, "Laptop", emptyList(), 47321)

        init {
            // In front of the person, so that a lost link is retried.
            manager.foreground = true
            phone.clock = clock
            phone.lookUp = { id -> manager.laptops.firstOrNull { it.id == id }?.let(::streamPeer) }
            phone.answers[target.key] = true
            connect()
            ask()
            asks.cameraLive()
        }

        fun connect(to: Target = target) {
            manager.connect(to, "Laptop", Transport.WIFI)
            made.last().accept()
        }

        fun ask() = made.last().events.onFrame(TextKind.STREAM_ASK.frame("camera/start/front"))

        fun comeBackAfter(ms: Long) {
            clock.advance(ms)
            manager.retryNow(target.key)
            made.last().accept()
        }

        fun cameras() = phone.done.count { it.startsWith("open") }
    }

    @Test
    fun anAccidentalLossGoesOnAfterFiveSeconds() {
        val rig = Rig()
        rig.made.last().drop()
        rig.comeBackAfter(5_000)
        assertEquals(2, rig.cameras())
        assertEquals(true, phone.resumed)
    }

    @Test
    fun anAccidentalLossIsOverAfterElevenSeconds() {
        val rig = Rig()
        rig.made.last().drop()
        rig.comeBackAfter(11_000)
        assertEquals(1, rig.cameras())
    }

    @Test
    fun disconnectThenAReconnectOpensNothing() {
        val rig = Rig()
        rig.manager.disconnect(rig.target.key)
        rig.connect()
        assertEquals(1, rig.cameras())
    }

    @Test
    fun disconnectAllThenAReconnectOpensNothing() {
        val rig = Rig()
        rig.manager.disconnectAll()
        rig.connect()
        assertEquals(1, rig.cameras())
    }

    @Test
    fun disconnectAllDuringTheGraceEndsIt() {
        val rig = Rig()
        rig.made.last().drop()
        rig.manager.disconnectAll()
        rig.connect()
        assertEquals(1, rig.cameras())
    }

    @Test
    fun aRefusalDuringTheGraceEndsIt() {
        val rig = Rig()
        rig.made.last().drop()
        rig.manager.retryNow(rig.target.key)
        rig.made.last().drop(LaptopLink.Cause.NOT_THIS_LAPTOP)
        rig.connect()
        assertEquals(1, rig.cameras())
    }

    @Test
    fun anotherLaptopInBetweenGetsNothing() {
        val rig = Rig()
        rig.made.last().drop()
        rig.connect(Target.Network(ByteArray(16) { 2 }, "Other", emptyList(), 47321))
        assertEquals(1, rig.cameras())
        rig.ask()
        assertEquals("camera/error", phone.said.last())
        assertEquals(1, rig.cameras())
    }

    @Test
    fun forgettingDuringTheGraceEndsIt() {
        val rig = Rig()
        rig.made.last().drop()
        rig.manager.forget(rig.target.key)
        asks.forgotten(rig.target.key)
        rig.connect()
        assertEquals(1, rig.cameras())
        assertNull(phone.answers[rig.target.key])
    }

    @Test
    fun aLiveCameraHoldsTheLinkAndStoppingLetsGo() {
        assertEquals(false, asks.holdsLink)
        live()
        assertEquals(true, asks.holdsLink)
        val changed = phone.changes
        asks.stopCamera()
        assertEquals(false, asks.holdsLink)
        assertEquals(changed + 1, phone.changes)
    }

    @Test
    fun aLostLinkIsRetriedWithTheDisplayOffForTheGraceOnly() {
        val rig = Rig()
        rig.manager.screenOn = false
        rig.made.last().drop()
        assertEquals(true, phone.awake)
        val before = rig.made.size
        rig.clock.advance(5_000)
        assertEquals(true, rig.made.size > before)
        rig.made.last().accept()
        assertEquals(2, rig.cameras())
        assertEquals(false, phone.awake)
    }

    @Test
    fun afterTheGraceNothingIsTriedWithTheDisplayOff() {
        val rig = Rig()
        rig.manager.screenOn = false
        rig.made.last().drop()
        rig.clock.advance(11_000)
        assertEquals(false, phone.awake)
        rig.made.last().drop(LaptopLink.Cause.UNREACHABLE)
        val before = rig.made.size
        rig.clock.advance(60_000)
        assertEquals(before, rig.made.size)
    }
}
