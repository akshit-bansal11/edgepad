package me.akshitbansal.edgepad

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.protocol.ProtocolConstants

// Small ways out of a screen, as extensions on the activity.

internal fun MainActivity.versionLine(): String =
    getString(R.string.settings_version, getString(R.string.app_version), ProtocolConstants.VERSION)

internal fun MainActivity.openFrom(
    from: Screen?,
    page: Screen,
) {
    childFrom = from
    goTo(page)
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
