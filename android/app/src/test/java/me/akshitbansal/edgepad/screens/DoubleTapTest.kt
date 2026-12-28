package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubleTapTest {
    @Test
    fun `only a finger past the slop is a drag`() {
        assertFalse(movedPast(12f, -12f, slop = 12f))
        assertTrue(movedPast(0f, -13f, slop = 12f))
    }

    private fun twice(
        same: Boolean = true,
        gapMs: Long = 100,
        dx: Float = 0f,
        dy: Float = 0f,
    ) = isDoubleTap(same, gapMs, timeoutMs = 300, dx = dx, dy = dy, slop = 100)

    @Test
    fun `a second tap on the same overlay in time and close by`() {
        assertTrue(twice())
        assertTrue(twice(gapMs = 300, dx = 60f, dy = 80f))
    }

    @Test
    fun `not another overlay, too late, or too far`() {
        assertFalse(twice(same = false))
        assertFalse(twice(gapMs = 301))
        assertFalse(twice(dx = 80f, dy = 80f))
    }
}
