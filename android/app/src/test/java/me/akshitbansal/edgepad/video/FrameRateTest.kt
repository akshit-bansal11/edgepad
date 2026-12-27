package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameRateTest {
    private val rate = FlexRate()
    private var now = 0L

    /** One second of thirty pictures, [missed] of them finding no room, each acknowledged after [roundTripMs]. */
    private fun second(
        roundTripMs: Int = 20,
        missed: Int = 0,
        workMs: Long = 1,
    ) {
        repeat(30) {
            rate.picture(left = it >= missed)
            rate.acknowledged(roundTripMs)
            rate.worked(workMs)
        }
        now += 1_000
        rate.tick(now)
    }

    @Test
    fun aGoodConnectionClimbsToTheCapAStepEveryFiveSeconds() {
        rate.limit(120, fixed = false, hot = false)
        assertEquals(60, rate.step)
        repeat(5) { second() }
        assertEquals(90, rate.step)
        repeat(5) { second() }
        assertEquals(120, rate.step)
        repeat(20) { second() }
        assertEquals(120, rate.step)
        assertEquals(30_000_000, rate.bitsPerSecond)
    }

    @Test
    fun aSlowConnectionLosesBitsFirstThenSteps() {
        rate.limit(120, fixed = false, hot = false)
        second()
        second(missed = 10)
        assertEquals(60, rate.step)
        assertEquals(7_500_000, rate.bitsPerSecond)
        repeat(4) { second(roundTripMs = 100) }
        assertTrue(rate.step < 60)
        repeat(20) { second(missed = 10) }
        assertEquals(24, rate.step)
        assertEquals(FlexRate.MIN_BITS, rate.bitsPerSecond)
    }

    @Test
    fun workTakingTooLongStepsDownAtOnce() {
        rate.limit(60, fixed = false, hot = false)
        second(workMs = 15)
        assertEquals(45, rate.step)
    }

    @Test
    fun aStepUpThatFailsWaitsTwiceAsLong() {
        rate.limit(90, fixed = false, hot = false)
        repeat(5) { second() }
        assertEquals(90, rate.step)
        second(workMs = 15)
        assertEquals(60, rate.step)
        repeat(9) { second() }
        assertEquals(60, rate.step)
        second()
        assertEquals(90, rate.step)
    }

    @Test
    fun aHotPhoneIsHeldAtThirtyAndRecovers() {
        rate.limit(120, fixed = false, hot = true)
        assertEquals(30, rate.step)
        rate.limit(120, fixed = false, hot = false)
        assertEquals(30, rate.step)
        repeat(5) { second() }
        assertEquals(45, rate.step)
    }

    @Test
    fun theCapIsItselfAStep() {
        rate.limit(75, fixed = false, hot = false)
        repeat(5) { second() }
        assertEquals(75, rate.step)
    }

    @Test
    fun aFixedRateStaysAndOnlyItsBitsMove() {
        rate.limit(100, fixed = true, hot = false)
        repeat(10) { second(missed = 10, workMs = 30) }
        assertEquals(100, rate.step)
        assertEquals(FlexRate.MIN_BITS, rate.bitsPerSecond)
    }

    @Test
    fun aStillScreenChangesNothing() {
        rate.limit(120, fixed = false, hot = false)
        repeat(30) { rate.tick(1_000L * it) }
        assertEquals(60, rate.step)
        assertEquals(3, rate.inFlight)
    }

    @Test
    fun roomFollowsTheRoundTripAndShrinksInTrouble() {
        rate.limit(60, fixed = true, hot = false)
        second(roundTripMs = 100)
        assertEquals(7, rate.inFlight)
        second(roundTripMs = 200, missed = 10)
        assertEquals(6, rate.inFlight)
        rate.limit(120, fixed = true, hot = false)
        repeat(12) { second(roundTripMs = 500) }
        assertEquals(FlexRate.MAX_IN_FLIGHT, rate.inFlight)
    }

    @Test
    fun theSliderEndsAtTheScreensRate() {
        assertEquals(60, screenRate(59.99f))
        assertEquals(90, screenRate(90f))
        assertEquals(120, screenRate(120.0001f))
        assertEquals(120, screenRate(240f))
        assertEquals(24, screenRate(10f))
    }

    @Test
    fun aCodecThatCannotKeepUpGetsLess() {
        assertEquals(120, supportedRate(120) { true })
        assertEquals(60, supportedRate(120) { it <= 60 })
        assertEquals(24, supportedRate(120) { false })
    }

    private fun few(
        pictures: Int,
        roundTripMs: Int,
        missed: Int = 0,
        workMs: Long = 1,
    ) {
        repeat(pictures) {
            rate.picture(left = true)
            rate.acknowledged(roundTripMs)
            rate.worked(workMs)
        }
        repeat(missed) { rate.picture(left = false) }
        now += 1_000
        rate.tick(now)
    }

    @Test
    fun aNearlyStillScreenWithSlowRoundTripsKeepsItsStepAndBits() {
        second(roundTripMs = 14)
        val bits = rate.bitsPerSecond
        repeat(60) { few(3, if (it % 2 == 0) 31 else 77) }
        assertEquals(60, rate.step)
        assertEquals(bits, rate.bitsPerSecond)
        repeat(2) { second(roundTripMs = 14) }
        assertEquals(60, rate.step)
        assertEquals(bits, rate.bitsPerSecond)
    }

    @Test
    fun fewPicturesWithAMissedOneStillLoseBits() {
        val bits = rate.bitsPerSecond
        few(3, 20, missed = 1)
        assertTrue(rate.bitsPerSecond < bits)
    }

    @Test
    fun fewPicturesThatTakeTooLongStillStepDown() {
        few(3, 20, workMs = 500)
        assertEquals(45, rate.step)
    }

    @Test
    fun tenLatePicturesASecondStillLoseBits() {
        second(roundTripMs = 14)
        val bits = rate.bitsPerSecond
        few(10, 77)
        assertTrue(rate.bitsPerSecond < bits)
    }
}
