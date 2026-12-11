package me.akshitbansal.edgepad.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetThrottleTest {
    private val gap = 5_000L

    @Test
    fun `a widget never drawn draws at once`() {
        assertEquals(0L, OverlayWidgetHub.drawDelay(Long.MIN_VALUE, 1_000L, gap))
    }

    @Test
    fun `at 5 s or later the delay is 0`() {
        assertEquals(0L, OverlayWidgetHub.drawDelay(1_000L, 6_000L, gap))
        assertEquals(0L, OverlayWidgetHub.drawDelay(1_000L, 60_000L, gap))
    }

    @Test
    fun `before 5 s the delay is the remainder`() {
        assertEquals(5_000L, OverlayWidgetHub.drawDelay(1_000L, 1_000L, gap))
        assertEquals(2_000L, OverlayWidgetHub.drawDelay(1_000L, 4_000L, gap))
        assertEquals(1L, OverlayWidgetHub.drawDelay(1_000L, 5_999L, gap))
    }
}
