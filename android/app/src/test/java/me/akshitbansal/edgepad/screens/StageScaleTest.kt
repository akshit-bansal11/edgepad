package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

private const val CLOSE = 0.001f

class StageScaleTest {
    @Test
    fun aPhoneIsLeftAsDrawnAndATabletGrows() {
        assertEquals(1f, stageScale(360f, 800f), CLOSE)
        assertEquals(0.9f, stageScale(800f, 360f), CLOSE)
        assertEquals(1.6f, stageScale(1333f, 800f), CLOSE)
    }

    @Test
    fun theScaleStaysWithinItsLimits() {
        assertEquals(0.8f, stageScale(240f, 320f), CLOSE)
        assertEquals(1.6f, stageScale(2000f, 2000f), CLOSE)
    }

    @Test
    fun theTopRowIsLeftAloneOnAPhoneAndGrowsOnATablet() {
        assertEquals(1f, surfaceScale(360f), CLOSE)
        assertEquals(1f, surfaceScale(480f), CLOSE)
        assertEquals(1.25f, surfaceScale(600f), CLOSE)
        assertEquals(1.6f, surfaceScale(800f), CLOSE)
        assertEquals(1.6f, surfaceScale(1200f), CLOSE)
    }
}
