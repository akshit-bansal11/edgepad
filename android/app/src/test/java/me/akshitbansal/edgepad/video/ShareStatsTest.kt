package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareStatsTest {
    @Test
    fun tellsFiveSecondsAtATime() {
        val stats = ShareStats()
        assertNull(stats.line(0, 60, 10_000_000, 30))
        repeat(300) { stats.picture(5_000, left = it % 2 == 0, late = it % 3 == 0) }
        assertNull(stats.line(4_999, 60, 10_000_000, 30))
        assertEquals(
            "Share: 60 encoded and 30 sent a second, 100 over the target, 150 dropped, step 60, " +
                "10000 kbit/s asked and 1200 used, round trip 30 ms",
            stats.line(5_000, 60, 10_000_000, 30),
        )
        assertEquals(
            "Share: 0 encoded and 0 sent a second, 0 over the target, 0 dropped, step 60, " +
                "10000 kbit/s asked and 0 used, round trip unknown",
            stats.line(10_000, 60, 10_000_000, ShareWindow.UNKNOWN_DELAY),
        )
    }
}
