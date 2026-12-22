package me.akshitbansal.edgepad.hid

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import me.akshitbansal.edgepad.R
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * The platform side of the phone as a Bluetooth keyboard and mouse: whether this phone can be one, the permissions it
 * takes, asking to be discoverable, and the system's HID device profile behind [HidProfile.Port].
 *
 * Only public SDK: `BluetoothHidDevice` (API 28; the app's minimum is 29). Some phones leave the profile out, and the
 * only sign of that is a proxy that never connects, so [probe] asks for one and the Devices list offers the page only
 * once one has arrived. Nothing is logged that names a host.
 */
object HidPairing {
    /** How long Make discoverable asks for. */
    const val DISCOVERABLE_S = 120

    /** True once this process has seen the profile's proxy arrive; the Devices list offers the page from then on. */
    @Volatile var supported = false
        private set

    @Volatile private var probing = false

    /** The runtime permissions the page needs: Nearby devices to register and send, and to be discoverable. */
    fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            emptyArray()
        }

    fun granted(context: Context): Boolean =
        permissions().all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** The proxy needs only Nearby devices' connect permission (Android 12 and up), not the advertise one. */
    private fun canProbe(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context): Boolean = adapter(context)?.isEnabled == true

    /** The system's request to be discoverable for [DISCOVERABLE_S]; its result code is the seconds granted. */
    fun discoverable(): Intent =
        Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, DISCOVERABLE_S)

    /**
     * Asks once for the profile's proxy and lets it go as soon as it arrives, which is all [supported] needs. With
     * Bluetooth off, or Nearby devices not granted (the proxy needs it on Android 12 and up), no proxy can come, so
     * nothing is asked then, and one probe at a time: a proxy that never comes
     * cannot be let go of.
     */
    fun probe(context: Context) {
        if (supported || !canProbe(context)) return
        val adapter = adapter(context)?.takeIf { it.isEnabled }
        // Bluetooth went off while a proxy was awaited: none will come, so the next probe may ask again.
        if (adapter == null) probing = false
        if (adapter == null || probing) return
        probing = true
        val listener =
            object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(
                    profile: Int,
                    proxy: BluetoothProfile,
                ) {
                    supported = true
                    probing = false
                    adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
                }

                override fun onServiceDisconnected(profile: Int) = Unit
            }
        if (!adapter.getProfileProxy(context.applicationContext, listener, BluetoothProfile.HID_DEVICE)) probing = false
    }

    /**
     * Asks for the profile and hands [ready] a [HidProfile.Port] on it, or null when it cannot be had or is lost, as
     * when Bluetooth is turned off. The returned function cancels: a proxy that arrives after it is let go of at once.
     */
    fun open(
        context: Context,
        ready: (HidProfile.Port?) -> Unit,
    ): () -> Unit {
        val adapter = adapter(context)
        if (adapter == null) {
            ready(null)
            return {}
        }
        var cancelled = false
        val app = context.applicationContext
        val listener =
            object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(
                    profile: Int,
                    proxy: BluetoothProfile,
                ) {
                    val hid = proxy as? BluetoothHidDevice
                    if (cancelled || hid == null) {
                        adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
                    } else {
                        supported = true
                        ready(AndroidPort(adapter, hid, app.mainExecutor, app.getString(R.string.app_name)))
                    }
                }

                override fun onServiceDisconnected(profile: Int) {
                    if (!cancelled) ready(null)
                }
            }
        if (!adapter.getProfileProxy(app, listener, BluetoothProfile.HID_DEVICE)) ready(null)
        return { cancelled = true }
    }

    private fun adapter(context: Context): BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
}

/**
 * [HidProfile.Port] on the system's profile. Every call that needs Nearby devices catches its [SecurityException]:
 * the permission can be taken away while the page is open, and then the page simply stops reaching the host.
 */
private class AndroidPort(
    private val adapter: BluetoothAdapter,
    private val hid: BluetoothHidDevice,
    private val executor: Executor,
    private val name: String,
) : HidProfile.Port {
    // Read by the typing thread as well as the main one.
    private val devices = ConcurrentHashMap<String, BluetoothDevice>()

    /** The host by address: as the system last named it, or, for the one a reopened page asks back, looked up. */
    private fun device(host: String): BluetoothDevice = devices.getOrPut(host) { adapter.getRemoteDevice(host) }

    override fun register(events: HidProfile.Events): Boolean {
        val sdp =
            BluetoothHidDeviceAppSdpSettings(
                name,
                name,
                name,
                BluetoothHidDevice.SUBCLASS1_COMBO,
                HidReports.DESCRIPTOR,
            )
        val callback =
            object : BluetoothHidDevice.Callback() {
                override fun onAppStatusChanged(
                    pluggedDevice: BluetoothDevice?,
                    registered: Boolean,
                ) {
                    events.onRegistered(registered)
                }

                override fun onConnectionStateChanged(
                    device: BluetoothDevice,
                    state: Int,
                ) {
                    devices[device.address] = device
                    when (state) {
                        BluetoothProfile.STATE_CONNECTED -> events.onConnection(device.address, true)
                        BluetoothProfile.STATE_DISCONNECTED -> events.onConnection(device.address, false)
                    }
                }
            }
        return try {
            hid.registerApp(sdp, null, null, executor, callback)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to register as a keyboard", e)
            false
        }
    }

    override fun connect(host: String) {
        val device = device(host)
        try {
            hid.connect(device)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to connect", e)
        }
    }

    override fun disconnect(host: String) {
        val device = device(host)
        try {
            hid.disconnect(device)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to disconnect", e)
        }
    }

    override fun send(
        host: String,
        id: Int,
        report: ByteArray,
    ) {
        val device = device(host)
        try {
            hid.sendReport(device, id, report)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to send", e)
        }
    }

    override fun name(host: String): String? {
        val device = device(host)
        return try {
            device.name
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to read the host's name", e)
            null
        }
    }

    override fun unregister() {
        try {
            hid.unregisterApp()
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to unregister", e)
        }
    }

    override fun close() {
        adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
    }

    private companion object {
        const val TAG = "Edgepad"
    }
}
