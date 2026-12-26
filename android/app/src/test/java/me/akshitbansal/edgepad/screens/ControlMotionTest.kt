package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlMotionTest {
    private fun knob(
        on: Float,
        held: Float,
        rtl: Boolean = false,
    ) = ControlMath.knob(52f, 4f, 24f, 30f, on, held, rtl)

    @Test
    fun theKnobRestsAtEitherEnd() {
        assertEquals(4f to 24f, knob(0f, 0f))
        assertEquals(24f to 24f, knob(1f, 0f))
    }

    @Test
    fun aHeldKnobWidensAwayFromItsSide() {
        assertEquals(4f to 30f, knob(0f, 1f))
        assertEquals(18f to 30f, knob(1f, 1f))
    }

    @Test
    fun rightToLeftIsTheMirror() {
        assertEquals(24f to 24f, knob(0f, 0f, rtl = true))
        assertEquals(4f to 24f, knob(1f, 0f, rtl = true))
    }

    @Test
    fun nothingMovesWithAnimationsOffOrBeforeTheFirstDraw() {
        assertTrue(ControlMath.animates(drawn = true, motion = true))
        assertFalse(ControlMath.animates(drawn = true, motion = false))
        assertFalse(ControlMath.animates(drawn = false, motion = true))
    }
}
