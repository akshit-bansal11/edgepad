package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarryMathTest {
    private val delta = 0.001f

    @Test
    fun theCoveredPageKeepsAThirdOfTheWidthTowardTheStartEdge() {
        assertEquals(-300f, CarryMath.behindX(1f, 1000f, false), delta)
        assertEquals(300f, CarryMath.behindX(1f, 1000f, true), delta)
    }

    @Test
    fun aPageAtRestIsNotShiftedOrDimmed() {
        assertEquals(0f, CarryMath.behindX(0f, 1000f, false), delta)
        assertEquals(1f, CarryMath.behindAlpha(0f), delta)
    }

    @Test
    fun theCoveredPageDimsToSeventyPercent() {
        assertEquals(0.7f, CarryMath.behindAlpha(1f), delta)
        assertEquals(0.85f, CarryMath.behindAlpha(0.5f), delta)
    }

    @Test
    fun aMarkIsFreshForSixHundredMilliseconds() {
        assertTrue(CarryMath.fresh(1000L, 1600L))
        assertFalse(CarryMath.fresh(1000L, 1601L))
    }
}
