package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XferStopTest {
    private fun failed(vararg why: XferFailure) = why.map { XferFailed("a", it) }

    @Test
    fun aStopAPersonMadeSaysNothingAndARealFailureStillDoes() {
        assertTrue(stoppedByPerson(failed(XferFailure.STOPPED, XferFailure.NOT_SENT), here = false))
        assertTrue(stoppedByPerson(failed(XferFailure.CANCELLED, XferFailure.NOT_SENT), here = true))
        // An older laptop's Stop, or a laptop's timeout or read error, comes as CANCELLED alone.
        assertFalse(stoppedByPerson(failed(XferFailure.CANCELLED), here = false))
        assertFalse(stoppedByPerson(failed(XferFailure.DAMAGED, XferFailure.STOPPED), here = false))
        assertFalse(stoppedByPerson(failed(XferFailure.TIMED_OUT), here = true))
        assertFalse(stoppedByPerson(emptyList(), here = true))
    }

    @Test
    fun aStoppedBatchLeavesNoCard() {
        val progress = XferProgress(post = { it() })
        progress.beginBatch(sending = true, total = 2)
        progress.startFile("a", 1)
        progress.requestCancel()
        progress.fileDone("a", XferFailure.CANCELLED)
        progress.fileDone("b", XferFailure.NOT_SENT)
        progress.endBatch()

        assertEquals(XferPhase.IDLE, progress.snapshot.phase)
    }

    @Test
    fun onlyATransferIdIsReadFromAStop() {
        assertEquals(255, stopId("255"))
        for (bad in listOf("", "0", "256", "+1", " 1", "a")) assertNull(bad, stopId(bad))
    }
}
