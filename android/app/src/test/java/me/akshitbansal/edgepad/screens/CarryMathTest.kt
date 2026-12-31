package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarryMathTest {
    private val delta = 0.001f

    @Test
    fun theArrivingPopupIsUnseenForAThirdAndWholeAtTheEnd() {
        assertEquals(0f, CarryMath.arriveAlpha(0f), delta)
        assertEquals(0f, CarryMath.arriveAlpha(1f / 3f), delta)
        assertEquals(0.5f, CarryMath.arriveAlpha(2f / 3f), delta)
        assertEquals(1f, CarryMath.arriveAlpha(1f), delta)
    }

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

    @Test
    fun theClipGrowsFromTheTileToTheWholeStage() {
        val tile = CarryMath.Box(100f, 200f, 300f, 400f)
        assertEquals(tile, CarryMath.between(tile, 1000f, 2000f, 0f))
        assertEquals(CarryMath.Box(50f, 100f, 650f, 1200f), CarryMath.between(tile, 1000f, 2000f, 0.5f))
        assertEquals(CarryMath.Box(0f, 0f, 1000f, 2000f), CarryMath.between(tile, 1000f, 2000f, 1f))
    }

    @Test
    fun theCornersSquareOffAsTheClipGrows() {
        assertEquals(40f, CarryMath.radius(40f, 0f), delta)
        assertEquals(10f, CarryMath.radius(40f, 0.75f), delta)
        assertEquals(0f, CarryMath.radius(40f, 1f), delta)
    }

    @Test
    fun aShrinkingPageFadesInTheLastThird() {
        assertEquals(1f, CarryMath.shrinkAlpha(0.5f), delta)
        assertEquals(0.5f, CarryMath.shrinkAlpha(5f / 6f), delta)
        assertEquals(0f, CarryMath.shrinkAlpha(1f), delta)
    }

    @Test
    fun aRememberedTileFitsOnlyTheStageItWasIn() {
        val tile = CarryMath.Box(100f, 200f, 300f, 400f)
        assertTrue(CarryMath.fits(tile, 1000, 2000, 1000, 2000))
        assertFalse(CarryMath.fits(tile, 1000, 2000, 2000, 1000))
        assertFalse(CarryMath.fits(CarryMath.Box(900f, 200f, 1100f, 400f), 1000, 2000, 1000, 2000))
        assertFalse(CarryMath.fits(CarryMath.Box(100f, 200f, 100f, 400f), 1000, 2000, 1000, 2000))
    }
}
