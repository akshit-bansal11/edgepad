package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress

class DirectRouteTest {
    private class FakeJoiner(
        var works: Boolean = true,
        var whileJoining: () -> Unit = {},
    ) : DirectJoiner {
        var joins = 0
        var leaves = 0

        override fun join(offer: DirectOffer): Boolean {
            joins++
            whileJoining()
            return works
        }

        override fun leave() {
            leaves++
        }
    }

    private val offer = "DIRECT-a1-epZ9\nAbc123Def456Ghi789Jk\n192.168.137.1\n5745"
    private val joiner = FakeJoiner()
    private var asks = 0
    private var now = 0L
    private val route = DirectRoute({ asks++ }, { joiner }, { now }, { work -> work() })

    @Test
    fun anAnsweredAskJoinsAndOffersTheLaptopsAddress() {
        route.ask()
        route.ask()
        route.offered(offer)
        assertEquals(1, asks)
        assertEquals("192.168.137.1", route.host)
        route.close()
        assertNull(route.host)
        assertEquals(1, joiner.leaves)
    }

    @Test
    fun anOfferNobodyAskedForIsIgnored() {
        route.offered(offer)
        assertEquals(0, joiner.joins)
    }

    @Test
    fun anEmptyOrLateOfferLeavesTheRouterPath() {
        route.ask()
        route.offered("")
        route.offered(offer)
        route.close()
        route.ask()
        now += DirectRoute.OFFER_MS + 1
        route.offered(offer)
        assertNull(route.host)
        assertEquals(0, joiner.joins)
    }

    @Test
    fun aFailedJoinLeavesAndIsNotAskedAgain() {
        joiner.works = false
        route.ask()
        route.offered(offer)
        route.ask()
        assertNull(route.host)
        assertEquals(1, asks)
        assertEquals(1, joiner.leaves)
    }

    @Test
    fun aRouteClosedWhileJoiningKeepsNoGroup() {
        joiner.whileJoining = { route.close() }
        route.ask()
        route.offered(offer)
        assertNull(route.host)
        assertEquals(2, joiner.leaves)
    }

    @Test
    fun aBrokenLinkGoesBackToTheRouterPath() {
        route.ask()
        route.offered(offer)
        route.fail()
        route.ask()
        assertNull(route.host)
        assertEquals(1, asks)
    }

    @Test
    fun aSlowLinkIsNeverAskedForAgain() {
        route.ask()
        route.offered(offer)
        route.ban()
        route.close()
        route.ask()
        assertNull(route.host)
        assertEquals(1, asks)
    }

    @Test
    fun eachWayFollowsTheLastOneThatGaveNoAddress() {
        val sent = mutableListOf<String>()
        val ladder =
            DirectRoute(
                { sent += it },
                { joiner },
                { now },
                { work -> work() },
                ways = listOf(DirectWay.JOIN, DirectWay.PAIRED),
            )
        joiner.works = false
        ladder.ask()
        ladder.offered(offer)
        joiner.works = true
        ladder.offered(offer)
        assertEquals(listOf("1\n", "0", "2\n"), sent)
        assertEquals("192.168.137.1", ladder.host)
        assertEquals(DirectWay.PAIRED, ladder.way)
    }

    @Test
    fun leavingNeverCancelsWhatThisAttemptDidNotStart() {
        assertEquals(Leave.CLOSE, leaveStep(Connect.NOT_ASKED))
        assertEquals(Leave.CLOSE, leaveStep(Connect.REFUSED))
        assertEquals(Leave.CANCEL_THEN_REMOVE, leaveStep(Connect.PENDING))
        assertEquals(Leave.REMOVE, leaveStep(Connect.JOINED))
    }

    @Test
    fun aSubnetIsMatchedBitByBit() {
        val own = InetAddress.getByName("192.168.1.20")
        assertEquals(true, samePrefix(own, InetAddress.getByName("192.168.1.1"), 24))
        assertEquals(false, samePrefix(own, InetAddress.getByName("192.168.137.1"), 24))
        assertEquals(false, samePrefix(own, own, 0))
    }
}
