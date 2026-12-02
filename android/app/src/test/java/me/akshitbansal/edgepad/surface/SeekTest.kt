package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekTest {
    @Test
    fun theSignIsAlwaysWritten() {
        assertEquals("+30", Seek.text(30))
        assertEquals("-10", Seek.text(-10))
    }

    @Test
    fun theSizeIsHeldToTheWireRange() {
        assertEquals("+1", Seek.text(0))
        assertEquals("+600", Seek.text(9000))
        assertEquals("-600", Seek.text(-9000))
    }
}
