package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareStatsTest {
    @Test
    fun timesPicturesAndLeavesOutRepeats() {
        val stats = ShareStats()
        stats.line(0, 60, 10_000_000, 30)
        stats.captured(1_000_000, 1_010_000)
        stats.captured(1_016_000, 1_046_000)
        // A still screen's repeats, and a clock that is not ours.
        stats.captured(1_116_000, 1_117_000)
        stats.captured(1_316_000, 1_317_000)
        stats.captured(99_000_000, 1_400_000)
        val line = stats.line(5_000, 60, 10_000_000, 30).orEmpty()
        assertEquals("picture to encoded 20 ms, at worst 30 ms", line.substringAfter("30 ms, "))
    }

    @Test
    fun tellsFiveSecondsAtATime() {
        val stats = ShareStats()
        assertNull(stats.line(0, 60, 10_000_000, 30))
        repeat(300) { stats.picture(5_000, left = it % 2 == 0, late = it % 3 == 0) }
        assertNull(stats.line(4_999, 60, 10_000_000, 30))
        assertEquals(
            "Share: 60 encoded and 30 sent a second, 100 over the target, 150 dropped, step 60, " +
                "10000 kbit/s asked and 1200 used, round trip 30 ms, picture to encoded unknown",
            stats.line(5_000, 60, 10_000_000, 30),
        )
        assertEquals(
            "Share: 0 encoded and 0 sent a second, 0 over the target, 0 dropped, step 60, " +
                "10000 kbit/s asked and 0 used, round trip unknown, picture to encoded unknown",
            stats.line(10_000, 60, 10_000_000, ShareWindow.UNKNOWN_DELAY),
        )
    }
}
