package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguagePositionTest {
    @Test
    fun systemDefaultIsFirstAndEachLanguageFollowsInOrder() {
        assertEquals(0, AppLanguages.position(""))
        assertEquals(0, AppLanguages.position("sv"))
        assertEquals(1, AppLanguages.position("en"))
        assertEquals("de", AppLanguages.all[AppLanguages.position("de-DE") - 1].tag)
    }
}
