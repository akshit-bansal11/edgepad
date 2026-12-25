package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraRulesTest {
    /** The corners (0,0), (1,0), (0,1), (1,1) of what is sent, as the places they are read from. */
    private fun corners(
        turn: Int,
        front: Boolean,
    ): String {
        val m = turnMatrix(turn, front)
        return listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1).joinToString(" ") { (x, y) ->
            val u = (m[0] * x + m[4] * y + m[12]).toInt()
            val v = (m[1] * x + m[5] * y + m[13]).toInt()
            "$u$v"
        }
    }

    @Test
    fun theBackCameraStandsUpInEveryTurn() {
        assertEquals("00 10 01 11", corners(0, false))
        assertEquals("01 00 11 10", corners(90, false))
        assertEquals("11 01 10 00", corners(180, false))
        assertEquals("10 11 00 01", corners(270, false))
    }

    // Mirrored back, and turned the other way than the back camera.
    @Test
    fun theFrontCameraStandsUpUnmirroredInEveryTurn() {
        assertEquals("10 00 11 01", corners(0, true))
        assertEquals("00 01 10 11", corners(90, true))
        assertEquals("01 11 00 10", corners(180, true))
        assertEquals("11 10 01 00", corners(270, true))
    }

    @Test
    fun theTurnCountsAgainstTheOrientation() {
        assertEquals(0, turnFor(0, 90))
        assertEquals(0, turnFor(350, 90))
        assertEquals(270, turnFor(90, 0))
        assertEquals(180, turnFor(180, 0))
        assertEquals(90, turnFor(270, 0))
    }

    @Test
    fun flatOrBetweenKeepsTheLast() {
        assertEquals(90, turnFor(-1, 90))
        assertEquals(90, turnFor(45, 90))
        assertEquals(180, turnFor(130, 180))
    }

    @Test
    fun thePictureStandsUpWithThePhone() {
        // A phone: the sensor lies sideways in it.
        assertEquals(720 to 1280, uprightSize(1280, 720, 90, 0))
        assertEquals(1280 to 720, uprightSize(1280, 720, 90, 90))
        assertEquals(720 to 1280, uprightSize(1280, 720, 270, 180))
        // A tablet held wide as it was made.
        assertEquals(1280 to 720, uprightSize(1280, 720, 0, 0))
    }
}
