package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraRulesTest {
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
