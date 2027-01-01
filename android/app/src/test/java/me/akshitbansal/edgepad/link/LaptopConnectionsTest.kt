package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeLink
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeScheduler
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.Recorder
import me.akshitbansal.edgepad.link.net.Sas
import me.akshitbansal.edgepad.link.xfer.provenIdentity
import me.akshitbansal.edgepad.link.xfer.retryLink
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.Pin
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LaptopConnectionsTest {
    private val scheduler = FakeScheduler()
    private val made = ArrayList<FakeLink>()
    private val log = Recorder()
    private val manager =
        LaptopConnections(
            { target, events, _ -> FakeLink(target, events).also { made.add(it) } },
            scheduler,
            log,
        ).apply {
            foreground = true
            reconnect = true
        }

    private fun net(
        n: Int,
        pairAgain: Boolean = false,
    ) = Target.Network(ByteArray(16) { n.toByte() }, "Laptop $n", emptyList(), 47321, pairAgain)

    private fun id(n: Int) = net(n).key

    private fun laptop(n: Int) = manager.laptops.first { it.id == id(n) }

    private fun connect(
        n: Int,
        tapped: Boolean = false,
    ): FakeLink {
        manager.connect(net(n), "Laptop $n", Transport.WIFI, tapped)
        return made.last()
    }

    private fun up(n: Int): FakeLink = connect(n).also { it.accept() }

    private fun linksTo(n: Int) = made.count { it.target.key == id(n) }

    private fun rowOf(n: Int) =
        laptopRows(emptyList(), manager.laptops, emptyList(), emptyList()).first { id(n) in it.keys }

    @Test
    fun sendGoesOnlyToTheSelectedLink() {
        val a = up(1)
        val b = up(2)
        manager.send(Frame.Ping(7))
        assertEquals(listOf<Frame>(Frame.Ping(7)), a.sent)
        assertTrue(b.sent.isEmpty())
        manager.select(id(2))
        manager.send(Frame.Ping(8))
        assertEquals(1, a.sent.size)
        assertEquals(listOf<Frame>(Frame.Ping(8)), b.sent)
    }

    @Test
    fun sendToReachesThatLaptopWhicheverIsSelected() {
        val a = up(1)
        val b = up(2)
        manager.sendTo(id(2), Frame.Ping(7))
        assertTrue(a.sent.isEmpty())
        assertEquals(1, b.sent.size)
    }

    @Test
    fun theFirstLaptopIsSelectedAndALaterOneIsNot() {
        up(1)
        up(2)
        assertSame(laptop(1), manager.selected)
    }

    @Test
    fun losingANonSelectedLinkRetriesWithNoEventForTheSelected() {
        val a = up(1)
        val b = up(2)
        log.lines.clear()
        b.drop()
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, linksTo(2))
        assertFalse(log.lines.any { it.endsWith(id(1)) })
        assertNull(a.closedWith)
        assertSame(laptop(1), manager.selected)
    }

    @Test
    fun selectingALostLaptopDoesNotDropTheOthers() {
        val a = up(1)
        val b = up(2)
        b.drop()
        manager.select(id(2))
        assertSame(laptop(2), manager.selected)
        assertNull(a.closedWith)
        assertTrue(a.connected)
    }

    @Test
    fun retryCapsAtMaxAttemptsPerLaptop() {
        val other = up(2)
        up(1).drop()
        repeat(LaptopConnections.MAX_ATTEMPTS * 2) {
            scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
            val last = made.last()
            if (last !== other) last.drop(LaptopLink.Cause.UNREACHABLE)
        }
        assertEquals(LaptopConnections.MAX_ATTEMPTS, linksTo(1))
        assertEquals(LaptopConnections.MAX_ATTEMPTS, laptop(1).attempts)
        assertEquals(0, laptop(2).attempts)
    }

    @Test
    fun aLinkThatLastedStartsAFreshSetOfAttempts() {
        val a = up(1)
        scheduler.advance(LaptopConnections.STABLE_LINK_MS)
        a.drop()
        assertEquals(0, laptop(1).attempts)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        made.last().accept()
        made.last().drop()
        assertEquals(1, laptop(1).attempts)
    }

    @Test
    fun closeAllEndsEveryLinkWithEnded() {
        val a = up(1)
        val b = up(2)
        manager.closeAll(LaptopLink.Cause.ENDED)
        assertEquals(LaptopLink.Cause.ENDED, a.closedWith)
        assertEquals(LaptopLink.Cause.ENDED, b.closedWith)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 2)
        assertEquals(2, made.size)
    }

    @Test
    fun aSelectionChangeFiresOneEventAndCancelsNothingElse() {
        val a = up(1)
        val b = up(2)
        up(3).drop()
        log.lines.clear()
        manager.select(id(2))
        manager.select(id(2))
        assertEquals(listOf("selected ${id(2)}"), log.lines)
        assertNull(a.closedWith)
        assertNull(b.closedWith)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, linksTo(3))
    }

    @Test
    fun anEventForAClosedLinkIsIgnored() {
        val old = connect(1)
        val next = connect(1)
        assertEquals(LaptopLink.Cause.ENDED, old.closedWith)
        log.lines.clear()
        old.events.onConnected()
        old.events.onFrame(Frame.Text(TextKind.NOW_PLAYING.id, "stale"))
        old.events.onFrame(Frame.Text(TextKind.INPUT_STATE.id, "blocked"))
        old.events.onRoundTrip(1.0)
        old.events.onClosed(LaptopLink.Closure(LaptopLink.Cause.LOST))
        assertTrue(log.lines.isEmpty())
        assertSame(next, laptop(1).link)
        assertEquals("", laptop(1).state.nowPlaying)
        assertFalse(laptop(1).state.inputBlocked)
        assertTrue(laptop(1).rtt.median().isNaN())
    }

    @Test
    fun aFrameGoesToItsOwnLaptopsState() {
        up(1)
        val b = up(2)
        log.lines.clear()
        b.events.onFrame(Frame.Text(TextKind.NOW_PLAYING.id, "song"))
        b.events.onRoundTrip(4.0)
        assertEquals("song", laptop(2).state.nowPlaying)
        assertEquals("", laptop(1).state.nowPlaying)
        assertEquals(4.0, laptop(2).rtt.median(), 0.0)
        assertEquals(listOf("frame ${id(2)}", "rtt ${id(2)}"), log.lines)
    }

    @Test
    fun theInputStateDoesNotOutliveItsLink() {
        val a = up(1)
        a.events.onFrame(Frame.Text(TextKind.INPUT_STATE.id, "blocked"))
        assertTrue(laptop(1).state.inputBlocked)
        a.drop()
        assertFalse(laptop(1).state.inputBlocked)
        val b = up(1)
        b.events.onFrame(Frame.Text(TextKind.INPUT_STATE.id, "blocked"))
        connect(1)
        assertFalse(laptop(1).state.inputBlocked)
    }

    @Test
    fun aFrameTheStateDoesNotKeepIsNoEvent() {
        val a = up(1)
        log.lines.clear()
        a.events.onFrame(Frame.Ping(1))
        assertTrue(log.lines.isEmpty())
    }

    @Test
    fun aTapThatNeverReachedTheLaptopGetsOneQuickRetry() {
        connect(1, tapped = true).drop(LaptopLink.Cause.UNREACHABLE)
        assertEquals(1, made.size)
        scheduler.advance(LaptopConnections.QUICK_RETRY_MS)
        assertEquals(2, made.size)
        made.last().drop(LaptopLink.Cause.UNREACHABLE)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 2)
        assertEquals(2, made.size)
    }

    @Test
    fun anAutomaticConnectGetsNoQuickRetry() {
        connect(1).drop(LaptopLink.Cause.UNREACHABLE)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 2)
        assertEquals(1, made.size)
    }

    @Test
    fun aRetryNeverRepeatsPairAgain() {
        manager.connect(net(1, pairAgain = true), "Laptop 1", Transport.WIFI)
        made.last().accept()
        made.last().drop()
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertTrue((made[0].target as Target.Network).pairAgain)
        assertFalse((made[1].target as Target.Network).pairAgain)
    }

    @Test
    fun theSelectedLaptopIsPingedFastAndTheOthersSlowly() {
        val a = up(1)
        val b = up(2)
        manager.fastPing = true
        scheduler.advance(LaptopConnections.PING_SLOW_MS)
        assertEquals(11, a.sent.size)
        assertEquals(2, b.sent.size)
    }

    @Test
    fun aClosedLinkStopsBeingPinged() {
        val a = up(1)
        scheduler.advance(0L)
        manager.disconnect(id(1))
        val pings = a.sent.size
        scheduler.advance(LaptopConnections.PING_SLOW_MS * 2)
        assertEquals(pings, a.sent.size)
    }

    @Test
    fun anEventAfterARebuildReachesTheNewActivity() {
        val a = connect(1)
        log.lines.clear()
        val rebuilt = Recorder()
        manager.events = rebuilt
        a.accept()
        assertEquals(listOf("connected ${id(1)}"), rebuilt.lines)
        assertTrue(log.lines.isEmpty())
    }

    @Test
    fun forgettingTheSelectedMovesToTheNextConnected() {
        val a = up(1)
        val b = up(2)
        manager.forget(id(1))
        assertEquals(LaptopLink.Cause.ENDED, a.closedWith)
        assertEquals(1, manager.laptops.size)
        assertSame(laptop(2), manager.selected)
        manager.forget(id(2))
        assertEquals(LaptopLink.Cause.ENDED, b.closedWith)
        assertNull(manager.selected)
    }

    @Test
    fun forgettingALostLaptopCancelsItsRetry() {
        up(1)
        up(2).drop()
        manager.forget(id(2))
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(1, linksTo(2))
    }

    @Test
    fun whatAForgottenLinkHadQueuedIsDroppedAndOnlyItsCloseArrives() {
        val attempt = connect(1)
        attempt.holdClose = true
        manager.forget(id(1))
        log.lines.clear()
        attempt.events.onConnected()
        attempt.events.onFrame(Frame.Text(TextKind.DEVICE.id, "${"01".repeat(16)}/windows/Desk"))
        assertTrue(log.lines.isEmpty())
        attempt.events.onClosed(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        assertEquals(listOf("closed ${id(1)}"), log.lines)
    }

    @Test
    fun whatADisconnectedLinkHadQueuedIsDropped() {
        val link = up(1)
        link.holdClose = true
        manager.disconnect(id(1))
        log.lines.clear()
        link.events.onFrame(Frame.Text(TextKind.DEVICE.id, "${"01".repeat(16)}/windows/Desk"))
        link.events.onRoundTrip(1.0)
        assertTrue(log.lines.isEmpty())
    }

    @Test
    fun aLossQueuedBehindADisconnectIsNotRetried() {
        val link = up(1)
        link.holdClose = true
        link.drop()
        manager.disconnect(id(1))
        link.events.onClosed(LaptopLink.Closure(LaptopLink.Cause.LOST))
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(1, made.size)
        assertFalse(laptop(1).failed)
    }

    @Test
    fun connectingAgainAfterADisconnectHearsTheNewLink() {
        up(1)
        manager.disconnect(id(1))
        log.lines.clear()
        up(1)
        assertTrue("connected ${id(1)}" in log.lines)
    }

    @Test
    fun disconnectKeepsTheLaptopAndEndsItsRetries() {
        up(1).drop()
        manager.disconnect(id(1))
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(1, made.size)
        assertEquals(1, manager.laptops.size)
    }

    @Test
    fun leavingTheForegroundHoldsRetriesAndComingBackTriesAtOnce() {
        up(1).drop()
        manager.foreground = false
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(1, made.size)
        manager.foreground = true
        scheduler.advance(0L)
        assertEquals(2, made.size)
    }

    @Test
    fun theReconnectSettingOffMeansNoRetry() {
        manager.reconnect = false
        up(1).drop()
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(1, made.size)
    }

    @Test
    fun stoppingRetriesEndsTheAttemptInFlightWithNoEvent() {
        up(1).drop()
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        val attempt = made.last()
        log.lines.clear()
        manager.stopRetrying(id(1))
        assertEquals(LaptopLink.Cause.ENDED, attempt.closedWith)
        assertTrue(log.lines.isEmpty())
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, made.size)
    }

    @Test
    fun retryNowStartsOverAfterTheCap() {
        up(1).drop()
        laptop(1).attempts = LaptopConnections.MAX_ATTEMPTS
        manager.retryNow(id(1))
        assertEquals(0, laptop(1).attempts)
        assertEquals(2, made.size)
    }

    @Test
    fun threeLaptopsLosingOneNeverTouchesTheSelected() {
        val a = up(1)
        val b = up(2)
        val c = up(3)
        manager.select(id(2))
        log.lines.clear()
        a.drop()
        assertSame(laptop(2), manager.selected)
        assertTrue(laptop(1).reconnecting)
        assertTrue(b.connected)
        assertTrue(c.connected)
        assertEquals(listOf("closed ${id(1)}"), log.lines)
    }

    @Test
    fun forgettingTheActiveOfThreeMovesToTheNextConnectedThenToNone() {
        up(1).drop()
        manager.select(id(1))
        val b = up(2)
        up(3)
        manager.select(id(2))
        manager.forget(id(2))
        assertEquals(LaptopLink.Cause.ENDED, b.closedWith)
        assertSame(laptop(3), manager.selected)
        manager.forget(id(3))
        assertNull(manager.selected)
    }

    @Test
    fun theOldLaptopHearsReleasesBeforeTheSelectionMoves() {
        val a = up(1)
        val b = up(2)
        log.onDeselecting = { manager.send(Frame.Key(7, false)) }
        manager.select(id(2))
        assertEquals(listOf<Frame>(Frame.Key(7, false)), a.sent)
        assertTrue(b.sent.isEmpty())
        assertEquals(1, log.deselected)
    }

    @Test
    fun disconnectingTheSelectedMovesToTheNextConnected() {
        up(1)
        up(2)
        manager.disconnect(id(1))
        assertSame(laptop(2), manager.selected)
        assertEquals(2, manager.laptops.size)
    }

    @Test
    fun aDisconnectWithNoOtherKeepsTheSelection() {
        up(1)
        manager.disconnect(id(1))
        assertSame(laptop(1), manager.selected)
    }

    @Test
    fun aSelectedLaptopThatFailsForGoodGivesWayToAConnectedOne() {
        val first = connect(1)
        up(2)
        first.drop(LaptopLink.Cause.REFUSED)
        assertSame(laptop(2), manager.selected)
        assertTrue(laptop(1).failed)
    }

    @Test
    fun theFirstLaptopUpTakesOverFromASelectedOneThatGaveUp() {
        connect(1).drop(LaptopLink.Cause.UNREACHABLE)
        assertSame(laptop(1), manager.selected)
        up(2)
        assertSame(laptop(2), manager.selected)
    }

    @Test
    fun aLostSelectedLaptopKeepsTheSelectionWhileItRetries() {
        up(1).drop()
        up(2)
        assertSame(laptop(1), manager.selected)
    }

    @Test
    fun aTapThatAsksForTheSelectionTakesIt() {
        up(1)
        manager.connect(net(2), "Laptop 2", Transport.WIFI, tapped = true, select = true)
        assertSame(laptop(2), manager.selected)
    }

    @Test
    fun aSecondTransportLandsOnTheSameRecordAndReplacesItsLink() {
        val wifi = up(1)
        manager.connect(net(1), "Laptop 1", Transport.USB)
        assertEquals(1, manager.laptops.size)
        assertEquals(LaptopLink.Cause.ENDED, wifi.closedWith)
        assertEquals(Transport.USB, laptop(1).kind)
    }

    @Test
    fun aLaptopClaimingAnotherLaptopsIdChangesNothing() {
        val wifi = up(1)
        // Stands in for a Bluetooth link, which no unit test can build: nothing here has proven the id it names.
        val claimant = up(2)
        log.lines.clear()
        claimant.events.onFrame(Frame.Text(TextKind.DEVICE.id, "${"01".repeat(16)}/windows/Desk"))
        assertTrue(wifi.connected)
        assertTrue(claimant.connected)
        assertNull(wifi.closedWith)
        assertEquals(2, manager.laptops.size)
        assertSame(laptop(1), manager.selected)
        assertEquals(listOf("frame ${id(2)}"), log.lines)
        assertEquals(2, laptopRows(emptyList(), manager.laptops, emptyList(), emptyList()).size)
    }

    @Test
    fun aPinFromALaptopNotSelectedWaitsOnItsRowAndATimeoutFailsOnlyThatLaptop() {
        val a = up(1)
        val pin = connect(2)
        pin.events.onPinRequest(3)
        assertEquals(Laptop.Ask.PIN, laptop(2).asking)
        assertEquals(RowStatus.ASKING, rowOf(2).status)
        assertSame(laptop(1), manager.selected)
        pin.drop(LaptopLink.Cause.NO_ANSWER)
        assertNull(laptop(2).asking)
        assertEquals(RowStatus.FAILED, rowOf(2).status)
        assertTrue(a.connected)
        assertSame(laptop(1), manager.selected)
    }

    @Test
    fun withNobodyListeningTheRecordsStillUpdate() {
        val link = up(1)
        val pin = connect(2)
        log.lines.clear()
        manager.events = LaptopConnections.Events.None

        link.events.onFrame(Frame.Text(TextKind.NOW_PLAYING.id, "Song"))
        pin.events.onPinRequest(3)
        link.drop(LaptopLink.Cause.LOST)

        assertEquals("Song", laptop(1).state.nowPlaying)
        assertEquals(Laptop.Ask.PIN, laptop(2).asking)
        assertNull(laptop(1).link?.takeIf { it === link })
        assertTrue(log.lines.isEmpty())
    }

    @Test
    fun aLaptopClaimingAnothersIdGetsNoneOfItsFailedFiles() {
        up(1)
        val other = up(2)
        val lost = provenIdentity(laptop(1))
        val claimed = lost.removePrefix("net:")
        other.events.onFrame(Frame.Text(TextKind.DEVICE.id, "$claimed/windows/Impostor"))

        val others = listOf(provenIdentity(laptop(2)) to true)
        val pick = retryLink(lost to false, lost, others, { it.first }, { it.second })

        assertNull(pick)
    }

    @Test
    fun theSameLaptopConnectedAgainGetsTheRetryAndTwoMatchesGetNone() {
        up(1)
        val id = provenIdentity(laptop(1))
        val again = id to true

        assertEquals(again, retryLink(id to false, id, listOf(again, "other" to true), { it.first }, { it.second }))
        assertNull(retryLink(null, id, listOf(again, id to true), { it.first }, { it.second }))
    }

    @Test
    fun keptLinksGetTheWorkOfAScreenForALinkMadeAgain() {
        val told = mutableListOf<Laptop?>()
        manager.events = KeptEvents(manager, onLinks = { told += it }) {}
        val link = up(1)

        link.events.onFrame(Frame.Text(TextKind.FEATURES.id, "files"))

        assertTrue(laptop(1) in told)
    }

    @Test
    fun keptLinksStopTheServiceOnlyWhenTheLastOneCloses() {
        val a = up(1)
        val b = up(2)
        var stops = 0
        manager.events = KeptEvents(manager) { stops++ }

        a.drop(LaptopLink.Cause.ENDED)
        assertEquals(0, stops)
        b.drop(LaptopLink.Cause.ENDED)

        assertEquals(1, stops)
    }

    @Test
    fun aNewLinkHasSentNoPinAnswerYet() {
        val first = connect(1)
        first.events.onPinRequest(3)
        laptop(1).pinSentOnLink = true
        first.drop(LaptopLink.Cause.LOST)

        connect(1, tapped = true)

        assertEquals(2, linksTo(1))
        assertFalse(laptop(1).pinSentOnLink)
    }

    private fun toldGuest(link: FakeLink) = link.events.onFrame(Frame.Text(TextKind.ROLE.id, "guest"))

    @Test
    fun aGuestToldThePlaceIsFreeConnectsAgainEvenWithReconnectOff() {
        manager.reconnect = false
        val link = up(1)
        toldGuest(link)
        link.events.onFrame(Frame.Text(TextKind.ROLE.id, "full"))
        assertEquals(LaptopLink.Cause.ENDED, link.closedWith)

        scheduler.advance(LaptopConnections.REJOIN_MS)

        assertNotSame(link, made.last())
        assertFalse(laptop(1).state.guest)
    }

    /** Record 1 stands for this phone's link over one transport, record 2 for the other to the same laptop. */
    private fun switchTransport(): FakeLink {
        up(1)
        manager.connect(net(2), "Laptop 2", Transport.BLUETOOTH, true, false, listOf(id(1)))
        return made.last().also { it.accept() }
    }

    @Test
    fun toldPlayer2BesideItsOwnStaleLinkThePhoneLeavesAndReturnsOnceTheLaptopHasForgottenBoth() {
        val link = switchTransport()
        toldGuest(link)
        assertEquals(LaptopLink.Cause.ENDED, link.closedWith)

        // Not before: the laptop holds the old session for up to 35 s and a guest that left for 30 s.
        scheduler.advance(LaptopConnections.LEAVE_GUEST_MS - 1)
        assertSame(link, made.last())
        scheduler.advance(1)
        val back = made.last()
        assertNotSame(link, back)

        // Told it is the guest even now, it is a real one and stays.
        back.accept()
        toldGuest(back)
        assertNull(back.closedWith)
        assertTrue(laptop(2).state.guest)
    }

    @Test
    fun theWaitAfterLeavingIsNotCutShortByTheServiceOrByReturningToTheApp() {
        val link = switchTransport()
        toldGuest(link)
        assertEquals(scheduler.now(), laptop(2).lostAt)

        // What the Stay connected service does on hearing of the drop, then the app left and returned to.
        manager.keepAlive = true
        manager.foreground = false
        manager.keepAlive = true
        scheduler.advance(1_000L)
        manager.foreground = true
        manager.screenOn = false
        manager.screenOn = true
        scheduler.advance(LaptopConnections.LEAVE_GUEST_MS - 1_001L)
        assertSame(link, made.last())
        scheduler.advance(1L)
        assertNotSame(link, made.last())
    }

    @Test
    fun tryNowPastTheStaleWindowButSoonAfterLeavingLeavesAgain() {
        val link = switchTransport()
        scheduler.advance(20_000L)
        toldGuest(link)
        scheduler.advance(16_000L)
        manager.retryNow(id(2))
        val early = made.last().also { it.accept() }
        assertNotSame(link, early)
        toldGuest(early)

        assertEquals(LaptopLink.Cause.ENDED, early.closedWith)
    }

    @Test
    fun toldPlayer2WithNoLinkOfItsOwnJustEndedThePhoneStaysPlayer2() {
        val alone = up(3)
        toldGuest(alone)
        assertNull(alone.closedWith)

        val link = switchTransport()
        scheduler.advance(LaptopConnections.OWN_STALE_MS)
        toldGuest(link)
        assertNull(link.closedWith)
    }

    @Test
    fun refusedBesideItsOwnStaleLinkThePhoneRetriesBeforeGivingTheOldLinkBack() {
        switchTransport()
        // And back again, now with player 2 seated, so the laptop refuses while it holds the old link.
        manager.connect(net(1), "Laptop 1", Transport.WIFI, true, false, listOf(id(2)))
        var link = made.last()
        repeat(7) {
            val before = linksTo(2)
            link.drop(LaptopLink.Cause.REFUSED)
            scheduler.advance(LaptopConnections.GUEST_RETRY_MS)
            assertEquals(before, linksTo(2))
            assertNotSame(link, made.last())
            link = made.last()
        }
        link.accept()
        assertTrue(laptop(1).connected)
        assertNull(laptop(2).link)
    }

    @Test
    fun stillRefusedPastItsStaleLinkThePhoneGivesUpAndTakesTheOldLinkBack() {
        up(1)
        manager.connect(net(2), "Laptop 2", Transport.BLUETOOTH, true, false, listOf(id(1)))
        scheduler.advance(LaptopConnections.OWN_STALE_MS)
        made.last().drop(LaptopLink.Cause.REFUSED)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)

        assertEquals(2, linksTo(1))
        assertEquals(1, linksTo(2))
    }

    @Test
    fun aRealPlayer2ChangingTransportDoesNotRetry() {
        val first = up(1)
        toldGuest(first)
        manager.connect(net(2), "Laptop 2", Transport.BLUETOOTH, true, false, listOf(id(1)))
        val second = made.last().also { it.accept() }
        toldGuest(second)

        assertNull(second.closedWith)
    }

    @Test
    fun aPairingCodeWaitsOnItsLaptopWithItsOwnDeadline() {
        up(1)
        val pairing = connect(2)
        val code = Sas("123456")
        pairing.events.onPairingCode(code)
        assertSame(code, laptop(2).pairCode)
        assertEquals(LaptopConnections.PAIR_CODE_MS, laptop(2).pairDeadline)
        assertEquals(Laptop.Ask.PAIR_CODE, laptop(2).asking)
        pairing.events.onPairingConfirm()
        assertTrue(laptop(2).pairAsking)
        pairing.accept()
        assertNull(laptop(2).asking)
        assertFalse(laptop(2).pairAsking)
    }

    @Test
    fun aRowFollowsItsLaptop() {
        up(1)
        val b = connect(2)
        assertEquals(RowStatus.CONNECTED, rowOf(1).status)
        assertEquals(RowStatus.CONNECTING, rowOf(2).status)
        b.events.onAwaitingLaptop()
        assertEquals(RowStatus.AWAITING, rowOf(2).status)
        b.accept()
        b.drop()
        assertEquals(RowStatus.RECONNECTING, rowOf(2).status)
    }

    @Test
    fun shutDownClosesEverythingWithNoEvent() {
        val a = up(1)
        val b = up(2)
        log.lines.clear()
        manager.shutDown()
        assertEquals(LaptopLink.Cause.ENDED, a.closedWith)
        assertEquals(LaptopLink.Cause.ENDED, b.closedWith)
        assertTrue(log.lines.isEmpty())
        assertTrue(manager.laptops.isEmpty())
        assertNull(manager.selected)
    }

    @Test
    fun aSelectionChangeSpeedsUpTheNewLaptopsPings() {
        up(1)
        val b = up(2)
        manager.fastPing = true
        scheduler.advance(0L)
        val before = b.sent.size
        manager.select(id(2))
        scheduler.advance(LaptopConnections.PING_FAST_MS * 2)
        assertEquals(before + 3, b.sent.size)
    }

    @Test
    fun aPinQuestionDuringARetryEndsTheRetrying() {
        up(1).drop()
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        val attempt = made.last()
        attempt.events.onPinRequest(3)
        assertEquals(3, laptop(1).pinAttemptsLeft)
        attempt.drop(LaptopLink.Cause.REFUSED)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, made.size)
    }

    @Test
    fun aConnectedLinkThatHasGoneSilentIsClosedAsLostAtTheNextPing() {
        val link = up(1)
        link.silent = LaptopConnections.SILENCE_MS + 1
        scheduler.advance(LaptopConnections.PING_SLOW_MS)
        assertEquals(LaptopLink.Cause.LOST, link.closedWith)
        assertTrue(laptop(1).reconnecting)
    }

    @Test
    fun aLinkHeardJustNowIsKept() {
        val link = up(1)
        link.silent = 14_000
        scheduler.advance(LaptopConnections.PING_SLOW_MS)
        assertNull(link.closedWith)
        assertTrue(laptop(1).connected)
    }

    @Test
    fun aSilentNonSelectedLaptopIsClosedToo() {
        up(1)
        val other = up(2)
        assertSame(laptop(1), manager.selected)
        other.silent = LaptopConnections.SILENCE_MS + 1
        scheduler.advance(LaptopConnections.PING_SLOW_MS)
        assertEquals(LaptopLink.Cause.LOST, other.closedWith)
        assertTrue(laptop(2).reconnecting)
    }

    private fun switchTo2(): FakeLink {
        manager.connect(net(2), "Laptop 2", Transport.WIFI, tapped = true, replacing = listOf(id(1)))
        return made.last()
    }

    @Test
    fun aSwitchOfTransportTakesTheSelectionAndEndsTheOldLinkOnceUp() {
        val old = up(1)
        val attempt = switchTo2()
        // Until the new link is up, input still goes to the working one.
        assertSame(laptop(1), manager.selected)
        attempt.accept()
        assertSame(laptop(2), manager.selected)
        assertEquals(LaptopLink.Cause.ENDED, old.closedWith)
        assertFalse(laptop(1).reconnecting)
        assertNull(laptop(1).retryTimer)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 5)
        assertEquals(1, linksTo(1))
    }

    @Test
    fun aSwitchClosesTheOldLinkBeforeTheNewOneConnects() {
        val old = up(1)
        old.holdClose = true
        manager.connect(net(2), "Laptop 2", Transport.WIFI, tapped = true, replacing = listOf(id(1)))
        assertEquals(LaptopLink.Cause.ENDED, old.closedWith)
        assertEquals(id(2), laptop(1).handedTo)
        // The new link waits for the old one's close to complete.
        assertEquals(1, made.size)
        old.events.onClosed(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        assertEquals(2, made.size)
        assertFalse(laptop(1).reconnecting)
        made.last().accept()
        assertSame(laptop(2), manager.selected)
        assertNull(laptop(1).handedTo)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 5)
        assertEquals(1, linksTo(1))
        assertFalse(laptop(1).reconnecting)
    }

    @Test
    fun aSwitchThatFailsGivesTheOldRecordBackAndSelected() {
        val old = up(1)
        switchTo2().drop(LaptopLink.Cause.UNREACHABLE)
        assertEquals(LaptopLink.Cause.ENDED, old.closedWith)
        assertTrue(laptop(1).reconnecting)
        assertNull(laptop(1).handedTo)
        assertSame(laptop(1), manager.selected)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, linksTo(1))
    }

    @Test
    fun aSwitchThatIsCancelledGivesTheOldRecordBackAndSelected() {
        up(1)
        switchTo2().drop(LaptopLink.Cause.ENDED)
        assertTrue(laptop(1).reconnecting)
        assertSame(laptop(1), manager.selected)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, linksTo(1))
    }

    @Test
    fun aSwitchCancelledBeforeTheOldCloseCompletesGivesTheOldRecordBack() {
        val old = up(1)
        old.holdClose = true
        manager.connect(net(2), "Laptop 2", Transport.WIFI, tapped = true, replacing = listOf(id(1)))
        manager.disconnect(id(2))
        old.events.onClosed(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        assertEquals(1, made.size)
        assertTrue(laptop(1).reconnecting)
        assertSame(laptop(1), manager.selected)
    }

    @Test
    fun aSwitchThatFailsGivesTheOldRecordBackEvenWithReconnectOff() {
        manager.reconnect = false
        up(1)
        switchTo2().drop(LaptopLink.Cause.UNREACHABLE)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, linksTo(1))
        made.last { it.target.key == id(1) }.accept()
        assertTrue(laptop(1).connected)
        assertSame(laptop(1), manager.selected)
    }

    @Test
    fun aSwitchClosesTheNewRecordsOwnAttemptAlreadyUnderWay() {
        val old = up(1)
        old.holdClose = true
        val early = connect(2)
        manager.connect(net(2), "Laptop 2", Transport.WIFI, tapped = true, replacing = listOf(id(1)))
        assertEquals(LaptopLink.Cause.ENDED, early.closedWith)
        old.events.onClosed(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        assertNotSame(early, made.last())
        made.last().accept()
        assertTrue(laptop(2).connected)
        assertFalse(laptop(1).reconnecting)
    }

    @Test
    fun disconnectAllDuringASwitchLeavesNothingToComeBack() {
        val old = up(1)
        old.holdClose = true
        manager.connect(net(2), "Laptop 2", Transport.WIFI, tapped = true, replacing = listOf(id(1)))
        manager.disconnectAll()
        old.events.onClosed(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        assertFalse(laptop(1).reconnecting)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(1, linksTo(1))
        assertEquals(0, linksTo(2))
    }

    @Test
    fun aRealDropOfANormalLinkStillReconnects() {
        up(1).drop()
        assertTrue(laptop(1).reconnecting)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        assertEquals(2, linksTo(1))
    }

    @Test
    fun aLaterDropOfTheNewRecordDoesNotEndTheOldOne() {
        up(1)
        val second = switchTo2().also { it.accept() }
        val again = up(1)
        second.drop()
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
        made.last().accept()
        assertTrue(laptop(2).connected)
        assertNull(again.closedWith)
    }

    @Test
    fun aRetryThatHearsNoStopsRetrying() {
        val causes =
            listOf(
                LaptopLink.Cause.REFUSED,
                LaptopLink.Cause.MISMATCH,
                LaptopLink.Cause.PIN_LOCKED,
                LaptopLink.Cause.NOT_PAIRED,
                LaptopLink.Cause.NOT_THIS_LAPTOP,
                LaptopLink.Cause.PAIRING_FAILED,
                LaptopLink.Cause.PAIRING_LOCKED,
                LaptopLink.Cause.NO_PERMISSION,
                LaptopLink.Cause.UNEXPECTED,
            )
        causes.forEachIndexed { i, cause ->
            val n = i + 1
            up(n).drop()
            assertTrue(laptop(n).reconnecting)
            scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
            made.last().drop(cause)
            scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 5)
            assertEquals(cause.name, 2, linksTo(n))
            assertFalse(cause.name, laptop(n).reconnecting)
            assertTrue(cause.name, laptop(n).idle)
            assertEquals(cause, laptop(n).lastCause)
        }
    }

    @Test
    fun aWorkingLinkThatLosesPermissionIsNotRetried() {
        up(1).drop(LaptopLink.Cause.NO_PERMISSION)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 5)
        assertEquals(1, linksTo(1))
        assertFalse(laptop(1).reconnecting)
        assertTrue(laptop(1).idle)
    }

    @Test
    fun onlyADropOrAMissIsRetryable() {
        val retryable = LaptopLink.Cause.entries.filter { LaptopConnections.retryable(it) }
        assertEquals(
            listOf(LaptopLink.Cause.LOST, LaptopLink.Cause.UNREACHABLE, LaptopLink.Cause.NO_ANSWER),
            retryable,
        )
        assertTrue(LaptopConnections.retryable(null))
    }

    @Test
    fun aLaptopThatForgotThePhoneIsRememberedAsSuchUntilTheNextAttempt() {
        connect(1).drop(LaptopLink.Cause.NOT_PAIRED)
        assertEquals(LaptopLink.Cause.NOT_PAIRED, laptop(1).lastCause)
        connect(1)
        assertNull(laptop(1).lastCause)
    }

    @Test
    fun disconnectAllEndsEveryLinkAndDropsTheRetriesWaiting() {
        val a = up(1)
        up(2).drop()
        manager.disconnectAll()
        assertEquals(LaptopLink.Cause.ENDED, a.closedWith)
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 2)
        assertEquals(2, made.size)
        assertFalse(laptop(2).reconnecting)
    }

    @Test
    fun aKeptAliveProcessGoesOnRetryingInTheBackgroundUpToTheCap() {
        up(1).drop()
        manager.keepAlive = true
        manager.foreground = false
        repeat(LaptopConnections.MAX_ATTEMPTS * 2) {
            scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
            made.last().drop(LaptopLink.Cause.UNREACHABLE)
        }
        assertEquals(LaptopConnections.MAX_ATTEMPTS, linksTo(1))
    }

    @Test
    fun theBackgroundRetriesStopWhenTheProcessIsNoLongerHeld() {
        up(1).drop()
        manager.keepAlive = true
        manager.foreground = false
        manager.keepAlive = false
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 2)
        assertEquals(1, made.size)
    }

    @Test
    fun aLostLaptopWaitsForTheScreenAndRetriesAtOnceWhenItComesOn() {
        manager.keepAlive = true
        manager.foreground = false
        manager.screenOn = false
        up(1).drop()
        scheduler.advance(LaptopConnections.RETRY_DELAY_MS * 2)
        assertEquals(1, made.size)
        manager.screenOn = true
        scheduler.advance(0L)
        assertEquals(2, made.size)
    }
}
