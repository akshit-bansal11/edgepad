package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Test

class XferSaveAllowanceTest {
    @Test
    fun theWaitAfterEndGrowsWithTheFileAndStops() {
        assertEquals(0L, XferLimits.saveAllowanceMs(0))
        assertEquals(400_000L, XferLimits.saveAllowanceMs(4_000_000_000))
        assertEquals(1_800_000L, XferLimits.saveAllowanceMs(Long.MAX_VALUE))
    }
}
