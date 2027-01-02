package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.Pin
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the notification that keeps the links alive names, and when there is nothing left to name. */
class LinkNoticeTest {
    private fun laptop(
        name: String,
        connected: Boolean = true,
        isRemote: Boolean = false,
    ): Laptop {
        val target = Target.Network(name.toByteArray().copyOf(16), name, emptyList(), 47321)
        return Laptop(target.key, name, Transport.WIFI, target).apply { link = FakeLink(connected, isRemote) }
    }

    @Test
    fun noLaptopsMeansNoNotice() {
        assertNull(linkNotice(emptyList(), null))
    }

    @Test
    fun laptopsThatAreNotConnectedMeanNoNotice() {
        val trying = laptop("Desk", connected = false)
        val lost = Laptop(trying.id, "Desk", Transport.WIFI, trying.target)
        assertNull(linkNotice(listOf(trying, lost), trying))
    }

    @Test
    fun namesTheSelectedLaptopAndCountsTheOthers() {
        val desk = laptop("Desk")
        val travel = laptop("Travel")
        assertEquals(LinkNotice("Travel", 1), linkNotice(listOf(desk, travel), travel))
        assertEquals(LinkNotice("Desk", 1), linkNotice(listOf(desk, travel), desk))
    }

    @Test
    fun aSelectedLaptopWithNoLinkIsReplacedByAConnectedOne() {
        val lost = laptop("Desk", connected = false)
        val travel = laptop("Travel")
        assertEquals(LinkNotice("Travel", 0), linkNotice(listOf(lost, travel), lost))
        assertEquals(LinkNotice("Travel", 0), linkNotice(listOf(lost, travel), null))
    }

    @Test
    fun prefersTheNameTheLaptopGaveItself() {
        val desk = laptop("Desk")
        desk.state.take(Frame.Text(TextKind.DEVICE.id, "0123456789abcdef0123456789abcdef/windows/Office PC"))
        assertEquals(LinkNotice("Office PC", 0), linkNotice(listOf(desk), desk))
    }

    private fun lost(name: String): Laptop {
        val target = Target.Network(name.toByteArray().copyOf(16), name, emptyList(), 47321)
        return Laptop(target.key, name, Transport.WIFI, target).apply {
            reconnecting = true
            retryTimer = {}
        }
    }

    @Test
    fun aLaptopBeingWonBackIsNamedWhenNothingIsConnected() {
        val desk = lost("Desk")
        assertEquals(LinkNotice("Desk", 0, reconnecting = true), linkNotice(listOf(desk), desk))
    }

    @Test
    fun aLaptopWhoseAttemptsRanOutIsNotNamed() {
        val desk = lost("Desk").apply { attempts = LaptopConnections.MAX_ATTEMPTS }
        assertNull(linkNotice(listOf(desk), desk))
    }

    @Test
    fun aLaptopWithNoRetryComingIsNotNamed() {
        val desk = lost("Desk").apply { retryTimer = null }
        assertNull(linkNotice(listOf(desk), desk))
    }

    @Test
    fun aConnectedLaptopOutranksALostOne() {
        val desk = lost("Desk")
        val travel = laptop("Travel")
        assertEquals(LinkNotice("Travel", 0), linkNotice(listOf(desk, travel), desk))
    }

    @Test
    fun theClipboardIsMentionedOnlyWhenSharingIsOnAndTheLaptopOffersIt() {
        val desk = laptop("Desk")
        assertEquals(false, linkNotice(listOf(desk), desk, clipboard = true)?.sharing)
        desk.state.take(Frame.Text(TextKind.FEATURES.id, "clipboard"))
        assertEquals(true, linkNotice(listOf(desk), desk, clipboard = true)?.sharing)
        assertEquals(false, linkNotice(listOf(desk), desk, clipboard = false)?.sharing)
    }

    @Test
    fun fromAwayIsOnlySetWhenEnabledAndRemote() {
        val remote = laptop("Desk", isRemote = true)
        val local = laptop("Desk", isRemote = false)
        assertEquals(true, linkNotice(listOf(remote), remote, remoteEnabled = true)?.fromAway)
        assertEquals(false, linkNotice(listOf(remote), remote, remoteEnabled = false)?.fromAway)
        assertEquals(false, linkNotice(listOf(local), local, remoteEnabled = true)?.fromAway)
    }

    private class FakeLink(
        override val connected: Boolean,
        override val isRemote: Boolean = false,
    ) : ManagedLink {
        override val id: Any = Any()
        override val wasConnected = true
        override var iconPx = 128
        override var blobs: ((Frame) -> Unit)? = null
        override val queued = 0
        override val lastInputMs = 0L

        override fun start() = Unit

        override fun send(frame: Frame) = Unit

        override fun answerPin(pin: Pin) = Unit

        override fun answerPairing(accepted: Boolean) = Unit

        override fun close(closure: LaptopLink.Closure) = Unit
    }

    @Test
    fun theNoticeFollowsTheLaptopsPlayFlag() {
        val desk = laptop("Desk")

        fun playing(flags: Int) = desk.state.take(Frame.StateReport(ControlId.MEDIA_POSITION.id, 0, flags))

        playing(1)
        assertEquals(true, linkNotice(listOf(desk), desk)?.isPlaying)
        playing(0)
        assertEquals(false, linkNotice(listOf(desk), desk)?.isPlaying)
    }

    /** With no activity this is all that rewrites the notification. */
    @Test
    fun theKeeperRewritesOnlyWhatChanged() {
        val desk = laptop("Desk")
        val shown = ArrayList<LinkNotice>()
        val keeper = NoticeKeeper(linkNotice(listOf(desk), desk), { linkNotice(listOf(desk), desk) }, { shown.add(it) })

        fun heard(frame: Frame) {
            desk.state.take(frame)
            keeper.refresh()
        }

        heard(Frame.StateReport(ControlId.MEDIA_POSITION.id, 0, 1))
        heard(Frame.StateReport(ControlId.MEDIA_POSITION.id, 500, 1))
        heard(Frame.Text(TextKind.NOW_PLAYING.id, "Song"))
        heard(Frame.StateReport(ControlId.VOLUME.id, 10, 0))
        heard(Frame.StateReport(ControlId.MEDIA_POSITION.id, 900, 0))

        assertEquals(listOf(true, true, false), shown.map { it.isPlaying })
        assertEquals(listOf("", "Song", "Song"), shown.map { it.playing })
    }
}
