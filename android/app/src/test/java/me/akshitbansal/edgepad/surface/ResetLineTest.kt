package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test

class ResetLineTest {
    private val delta = 0.001f

    @Test
    fun linesThatFitKeepTheirSize() {
        assertEquals(12f, resetSize(12f, 80f, 100f, 10f), delta)
    }

    @Test
    fun theWidestLineSetsTheSizeOfBoth() {
        assertEquals(10f, resetSize(12f, 120f, 100f, 8f), delta)
    }

    @Test
    fun theSizeStopsAtTheFloor() {
        assertEquals(11f, resetSize(12f, 300f, 100f, 11f), delta)
        // A tile made very small is not blown apart by it.
        assertEquals(15f, resetSize(12f, 300f, 100f, 40f), delta)
    }

    @Test
    fun aSentenceThatDoesNotFitGivesWayToItsDuration() {
        assertEquals("Resets in 4 h", resetPhrase("Resets in 4 h", "4 h", 120f, 12f, 10f, 100f))
        assertEquals("4 h", resetPhrase("Resets in 4 h", "4 h", 300f, 12f, 11f, 100f))
    }
}
