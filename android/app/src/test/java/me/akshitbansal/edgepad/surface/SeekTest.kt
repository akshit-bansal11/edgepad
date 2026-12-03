package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekTest {
    @Test
    fun theSignIsAlwaysWritten() {
        assertEquals("+30", Seek.text(30))
        assertEquals("-10", Seek.text(-10))
    }

    @Test
    fun seekingNeedsTheSwitchTheLaptopAndATimeline() {
        assertTrue(Seek.active(enabled = true, laptopSeeks = true, timeline = true))
        assertFalse(Seek.active(enabled = true, laptopSeeks = false, timeline = true))
        assertFalse(Seek.active(enabled = false, laptopSeeks = true, timeline = true))
    }

    @Test
    fun mediaWithNoTimelineShowsNoSeekButtons() {
        // VLC 3 sends no TEXT 2: the switch is on and the laptop seeks, but there is nothing to seek in.
        assertFalse(Seek.active(enabled = true, laptopSeeks = true, timeline = false))
    }

    @Test
    fun theSizeIsHeldToTheWireRange() {
        assertEquals("+1", Seek.text(0))
        assertEquals("+600", Seek.text(9000))
        assertEquals("-600", Seek.text(-9000))
    }

    @Test
    fun storedSecondsSnapToTheSliderSteps() {
        assertEquals(20, Seek.stepped(21))
        assertEquals(25, Seek.stepped(23))
        assertEquals(5, Seek.stepped(1))
        assertEquals(120, Seek.stepped(500))
        assertEquals(30, Seek.stepped(30))
    }
}
