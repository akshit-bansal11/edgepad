package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceGateTest {
    private var now = 5_000L
    private val gate = PaceGate { now }

    @Test
    fun aFastTransferPostsAboutThreeTimesASecond() {
        var posts = 0
        repeat(1000) {
            if (gate.pass()) posts++
            now++
        }
        assertEquals(3, posts)
    }

    @Test
    fun anOutcomeWaitsItsTurnAndAClearedNotificationStartsOver() {
        assertTrue(gate.pass())
        now += 100
        assertEquals(POST_GAP_MS - 100, gate.wait())
        now += POST_GAP_MS
        gate.mark()
        assertFalse(gate.pass())
        gate.open()
        assertTrue(gate.pass())
    }
}
