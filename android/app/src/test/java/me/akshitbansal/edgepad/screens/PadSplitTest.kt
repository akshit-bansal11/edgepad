package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PadSplitTest {
    private val widest = KeyboardSize.entries.maxOf { layoutFor(it).width }
    private val usual = layoutFor(KeyboardSize.SEVENTY_FIVE).width

    @Test
    fun `sideways the pad is on the right and the keyboard keeps two thirds or more`() {
        for (width in listOf(800f, 900f, 1280f)) {
            val split = padSplit(width, width / 2, usual, widest)
            assertEquals(PadPlace.SIDE, split.place)
            assertTrue(split.keyboardWidth >= width * 2 / 3 - 1)
            assertTrue(split.keyboardWidth <= width * 3 / 4 + 1)
        }
    }

    @Test
    fun `a tablet held upright has the pad below`() {
        assertEquals(PadPlace.BELOW, padSplit(800f, 1200f, usual, widest).place)
    }

    @Test
    fun `too narrow a screen keeps the keyboard only`() {
        assertEquals(PadPlace.NONE, padSplit(360f, 740f, usual, widest).place)
        assertEquals(PadPlace.NONE, padSplit(480f, 320f, usual, widest).place)
        assertEquals(PadPlace.NONE, padSplit(800f, 360f, widest, widest).place)
    }

    @Test
    fun `a shown pad never makes keys narrower than the most crowded board alone`() {
        for (size in KeyboardSize.entries) {
            val units = layoutFor(size).width
            for (width in 320..1600 step 20) {
                for (height in listOf(300f, 400f, 800f, 1200f)) {
                    val split = padSplit(width.toFloat(), height, units, widest)
                    if (split.place == PadPlace.NONE) continue
                    val least = minOf(40f, (maxOf(width.toFloat(), height) - 12f) / widest)
                    assertTrue((split.keyboardWidth - 12f) / units >= least)
                }
            }
        }
    }
}
