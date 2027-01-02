package me.akshitbansal.edgepad.widget

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetTapPaddingTest {
    @Test
    fun paddingLeavesTheRectangleInPixels() {
        val rects = floatArrayOf(0f, 0f, 0f, 0f, 0.1f, 0.25f, 0.5f, 0.75f)
        assertArrayEquals(intArrayOf(50, 25, 250, 25), tapPadding(rects, 4, 200f, 40f, 2.5f))
    }

    @Test
    fun anEmptyRectangleHasNoPadding() {
        assertNull(tapPadding(FloatArray(4), 0, 200f, 40f, 2f))
        assertNull(tapPadding(floatArrayOf(0.2f, 0.5f, 0.6f, 0.5f), 0, 200f, 40f, 2f))
    }

    @Test
    fun anEdgeIsZeroAndNeverNegative() {
        assertArrayEquals(
            intArrayOf(0, 0, 200, 0),
            tapPadding(floatArrayOf(0f, -0.01f, 0.5f, 1.01f), 0, 200f, 40f, 2f),
        )
    }
}
