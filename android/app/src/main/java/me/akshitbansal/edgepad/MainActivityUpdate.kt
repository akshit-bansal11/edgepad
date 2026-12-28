package me.akshitbansal.edgepad

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Toast
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.screens.showOver
import me.akshitbansal.edgepad.update.Installer
import me.akshitbansal.edgepad.update.UpdateJob
import me.akshitbansal.edgepad.update.UpdateNotice
import me.akshitbansal.edgepad.update.Updates
import me.akshitbansal.edgepad.video.Consents
import kotlin.concurrent.thread

// The update check, its row in Settings and the install, as extensions on the activity.

/**
 * Asks GitHub which release is newest, off the main thread, and remembers the answer. The answer is
 * stored from the worker so that it survives a rotation mid-check, which the row's text does not.
 */
internal fun MainActivity.checkForUpdate() {
    if (checkingUpdate) return
    checkingUpdate = true
    updateCheckFailed = false
    updateChanged()
    val app = applicationContext
    thread(name = "edgepad-update") {
        val latest = Updates.latest()
        if (latest != null) {
            settings.latestVersion = latest
            settings.lastUpdateCheck = System.currentTimeMillis()
            // D-ANDNOTE: only when the check ended with the app out of sight; the notice posts once a version.
            val newer = Updates.isNewer(latest, app.getString(R.string.app_version))
            if (!started && newer && updateChoice.shouldShow(latest, System.currentTimeMillis())) {
                UpdateNotice.post(app, latest)
            }
        }
        runOnUiThread {
            checkingUpdate = false
            updateCheckFailed = latest == null
            settleUpdateFailure()
            updateChanged()
        }
    }
}

/** The Updates row follows the state, and so does the notice on Devices: both say the same thing. */
internal fun MainActivity.updateChanged() {
    updateSummaryView?.text = updateSummary()
    if (screen == Screen.PAIRING) refreshPicker()
}

/**
 * A newer release the user has not skipped or put off: what the Devices notice and the Updates row announce.
 * Never in the store build, which its store updates.
 */
internal fun MainActivity.updateAvailable(): Boolean =
    resources.getBoolean(R.bool.updater_enabled) &&
        Updates.isNewer(settings.latestVersion, getString(R.string.app_version)) &&
        updateChoice.shouldShow(settings.latestVersion, System.currentTimeMillis())

/** Ends the opening screen: noted as shown for this version, then on to the guide on a first run or the app. */
internal fun MainActivity.finishOpening() {
    settings.openingVersion = getString(R.string.app_version)
    if (!settings.onboarded) {
        goTo(Screen.ONBOARDING)
        return
    }
    goTo(Screen.PAIRING)
    if (settings.reconnect) connectSaved()
    syncService()
    if (serviceUp) askNotifications()
    checkForUpdateIfDue()
}

/** The app is a different version from the one last noted; cleared on leaving About, see [goTo]. */
internal fun MainActivity.justUpdated(): Boolean = settings.seenVersion != getString(R.string.app_version)

/** What the Updates row says. Empty until GitHub has answered once, because nothing is known before that. */
internal fun MainActivity.updateSummary(): String {
    val progress = UpdateJob.progress
    return when {
        progress != null -> getString(R.string.updates_downloading, progress)
        checkingUpdate -> getString(R.string.updates_checking)
        settings.updateFailure != 0 -> getString(R.string.updates_problem)
        updateCheckFailed -> getString(R.string.updates_failed)
        updateAvailable() -> getString(R.string.updates_available, settings.latestVersion)
        justUpdated() -> getString(R.string.updates_updated, getString(R.string.app_version))
        settings.lastUpdateCheck == 0L -> ""
        else -> getString(R.string.updates_current)
    }
}

/** A kept failure with no newer release left to install, as after an update by hand, is cleared. */
internal fun MainActivity.settleUpdateFailure() {
    val failure = settings.updateFailure
    if (failure != 0 && !Updates.failureStands(settings.latestVersion, getString(R.string.app_version), failure)) {
        settings.updateFailure = 0
    }
}

/**
 * The Updates row, and the notice on Devices: a problem with the last update is explained, a newer release is
 * confirmed before anything is downloaded, and otherwise GitHub is asked afresh.
 */
internal fun MainActivity.openUpdate() {
    when {
        UpdateJob.progress != null -> Unit
        settings.updateFailure != 0 -> explainUpdateFailure()
        updateAvailable() -> confirmUpdate(settings.latestVersion)
        else -> checkForUpdate()
    }
}

/** What an update does to the app before it does it: it restarts, which drops every link. */
internal fun MainActivity.confirmUpdate(version: String) {
    val body = getString(R.string.updates_confirm_body)
    val message =
        if (Updates.majorDiffers(version, getString(R.string.app_version))) {
            getString(R.string.sentences_joined, body, getString(R.string.updates_confirm_major))
        } else {
            body
        }
    AlertDialog
        .Builder(this)
        .setTitle(getString(R.string.updates_confirm_title, version))
        .setMessage(message)
        .setPositiveButton(R.string.updates_confirm_action) { _, _ -> installUpdate(version) }
        .setNeutralButton(R.string.updates_release_notes) { _, _ -> open(Updates.releaseUrl(version)) }
        .setNegativeButton(android.R.string.cancel, null)
        .showOver(findViewById<View>(android.R.id.content))
}

/** Why the last update did not go through, and the step that fits: Android's own switch, or another try. */
internal fun MainActivity.explainUpdateFailure() {
    val code = settings.updateFailure
    val page = Updates.releaseUrl(settings.latestVersion)
    val dialog =
        AlertDialog
            .Builder(this)
            .setMessage(Installer.failureText(code))
            .setNegativeButton(R.string.updates_release_page) { _, _ -> open(page) }
    if (Installer.isBlocked(code)) {
        dialog.setPositiveButton(R.string.updates_open_settings) { _, _ -> openInstallSettings() }
    } else {
        dialog.setPositiveButton(R.string.updates_try_again) { _, _ ->
            settings.updateFailure = 0
            updateChanged()
            openUpdate()
        }
    }
    dialog.showOver(findViewById<View>(android.R.id.content))
}

/** Android's switch for installing from this app, where an update that was blocked can be allowed. */
internal fun MainActivity.openInstallSettings() {
    val page = Uri.fromParts("package", packageName, null)
    try {
        startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, page))
        Consents.systemAsked()
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No activity for the install permission", e)
        openAppSettings()
    }
}

internal fun MainActivity.showLicences() {
    AlertDialog
        .Builder(this)
        .setTitle(R.string.licences_title)
        .setMessage(R.string.licences_body)
        .setPositiveButton(R.string.editor_done, null)
        .showOver(findViewById<View>(android.R.id.content))
}

/** From Android 13 the system confirms a copy itself, so the toast is only for older phones. */
internal fun MainActivity.copyCrashLog() {
    if (CrashLog.copy(this) && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(this, R.string.crash_copied, Toast.LENGTH_SHORT).show()
    }
}

/**
 * Downloads [version] and hands it to the system. Once that is done the row goes back to offering the
 * update: what happens next is the system's question or the app being replaced, and a refusal is
 * reported by [Installer.StatusReceiver], so there is nothing more for the row to wait on.
 */
internal fun MainActivity.installUpdate(version: String) {
    // One download per process: a second tap, or the same tap after a rotation, finds this one running.
    if (!UpdateJob.begin()) return
    settings.updateFailure = 0
    updateChanged()
    // Nothing below holds this activity: a rotation mid-download leaves it to whichever one is on screen.
    val app = applicationContext
    val main = Handler(Looper.getMainLooper())
    thread(name = "edgepad-update") {
        val handed =
            Installer.install(app, version) { percent ->
                UpdateJob.progress = percent
                main.post { UpdateJob.onChange?.invoke() }
            }
        // Kept on the row after the Toast is gone: a refusal from the system is kept the same way.
        if (!handed) Settings(app).updateFailure = Installer.DOWNLOAD_FAILED
        UpdateJob.finish()
        main.post {
            UpdateJob.onChange?.invoke()
            if (!handed) Toast.makeText(app, R.string.updates_download_failed, Toast.LENGTH_LONG).show()
        }
    }
}
