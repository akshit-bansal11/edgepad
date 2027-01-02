package me.akshitbansal.edgepad

import android.Manifest
import android.app.AlertDialog
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.InputType
import android.util.Log
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_BLUETOOTH
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_CAMERA
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_DISCOVERABLE
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_HID
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_LOCAL_NETWORK
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.hid.HidPairing
import me.akshitbansal.edgepad.link.AddressProblem
import me.akshitbansal.edgepad.link.BluetoothAccess
import me.akshitbansal.edgepad.link.BluetoothTapHint
import me.akshitbansal.edgepad.link.Found
import me.akshitbansal.edgepad.link.HostPort
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.LaptopConnections
import me.akshitbansal.edgepad.link.LaptopRow
import me.akshitbansal.edgepad.link.LocalNetwork
import me.akshitbansal.edgepad.link.NET_KEY
import me.akshitbansal.edgepad.link.PickerHint
import me.akshitbansal.edgepad.link.SavedLaptop
import me.akshitbansal.edgepad.link.Target
import me.akshitbansal.edgepad.link.TetherProbe
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.addressProblem
import me.akshitbansal.edgepad.link.bluetoothTapHint
import me.akshitbansal.edgepad.link.decodeSaved
import me.akshitbansal.edgepad.link.encodeSaved
import me.akshitbansal.edgepad.link.laptopRows
import me.akshitbansal.edgepad.link.mergeFound
import me.akshitbansal.edgepad.link.mergedRows
import me.akshitbansal.edgepad.link.net.LinkKeys
import me.akshitbansal.edgepad.link.net.QrText
import me.akshitbansal.edgepad.link.net.RemoteDialer
import me.akshitbansal.edgepad.link.onlyAutoConnecting
import me.akshitbansal.edgepad.link.parseHex
import me.akshitbansal.edgepad.link.parseHostPort
import me.akshitbansal.edgepad.link.pickerHint
import me.akshitbansal.edgepad.link.probeAddress
import me.akshitbansal.edgepad.link.rememberLaptop
import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.screens.PickerScreen
import me.akshitbansal.edgepad.screens.QrScanScreen
import me.akshitbansal.edgepad.screens.onEdited
import me.akshitbansal.edgepad.screens.openOver
import me.akshitbansal.edgepad.screens.submitsWith
import me.akshitbansal.edgepad.video.Consents
import java.io.IOException
import kotlin.concurrent.thread

// The Devices list and everything that connects from it, as extensions on the activity.

/** The first run's guide, or the list of what Edgepad uses opened from it: no permission question yet. */
internal fun MainActivity.inIntro(): Boolean =
    screen == Screen.OPENING || screen == Screen.ONBOARDING || (screen == Screen.USES && !settings.onboarded)

internal fun MainActivity.refreshPicker() {
    // The guide comes first; the permission prompts wait for the list they are asked for.
    if (inIntro()) return
    val adapter = getSystemService(BluetoothManager::class.java)?.adapter
    val permitted = BluetoothAccess.granted(this)
    // Asked for once by itself, where it used to be asked for on every refresh; after a refusal the
    // Devices list offers the way back instead, which after "don't ask again" is the app's settings page,
    // since asking again would then be refused without a word. Before Android 12 there is no prompt to ask:
    // the Bluetooth permission is granted at install.
    if (adapter != null && adapter.isEnabled && !permitted && !askedPermission &&
        BluetoothAccess.requestPermission != null
    ) {
        askPermission()
    }
    val paired = bonded()
    val remembered = saved
    val addresses = remembered.map { it.btAddress }
    val laptops = paired.filter { isComputer(it) || it.address in addresses }
    val shown = if (showAllDevices) paired else laptops
    if (!permissionPending && !askedLocalNetwork && LocalNetwork.required && !LocalNetwork.granted(this)) {
        askLocalNetwork()
    }
    val rows = deviceRows(shown)
    picker.setScanning(rows.isEmpty() && probe != null)
    // Until a sweep has finished, the cable and tethering are asked for here: the first drawing knows, and the note
    // over the list does not come in later and push the rows down.
    if (sweep == null) usbCable = usbCableIn()
    val hint =
        pickerHint(
            permissionPending = permissionPending,
            bluetoothOn = adapter?.isEnabled ?: true,
            bluetoothPermitted = permitted || adapter == null,
            // A Bluetooth-only user who said Not now is not nagged on every visit.
            localNetworkGranted = LocalNetwork.granted(this) || settings.localNetworkHintDismissed,
            usbCable = usbCable,
            usbUp = sweep?.let { it.usb != null } ?: if (usbCable) TetherProbe().usbUp() else null,
            anyDevices = rows.isNotEmpty(),
        )
    val byAddress = paired.associateBy { it.address }
    picker.showDevices(
        rows.map { row ->
            val device = row.bluetooth?.let(byAddress::get)
            val kind =
                if (device == null) {
                    PickerScreen.Kind.LAPTOP
                } else {
                    deviceKind(device, remembered = device.address in addresses)
                }
            PickerScreen.Device(row, row.laptops.any { it === selected }, kind)
        },
        hidden = paired.size - laptops.size,
        showingAll = showAllDevices,
    )
    picker.setCable(hint == PickerHint.USB_TETHER_OFF)
    when (hint) {
        // First, because Wi-Fi and USB laptops cannot be found without it.
        PickerHint.LOCAL_NETWORK -> {
            val dismiss = {
                settings.localNetworkHintDismissed = true
                refreshPicker()
            }
            if (shouldShowRequestPermissionRationale(LocalNetwork.PERMISSION)) {
                val allow = getString(R.string.allow_local_network)
                picker.setMessage(getString(R.string.local_network_needed), allow, dismiss) { askLocalNetwork() }
            } else {
                val settingsLabel = getString(R.string.open_app_settings)
                picker.setMessage(getString(R.string.local_network_needed), settingsLabel, dismiss) {
                    openAppSettings()
                }
            }
        }

        // Said over the list, not under it.
        PickerHint.USB_TETHER_OFF -> {
            picker.setMessage("")
        }

        PickerHint.BLUETOOTH_OFF -> {
            picker.setMessage(getString(R.string.bluetooth_off), getString(R.string.open_bluetooth_settings)) {
                openBluetoothSettings()
            }
        }

        PickerHint.BLUETOOTH_PERMISSION -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)
            ) {
                picker.setMessage(getString(R.string.permission_needed), getString(R.string.allow_permission)) {
                    askPermission()
                }
            } else {
                picker.setMessage(getString(R.string.permission_needed), getString(R.string.open_app_settings)) {
                    openAppSettings()
                }
            }
        }

        PickerHint.NOTHING_FOUND -> {
            if (paired.isEmpty()) {
                // The short answer, and the way to the long one: the Guide's Connect step.
                picker.setMessage(getString(R.string.no_paired), getString(R.string.how_to_connect)) {
                    // Not a trip from a laptop's screen, whatever Settings was last opened from.
                    settingsReturn = Screen.PAIRING
                    openFrom(Screen.PAIRING, Screen.GUIDE)
                }
            } else {
                // Paired devices, none of them claiming to be a computer: the list's own button shows them all.
                picker.setMessage(getString(R.string.no_laptop_paired))
            }
        }

        PickerHint.NONE -> {
            // Nothing to fix; but while the system's question is up, the reason for it stays on the list.
            val blocked = selected?.takeIf { it.connected && it.state.inputBlocked }
            picker.setMessage(
                when {
                    blocked != null -> {
                        val name = blocked.state.laptopName?.takeIf { it.isNotEmpty() } ?: blocked.name
                        val windows = blocked.state.os == DeviceOs.WINDOWS
                        getString(if (windows) R.string.input_blocked_windows else R.string.input_blocked, name)
                    }

                    permissionPending -> {
                        getString(permissionReason)
                    }

                    else -> {
                        versionRefusal()
                    }
                },
            )
        }
    }
    picker.setStatus(if (rows.isEmpty()) sweepStatus() else "")
    picker.setUpdate(if (updateAvailable()) settings.latestVersion else null)
}

/** The merged rows Devices shows over [paired], which Settings counts too, so the two agree. */
internal fun MainActivity.deviceRows(paired: List<BluetoothDevice>): List<LaptopRow> =
    mergedRows(
        laptopRows(
            saved,
            manager.laptops,
            paired.map { it.address to nameOf(it) },
            mergeFound(wifiFound + usbFound),
        ),
        selected,
    )

/**
 * Where the last sweep looked and found nothing, in plain words. Shown only when no laptop is listed: a list with
 * laptops in it needs no explanation of the network.
 */
internal fun MainActivity.sweepStatus(): String {
    val last = sweep ?: return ""
    val wifi = if (last.wifi != null) R.string.status_searched_wifi else R.string.status_no_wifi
    val usb = if (last.usb != null) R.string.status_searched_usb else null
    val said = getString(wifi)
    return if (usb == null) said else getString(R.string.sentences_joined, said, getString(usb))
}

/**
 * Whether a USB cable is in, from the sticky `USB_STATE` broadcast. A null receiver only reads the last one, so
 * nothing is left registered and the exported flag, which is for receivers and needs API 33, does not apply.
 */
internal fun MainActivity.usbCableIn(): Boolean {
    val state = registerReceiver(null, IntentFilter("android.hardware.usb.action.USB_STATE"))
    return state?.getBooleanExtra("connected", false) == true
}

internal fun MainActivity.askPermission() {
    // Before Android 12 there is nothing to ask: BLUETOOTH is granted at install.
    val permission = BluetoothAccess.requestPermission ?: return
    askedPermission = true
    permissionPending = true
    // The reason stays on the list behind the system's question, and goes when the answer refreshes it.
    permissionReason = R.string.permission_needed
    picker.setMessage(getString(permissionReason))
    askPermissions(arrayOf(permission), REQUEST_BLUETOOTH)
}

/**
 * The keyboard and mouse page's permissions, asked only from that page. Once refused, Android stops asking, so the
 * page's Allow opens the app's system settings instead, where they still can be granted.
 */
internal fun MainActivity.askHid() {
    val wanted = HidPairing.permissions()
    if (wanted.isEmpty()) return
    if (hidRefused) {
        openAppSettings()
    } else {
        askPermissions(wanted, REQUEST_HID)
    }
}

/** Asks Android to make the phone discoverable; the seconds it granted come back to [activityResult]. */
internal fun MainActivity.askDiscoverable() {
    try {
        @Suppress("DEPRECATION")
        startActivityForResult(HidPairing.discoverable(), REQUEST_DISCOVERABLE)
        Consents.systemAsked(REQUEST_DISCOVERABLE)
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No activity to make the phone discoverable", e)
        openBluetoothSettings()
    } catch (e: SecurityException) {
        Log.w("Edgepad", "Not allowed to make the phone discoverable", e)
        askHid()
    }
}

/** Some builds have no Bluetooth page to open; the app's own page is the nearest thing. */
internal fun MainActivity.openBluetoothSettings() {
    try {
        startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
        Consents.systemAsked(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No activity for the Bluetooth settings", e)
        openAppSettings()
    }
}

/** This app's page in the system settings, where a permission refused for good can still be granted. */
internal fun MainActivity.openAppSettings() {
    val intent =
        Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
    try {
        startActivity(intent)
        Consents.systemAsked(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No activity to open the app's settings", e)
    }
}

/** Bluetooth is on and this app may use it: only then does an empty [bonded] list mean "not paired". */
internal fun MainActivity.bluetoothReady(): Boolean {
    val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return false
    return adapter.isEnabled && BluetoothAccess.granted(this)
}

/**
 * Every paired device, of every kind. The Devices list narrows it to computers for itself; everything
 * that connects looks through all of them, so a laptop reached through "show all" once is still found
 * by the reconnect that follows, however its Bluetooth class reads.
 */
internal fun MainActivity.bonded(): List<BluetoothDevice> {
    val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
    // Checked here and not through bluetoothReady(), so lint sees the permission check next to its use.
    if (!adapter.isEnabled) return emptyList()
    if (!BluetoothAccess.granted(this)) return emptyList()
    return try {
        adapter.bondedDevices.orEmpty().toList()
    } catch (e: SecurityException) {
        emptyList()
    }
}

/** Whether [device] says it is a computer: headsets, watches, mice and keyboards are paired too. */
internal fun MainActivity.isComputer(device: BluetoothDevice): Boolean =
    try {
        device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER
    } catch (e: SecurityException) {
        false
    }

/** The major Bluetooth device class of [device], or null when absent or refused. */
internal fun MainActivity.majorClass(device: BluetoothDevice): Int? =
    try {
        device.bluetoothClass?.majorDeviceClass
    } catch (e: SecurityException) {
        null
    }

/** The row picture kind for paired [device]; a remembered laptop with unknown class stays a laptop. */
internal fun MainActivity.deviceKind(
    device: BluetoothDevice,
    remembered: Boolean,
): PickerScreen.Kind =
    when (majorClass(device)) {
        BluetoothClass.Device.Major.COMPUTER -> {
            PickerScreen.Kind.LAPTOP
        }

        BluetoothClass.Device.Major.AUDIO_VIDEO -> {
            PickerScreen.Kind.AUDIO
        }

        null, BluetoothClass.Device.Major.UNCATEGORIZED -> {
            if (remembered) PickerScreen.Kind.LAPTOP else PickerScreen.Kind.OTHER
        }

        else -> {
            PickerScreen.Kind.OTHER
        }
    }

/** The laptops to remember, as Settings holds them. */
internal var MainActivity.saved: List<SavedLaptop>
    get() = decodeSaved(settings.savedLaptops)
    set(value) {
        settings.savedLaptops = encodeSaved(value)
    }

/**
 * Every remembered laptop that connects on its own and has nothing going on, each over the transport it last used,
 * active one first. Lost ones are left to their retries.
 */
internal fun MainActivity.connectSaved() {
    val paired = bonded()
    for (entry in saved.filter { it.autoConnect }) {
        val live = manager.laptops.firstOrNull { it.id in entry.keys }
        // A laptop that said no is not asked again at every return to the app; a tap still connects it.
        if (live != null && (!live.idle || !LaptopConnections.retryable(live.lastCause))) continue
        val device = paired.firstOrNull { it.address == entry.btAddress }?.let { Target.Bluetooth(it) }
        val network = entry.networkTarget()
        val target = if (entry.kind == Transport.BLUETOOTH) device ?: network else network ?: device
        target?.let { connect(it, entry.kind.takeUnless { kind -> kind == Transport.BLUETOOTH }) }
    }
}

internal fun MainActivity.nameOf(device: BluetoothDevice): String =
    try {
        device.name ?: device.address
    } catch (e: SecurityException) {
        device.address
    }

internal fun MainActivity.targetOf(found: Found) = Target.Network(found.laptopId, found.name, found.hosts, found.port)

/** Pairing keys are kept per laptop id, so a network laptop forgotten here is paired from scratch next time. */
internal fun MainActivity.dropPairingKeys(keys: Set<String>) {
    val ids = keys.filter { it.startsWith(NET_KEY) }.mapNotNull { parseHex(it.removePrefix(NET_KEY)) }
    if (ids.isEmpty()) return
    val store = LinkKeys.open(applicationContext)
    val away = resources.getBoolean(R.bool.remote_enabled)
    thread(name = "edgepad-forget") {
        try {
            ids.forEach { id ->
                try {
                    // Needs the record that forget deletes, so it goes first; the keys go whatever the server says.
                    if (away && store.hasRemote(id)) RemoteDialer.create(store).remove(id)
                } finally {
                    store.forget(id)
                }
            }
        } catch (e: IOException) {
            Log.w("Edgepad", "Could not delete a pairing key", e)
            handler.post { Toast.makeText(this, R.string.forget_key_failed, Toast.LENGTH_LONG).show() }
        }
    }
}

/** A tap on a row: the prompt it is waiting on, the controls of a connected laptop, or else a connect. */
internal fun MainActivity.tapDevice(device: PickerScreen.Device) {
    val row = device.row
    val laptop = row.laptop
    val ask = laptop?.asking
    when {
        laptop == null -> {
            connectTo(row, row.via)
        }

        ask != null -> {
            manager.select(laptop.id)
            goTo(if (ask == Laptop.Ask.PIN) Screen.PIN else Screen.PAIR_CODE)
        }

        laptop.connected -> {
            manager.select(laptop.id)
            goTo(Screen.SURFACE)
        }

        else -> {
            connectTo(row, row.via)
        }
    }
}

/**
 * The row's laptop over [via]. Connected already, its link there is replaced by this one. [pairAgain] is the
 * user's own "Pair again" for a network laptop that forgot this phone: this one attempt pairs with a new code.
 */
internal fun MainActivity.connectTo(
    row: LaptopRow,
    via: Transport?,
    pairAgain: Boolean = false,
) {
    // A tap starts a fresh set of attempts and earns the quick retry: the first connect after a long idle often
    // fails once and then works.
    val target =
        when (via) {
            null -> {
                null
            }

            Transport.BLUETOOTH -> {
                bonded().firstOrNull { it.address == row.bluetooth }?.let { Target.Bluetooth(it) }
            }

            else -> {
                row.network.firstOrNull { it.transport == via }?.let(this::targetOf) ?: row.saved?.networkTarget()
            }
        }
    val chosen = target ?: row.laptop?.target
    if (chosen == null) {
        if (via == Transport.BLUETOOTH) {
            tappedUnpairedBluetooth()
        } else {
            picker.setMessage(getString(R.string.not_paired))
        }
    } else {
        // The row's other record, over the other transport, hands over to this one once it connects, and only
        // this one connects by itself at the next launch.
        val others = row.laptops.filter { it.id != chosen.key }
        saved = onlyAutoConnecting(saved, row.keys, chosen.key)
        val next = if (pairAgain && chosen is Target.Network) chosen.again() else chosen
        connect(next, via, tapped = true, switching = others)
    }
}

/** With Bluetooth off or not allowed, the empty bonded list says nothing about the pairing, so that is said. */
internal fun MainActivity.tappedUnpairedBluetooth() {
    val adapterOn = getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    val permitted = BluetoothAccess.granted(this)
    when (bluetoothTapHint(adapterOn, permitted)) {
        BluetoothTapHint.NOT_READY_OFF -> {
            val settingsLabel = getString(R.string.open_bluetooth_settings)
            picker.setMessage(getString(R.string.bluetooth_tap_off), settingsLabel) { openBluetoothSettings() }
        }

        // The usual question, which already offers the app's settings after a refusal for good.
        BluetoothTapHint.NOT_READY_PERMISSION -> {
            if (!permissionPending) askPermission()
        }

        BluetoothTapHint.READY -> {
            picker.setMessage(getString(R.string.not_paired))
        }
    }
}

/** It stays listed and off the automatic connect, until the next time it is connected to. */
internal fun MainActivity.disconnectRow(row: LaptopRow) {
    saved = saved.map { if (it.isIn(row.keys)) it.copy(autoConnect = false) else it }
    row.laptops.forEach { manager.disconnect(it.id) }
    syncService()
    refreshDevices()
}

/** Every link ends and none reconnects by itself until it is tapped, as Disconnect on a row does. */
internal fun MainActivity.disconnectAll() {
    saved = saved.map { it.copy(autoConnect = false) }
    manager.disconnectAll()
    syncService()
    refreshDevices()
}

internal fun MainActivity.askLocalNetwork() {
    askedLocalNetwork = true
    permissionPending = true
    permissionReason = R.string.local_network_reason
    picker.setMessage(getString(permissionReason))
    askPermissions(arrayOf(LocalNetwork.PERMISSION), REQUEST_LOCAL_NETWORK)
}

/** "Scan QR": the camera permission is asked once, here; refused, Devices stays and the code can be typed. */
internal fun MainActivity.askScan() {
    if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
        openScanner()
    } else {
        askPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
    }
}

internal fun MainActivity.openScanner() {
    scanner?.close()
    scanner = QrScanScreen(ui) { code -> connectQr(code) }.also { it.show() }
}

/** A scanned laptop: paired by the code's one-time secret, which the transport zeroes after its one attempt. */
internal fun MainActivity.connectQr(code: QrText) {
    scanner = null
    val first = code.hosts.first()
    val name = code.name.ifBlank { first.hostAddress.orEmpty() }
    val scanned = Target.Network(code.laptopId, name, code.hosts, code.port, qrSecret = code.secret)
    // A laptop already paired here is only dialled at the addresses known for it; a code naming none is refused.
    val row = saved.firstOrNull { scanned.key in it.keys }
    val known = row?.networkTarget()?.hosts.orEmpty()
    // The key lookup reads storage and the Keystore, so it runs off the main thread.
    thread(name = "edgepad-qr") {
        // A key left behind with no row on the list is no pairing: the code is taken as a new laptop's.
        val paired = row != null && LinkKeys.open(applicationContext).pairingKey(code.laptopId) != null
        val hosts = code.dialable(known, paired)
        handler.post {
            if (hosts == null) {
                code.secret.fill(0)
                picker.setMessage(getString(R.string.qr_other_address))
            } else {
                val target = Target.Network(code.laptopId, name, hosts, code.port, qrSecret = code.secret)
                connect(target, Transport.WIFI, tapped = true)
            }
        }
    }
}

/** What "Add by address" last held. Process memory only, like the Type text box's draft. */
private var lastAddress = ""

/** "Add by address": a host and optional port typed by hand, asked INFO of off the main thread, then connected. */
internal fun MainActivity.askAddress() {
    val field =
        EditText(this).apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = getString(R.string.add_by_address_hint)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            val pad = ui.dp(Space.L)
            setPadding(pad, pad, pad, pad)
            // UX-14: what was typed last is there again, so a laptop that did not answer is not typed twice.
            setText(lastAddress)
            setSelection(text.length)
        }
    // UX-17: what is wrong is said under the field, in words, and goes as soon as the text is changed.
    val problem =
        ui.text("", Type.SMALL, ui.palette.danger).apply {
            visibility = View.GONE
            val pad = ui.dp(Space.L)
            setPadding(pad, 0, pad, 0)
        }
    val body =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(field)
            addView(problem)
        }

    fun check(): Boolean {
        val typed = field.text.toString().trim()
        val found = if (typed.isEmpty()) AddressProblem.NOT_AN_ADDRESS else addressProblem(typed)
        problem.text =
            when (found) {
                null -> ""
                AddressProblem.PORT_OUT_OF_RANGE -> getString(R.string.address_bad_port)
                AddressProblem.NOT_AN_ADDRESS -> getString(R.string.address_invalid)
            }
        problem.visibility = if (found == null) View.GONE else View.VISIBLE
        return found == null
    }
    field.onEdited { text ->
        lastAddress = text?.toString().orEmpty()
        problem.visibility = View.GONE
    }
    // Leaving the field with something typed in it is the moment to say it is wrong; an empty field is not yet.
    field.setOnFocusChangeListener { _, focused ->
        if (!focused && field.text.isNotBlank()) check()
    }
    val dialog =
        AlertDialog
            .Builder(this)
            .setTitle(R.string.add_by_address)
            .setView(body)
            .setPositiveButton(R.string.address_connect, null)
            .setNegativeButton(android.R.string.cancel, null)
            .openOver(picker.view)
    // Set after the dialog is up, so that an address that is not one leaves it open with the text still in it.
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        if (check()) {
            val typed = field.text.toString().trim()
            dialog.dismiss()
            probeManual(parseHostPort(typed) ?: return@setOnClickListener, typed)
        }
    }
    field.submitsWith(dialog.getButton(AlertDialog.BUTTON_POSITIVE))
}

internal fun MainActivity.probeManual(
    address: HostPort,
    typed: String,
) {
    picker.setMessage(getString(R.string.address_looking, typed))
    thread(name = "edgepad-probe-address") {
        val found = probeAddress(address)
        handler.post {
            if (isFinishing || isDestroyed) return@post
            if (found == null) {
                picker.setMessage(getString(R.string.address_no_laptop))
            } else {
                connect(targetOf(found), found.transport, tapped = true)
            }
        }
    }
}

/** The system's tethering page, where USB tethering is switched on; failing that, the wireless settings. */
internal fun MainActivity.openTetherSettings() {
    for (action in listOf("android.settings.TETHER_SETTINGS", android.provider.Settings.ACTION_WIRELESS_SETTINGS)) {
        try {
            startActivity(Intent(action))
            return
        } catch (e: ActivityNotFoundException) {
            Log.w("Edgepad", "No activity for $action", e)
        }
    }
}

/**
 * Leaves every other laptop alone. A tap with no working laptop on screen takes the selection, so what was tapped
 * is what opens; otherwise the new laptop waits on its row. [via] is how a network laptop was found.
 */
internal fun MainActivity.connect(
    target: Target,
    via: Transport? = null,
    tapped: Boolean = false,
    switching: List<Laptop> = emptyList(),
) {
    // A switch keeps the working link selected until the new one is up; the manager hands over then.
    val select = tapped && !connected
    val replacing = switching.map { it.id }
    when (target) {
        is Target.Bluetooth -> {
            manager.connect(target, nameOf(target.device), Transport.BLUETOOTH, tapped, select, replacing)
        }

        is Target.Network -> {
            manager.connect(target, target.name, via ?: Transport.WIFI, tapped, select, replacing)
        }
    }
}

/** [laptop] works, so it is remembered, under the key it was reached by; TEXT DEVICE brings its real name here. */
internal fun MainActivity.remember(laptop: Laptop) {
    val target = laptop.target
    val network = target as? Target.Network
    val entry =
        SavedLaptop(
            id = target.key,
            kind = laptop.kind,
            name = laptop.state.laptopName ?: laptop.name,
            btAddress = (target as? Target.Bluetooth)?.device?.address.orEmpty(),
            hosts = network?.hosts?.mapNotNull { it.hostAddress }.orEmpty(),
            port = network?.port ?: 0,
        )
    saved = rememberLaptop(saved, entry, first = laptop === selected)
    // A retry goes to every address this laptop is known by, not only the one that just went away with its network.
    if (network != null) saved.firstOrNull { it.isIn(entry.keys) }?.networkTarget()?.let { laptop.target = it }
}

/** Devices follows every laptop's state, the selected one's or not. */
internal fun MainActivity.refreshDevices() {
    if (screen == Screen.PAIRING) refreshPicker()
    // Settings opens with the connected laptops: drawn again only when they change, so reading it does not jump to
    // the top on every input-state frame.
    if (screen == Screen.SETTINGS && settingsKey() != settingsDrawn) goTo(Screen.SETTINGS)
}
