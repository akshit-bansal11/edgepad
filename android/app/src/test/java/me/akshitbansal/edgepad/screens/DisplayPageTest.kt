package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayPageTest {
    @Test
    fun aPageBuiltBeforeTheLaptopNamedItsScreenIsBuiltAgain() {
        assertTrue(pageIsBehind(watches = false, shares = false, canWatch = true, canShare = false))
        assertTrue(pageIsBehind(watches = true, shares = false, canWatch = true, canShare = true))
        assertFalse(pageIsBehind(watches = true, shares = true, canWatch = true, canShare = true))
        assertFalse(pageIsBehind(watches = false, shares = false, canWatch = false, canShare = false))
    }
}
