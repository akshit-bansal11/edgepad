package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeLink
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.FakeScheduler
import me.akshitbansal.edgepad.link.LaptopConnectionsFakes.Recorder
import me.akshitbansal.edgepad.screens.ReconnectingScreen
import me.akshitbansal.edgepad.screens.reconnectState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkRetryTest {
    private class FakeNetworks : Networks {
        var there = setOf(1L)
        var changed: (() -> Unit)? = null

        override fun usable(relayed: Boolean) = there

        override fun relayed(laptopId: ByteArray) = false

        override fun watch(changed: () -> Unit): () -> Unit {
            this.changed = changed
            return { this.changed = null }
        }

        fun become(vararg handles: Long) {
            there = handles.toSet()
            changed?.invoke()
        }
    }

    private val scheduler = FakeScheduler()
    private val networks = FakeNetworks()
    private val made = ArrayList<FakeLink>()
    private val manager =
        LaptopConnections(
            { target, events, _ -> FakeLink(target, events).also { made.add(it) } },
            scheduler,
            Recorder(),
            networks,
        ).apply {
            foreground = true
            reconnect = true
        }

    private val target = Target.Network(ByteArray(16) { 1 }, "Laptop", emptyList(), 47321)

    private fun up(): FakeLink {
        manager.connect(target, "Laptop", Transport.WIFI)
        return made.last().also { it.accept() }
    }

    // A link that stayed up long enough to earn a full set of attempts, then dropped.
    private fun lose() {
        val link = up()
        scheduler.advance(LaptopConnections.STABLE_LINK_MS)
        link.drop()
    }

    // Every try fails as unreachable until none is left.
    private fun useUpTheTries() {
        repeat(LaptopConnections.MAX_ATTEMPTS) {
            scheduler.advance(LaptopConnections.RETRY_DELAY_MS)
            made.last().drop(LaptopLink.Cause.UNREACHABLE)
        }
    }

    @Test
    fun aLaptopSavedAsTetheredWaitsForANetworkToo() {
        manager.connect(target, "Laptop", Transport.USB)
        made.last().accept()
        scheduler.advance(LaptopConnections.STABLE_LINK_MS)
        made.last().drop()
        networks.become()
        scheduler.advance(60_000)
        assertEquals(1, made.size)
        assertEquals(0, manager.laptops.single().attempts)
        networks.become(2)
        scheduler.advance(0)
        assertEquals(2, made.size)
    }

    @Test
    fun theLiveLinkCorrectsAStaleLabel() {
        manager.connect(target, "Laptop", Transport.USB)
        made.last().via = Transport.WIFI
        made.last().accept()
        assertEquals(Transport.WIFI, manager.laptops.single().kind)
    }

    @Test
    fun aBluetoothLinkKeepsItsLabel() {
        manager.connect(target, "Laptop", Transport.BLUETOOTH)
        made.last().accept()
        assertEquals(Transport.BLUETOOTH, manager.laptops.single().kind)
    }

    @Test
    fun waitingForANetworkCountsNoAttempt() {
        assertEquals(
            ReconnectingScreen.State.WAITING,
            reconnectState(reconnect = true, hasLink = false, attempts = 1, networkWait = true),
        )
        assertEquals(
            ReconnectingScreen.State.TRYING,
            reconnectState(reconnect = true, hasLink = false, attempts = 1, networkWait = false),
        )
    }

    @Test
    fun theLaptopIsNamedNeverByItsId() {
        lose()
        assertEquals("Laptop", nameOf(manager.laptops.single()))
    }

    @Test
    fun withNoNetworkNoTryIsMadeOrCounted() {
        lose()
        networks.become()
        scheduler.advance(60_000)
        assertEquals(1, made.size)
        assertEquals(0, manager.laptops.single().attempts)
    }

    @Test
    fun theNetworkComingBackTriesAtOnce() {
        lose()
        networks.become()
        scheduler.advance(20_000)
        networks.become(2)
        scheduler.advance(0)
        assertEquals(2, made.size)
    }

    @Test
    fun aNewNetworkAfterGivingUpStartsTheTriesAgain() {
        lose()
        useUpTheTries()
        val tried = made.size
        scheduler.advance(60_000)
        assertEquals(tried, made.size)
        // The same network again earns nothing.
        networks.become(1)
        scheduler.advance(0)
        assertEquals(tried, made.size)
        networks.become(2)
        scheduler.advance(0)
        assertEquals(tried + 1, made.size)
    }

    @Test
    fun aDisconnectByThePersonIsNotUndone() {
        lose()
        manager.disconnect(target.key)
        assertNull(networks.changed)
        networks.become(2)
        scheduler.advance(60_000)
        assertEquals(1, made.size)
    }

    @Test
    fun aMismatchIsNotRetried() {
        up().drop(LaptopLink.Cause.MISMATCH)
        assertNull(networks.changed)
        scheduler.advance(60_000)
        assertEquals(1, made.size)
    }

    @Test
    fun aNewNetworkDoesNotCutTheGuestWaitShort() {
        lose()
        val laptop = manager.laptops.single()
        laptop.heldUntil = scheduler.now() + LaptopConnections.LEAVE_GUEST_MS
        networks.become()
        networks.become(2)
        scheduler.advance(LaptopConnections.LEAVE_GUEST_MS - 1)
        assertEquals(1, made.size)
        scheduler.advance(1)
        assertEquals(2, made.size)
    }
}
