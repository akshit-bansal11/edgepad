package me.akshitbansal.edgepad

import android.Manifest
import android.app.AlertDialog
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_REMOTE_CAMERA
import me.akshitbansal.edgepad.link.StreamAsks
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
            .show()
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
    requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_REMOTE_CAMERA)
}
