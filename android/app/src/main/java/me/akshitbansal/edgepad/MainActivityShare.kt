package me.akshitbansal.edgepad

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.streamPeer
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.LaptopControlService
import me.akshitbansal.edgepad.video.RemoteStreams
import me.akshitbansal.edgepad.video.ShareService
import me.akshitbansal.edgepad.video.asksWholeScreen
import me.akshitbansal.edgepad.video.maySendSound
import me.akshitbansal.edgepad.video.takesPhoneSound

private const val PHONE_SCREEN_STREAM = 2

// What the capture question last asked for. Here, so that it survives the activity being rebuilt under the question.
private var askedWholeScreen = false

// The request whose question about sound is up, so its answer is told from the notification one's.
private var soundCode = 0

// Showing this phone on the laptop: from the tap on the Displays screen, or a laptop's request, to the service, and
// nothing without it. Which request an answer belongs to is [me.akshitbansal.edgepad.link.StreamAsks]'s to say.

/** The selected laptop can show this phone: it said so, over a network link, at home or through a relay. */
internal fun MainActivity.canShare(): Boolean {
    val link = selected?.link
    val network = selected?.kind != Transport.BLUETOOTH && (link?.peer != null || link?.relayDial != null)
    return Feature.PHONE_SCREEN in state.features && network
}

/** The Displays screen's button. */
internal fun MainActivity.toggleShare() {
    if (ShareService.running) return ShareService.stop(this)
    val laptop = selected ?: return
    if (canShare()) RemoteStreams.asks.shareTapped(streamPeer(laptop))
}

/**
 * Android's capture question, or first the notification permission the share needs, and once the permission its sound
 * needs; answered under [code].
 */
internal fun MainActivity.askCapture(code: Int) {
    if (ShareService.canNotify(this)) {
        askSoundThenCapture(code)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        askPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), code)
    } else {
        note(R.string.display_share_notifications)
        RemoteStreams.asks.captureFailed(code)
    }
}

private fun MainActivity.shareNotificationsAnswered(code: Int) {
    if (!ShareService.canNotify(this)) {
        note(R.string.display_share_notifications)
        RemoteStreams.asks.captureFailed(code)
        return
    }
    RemoteStreams.asks.recode(code)?.let(::askSoundThenCapture)
}

// Asked only for a share that could send sound, which is known before Android's question: only one that will be of the
// whole screen. Asked until it is answered once; a no leaves the share as it was, without its sound.
private fun MainActivity.askSoundThenCapture(code: Int) {
    val whole = asksWholeScreen(Build.VERSION.SDK_INT, LaptopControlService.allowed(this))
    val canSend = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    if (!canSend || !whole || settings.soundAsked || maySendSound()) return putCaptureQuestion(code)
    soundCode = code
    askPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), code)
}

/** A permission answer under a stream's [code]: about the sound, or else about notifications. */
internal fun MainActivity.sharePermissionAnswered(
    code: Int,
    grantResults: IntArray,
) {
    if (code != soundCode) return shareNotificationsAnswered(code)
    soundCode = 0
    // Empty is an ask that was interrupted, not an answer: the share goes on, and it is asked next time.
    if (grantResults.isNotEmpty()) settings.soundAsked = true
    RemoteStreams.asks.recode(code)?.let(::putCaptureQuestion)
}

internal fun MainActivity.captureAnswered(
    code: Int,
    resultCode: Int,
    data: Intent?,
) {
    val allowed = resultCode == Activity.RESULT_OK && data != null
    // Null for a no, and for an answer nothing waits for any more.
    val asked = RemoteStreams.asks.captured(code, allowed)
    if (!allowed) note(R.string.display_share_denied)
    if (asked == null || data == null) return
    val laptop = manager.laptops.firstOrNull { it.id == asked.id }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        val bluetooth = laptop != null && takesPhoneSound(laptop.state.os, laptop.state.features)
        note(if (bluetooth) R.string.display_share_bluetooth_sound else R.string.display_share_no_sound)
    }
    val link = laptop?.link
    if (laptop == null || link == null) return
    ShareService.start(
        applicationContext,
        ShareService.Offer(
            laptop.id,
            laptop.name,
            mediaSocket(applicationContext, laptop, PHONE_SCREEN_STREAM),
            { laptop.link === link && link.connected },
            { streamPeer(laptop).trusted },
            askedWholeScreen,
            resultCode,
            data,
            { takesPhoneSound(laptop.state.os, laptop.state.features) },
        ),
    )
}

// Android asks every time; a yes is used once and never kept.
private fun MainActivity.putCaptureQuestion(code: Int) {
    val manager = getSystemService(MediaProjectionManager::class.java) ?: return
    try {
        val whole = asksWholeScreen(Build.VERSION.SDK_INT, LaptopControlService.allowed(this))
        askedWholeScreen = whole
        val question =
            if (whole && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else {
                manager.createScreenCaptureIntent()
            }
        startForResult(question, code)
        Consents.systemAsked(code)
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No screen capture prompt on this phone", e)
        note(R.string.display_share_failed)
        RemoteStreams.asks.captureFailed(code)
    }
}

private fun MainActivity.note(line: Int) = Toast.makeText(this, line, Toast.LENGTH_LONG).show()
