package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.MainActivity.Companion.laptopScreens
import me.akshitbansal.edgepad.MainActivity.Companion.tripStarts
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.screens.SettingPage

// Where the settings screens lead and return: plain answers, so a test can ask them.

/** The screen that draws [page]. */
internal fun screenOf(page: SettingPage): Screen =
    when (page) {
        SettingPage.CONNECTION -> Screen.SETTINGS_CONNECTION
        SettingPage.SHARING -> Screen.SETTINGS_SHARING
        SettingPage.TRACKPAD -> Screen.SETTINGS_TRACKPAD
        SettingPage.DIALS -> Screen.SETTINGS_DIALS
        SettingPage.CORNERS -> Screen.CORNERS
        SettingPage.DIAL_FEEL -> Screen.DIAL_FEEL
        SettingPage.WIDGETS -> Screen.OVERLAYS
        SettingPage.CONTROLS -> Screen.SETTINGS_CONTROLS
        SettingPage.KEYBOARD -> Screen.SETTINGS_KEYBOARD
        SettingPage.MACROS -> Screen.SETTINGS_MACROS
        SettingPage.CAPTURE -> Screen.SETTINGS_CAPTURE
        SettingPage.PRESENTER -> Screen.SETTINGS_PRESENTER
        SettingPage.APPEARANCE -> Screen.SETTINGS_APPEARANCE
        SettingPage.ACCESSIBILITY -> Screen.ACCESSIBILITY
        SettingPage.HELP -> Screen.SETTINGS_HELP
        SettingPage.ABOUT -> Screen.SETTINGS_ABOUT
    }

/** Whether [page] ends in All settings: it was opened by a screen's own settings button, which [ownPage] names. */
internal fun offersAllSettings(
    page: Screen,
    ownPage: Screen?,
): Boolean = page == ownPage && page != Screen.SETTINGS

/** What the settings button on [screen] opens: that screen's own page, or Settings when it has none. */
internal fun settingsFor(screen: Screen): Screen =
    when (screen) {
        Screen.KEYBOARD -> Screen.SETTINGS_KEYBOARD

        Screen.MACROS -> Screen.SETTINGS_MACROS

        // The pen's settings are the second card of the Capture page.
        Screen.CAPTURE, Screen.ANNOTATE -> Screen.SETTINGS_CAPTURE

        Screen.PRESENTER -> Screen.SETTINGS_PRESENTER

        Screen.DISPLAY, Screen.SECOND_SCREEN -> Screen.SETTINGS_SHARING

        else -> Screen.SETTINGS
    }

/**
 * Where Back leads from [screen] under Settings. [ownPage] is the page a screen's settings button opened, which leads
 * back to that screen, [from]; every other one leads where [childBackTo] says.
 */
internal fun pageBackTo(
    screen: Screen,
    childFrom: Screen?,
    ownPage: Screen?,
    from: Screen,
    connected: Boolean,
): Screen = if (screen == ownPage) settingsBackTo(from, connected) else childBackTo(screen, childFrom)

/** Where Back leads from a screen under Settings that nothing else opened. */
internal fun settingsParent(screen: Screen): Screen =
    when (screen) {
        Screen.GESTURES, Screen.SHAPES -> Screen.SETTINGS_TRACKPAD
        Screen.SHAPE_DRAW -> Screen.SHAPES
        Screen.CORNERS, Screen.DIAL_FEEL -> Screen.SETTINGS_DIALS
        Screen.OVERLAY_LAYOUT -> Screen.OVERLAYS
        Screen.GUIDE -> Screen.SETTINGS_HELP
        Screen.USES, Screen.LICENCES -> Screen.SETTINGS_ABOUT
        else -> Screen.SETTINGS
    }

/**
 * Where Back leads from a screen under Settings, and from the app list: what opened it, or else the page above it.
 * The shape picker always steps back to the shapes.
 */
internal fun childBackTo(
    screen: Screen,
    childFrom: Screen?,
): Screen =
    when (screen) {
        Screen.SHAPE_DRAW -> settingsParent(screen)
        Screen.APPS -> childFrom ?: Screen.MACROS
        else -> childFrom ?: settingsParent(screen)
    }

/**
 * What [childFrom] still holds once [next] is on show: nothing at a screen that starts a trip of its own, and nothing
 * once Back has arrived there, or the next Back would lead to the same page for ever.
 */
internal fun childFromAfter(
    childFrom: Screen?,
    next: Screen,
): Screen? = childFrom.takeUnless { next in tripStarts || next == it }

/**
 * Where Back from Settings leads: the screen it was opened from, or the Devices list when that screen needs a laptop
 * and there is none any more.
 */
internal fun settingsBackTo(
    from: Screen,
    connected: Boolean,
): Screen = if (from in laptopScreens && !connected) Screen.PAIRING else from

/** The name of [screen], for a back link that leads to it. */
internal fun screenTitle(screen: Screen): Int =
    SettingPage.entries.firstOrNull { screenOf(it) == screen }?.title
        ?: when (screen) {
            Screen.SETTINGS -> R.string.settings_system
            Screen.SURFACE -> R.string.settings_surface
            Screen.KEYBOARD -> R.string.keyboard_title
            Screen.GAMEPAD -> R.string.controls_gamepad
            Screen.MACROS -> R.string.controls_macros
            Screen.CAPTURE -> R.string.controls_capture
            Screen.ANNOTATE -> R.string.controls_annotate
            Screen.PRESENTER -> R.string.presenter_title
            Screen.SHAPES -> R.string.shapes_title
            Screen.OVERLAYS -> R.string.widgets_title
            else -> R.string.pairing_title
        }

/** The pages with a row that is dimmed without a laptop that can do it: a change of link draws them again. */
internal val LAPTOP_AWARE_PAGES =
    setOf(Screen.SETTINGS_CONNECTION, Screen.SETTINGS_DIALS, Screen.SETTINGS_MACROS)
