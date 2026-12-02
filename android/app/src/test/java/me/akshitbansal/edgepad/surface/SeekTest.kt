package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.ActionId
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
    fun seekingNeedsTheSwitchAndTheLaptop() {
        assertTrue(Seek.active(enabled = true, laptopSeeks = true))
        assertFalse(Seek.active(enabled = true, laptopSeeks = false))
        assertFalse(Seek.active(enabled = false, laptopSeeks = true))
    }

    @Test
    fun skipButtonsSeekOnlyWhenActive() {
        assertEquals(Seek.frame(-10), Seek.route(ActionId.PREVIOUS_TRACK, true, 10, 30))
        assertEquals(Seek.frame(30), Seek.route(ActionId.NEXT_TRACK, true, 10, 30))
        assertEquals(ActionId.PREVIOUS_TRACK.frame(), Seek.route(ActionId.PREVIOUS_TRACK, false, 10, 30))
        assertEquals(ActionId.NEXT_TRACK.frame(), Seek.route(ActionId.NEXT_TRACK, false, 10, 30))
        assertEquals(ActionId.PLAY_PAUSE.frame(), Seek.route(ActionId.PLAY_PAUSE, true, 10, 30))
    }

    @Test
    fun theSizeIsHeldToTheWireRange() {
        assertEquals("+1", Seek.text(0))
        assertEquals("+600", Seek.text(9000))
        assertEquals("-600", Seek.text(-9000))
    }
}
