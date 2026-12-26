package me.akshitbansal.edgepad

import android.Manifest
import android.content.pm.PackageManager
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_BLUETOOTH
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_CAMERA
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_HID
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_LOCAL_NETWORK
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_REMOTE_CAMERA
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.LocalNetwork
import me.akshitbansal.edgepad.link.TetherProbe
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.mergeFound
import me.akshitbansal.edgepad.video.RemoteStreams
import kotlin.concurrent.thread

// Looking for laptops while the Devices list is showing, as extensions on the activity.

/** What the system's permission prompts answered; [MainActivity.onRequestPermissionsResult] hands it here. */
internal fun MainActivity.permissionsResult(
    requestCode: Int,
    grantResults: IntArray,
) {
    // Granted or refused, the page looks for itself; it asks only once.
    // Empty when the request was interrupted rather than answered.
    if (requestCode == REQUEST_REMOTE_CAMERA && grantResults.isNotEmpty()) {
        val granted = grantResults.first() == PackageManager.PERMISSION_GRANTED
        RemoteStreams.asks.permissionAnswered(granted)
        // Refused for good, Android answers without showing anything: said here, with the way to undo it.
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) sayCameraBlocked()
        syncService()
    }
    if (requestCode == REQUEST_CAMERA) {
        // Empty when the request was interrupted rather than answered.
        if (grantResults.isEmpty()) return
        // Refused for good as much as once: the same words, and the typed code is still there.
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            openScanner()
        } else {
            picker.setMessage(getString(R.string.camera_denied))
        }
        return
    }
    if (requestCode == REQUEST_HID) {
        // Empty when the request was interrupted rather than answered.
        if (grantResults.isEmpty()) return
        hidRefused = grantResults.any { it != PackageManager.PERMISSION_GRANTED }
        hidPage?.start()
        return
    }
    if (requestCode != REQUEST_BLUETOOTH && requestCode != REQUEST_LOCAL_NETWORK) return
    permissionPending = false
    // Refused as well as granted: a refusal changes what the list offers, from nothing to a way back.
    refreshPicker()
    // Browsing does nothing until the permission is held, so it begins now that it may be.
    startScan()
}

/** Begins looking for laptops on the network, if the Devices list is what is showing. */
internal fun MainActivity.startScan() {
    if (!started || screen != Screen.PAIRING) return
    handler.removeCallbacks(rescan)
    handler.post(rescan)
}

internal fun MainActivity.stopScan() {
    handler.removeCallbacks(rescan)
    discovery?.stop()
    probe?.stop()
    probe = null
    wifiFound = emptyList()
    usbFound = emptyList()
    sweep = null
    swept = false
    usbCable = false
}

/**
 * One pass of the network probe on its own thread; a pass still running is left to finish. One that [stopScan]
 * abandoned is no longer [probe], so what it found goes nowhere and the next pass need not wait for it.
 */
internal fun MainActivity.probeTether() {
    if (probe != null || !LocalNetwork.granted(this)) return
    val pass = TetherProbe()
    probe = pass
    // The Wi-Fi is swept address by address once a visit, not every ten seconds: on a shared network that is a
    // knock on every neighbour. USB too is swept once a visit; its results stand after. Refresh sweeps again.
    val spared = wifiFound.isNotEmpty() || swept
    val usbDue = !swept
    val earlier = usbFound.filter { if (it.transport == Transport.USB) !usbDue else spared }
    thread(name = "edgepad-probe") {
        val result = pass.run(mdnsFound = spared, usbDue = usbDue)
        handler.post {
            if (probe === pass) {
                probe = null
                if (started && screen == Screen.PAIRING) {
                    swept = true
                    // A USB laptop stands only while this pass still sees the USB link: unplugged, it goes.
                    val seen = (earlier + result.found).filter { it.transport != Transport.USB || result.usb != null }
                    usbFound = mergeFound(seen)
                    sweep = result
                    refreshPicker()
                }
            }
        }
    }
}
