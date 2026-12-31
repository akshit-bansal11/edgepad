package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleRulesTest {
    @Test
    fun theTitleTravelsOverTheFirstStretchOfScroll() {
        assertEquals(0f, TitleRules.progress(0, 48), 0f)
        assertEquals(0.5f, TitleRules.progress(24, 48), 0f)
        assertEquals(1f, TitleRules.progress(200, 48), 0f)
    }

    @Test
    fun theSmallTitleComesInLate() {
        assertEquals(0f, TitleRules.smallShown(0.55f), 0f)
        assertEquals(1f, TitleRules.smallShown(1f), 0.001f)
    }

    @Test
    fun aHalfMovedTitleSettlesToTheNearerEnd() {
        assertEquals(0, TitleRules.settle(20, 48, 500))
        assertEquals(48, TitleRules.settle(30, 48, 500))
        assertNull(TitleRules.settle(0, 48, 500))
        assertNull(TitleRules.settle(48, 48, 500))
        // A page that scrolls less than the title travels goes as far as it can.
        assertEquals(40, TitleRules.settle(30, 48, 40))
        assertNull(TitleRules.settle(40, 48, 40))
    }

    @Test
    fun aLongTitleShrinksThenStops() {
        assertEquals(18f, TitleRules.size(100f, 200f, 18f, 12f), 0f)
        assertEquals(15f, TitleRules.size(240f, 200f, 18f, 12f), 0.001f)
        assertEquals(12f, TitleRules.size(600f, 200f, 18f, 12f), 0f)
        assertFalse(TitleRules.tooWide(240f, 200f, 32f, 24f))
        assertTrue(TitleRules.tooWide(300f, 200f, 32f, 24f))
    }
}
