package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.link.xfer.XferFailed
import me.akshitbansal.edgepad.link.xfer.XferFailure
import me.akshitbansal.edgepad.link.xfer.XferPhase
import me.akshitbansal.edgepad.link.xfer.XferSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class XferCardTest {
    private val base = XferSnapshot.IDLE

    private fun failed(n: Int) = List(n) { XferFailed("f$it", XferFailure.REFUSED) }

    @Test
    fun titleKinds() {
        val running = base.copy(phase = XferPhase.RUNNING, sending = true)
        assertEquals(CardTitle.RUNNING_SEND, titleKind(running))
        assertEquals(CardTitle.RUNNING_RECEIVE, titleKind(running.copy(sending = false)))
        val finished = running.copy(phase = XferPhase.FINISHED)
        assertEquals(CardTitle.DONE_ALL, titleKind(finished.copy(done = 5)))
        assertEquals(CardTitle.DONE_SOME, titleKind(finished.copy(done = 3, failed = failed(2))))
        assertEquals(CardTitle.FAILED_ONE, titleKind(finished.copy(failed = failed(1))))
        assertEquals(CardTitle.FAILED_MANY, titleKind(finished.copy(failed = failed(2))))
    }

    @Test
    fun buttonsFollowTheState() {
        val running = base.copy(phase = XferPhase.RUNNING, sending = true)
        assertEquals(CardButtons(hold = true, resume = false, stop = true, retry = false), buttonsOf(running))
        val held = CardButtons(hold = true, resume = true, stop = true, retry = false)
        assertEquals(held, buttonsOf(running.copy(paused = true, heldHere = true)))
        val theirs = CardButtons(hold = false, resume = true, stop = true, retry = false)
        assertEquals(theirs, buttonsOf(running.copy(paused = true)))
        val failedSend = running.copy(phase = XferPhase.FINISHED, failed = failed(1))
        assertEquals(CardButtons(hold = false, resume = false, stop = false, retry = true), buttonsOf(failedSend))
        // No laptop to send to, or only files that are too big: no button that cannot work.
        assertFalse(buttonsOf(failedSend, canRetry = false).retry)
        val tooBig = failedSend.copy(failed = listOf(XferFailed("a", XferFailure.TOO_BIG)))
        assertFalse(buttonsOf(tooBig).retry)
        val received = failedSend.copy(sending = false)
        assertEquals(CardButtons(hold = false, resume = false, stop = false, retry = false), buttonsOf(received))
    }

    @Test
    fun aReceiveSaysSavedAsSoonAsEverythingAnnouncedIsIn() {
        val receiving = base.copy(phase = XferPhase.RUNNING, between = true, done = 1, savedTop = "")
        assertEquals(CardTitle.DONE_ALL, titleKind(receiving))
        val saved = CardButtons(hold = false, resume = false, stop = false, retry = false, open = true)
        assertEquals(saved, buttonsOf(receiving))
        assertEquals(CardTitle.RUNNING_RECEIVE, titleKind(receiving.copy(total = 3)))
        assertEquals(CardTitle.DONE_ALL, titleKind(receiving.copy(total = 3, done = 3)))
        assertEquals(CardTitle.DONE_SOME, titleKind(receiving.copy(total = 3, done = 2, failed = failed(1))))
        assertEquals(CardTitle.FAILED_ONE, titleKind(receiving.copy(done = 0, failed = failed(1))))
        // A file following late, and a send, wait for their own end.
        assertEquals(CardTitle.RUNNING_RECEIVE, titleKind(receiving.copy(between = false)))
        assertEquals(CardTitle.RUNNING_SEND, titleKind(receiving.copy(sending = true)))
    }

    @Test
    fun aClosedCardComesBackForTheNextFileAfterSavedAndForAFailure() {
        val running = base.copy(phase = XferPhase.RUNNING)
        val saved = running.copy(between = true, done = 1)
        // Closed while running: stays closed, between files too.
        assertEquals(true, staysHidden(saved, closedSettled = false, failedAtClose = 0))
        assertEquals(true, staysHidden(running, closedSettled = false, failedAtClose = 0))
        assertEquals(true, staysHidden(saved, closedSettled = true, failedAtClose = 0))
        assertEquals(false, staysHidden(running, closedSettled = true, failedAtClose = 0))
        val bad = saved.copy(failed = failed(1))
        assertEquals(false, staysHidden(bad, closedSettled = false, failedAtClose = 0))
    }

    @Test
    fun countShowsOnlyForABatchOfSeveral() {
        val running = base.copy(phase = XferPhase.RUNNING, sending = true, index = 2, total = 5)
        assertEquals(true, showsCount(running))
        assertEquals(false, showsCount(running.copy(total = 1)))
        assertEquals(false, showsCount(running.copy(index = 0)))
    }

    @Test
    fun oneFailureBesideOneArrivedIsPartialNotFailedOne() {
        val finished = base.copy(phase = XferPhase.FINISHED, sending = true, done = 1, failed = failed(1))
        assertEquals(CardTitle.DONE_SOME, titleKind(finished))
    }

    @Test
    fun aLongNameIsShortenedAndTheWordsAfterItStay() {
        val name = "edgepad-test-1100mb.bin"
        val title = "$name could not be sent"
        assertEquals(title, fittedTitle(title, name) { true })
        val cut = fittedTitle(title, name) { it.length <= 36 }
        assertEquals(36, cut.length)
        assertEquals(true, cut.endsWith(".bin could not be sent") && '…' in cut)
        // Nothing to shorten: the words take the lines they need.
        assertEquals("3 files not sent", fittedTitle("3 files not sent", name) { false })
    }
}
