package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StripFitTest {
    @Test
    fun theScaleStaysBetweenTheFloorAndOne() {
        assertEquals(1f, StripFit.scale(1.4f, 0.7f), 0f)
        assertEquals(0.8f, StripFit.scale(0.8f, 0.7f), 0f)
        assertEquals(0.7f, StripFit.scale(0.5f, 0.7f), 0f)
    }

    @Test
    fun iconsGoOnlyWhenTheTextWouldGoUnderTheFloor() {
        assertFalse(StripFit.dropsIcons(0.8f, 0.7f))
        assertFalse(StripFit.dropsIcons(0.7f, 0.7f))
        assertTrue(StripFit.dropsIcons(0.6f, 0.7f))
    }

    @Test
    fun thePressedPillHugsTheContent() {
        val box = StripFit.pill(100f, 300f, 20f, 14f, 8f, 4f, 0f, 36f, 400f)
        assertArrayEquals(floatArrayOf(92f, 9f, 308f, 31f), box, 0f)
    }

    @Test
    fun thePillStaysOnTheSurfaceAndOffTheButtonsStillCentred() {
        val box = StripFit.pill(3f, 397f, 20f, 40f, 8f, 4f, 0f, 36f, 400f)
        assertArrayEquals(floatArrayOf(0f, 4f, 400f, 36f), box, 0f)
    }
}
