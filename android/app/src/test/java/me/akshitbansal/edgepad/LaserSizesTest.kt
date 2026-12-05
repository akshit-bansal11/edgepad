package me.akshitbansal.edgepad

import org.junit.Assert.assertEquals
import org.junit.Test

class LaserSizesTest {
    @Test
    fun theFiveStepsAreTheSharedWireValues() {
        assertEquals(listOf(6, 10, 15, 20, 26), LaserSizes.STEPS.toList())
        assertEquals(listOf(6, 10, 15, 20, 26), (0..4).map { LaserSizes.at(it) })
    }

    @Test
    fun oldSmallMediumLargeMoveToStepsTwoThreeFour() {
        assertEquals(1, LaserSizes.step(10))
        assertEquals(2, LaserSizes.step(15))
        assertEquals(3, LaserSizes.step(20))
    }

    @Test
    fun otherSavedSizesMapToTheNearestStep() {
        assertEquals(6, LaserSizes.nearest(5))
        assertEquals(10, LaserSizes.nearest(11))
        assertEquals(15, LaserSizes.nearest(17))
        assertEquals(26, LaserSizes.nearest(24))
        assertEquals(26, LaserSizes.nearest(100))
    }

    @Test
    fun theWireValuesMapToThemselves() {
        LaserSizes.STEPS.forEach { assertEquals(it, LaserSizes.nearest(it)) }
    }

    @Test
    fun aStepOutsideTheSliderIsClamped() {
        assertEquals(6, LaserSizes.at(-1))
        assertEquals(26, LaserSizes.at(9))
    }

    @Test
    fun thePreviewDotIsZoomedBySixOnA84DpBox() {
        assertEquals(3.78f, LaserSizes.radius(84f, 15) * LaserSizes.PREVIEW_ZOOM, 0.001f)
    }

    @Test
    fun theDefaultIsStepThree() {
        assertEquals(15, LaserSizes.DEFAULT)
        assertEquals(2, LaserSizes.step(LaserSizes.DEFAULT))
    }

    @Test
    fun theRadiusIsTheLaptopsShareOfTheScreenHeight() {
        assertEquals(84f * 0.0075f, LaserSizes.radius(84f, 15), 0.0001f)
        assertEquals(1080f * 0.005f, LaserSizes.radius(1080f, 10), 0.001f)
    }
}
