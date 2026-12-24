package me.akshitbansal.edgepad

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.protocol.ProtocolConstants
import me.akshitbansal.edgepad.screens.SettingsPages
import me.akshitbansal.edgepad.screens.SurfaceSettingsScreen
import me.akshitbansal.edgepad.screens.Tiles

// Where the settings rows lead, as extensions on the activity.

internal fun MainActivity.versionLine(): String =
    getString(R.string.settings_version, getString(R.string.app_version), ProtocolConstants.VERSION)

/** What the surface's settings pages share: where their rows lead, and the two switches the surface keeps. */
internal fun MainActivity.surfaceRoutes() =
    SurfaceSettingsScreen.Routes(
        rows = surfaceRows(),
        system = settingsRoute(),
        back = { navigateBack() },
        dialsHidden = dialsHidden,
        onHideDials = { on ->
            dialsHidden = on
            if (!on && mediaFromFocus) {
                mediaFromFocus = false
                mediaHidden = false
            }
            surface?.setDialsHidden(on)
        },
        mediaHidden = mediaHidden,
        onHideMedia = { on ->
            mediaHidden = on
            mediaFromFocus = false
            surface?.setMediaHidden(on)
        },
        laptopConnected = { connected },
        onFloatingChanged = this::syncFloating,
    )

/** The surface's pages: back from any of them returns to the surface's settings, which they are opened from. */
private fun MainActivity.surfaceRows() =
    SurfaceSettingsScreen.Rows(
        corners = { goTo(Screen.CORNERS) },
        gestures = { goTo(Screen.GESTURES) },
        shapes = { goTo(Screen.SHAPES) },
        dialFeel = { goTo(Screen.DIAL_FEEL) },
        appearance = { goTo(Screen.APPEARANCE) },
        profiles = { goTo(Screen.PROFILES) },
        overlays = { goTo(Screen.OVERLAYS) },
        dials = { goTo(Screen.SURFACE_DIALS) },
        display = { goTo(Screen.SURFACE_DISPLAY) },
    )

internal fun MainActivity.openFrom(
    from: Screen?,
    page: Screen,
) {
    childFrom = from
    goTo(page)
}

/** The Screens page of Settings: each screen's own settings, which go back to it when opened from it. */
internal fun MainActivity.settingsScreens() =
    listOf(
        SettingsPages.ScreenRow(R.string.gestures_title, Tiles.TRACKPAD, false) {
            openFrom(Screen.SETTINGS_SCREENS, Screen.SURFACE_SETTINGS)
        },
        SettingsPages.ScreenRow(R.string.controls_title, Tiles.CONTROLS, true) {
            openFrom(Screen.SETTINGS_SCREENS, Screen.CONTROLS_SETTINGS)
        },
        SettingsPages.ScreenRow(R.string.keyboard_title, Tiles.KEYBOARD, true) {
            openFrom(Screen.SETTINGS_SCREENS, Screen.KEYBOARD_SETTINGS)
        },
        SettingsPages.ScreenRow(R.string.controls_gamepad, Tiles.GAMEPAD, true) {
            openFrom(Screen.SETTINGS_SCREENS, Screen.GAMEPAD_SETTINGS)
        },
        SettingsPages.ScreenRow(R.string.macros_title, Tiles.MACROS, true) {
            openFrom(Screen.SETTINGS_SCREENS, Screen.MACRO_SETTINGS)
        },
        SettingsPages.ScreenRow(R.string.controls_capture, Tiles.CAPTURE, true) {
            openFrom(Screen.SETTINGS_SCREENS, Screen.CAPTURE_SETTINGS)
        },
        SettingsPages.ScreenRow(R.string.presenter_title, Tiles.PRESENTER, true) {
            openFrom(Screen.SETTINGS_SCREENS, Screen.PRESENTER_SETTINGS)
        },
    )

/** The name of a page of Settings, for the back link of the page opened from it; null for any other screen. */
internal fun hubName(page: Screen?): Int? =
    when (page) {
        Screen.SETTINGS -> R.string.settings_system
        Screen.SETTINGS_SCREENS -> R.string.settings_screens
        Screen.SETTINGS_HELP -> R.string.settings_guide_help
        Screen.SETTINGS_ABOUT -> R.string.settings_about
        else -> null
    }

/** The per-screen settings pages' way on to Settings, which is not offered on a page opened from Settings. */
internal fun MainActivity.settingsRoute(): (() -> Unit)? = if (hubName(childFrom) != null) null else this::openSettings

internal fun MainActivity.openSettings() {
    if (screen != Screen.SETTINGS) settingsReturn = screen
    goTo(Screen.SETTINGS)
}

/**
 * A page in whatever browser the phone has: the documentation site, which the laptop's tray menu also
 * offers so the two halves point at one page rather than each explaining itself, or the newest release.
 */
internal fun MainActivity.open(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        // A phone with no browser at all. Nothing to fall back to, and a settings row must not
        // take the app down with it.
        Log.w("Edgepad", "No activity to open $url", e)
    }
}
