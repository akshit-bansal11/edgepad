package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.protocol.DeviceOs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockedCardTest {
    @Test
    fun `a Windows laptop gets the administrator wording and two steps`() {
        val words = blockedWords(DeviceOs.WINDOWS)
        assertEquals(R.string.blocked_title_windows, words.title)
        assertEquals(R.string.blocked_body_windows, words.why)
        assertEquals(listOf(R.string.blocked_step_click, R.string.blocked_step_restart), words.steps)
    }

    @Test
    fun `other laptops, and an unknown one, are asked to allow Edgepad`() {
        for (os in listOf(DeviceOs.MACOS, DeviceOs.LINUX, null)) {
            val words = blockedWords(os)
            assertEquals(R.string.blocked_title, words.title)
            assertNull(words.why)
            assertEquals(listOf(R.string.blocked_step_allow), words.steps)
        }
    }
}
