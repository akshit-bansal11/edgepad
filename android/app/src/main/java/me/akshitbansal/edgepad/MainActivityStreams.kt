package me.akshitbansal.edgepad

import android.Manifest
import android.app.AlertDialog
import android.view.View
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_REMOTE_CAMERA
import me.akshitbansal.edgepad.link.StreamAsks
import me.akshitbansal.edgepad.screens.openOver
import me.akshitbansal.edgepad.video.Consent
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.RemoteStreams

// What a laptop's request for the camera asks of the person, which only an activity can.

internal fun MainActivity.askCameraConsent(peer: StreamAsks.Peer) {
    consentDialog =
        AlertDialog
            .Builder(this)
            .setTitle(getString(R.string.camera_ask_title, peer.name))
            .setPositiveButton(R.string.camera_allow) { _, _ -> answerCamera(peer, true) }
            .setNegativeButton(R.string.camera_deny) { _, _ -> answerCamera(peer, false) }
            .setOnCancelListener { RemoteStreams.asks.consentDismissed() }
            .openOver(findViewById<View>(android.R.id.content))
            .also { Consents.guard(it, Consent.CAMERA) }
}

// The service takes the camera type while Edgepad is still on screen, or it could not later.
private fun MainActivity.answerCamera(
    peer: StreamAsks.Peer,
    allow: Boolean,
) {
    RemoteStreams.asks.consented(peer, allow)
    syncService()
}

internal fun MainActivity.askCameraPermission() {
    askPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_REMOTE_CAMERA)
}

internal fun MainActivity.askShowScreen(peer: StreamAsks.Peer) {
    screenDialog =
        AlertDialog
            .Builder(this)
            .setTitle(getString(R.string.screen_ask_title, peer.name))
            .setPositiveButton(R.string.screen_show) { _, _ -> RemoteStreams.asks.showAnswered(peer.id, true) }
            .setNegativeButton(R.string.screen_dont_show) { _, _ -> RemoteStreams.asks.showAnswered(peer.id, false) }
            .setOnCancelListener { RemoteStreams.asks.showDismissed() }
            .openOver(findViewById<View>(android.R.id.content))
            .also { Consents.guard(it, Consent.SHOW_SCREEN) }
}

internal fun MainActivity.sayCameraBlocked() {
    AlertDialog
        .Builder(this)
        .setTitle(R.string.camera_blocked_title)
        .setPositiveButton(R.string.camera_open_settings) { _, _ -> openAppSettings() }
        .setNegativeButton(android.R.string.cancel, null)
        .openOver(findViewById<View>(android.R.id.content))
}
