package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.screens.SettingPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    /** Presses Back from [start] until Settings, failing if a press stays on its page or Settings never comes. */
    private fun walkBack(
        start: Screen,
        openedBy: Screen?,
    ) {
        var at = start
        var childFrom = openedBy
        repeat(MainActivity.settingsHub.size) {
            if (at == Screen.SETTINGS) return
            val next = childBackTo(at, childFrom)
            assertNotEquals("$start opened by $openedBy", at, next)
            childFrom = childFromAfter(childFrom, next)
            at = next
        }
        assertEquals("$start opened by $openedBy", Screen.SETTINGS, at)
    }

    @Test
    fun backFromOverlaysLeadsToSettings() {
        assertEquals(Screen.SETTINGS, settingsParent(Screen.OVERLAYS))
        assertEquals(Screen.OVERLAYS, settingsParent(Screen.OVERLAY_LAYOUT))
    }

    @Test
    fun backFromEveryPageEndsAtSettings() {
        (MainActivity.settingsHub - Screen.SETTINGS).forEach { page ->
            // By a row on the page above it, then by a search result on Settings.
            walkBack(page, null)
            walkBack(page, Screen.SETTINGS)
        }
        // "Add from laptop", on the Macros page and as a search result.
        walkBack(Screen.APPS, Screen.SETTINGS_MACROS)
        walkBack(Screen.APPS, Screen.SETTINGS)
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
