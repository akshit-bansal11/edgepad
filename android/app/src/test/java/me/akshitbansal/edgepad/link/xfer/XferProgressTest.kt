package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XferProgressTest {
    @Test
    fun aSpeedGoesWhenNothingMovesAndComesBack() {
        var now = 0L
        val waiting = mutableListOf<() -> Unit>()
        val p = XferProgress(clock = { now }, post = { it() }, later = { _, work -> waiting += work })
        p.beginBatch(true, 1)
        p.startFile("a", 10_000)
        now = 300
        p.bytes(100)
        now = 1_300
        p.bytes(1_100)
        assertEquals(1_000L, p.snapshot.bytesPerSecond)

        now = 4_300
        waiting.removeAt(0)()
        assertEquals(0L, p.snapshot.bytesPerSecond)

        now = 60_000
        p.bytes(2_000)
        now = 61_000
        p.bytes(3_000)
        assertEquals(1_000L, p.snapshot.bytesPerSecond)
    }

    @Test
    fun aNumberedCopyShowsTheNameItWasSavedUnder() {
        val p = XferProgress(clock = { 0 }, post = { it() })
        p.beginBatch(false, 0)
        p.startFile("a.bin", 1)
        p.fileDone("a (1).bin", null)
        assertEquals("a (1).bin", p.snapshot.name)
    }

    private var now = 1_000L
    private val posted = mutableListOf<() -> Unit>()
    private val heard = mutableListOf<XferSnapshot>()

    private fun progress(listening: Boolean = true): XferProgress {
        val p = XferProgress(clock = { now }, post = { posted += it })
        if (listening) p.addListener { heard += it }
        return p
    }

    private fun deliver() {
        posted.forEach { it() }
        posted.clear()
    }

    @Test
    fun aReceiveSettlesBetweenFilesAndRunsAgainWhenOneFollows() {
        val p = progress(listening = false)
        p.beginBatch(sending = false, total = 0)
        p.startFile("a", 10)
        assertFalse(p.snapshot.settled)
        p.fileDone("a", null)
        assertTrue(p.snapshot.settled)
        p.startFile("b", 10)
        assertFalse(p.snapshot.settled)
        p.fileDone("b", XferFailure.DAMAGED)
        assertTrue(p.snapshot.settled)
    }

    @Test
    fun everyCodeMapsToAFailureOrNone() {
        val expected =
            mapOf(
                XferCode.READY to XferFailure.NOT_SENT,
                XferCode.PROGRESS to XferFailure.NOT_SENT,
                XferCode.SAVED to null,
                XferCode.BAD_HASH to XferFailure.DAMAGED,
                XferCode.REJECTED to XferFailure.REFUSED,
                XferCode.WRITE_FAILED to XferFailure.WRITE_FAILED,
                XferCode.CANCELLED to XferFailure.CANCELLED,
                XferCode.BUSY to XferFailure.BUSY,
                XferCode.TIMED_OUT to XferFailure.TIMED_OUT,
                XferCode.SESSION_ENDED to XferFailure.LINK_LOST,
                XferCode.PAUSED to XferFailure.NOT_SENT,
                XferCode.RESUME to XferFailure.NOT_SENT,
                XferCode.STOPPED to XferFailure.STOPPED,
            )
        assertEquals(XferCode.entries.size, expected.size)
        for ((code, failure) in expected) assertEquals(code.name, failure, failureOf(code))
    }

    @Test
    fun onlyAFaultOfOneFileLetsTheBatchGoOn() {
        val goesOn =
            setOf(
                XferFailure.REFUSED,
                XferFailure.DAMAGED,
                XferFailure.WRITE_FAILED,
                XferFailure.UNREADABLE,
                XferFailure.TOO_BIG,
            )
        for (f in XferFailure.entries) assertEquals(f.name, f in goesOn, continuesAfter(f))
    }

    @Test
    fun bytesPublishAtMostOncePerQuarterSecond() {
        val p = progress()
        p.beginBatch(sending = true, total = 1)
        p.startFile("a.bin", 1_000_000)
        posted.clear()
        now += 300
        repeat(1000) { i ->
            p.bytes(i * 100L)
            if (i % 10 == 0) now += 1
        }
        assertEquals(1, posted.size)
        p.fileDone("a.bin", null)
        assertEquals(2, posted.size)
    }

    @Test
    fun stateChangesPublishAtOnce() {
        val p = progress()
        p.beginBatch(sending = true, total = 2)
        p.startFile("a", 10)
        p.fileDone("a", null)
        deliver()
        assertEquals(3, heard.size)
        assertEquals(1, heard.last().done)
    }

    @Test
    fun percentMath() {
        val base = XferSnapshot.IDLE
        assertEquals(100, base.copy(size = 0, sent = 0).percent)
        assertEquals(33, base.copy(size = 3, sent = 1).percent)
        assertEquals(100, base.copy(size = 3, sent = 3).percent)
    }

    @Test
    fun speedMeterReadsASteadyRate() {
        val meter = SpeedMeter { now }
        var total = 0L
        meter.add(total)
        repeat(8) {
            now += 250
            total += 500_000
            meter.add(total)
        }
        assertEquals(2_000_000L, meter.bytesPerSecond)
    }

    @Test
    fun speedMeterIgnoresSamplesTooClose() {
        val meter = SpeedMeter { now }
        meter.add(0)
        now += 100
        meter.add(1_000_000)
        assertEquals(0L, meter.bytesPerSecond)
        now += 150
        meter.add(1_000_000)
        assertEquals(4_000_000L, meter.bytesPerSecond)
        meter.reset()
        assertEquals(0L, meter.bytesPerSecond)
    }

    @Test
    fun aHoldShowsOnARunningBatchAndEndsWithIt() {
        val p = progress()
        p.setPaused(true)
        assertFalse(p.snapshot.paused)
        p.beginBatch(sending = true, total = 1)
        p.setPaused(true)
        assertTrue(p.snapshot.paused)
        p.setPaused(false)
        assertFalse(p.snapshot.paused)
        p.setPaused(true)
        p.endBatch()
        assertFalse(p.snapshot.paused)
    }

    @Test
    fun aBatchCountsWhatArrivedAndWhatFailed() {
        val p = progress()
        p.beginBatch(sending = true, total = 3)
        for (name in listOf("a", "b", "c")) {
            p.startFile(name, 10)
            p.fileDone(name, if (name == "b") XferFailure.REFUSED else null)
        }
        p.endBatch()
        val s = p.snapshot
        assertEquals(XferPhase.FINISHED, s.phase)
        assertEquals(3, s.index)
        assertEquals(2, s.done)
        assertEquals(listOf(XferFailed("b", XferFailure.REFUSED)), s.failed)
    }

    @Test
    fun addToBatchGrowsTheTotal() {
        val p = progress()
        p.beginBatch(sending = true, total = 2)
        p.addToBatch(3)
        assertEquals(5, p.snapshot.total)
    }

    @Test
    fun aReceivingBatchStaysOfUnknownSize() {
        val p = progress()
        p.beginBatch(sending = false, total = 0)
        p.addToBatch(1)
        assertEquals(0, p.snapshot.total)
    }

    @Test
    fun requestCancelMarksTheBatch() {
        val p = progress()
        p.beginBatch(sending = true, total = 1)
        assertFalse(p.snapshot.cancelling)
        p.requestCancel()
        assertTrue(p.snapshot.cancelling)
    }

    @Test
    fun dismissReturnsToIdle() {
        val p = progress()
        p.beginBatch(sending = true, total = 1)
        p.startFile("a", 10)
        p.bytes(5)
        p.endBatch()
        p.dismiss()
        assertEquals(XferSnapshot.IDLE, p.snapshot)
    }

    @Test
    fun noListenerMeansNoPosts() {
        val p = progress(listening = false)
        p.beginBatch(sending = true, total = 1)
        p.startFile("a", 10)
        now += 1_000
        p.bytes(5)
        p.fileDone("a", null)
        p.endBatch()
        assertTrue(posted.isEmpty())
    }

    @Test
    fun eachListenerIsRemovedAloneAndAllAreTold() {
        val p = progress(listening = false)
        val share = mutableListOf<XferSnapshot>()
        val main = mutableListOf<XferSnapshot>()
        val shareHeard: (XferSnapshot) -> Unit = { share += it }
        val mainHeard: (XferSnapshot) -> Unit = { main += it }
        p.addListener(shareHeard)
        p.addListener(mainHeard)
        p.addListener(mainHeard)
        p.beginBatch(sending = true, total = 1)
        deliver()
        assertEquals(1, share.size)
        assertEquals(1, main.size)
        // The main screen stops: the share screen still sees the batch end.
        p.removeListener(mainHeard)
        p.endBatch()
        p.dismiss()
        deliver()
        assertEquals(XferPhase.IDLE, share.last().phase)
        assertEquals(1, main.size)
        p.removeListener(shareHeard)
        p.beginBatch(sending = true, total = 1)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun aListenerMayRemoveItselfWhileTold() {
        val p = progress(listening = false)
        val other = mutableListOf<XferSnapshot>()
        lateinit var once: (XferSnapshot) -> Unit
        once = { p.removeListener(once) }
        p.addListener(once)
        p.addListener { other += it }
        p.beginBatch(sending = true, total = 1)
        deliver()
        p.endBatch()
        deliver()
        assertEquals(2, other.size)
    }

    @Test
    fun aReceiveWaitsForSendsAndForASendsFailuresToBeDismissed() {
        val p = progress(listening = false)
        assertTrue(receiveMayOpen(0, p))
        assertFalse(receiveMayOpen(1, p))
        p.beginBatch(sending = true, total = 1)
        p.fileDone("a", XferFailure.REFUSED)
        p.endBatch()
        assertFalse(receiveMayOpen(0, p))
        p.dismiss()
        assertTrue(receiveMayOpen(0, p))
        // A send that ended clean leaves nothing to keep.
        p.beginBatch(sending = true, total = 1)
        p.fileDone("a", null)
        p.endBatch()
        assertTrue(receiveMayOpen(0, p))
        // A new send replaces the failures, and while it runs the count already holds the receive off.
        p.beginBatch(sending = true, total = 1)
        p.fileDone("a", XferFailure.REFUSED)
        p.endBatch()
        p.beginBatch(sending = true, total = 1)
        assertTrue(receiveMayOpen(0, p))
    }

    @Test
    fun oneLinkOwnsTheReceiveCardUntilItIsReleased() {
        val owner = ReceiveOwner()
        val first = Any()
        val second = Any()
        assertFalse(owner.heldByAnother(second))
        assertTrue(owner.claim(first))
        assertTrue(owner.claim(first))
        assertFalse(owner.claim(second))
        assertTrue(owner.heldByAnother(second))
        assertFalse(owner.heldByAnother(first))
        owner.release()
        assertTrue(owner.claim(second))
        assertTrue(owner.heldByAnother(first))
    }

    @Test
    fun filesSavedBesideTheOwnerAreCountedUntilItIsReleased() {
        val owner = ReceiveOwner()
        owner.claim(Any())
        assertEquals(1, owner.countBeside())
        assertEquals(2, owner.countBeside())
        owner.release()
        assertEquals(1, owner.countBeside())
    }

    @Test
    fun theSnapshotCarriesTheLatestBytes() {
        val p = progress()
        p.beginBatch(sending = true, total = 1)
        p.startFile("a", 10)
        p.bytes(7)
        assertEquals(7L, p.snapshot.sent)
        assertEquals(70, p.snapshot.percent)
    }

    @Test
    fun onePercentForTheWholeBatch() {
        assertEquals(75, batchPercent(100, 50, 25, 50, 2, 2))
        assertEquals(100, batchPercent(100, 90, 50, 50, 3, 2))
        assertEquals(37, batchPercent(0, 0, 5, 10, 2, 4))
        assertEquals(0, batchPercent(0, 0, 0, 0, 1, 1))
        assertEquals(100, batchPercent(Long.MAX_VALUE, Long.MAX_VALUE, 0, 0, 1, 1))
    }

    @Test
    fun aFoldersBarNeverGoesBackAndCountsWhatIsPassedOver() {
        val p = XferProgress(clock = { 0 }, post = { it() })
        p.beginBatch(sending = true, total = 3, folder = "Trip")
        p.addBytes(100)
        p.startFile("a", 40)
        p.fileDone("a", XferFailure.REFUSED)
        assertEquals(40, p.snapshot.percent)
        p.startFile("b", 0)
        assertEquals(40, p.snapshot.percent)
        p.fileDone("b", null)
        p.startFile("c", 60)
        assertEquals(40, p.snapshot.percent)
        p.fileDone("c", null)
        assertEquals(100, p.snapshot.percent)
    }

    @Test
    fun aReceivedFolderTakesItsTotalsFromThePromise() {
        val p = XferProgress(clock = { 0 }, post = { it() })
        p.beginBatch(sending = false, total = 0)
        p.expect(2, 100, "Trip")
        p.startFile("a", 25)
        p.fileDone("a", null)
        assertEquals(25, p.snapshot.percent)
        assertEquals("Trip", p.snapshot.folder)
    }

    @Test
    fun aFolderAnnouncedAfterAnotherReachedItsEndMovesTheBarAgain() {
        val p = XferProgress(clock = { 0 }, post = { it() })
        p.beginBatch(sending = false, total = 0)
        p.expect(1, 100, "A")
        p.startFile("a", 100)
        p.fileDone("a", null)
        assertEquals(100, p.snapshot.percent)
        p.expect(1, 900, "B")
        assertEquals(10, p.snapshot.percent)
    }

    @Test
    fun aFolderAfterALooseFileCountsItsOwnShare() {
        val p = XferProgress(clock = { 0 }, post = { it() })
        p.beginBatch(sending = false, total = 0)
        p.startFile("a", 10)
        p.fileDone("a", null)
        p.expect(1, 990, "Trip")
        p.startFile("b", 990)
        assertEquals(1, p.snapshot.percent)
    }

    @Test
    fun aFolderAddedMidSendLowersTheBarToTheNewShare() {
        val p = XferProgress(clock = { 0 }, post = { it() })
        p.beginBatch(sending = true, total = 2, folder = "A")
        p.addBytes(100)
        p.startFile("a", 100)
        p.bytes(90)
        assertEquals(90, p.snapshot.percent)
        p.addToBatch(1, "B")
        p.addBytes(900)
        assertEquals(9, p.snapshot.percent)
    }
}
