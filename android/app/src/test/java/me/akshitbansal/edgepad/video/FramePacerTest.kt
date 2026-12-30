package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePacerTest {
    private val pacer = FramePacer()

    private fun at(now: Long) = pacer.showAt(now, PERIOD)

    @Test
    fun evenlySpacedPicturesAreNotDelayed() {
        for (n in 0..4) assertEquals(START + n * PERIOD, at(START + n * PERIOD))
    }

    @Test
    fun twoPicturesCloseTogetherLandOnePeriodApart() {
        assertEquals(START, at(START))
        assertEquals(START + PERIOD, at(START + MS))
    }

    @Test
    fun aBurstNeverGetsMoreThanOnePeriodAhead() {
        for (n in 0..4) {
            val now = START + n * MS
            assertTrue(at(now) - now in 0..PERIOD)
        }
    }

    @Test
    fun aLongPauseStartsAgain() {
        at(START)
        at(START + MS)
        assertEquals(START + 10 * PERIOD, at(START + 10 * PERIOD))
    }

    @Test
    fun anUnknownPeriodIsNow() {
        assertEquals(START, pacer.showAt(START, 0))
        assertEquals(START + MS, pacer.showAt(START + MS, 0))
    }

    @Test
    fun resetForgetsThePictureBefore() {
        at(START)
        pacer.reset()
        assertEquals(START + MS, at(START + MS))
    }

    private companion object {
        const val MS = 1_000_000L
        const val PERIOD = 8_333_333L
        const val START = 1_000 * MS
    }
}
