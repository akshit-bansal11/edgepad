package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRevealTest {
    private fun wanted(
        motion: Boolean = true,
        lowMemory: Boolean = false,
        secret: Boolean = false,
        looksDifferent: Boolean = true,
    ) = ThemeReveal.wanted(motion, lowMemory, secret, looksDifferent)

    @Test
    fun aChosenChangeOpensAsACircle() {
        assertTrue(wanted())
    }

    @Test
    fun theCircleIsSkipped() {
        assertFalse(wanted(motion = false))
        assertFalse(wanted(lowMemory = true))
        assertFalse(wanted(secret = true))
        assertFalse(wanted(looksDifferent = false))
    }

    @Test
    fun theCircleReachesTheFarthestCorner() {
        assertEquals(500f, ThemeReveal.reach(0f, 0f, 300f, 400f), 0.01f)
        assertEquals(500f, ThemeReveal.reach(300f, 400f, 300f, 400f), 0.01f)
    }
}
