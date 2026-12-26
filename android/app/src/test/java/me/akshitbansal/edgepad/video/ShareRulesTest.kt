package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareRulesTest {
    @Test
    fun aPortraitScreenFitsTheLaptopsBox() {
        assertEquals(864 to 1920, shareSize(1080, 2400, 1920, 1080, 2, 2))
        assertEquals(576 to 1280, shareSize(1080, 2400, 1920, 1080, 2, 2, SMALL_LONG_SIDE))
    }

    @Test
    fun theLongSideIsCappedAndSidesAreAligned() {
        assertEquals(1920 to 864, shareSize(2400, 1080, 4096, 4096, 16, 16))
    }

    @Test
    fun aSmallScreenIsNotScaledUpAndNoSideGoesUnder160() {
        assertEquals(720 to 480, shareSize(720, 480, 1920, 1080, 2, 2))
        assertEquals(160 to 160, shareSize(1080, 2400, 160, 160, 2, 2))
    }

    @Test
    fun theRateStepsDownWhilePicturesWaitAndBackUpWhenNoneDo() {
        val rate = ShareRate()
        assertNull(rate.sent(0))
        assertEquals(7_500_000, rate.waited(100))
        assertNull(rate.waited(200))
        assertEquals(5_625_000, rate.waited(1_100))
        assertNull(rate.sent(6_000))
        assertEquals(7_031_250, rate.sent(6_100))
        for (i in 1..20) rate.waited(10_000L + i * 1_000)
        assertEquals(ShareRate.MIN, rate.bitsPerSecond)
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
