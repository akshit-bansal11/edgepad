package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.screens.SettingPage
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsNavTest {
    /** Every screen with a settings button, all of which open Settings: Back from it returns there. */
    private val buttons =
        listOf(
            Screen.SURFACE,
            Screen.KEYBOARD,
            Screen.GAMEPAD,
            Screen.MACROS,
            Screen.CAPTURE,
            Screen.ANNOTATE,
            Screen.PRESENTER,
            Screen.PAIRING,
        )

    @Test
    fun backReturnsToTheScreenTheButtonWasOn() {
        buttons.forEach { assertEquals(it, settingsBackTo(it, connected = true)) }
    }

    @Test
    fun withoutALaptopBackLeadsToDevices() {
        buttons.forEach { assertEquals(Screen.PAIRING, settingsBackTo(it, connected = false)) }
    }

    @Test
    fun everyPageLeadsBackUpToSettings() {
        SettingPage.entries.forEach { page ->
            var at = screenOf(page)
            repeat(2) { at = settingsParent(at) }
            assertEquals(page.name, Screen.SETTINGS, at)
        }
    }
}
