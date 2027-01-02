package me.akshitbansal.edgepad

import android.content.pm.ActivityInfo
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.screens.SettingPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsNavTest {
    /** Every screen with a settings button: Back from what it opens returns there. */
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
    fun eachScreensButtonOpensItsOwnPage() {
        val own =
            mapOf(
                Screen.KEYBOARD to Screen.SETTINGS_KEYBOARD,
                Screen.MACROS to Screen.SETTINGS_MACROS,
                Screen.CAPTURE to Screen.SETTINGS_CAPTURE,
                Screen.ANNOTATE to Screen.SETTINGS_CAPTURE,
                Screen.PRESENTER to Screen.SETTINGS_PRESENTER,
                Screen.DISPLAY to Screen.SETTINGS_SHARING,
                Screen.SECOND_SCREEN to Screen.SETTINGS_SHARING,
            )
        Screen.entries.forEach { assertEquals(it.name, own[it] ?: Screen.SETTINGS, settingsFor(it)) }
    }

    @Test
    fun everyScreensOwnPageEndsInAllSettings() {
        Screen.entries.map { settingsFor(it) }.filter { it != Screen.SETTINGS }.forEach {
            assertTrue(it.name, offersAllSettings(it, it))
            assertFalse(it.name, offersAllSettings(it, null))
        }
        assertFalse(offersAllSettings(Screen.SETTINGS, null))
    }

    @Test
    fun controlsWaitsOnlyForATurnThatIsStillToCome() {
        val upright = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val sideways = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        assertTrue(waitsForTurn(upright, landscape = true, refusable = false))
        assertTrue(waitsForTurn(sideways, landscape = false, refusable = false))
        assertFalse(waitsForTurn(upright, landscape = false, refusable = false))
        assertFalse(waitsForTurn(sideways, landscape = true, refusable = false))
        assertFalse(waitsForTurn(upright, landscape = true, refusable = true))
    }

    @Test
    fun backFromAScreensOwnPageReturnsToTheScreen() {
        val page = Screen.SETTINGS_KEYBOARD
        assertEquals(Screen.KEYBOARD, pageBackTo(page, null, page, Screen.KEYBOARD, connected = true))
        assertEquals(Screen.PAIRING, pageBackTo(page, null, page, Screen.KEYBOARD, connected = false))
    }

    @Test
    fun backFromAPageOpenedInSettingsReturnsToSettings() {
        val to = pageBackTo(Screen.SETTINGS_KEYBOARD, Screen.SETTINGS, null, Screen.KEYBOARD, connected = true)
        assertEquals(Screen.SETTINGS, to)
    }

    @Test
    fun backFromASubPageReturnsToThePageThatOpenedIt() {
        val page = Screen.SETTINGS_MACROS
        assertEquals(page, pageBackTo(Screen.APPS, page, page, Screen.MACROS, connected = true))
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
    fun theLayoutEditorLeadsBackToWhereItWasOpenedFromThisTime() {
        // From the gamepad's own gear, and out again.
        val gear = childFromAfter(Screen.GAMEPAD, Screen.GAMEPAD_LAYOUT)
        assertEquals(Screen.GAMEPAD, pageBackTo(Screen.GAMEPAD_LAYOUT, gear, null, Screen.GAMEPAD, connected = true))
        assertEquals(null, childFromAfter(gear, Screen.GAMEPAD))
        // Then from Settings, opened from the trackpad.
        val row = childFromAfter(Screen.SETTINGS, Screen.GAMEPAD_LAYOUT)
        assertEquals(Screen.SETTINGS, pageBackTo(Screen.GAMEPAD_LAYOUT, row, null, Screen.SURFACE, connected = true))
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
