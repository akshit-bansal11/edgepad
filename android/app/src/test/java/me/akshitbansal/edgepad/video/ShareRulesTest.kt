package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareRulesTest {
    @Test
    fun aPortraitScreenFitsTheLaptopsBox() {
        assertEquals(486 to 1080, shareSize(1080, 2400, 1920, 1080, 2, 2))
    }

    @Test
    fun theLongSideIsCappedAndSidesAreAligned() {
        assertEquals(1280 to 576, shareSize(2400, 1080, 4096, 4096, 16, 16))
    }

    @Test
    fun aSmallScreenIsNotScaledUpAndNoSideGoesUnder160() {
        assertEquals(720 to 480, shareSize(720, 480, 1920, 1080, 2, 2))
        assertEquals(160 to 160, shareSize(1080, 2400, 160, 160, 2, 2))
    }

    @Test
    fun aSpsIsFoundAfterEitherStartCode() {
        assertTrue(startsWithSps(byteArrayOf(0, 0, 0, 1, 0x67), 0))
        assertTrue(startsWithSps(byteArrayOf(9, 0, 0, 1, 0x27), 1))
        assertFalse(startsWithSps(byteArrayOf(0, 0, 0, 1, 0x65), 0))
        assertFalse(startsWithSps(byteArrayOf(0, 0, 0, 1), 0))
    }

    @Test
    fun aFourthPictureWaitsAndThenOnlyAKeyframeFollows() {
        val window = ShareWindow()
        assertNull(window.take(key = false, now = 0))
        assertEquals(1, window.take(key = true, now = 0))
        assertEquals(2, window.take(key = false, now = 0))
        assertEquals(3, window.take(key = false, now = 0))
        assertNull(window.take(key = false, now = 0))
        assertTrue(window.acknowledge(1, now = 40))
        assertEquals(40, window.delayMs)
        assertNull(window.take(key = false, now = 50))
        assertEquals(4, window.take(key = true, now = 50))
        assertFalse(window.acknowledge(2, now = 60))
        assertFalse(window.acknowledge(99, now = 60))
    }
}
