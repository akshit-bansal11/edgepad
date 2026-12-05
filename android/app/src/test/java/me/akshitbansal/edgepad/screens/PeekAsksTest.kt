package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeekAsksTest {
    @Test
    fun onlyOneAskIsInFlight() {
        val asks = PeekAsks()
        assertTrue(asks.ask(0L))
        assertFalse(asks.ask(PeekAsks.EVERY_MS))
        assertFalse(asks.ask(PeekAsks.EVERY_MS * 2))
        asks.answered()
        assertTrue(asks.ask(PeekAsks.EVERY_MS * 3))
    }

    @Test
    fun anUnansweredAskStopsBlockingAfterTheTimeout() {
        val asks = PeekAsks()
        assertTrue(asks.ask(1_000L))
        assertFalse(asks.ask(1_000L + PeekAsks.TIMEOUT_MS - 1))
        assertTrue(asks.ask(1_000L + PeekAsks.TIMEOUT_MS))
    }

    @Test
    fun theTimerAsksEveryTwoSeconds() {
        assertEquals(2_000L, PeekAsks.EVERY_MS)
    }

    @Test
    fun aPictureIsDecodedNoLargerThanThePad() {
        assertEquals(1, PeekAsks.sampleSize(1280, 720, 2000, 1000))
        assertEquals(1, PeekAsks.sampleSize(1280, 720, 1000, 600))
        assertEquals(2, PeekAsks.sampleSize(1280, 720, 600, 300))
        assertEquals(4, PeekAsks.sampleSize(1280, 720, 300, 150))
        assertEquals(1, PeekAsks.sampleSize(1280, 720, 0, 0))
    }
}
