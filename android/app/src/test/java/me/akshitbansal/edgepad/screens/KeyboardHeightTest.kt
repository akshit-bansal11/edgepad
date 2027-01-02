package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardHeightTest {
    @Test
    fun byDefaultAKeyIsAsHighAsItIsWide() {
        KeyboardSize.entries.forEach { size ->
            val board = layoutFor(size)
            val rows = board.rows.size
            val width = board.width * 50f + 2 * BOARD_PAD_DP
            val height = KeyboardHeight.height(width, 2000f, board.width, rows, 0)
            assertEquals(size.name, rows * 50f + 2 * BOARD_PAD_DP, height, 0.01f)
        }
    }

    @Test
    fun theLimitsAreTheLeastRowAndTheRoom() {
        KeyboardSize.entries.forEach { size ->
            val rows = layoutFor(size).rows.size
            val limits = KeyboardHeight.limits(600f, 900f, rows)
            assertEquals(size.name, -40, limits.first)
            assertEquals(size.name, 50, limits.last)
            val tight = KeyboardHeight.limits(rows * 40f + 12f, 900f, rows)
            assertTrue(size.name, tight.first > -40)
        }
    }

    @Test
    fun withNoRoomAboveTheSliderEndsAtZero() {
        val limits = KeyboardHeight.limits(360f, 360f, 6)
        assertEquals(0, limits.last)
        assertEquals(0, KeyboardHeight.percentAt(KeyboardHeight.steps(limits), limits))
        assertEquals(KeyboardHeight.steps(limits), KeyboardHeight.stepOf(0, limits))
    }

    @Test
    fun theSliderReachesBothEnds() {
        val limits = -40..50
        assertEquals(-40, KeyboardHeight.percentAt(0, limits))
        assertEquals(50, KeyboardHeight.percentAt(KeyboardHeight.steps(limits), limits))
        assertEquals(0, KeyboardHeight.percentAt(KeyboardHeight.stepOf(0, limits), limits))
    }
}
