package me.akshitbansal.edgepad.link

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Bluetooth's permission split. Android 12 turned the install-time `BLUETOOTH` permission into the runtime
 * `BLUETOOTH_CONNECT`; on Android 10 and 11 the manifest's `BLUETOOTH` is all there is, and it is granted at
 * install. Branching here keeps every caller from having to say the version check itself.
 *
 * No location permission is needed on any version: Edgepad only lists bonded devices and opens RFCOMM
 * sockets to them. `ACCESS_FINE_LOCATION` is for discovering nearby devices, which Edgepad never does; pairing
 * is left to Android's own Bluetooth settings.
 */
object BluetoothAccess {
    /**
     * The permission a runtime prompt can ask for, or null before Android 12, where there is no prompt:
     * the old permission is already held. Callers read the manifest's own constant only after checking.
     */
    val requestPermission: String?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null

    /** Whether this app may talk to Bluetooth devices: the runtime one from 12, the install-time one before. */
    fun granted(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            context.checkSelfPermission(Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
}
