package me.akshitbansal.edgepad

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_SCREEN_SHARE
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_SHARE_NOTIFICATIONS
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.video.RemoteStreams
import me.akshitbansal.edgepad.video.ShareService

/** MEDIA_HELLO's stream number for this phone's screen. */
private const val PHONE_SCREEN_STREAM = 2

// Showing this phone on the laptop: from the tap on the Displays screen to the service, and nothing without it.

/** The selected laptop can show this phone: it said so, over a network link, at home or through a relay. */
internal fun MainActivity.canShare(): Boolean {
    val link = selected?.link
    val network = selected?.kind != Transport.BLUETOOTH && (link?.peer != null || link?.relayDial != null)
    return Feature.PHONE_SCREEN in state.features && network
}

/** The Displays screen's button. */
internal fun MainActivity.toggleShare() {
    if (ShareService.running) {
        ShareService.stop(this)
    } else if (!canShare()) {
        return
    } else if (ShareService.canNotify(this)) {
        askCapture(selected?.id)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        ShareService.askedFor = selected?.id
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_SHARE_NOTIFICATIONS)
    } else {
        note(R.string.display_share_notifications)
    }
}

internal fun MainActivity.shareNotificationsAnswered() {
    val id = ShareService.askedFor
    if (ShareService.canNotify(this)) {
        askCapture(id)
    } else {
        note(R.string.display_share_notifications)
        id?.let { RemoteStreams.asks.captureAnswered(it, false) }
    }
}

/** A laptop asked for this phone's screen: the same prompts as the button, for that laptop. */
internal fun MainActivity.askCaptureFor(id: String) {
    if (ShareService.canNotify(this)) {
        askCapture(id)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        ShareService.askedFor = id
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_SHARE_NOTIFICATIONS)
    } else {
        note(R.string.display_share_notifications)
        RemoteStreams.asks.captureAnswered(id, false)
    }
}

internal fun MainActivity.captureAnswered(
    resultCode: Int,
    data: Intent?,
) {
    val asked = ShareService.askedFor
    val laptop = manager.laptops.firstOrNull { it.id == asked }
    val allowed = resultCode == Activity.RESULT_OK && data != null
    if (asked != null) RemoteStreams.asks.captureAnswered(asked, allowed)
    if (!allowed || data == null) {
        note(R.string.display_share_denied)
        return
    }
    val link = laptop?.link
    if (laptop == null || link == null || laptop.kind == Transport.BLUETOOTH) {
        note(R.string.display_share_failed)
        return
    }
    ShareService.start(
        applicationContext,
        ShareService.Offer(
            laptop.id,
            laptop.name,
            mediaSocket(applicationContext, laptop, PHONE_SCREEN_STREAM),
            { laptop.link === link && link.connected },
            resultCode,
            data,
        ),
    )
}

// Android asks every time; a yes is used once and never kept.
private fun MainActivity.askCapture(id: String?) {
    val manager = getSystemService(MediaProjectionManager::class.java) ?: return
    ShareService.askedFor = id
    try {
        startForResult(manager.createScreenCaptureIntent(), REQUEST_SCREEN_SHARE)
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No screen capture prompt on this phone", e)
        note(R.string.display_share_failed)
    }
}

private fun MainActivity.note(line: Int) = Toast.makeText(this, line, Toast.LENGTH_LONG).show()
