package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AckLedgerTest {
    private val acked = mutableListOf<Int>()
    private val ledger = AckLedger(ack = { acked += it }, timeoutMs = 500)

    @Test
    fun eachPictureOutAcknowledgesItsFrame() {
        ledger.arrived(1, 0)
        ledger.output(1, 10)
        ledger.arrived(2, 20)
        ledger.output(2, 30)
        assertEquals(listOf(1, 2), acked)
        assertNull(ledger.deadline)
    }

    @Test
    fun aDecoderOneFrameBehindIsAnsweredForOnAStaticScreen() {
        ledger.arrived(1, 0)
        assertEquals(AckLedger.Stall.NONE, ledger.tick(499))
        assertEquals(AckLedger.Stall.ASK_KEYFRAME, ledger.tick(500))
        ledger.arrived(2, 510)
        ledger.output(1, 520)
        assertEquals(listOf(1), acked)
        assertEquals(AckLedger.Stall.ASK_KEYFRAME, ledger.tick(1_020))
        assertEquals(listOf(1, 2), acked)
    }

    @Test
    fun aDecoderThatHoldsAWindowIsAnsweredOnArrivalOnceItShows() {
        for (seq in 1..3) ledger.arrived(seq, 0)
        ledger.tick(500)
        ledger.arrived(4, 510)
        ledger.output(1, 520)
        assertEquals(listOf(1, 2, 3, 4), acked)
        ledger.arrived(5, 530)
        assertEquals(listOf(1, 2, 3, 4, 5), acked)
        // Nothing out after that still times out.
        assertEquals(AckLedger.Stall.ASK_KEYFRAME, ledger.tick(1_030))
        assertEquals(listOf(1, 2, 3, 4, 5), acked)
    }

    @Test
    fun aNewCodecIsWaitedForAgain() {
        for (seq in 1..3) ledger.arrived(seq, 0)
        ledger.tick(500)
        ledger.output(1, 520)
        ledger.reset()
        acked.clear()
        ledger.arrived(4, 530)
        assertEquals(emptyList<Int>(), acked)
    }

    @Test
    fun aSkippedPictureIsAcknowledgedByTheOneAfterIt() {
        for (seq in 1..3) ledger.arrived(seq, 0)
        ledger.output(3, 10)
        assertEquals(listOf(1, 2, 3), acked)
    }

    @Test
    fun aDecoderThatGivesNothingIsGivenUpOnTheFifthTime() {
        var now = 0L
        repeat(4) {
            ledger.arrived(it, now)
            now += 500
            assertEquals(AckLedger.Stall.ASK_KEYFRAME, ledger.tick(now))
        }
        ledger.arrived(4, now)
        assertEquals(AckLedger.Stall.GIVE_UP, ledger.tick(now + 500))
    }

    @Test
    fun droppedFramesDoNotHideThatNothingComesOut() {
        ledger.arrived(1, 0)
        ledger.dropped(1)
        ledger.arrived(2, 400)
        assertEquals(AckLedger.Stall.ASK_KEYFRAME, ledger.tick(500))
        assertEquals(listOf(1, 2), acked)
    }

    @Test
    fun aLateOutputOrDropNeverAcknowledgesTwice() {
        ledger.arrived(1, 0)
        ledger.tick(500)
        ledger.output(1, 600)
        ledger.dropped(1)
        ledger.flush()
        assertEquals(listOf(1), acked)
    }

    @Test
    fun theThirdKeyframeTooBigGivesUp() {
        assertFalse(ledger.keyframeTooBig())
        assertFalse(ledger.keyframeTooBig())
        assertTrue(ledger.keyframeTooBig())
    }
}
