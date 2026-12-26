package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test

class DialHitTest {
    private val own = DialHit.own(100f, 1f)
    private val wide = DialHit.wide(100f, 1f)
    private val upright = Perimeter(1080f, 2400f, 60f)
    private val sideways = Perimeter(2400f, 1080f, 60f)

    private fun pick(
        perimeter: Perimeter,
        off: Float,
        inward: Float,
        onControl: Boolean = false,
    ): Int {
        val centres = floatArrayOf(perimeter.lengthAt(0.5f), perimeter.lengthAt(0.5f) + 220f)
        return DialHit.pick(perimeter, centres[0] + off, inward, centres, own, wide, onControl) { _, _ -> 100f }
    }

    @Test
    fun theMarginIsAFifthOfTheThicknessOnEverySide() {
        assertEquals(120f, wide.depth, 0.01f)
        assertEquals(20f, wide.slack, 0.01f)
    }

    @Test
    fun insideInTheMarginAndJustOutside() {
        for (perimeter in listOf(upright, sideways)) {
            assertEquals(0, pick(perimeter, 0f, 50f))
            assertEquals(0, pick(perimeter, -119f, 50f))
            assertEquals(0, pick(perimeter, 0f, 119f))
            assertEquals(-1, pick(perimeter, -121f, 50f))
            assertEquals(-1, pick(perimeter, 0f, 121f))
        }
    }

    @Test
    fun betweenTwoTheNearerRulerWins() {
        assertEquals(0, pick(upright, 105f, 50f))
        assertEquals(1, pick(upright, 115f, 50f))
    }

    @Test
    fun aControlKeepsItsOwnAreaFromTheMarginOnly() {
        assertEquals(0, pick(upright, 0f, 99f, onControl = true))
        assertEquals(-1, pick(upright, 0f, 110f, onControl = true))
        assertEquals(-1, pick(upright, -115f, 50f, onControl = true))
    }
}
