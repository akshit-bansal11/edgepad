package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneLevelsTest {
    @Test
    fun aPercentBecomesAStepWithinTheStreamsRange() {
        assertEquals(0, stepFor(0, 0, 15))
        assertEquals(15, stepFor(100, 0, 15))
        assertEquals(8, stepFor(50, 0, 15))
        assertEquals(1, stepFor(0, 1, 255))
    }

    @Test
    fun aStepReadsBackAsAPercentWithinTheLimits() {
        assertEquals(0, percentOf(1, 1, 255))
        assertEquals(100, percentOf(255, 1, 255))
        assertEquals(100, percentOf(4095, 1, 255))
        assertEquals(0, percentOf(3, 5, 5))
    }
}
