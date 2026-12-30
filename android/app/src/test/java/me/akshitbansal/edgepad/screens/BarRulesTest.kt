package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.protocol.MediaWire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarRulesTest {
    @Test
    fun theyStayForAScreenReaderAPanelOrANote() {
        assertTrue(BarRules.mayHide(screenReader = false, panelOpen = false, note = false))
        assertFalse(BarRules.mayHide(screenReader = true, panelOpen = false, note = false))
        assertFalse(BarRules.mayHide(screenReader = false, panelOpen = true, note = false))
        assertFalse(BarRules.mayHide(screenReader = false, panelOpen = false, note = true))
    }

    @Test
    fun aSwipeDownBringsThemBackAndAnythingElseIsTheLaptops() {
        assertEquals(BarRules.Swipe.WAIT, BarRules.swipe(3f, 3f, 8f))
        assertEquals(BarRules.Swipe.REVEAL, BarRules.swipe(3f, 20f, 8f))
        assertEquals(BarRules.Swipe.PASS, BarRules.swipe(20f, 3f, 8f))
        assertEquals(BarRules.Swipe.PASS, BarRules.swipe(0f, -20f, 8f))
    }

    @Test
    fun theKeepCountdownRunsFromTenToNothing() {
        assertEquals(10, keepLeft(1_000, 1_000))
        assertEquals(10, keepLeft(1_000, 1_001))
        assertEquals(1, keepLeft(1_000, 10_999))
        assertEquals(0, keepLeft(1_000, 11_000))
        assertEquals(0, keepLeft(1_000, 60_000))
    }

    @Test
    fun withoutTheDriverOnlyDuplicateWorks() {
        for (mode in MODE_TILES) {
            assertTrue(modeAllowed(mode, 0))
            assertEquals(mode == MediaWire.MODE_DUPLICATE, modeAllowed(mode, MediaWire.MODE_NO_DRIVER))
        }
    }
}
