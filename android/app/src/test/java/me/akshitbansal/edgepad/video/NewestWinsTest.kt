package me.akshitbansal.edgepad.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewestWinsTest {
    private val gate = NewestWins()

    @Test
    fun onlyTheNewestCountsUnlessItHidesThePicture() {
        val live = gate.arrived()
        val locked = gate.arrived(always = true)
        val again = gate.arrived()
        assertFalse(live())
        assertTrue(locked())
        assertTrue(again())
    }
}
