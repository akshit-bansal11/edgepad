package me.akshitbansal.edgepad.gamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** The stick and trigger arithmetic the play surface runs on every touch event, at density 1. */
class PadAxisTest {
    @Test
    fun aThumbAtRestIsNothing() {
        assertEquals(0, PadAxis.stick(0f, 0f, TRAVEL, DEAD))
    }

    @Test
    fun insideTheDeadZoneIsNothing() {
        assertEquals(0, PadAxis.stick(10f, 10f, TRAVEL, DEAD))
    }

    @Test
    fun theRimIsFullDeflectionEitherWay() {
        assertEquals(PadAxis.MAX, PadAxis.stick(TRAVEL, TRAVEL, TRAVEL, DEAD))
        assertEquals(-PadAxis.MAX, PadAxis.stick(-TRAVEL, TRAVEL, TRAVEL, DEAD))
    }

    @Test
    fun pastTheRimIsStillOnlyFull() {
        // The thumb is clamped to the rim before it gets here, but a magnitude over 1 must not wrap the
        // axis round into the opposite direction if one ever does arrive.
        assertEquals(PadAxis.MAX, PadAxis.stick(200f, 200f, TRAVEL, DEAD))
    }

    @Test
    fun theDeadZoneComesOutOfTheTravelRatherThanOffTheTop() {
        // Half way from the edge of the dead zone to the rim is half deflection: 15 + 85/2 of 100 travel.
        assertEquals(16_384, PadAxis.stick(57.5f, 57.5f, TRAVEL, DEAD))
    }

    @Test
    fun aDiagonalStaysADiagonal() {
        // Scaling the magnitude rather than each axis is what keeps these two equal; scaling them one at a
        // time would push a 45 degree push out to the corner of the square and past full on both.
        val offset = 70f
        val distance = hypot(offset, offset)
        val x = PadAxis.stick(offset, distance, TRAVEL, DEAD)
        val y = PadAxis.stick(offset, distance, TRAVEL, DEAD)
        assertEquals(x, y)
        assertTrue("$x should be short of full", x < PadAxis.MAX)
    }

    @Test
    fun theLeftStickSendsWhatItAlwaysHas() {
        assertEquals(5_782, PadAxis.stick(30f, 30f, TRAVEL, DEAD))
        assertEquals(13_492, PadAxis.stick(50f, 50f, TRAVEL, DEAD))
        assertEquals(23_130, PadAxis.stick(75f, 75f, TRAVEL, DEAD))
    }

    @Test
    fun theRightStickStartsPastTheGamesDeadZone() {
        assertEquals(0, right(0f))
        assertEquals(0, right(RIGHT_DEAD))
        assertTrue(right(RIGHT_DEAD + 0.1f) >= PadAxis.RIGHT_STICK_FLOOR)
        assertEquals(19_681, right(50f))
        assertEquals(PadAxis.MAX, right(TRAVEL))
    }

    @Test
    fun aDiagonalOnTheRightStickKeepsItsDirection() {
        val distance = hypot(60f, 80f)
        val x = PadAxis.stick(60f, distance, TRAVEL, RIGHT_DEAD, PadAxis.RIGHT_STICK_FLOOR)
        val y = PadAxis.stick(80f, distance, TRAVEL, RIGHT_DEAD, PadAxis.RIGHT_STICK_FLOOR)
        assertEquals(0.75f, x.toFloat() / y, 0.001f)
        assertTrue("$x $y", x <= PadAxis.MAX && y <= PadAxis.MAX)
    }

    /** A straight push of the right stick. */
    private fun right(distance: Float): Int =
        PadAxis.stick(distance, distance, TRAVEL, RIGHT_DEAD, PadAxis.RIGHT_STICK_FLOOR)

    @Test
    fun aTriggerCountsFromTheTopEdgeAndIsFullFromTheMiddleDown() {
        assertEquals(64, PadAxis.trigger(-HALF_HEIGHT, HALF_HEIGHT))
        assertEquals(160, PadAxis.trigger(-HALF_HEIGHT / 2, HALF_HEIGHT))
        assertEquals(PadAxis.TRIGGER_MAX, PadAxis.trigger(0f, HALF_HEIGHT))
        assertEquals(PadAxis.TRIGGER_MAX, PadAxis.trigger(HALF_HEIGHT, HALF_HEIGHT))
    }

    @Test
    fun aFingerPastEitherEdgeOfATriggerDoesNotWrap() {
        // The hit area is wider than the control, so a finger on the slack around it lands outside.
        assertEquals(64, PadAxis.trigger(-100f, HALF_HEIGHT))
        assertEquals(PadAxis.TRIGGER_MAX, PadAxis.trigger(100f, HALF_HEIGHT))
    }

    private companion object {
        const val TRAVEL = 100f
        const val DEAD = 15f
        const val RIGHT_DEAD = 8f
        const val HALF_HEIGHT = 20f
    }
}
