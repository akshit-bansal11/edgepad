package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PadLookTest {
    @Test
    fun ticksLightTowardsThePushAndMoreWithItsStrength() {
        assertTrue(tickReach(90f, 90f, 1f) > tickReach(90f, 90f, 0.5f))
        assertTrue(tickReach(270f, 90f, 1f) < 0f)
        assertTrue(tickReach(354f, 6f, 1f) > 0f)
        assertTrue(tickReach(90f, 90f, 0.05f) < 0f)
        val lit = { push: Float -> (0 until 60).count { tickReach(it * 6f, 0f, push) >= 0f } }
        assertTrue(lit(1f) > lit(0.3f))
    }

    @Test
    fun aTriggerFillsAsFarAsItIsPulled() {
        assertEquals(0f, triggerFill(0), 0f)
        assertEquals(1f, triggerFill(255), 0f)
        assertEquals(0.5f, triggerFill(128), 0.01f)
    }
}
