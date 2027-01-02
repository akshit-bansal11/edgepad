package me.akshitbansal.edgepad

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings.Global
import android.util.Log
import android.view.ViewGroup
import me.akshitbansal.edgepad.MainActivity.Companion.MILLIS_PER_SECOND
import me.akshitbansal.edgepad.MainActivity.Companion.RESUMABLE
import me.akshitbansal.edgepad.MainActivity.Companion.SECONDS_PER_MINUTE
import me.akshitbansal.edgepad.MainActivity.Companion.laptopScreens
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import me.akshitbansal.edgepad.link.BluetoothTransport
import me.akshitbansal.edgepad.link.CaptureInbox
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.LaptopConnections
import me.akshitbansal.edgepad.link.LaptopFollowers
import me.akshitbansal.edgepad.link.LaptopLink
import me.akshitbansal.edgepad.link.LinkTransport
import me.akshitbansal.edgepad.link.OlderHalf
import me.akshitbansal.edgepad.link.Target
import me.akshitbansal.edgepad.link.TcpTransport
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.canSeek
import me.akshitbansal.edgepad.link.net.LinkKeys
import me.akshitbansal.edgepad.link.net.RelayDial
import me.akshitbansal.edgepad.link.net.RemoteDialer
import me.akshitbansal.edgepad.link.olderHalf
import me.akshitbansal.edgepad.link.promoted
import me.akshitbansal.edgepad.link.wake.Waker
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.ProtocolConstants
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.screens.DialPreview
import me.akshitbansal.edgepad.screens.PairedPill
import me.akshitbansal.edgepad.screens.SettingsScreen
import me.akshitbansal.edgepad.screens.pageIsBehind
import me.akshitbansal.edgepad.screens.reconnectState
import me.akshitbansal.edgepad.widget.OverlayWidgetHub

// What each link event does to the screens, as extensions on the activity; the overrides in MainActivity call these.

/**
 * Every attempt, the manager's retries too, starts here. A retry aims at the device it had, so this is where a
 * laptop no longer bonded stops it: retrying cannot help, and a bare "Stopped retrying" would not say why.
 */
internal fun MainActivity.linkConnecting(laptop: Laptop) {
    val target = laptop.target
    // Bluetooth off is not "not paired": that attempt fails as unreachable and retries.
    if (target is Target.Bluetooth && bluetoothReady() && bonded().none { it.address == target.key }) {
        val shown = laptop === selected
        manager.stopRetrying(laptop.id)
        if (shown && screen == Screen.RECONNECTING) goTo(Screen.PAIRING)
        if (shown) picker.setMessage(getString(R.string.not_paired))
        return
    }
    if (laptop === selected) {
        CaptureInbox.owner = laptop.link?.id
        watchingMacros = false
        watchingForeground = false
        dashMask = 0
        listingApps = false
        picker.setRtt(Double.NaN)
        picker.setMessage("")
        updateReconnecting()
    }
    refreshDevices()
}

internal fun MainActivity.linkConnected(laptop: Laptop) {
    LaptopFollowers.changed()
    val first = saved.none { it.id == laptop.target.key }
    remember(laptop)
    syncService()
    refreshAwayBanner()
    if (laptop !== selected) {
        refreshDevices()
        return
    }
    // The trust hint, if it was showing, has been answered.
    picker.setMessage("")
    if (first) {
        window.decorView.buzz(hapticConfirm)
        PairedPill.show(ui, root, getString(R.string.connected_to, laptop.name))
    }
    when (screen) {
        Screen.PAIRING, Screen.RECONNECTING, Screen.PIN, Screen.PAIR_CODE -> {
            // The first time, one short question comes before the controls; see [SharingScreen].
            val back = resumeScreen.takeIf { screen == Screen.RECONNECTING } ?: Screen.SURFACE
            resumeScreen = null
            goTo(if (settings.sharingAsked) back else Screen.SHARING)
        }

        // Opened from Devices, back now leads to the surface the connect would have gone to.
        Screen.SETTINGS -> {
            sharingDue = !settings.sharingAsked
            if (settingsReturn == Screen.PAIRING) settingsReturn = Screen.SURFACE
            refreshDevices()
        }

        // What is connected, and which rows are dimmed, changed under the page.
        Screen.SETTINGS_CONNECTION, Screen.SETTINGS_DIALS, Screen.SETTINGS_MACROS -> {
            sharingDue = !settings.sharingAsked
            goTo(screen)
        }

        else -> {}
    }
}

/** Whether what this link says of the wake address is kept: only Wi-Fi's, and not from a laptop reached from away. */
internal fun keepsWakeAddress(
    kind: Transport,
    relayed: Boolean,
): Boolean = kind == Transport.WIFI && !relayed

internal fun MainActivity.linkFrame(
    laptop: Laptop,
    frame: Frame,
) {
    // Said once a connection, for any laptop: the one that offers the clipboard may be the one selected.
    if (frame is Frame.Text && frame.kind == TextKind.FEATURES.id) {
        refreshBlobLinks()
        // The laptop forgets this at the end of a session, so each connection is told again.
        if (Feature.NOTIFY in laptop.state.features) {
            laptop.link?.send(ControlId.NOTIFY.set(if (settings.notifyForward) 1 else 0))
        }
        // The notification only mentions the clipboard once the laptop has said it offers one.
        syncService()
    }
    if (frame is Frame.Text && frame.kind == TextKind.TEXT_BOX.id && laptop === selected) textBoxFocused()
    // TEXT 18, input state: the banner lives on the Devices list, which is the connection status.
    if (frame is Frame.Text && frame.kind == TextKind.INPUT_STATE.id) refreshDevices()
    if (frame is Frame.Text && frame.kind == TextKind.DEVICE.id) {
        remember(laptop)
        refreshDevices()
    }
    // The address to wake a laptop by is kept only from one reached over Wi-Fi that names wake: over USB it is the
    // tether adapter's, which nothing wakes. A TEXT 9 without wake takes it away again.
    // Through the relay the laptop sends none, so what was saved at home stays.
    val wakeNews = frame is Frame.Text && (frame.kind == TextKind.MAC_ADDRESS.id || frame.kind == TextKind.FEATURES.id)
    if (wakeNews && keepsWakeAddress(laptop.kind, relayed = laptop.link?.relayDial != null)) {
        val mac = if (Feature.WAKE in laptop.state.features) laptop.state.mac.orEmpty() else ""
        saved = saved.map { if (it.id == laptop.target.key) it.copy(mac = mac) else it }
    }
    if (frame is Frame.Text &&
        (
            frame.kind == TextKind.BATTERIES.id ||
                frame.kind == TextKind.OUTPUT.id ||
                frame.kind == TextKind.DEVICE.id
        )
    ) {
        refreshBatteries()
    }
    if (laptop !== selected) return
    // The widget and the lock screen follow what plays; both skip a redraw that would show the same thing.
    val titled = frame is Frame.Text && (frame.kind == TextKind.NOW_PLAYING.id || frame.kind == TextKind.APP.id)
    if (titled || (frame is Frame.StateReport && frame.control == ControlId.MEDIA_POSITION.id)) nowPlayingChanged()
    // The notification's seek buttons come and go with the timeline; its position alone rewrites nothing.
    val timeline = frame is Frame.Text && frame.kind == TextKind.TIMELINE.id
    if (timeline && shownNotice?.let { (it.seekBack > 0) != canSeek(laptop.state) } == true) syncLinkService()
    // Admitted as player 2: straight to the gamepad, which goTo keeps it on.
    if (frame is Frame.Text && frame.kind == TextKind.ROLE.id) {
        if (state.guest) {
            laptop.padForRole = laptop.padForRole || screen != Screen.GAMEPAD
            goTo(Screen.GAMEPAD)
        } else if (laptop.padForRole) {
            // No longer player 2: a gamepad the person did not open gives way to the controls.
            laptop.padForRole = false
            goTo(Screen.SURFACE)
        }
    }
    if (frame is Frame.Text && frame.kind == TextKind.FEATURES.id) syncForegroundWatch()
    if (frame is Frame.Text && frame.kind == TextKind.FEATURES.id) developerReported()
    if (frame is Frame.Text && frame.kind == TextKind.FEATURES.id) syncDashWatch()
    refreshDashboard(frame)
    val frontId = TextKind.FOREGROUND_APP.id
    val kindId = TextKind.FOREGROUND_KIND.id
    if (frame is Frame.Text && (frame.kind == frontId || frame.kind == kindId)) followForeground()
    val openedId = TextKind.OPEN_APPS.id
    if (screen == Screen.PROFILES && frame is Frame.Text && frame.kind == openedId) goTo(Screen.PROFILES)
    // The Dial feel preview opens with the volume known then (50 if none yet); a later report updates it in place,
    // so the page is not rebuilt and a slider being dragged is not reset.
    if (screen == Screen.DIAL_FEEL && frame is Frame.StateReport && frame.control == ControlId.VOLUME.id) {
        val preview = window.decorView.findViewWithTag<DialPreview>(DialPreview.TAG)
        laptop.state.level(ControlId.VOLUME)?.let { preview?.level = it.toFloat() }
    }
    if (frame is Frame.Text && (frame.kind == TextKind.FEATURES.id || frame.kind == TextKind.UNAVAILABLE.id)) {
        LaptopFollowers.changed()
    }
    surface?.stateChanged()
    blockedCard?.refresh()
    floating?.takeIf { it.isShown }?.stateChanged()
    // The overlay widgets follow the same messages; the hub skips an unchanged picture and throttles the rest.
    OverlayWidgetHub.refresh(applicationContext)
    // Capture is drawn from the features the laptop named, which it sends once after the handshake: one that
    // lands while it is open rebuilds it rather than leaving it saying "none". The Controls popup is redrawn.
    val sized = frame is Frame.Text && (frame.kind == TextKind.FEATURES.id || frame.kind == TextKind.SCREEN_SIZE.id)
    if (screen == Screen.CAPTURE && sized) goTo(screen)
    // The same for Displays, which a reconnect builds before the laptop has named anything.
    val named = frame is Frame.Text && frame.kind == TextKind.FEATURES.id
    val page = displayPage.takeIf { screen == Screen.DISPLAY && named }
    val behind =
        page != null &&
            pageIsBehind(
                page.watches,
                page.shares,
                !displayAtCamera && Feature.SCREEN in state.features,
                !displayAtCamera && canShare(),
                page.films,
                displayAtCamera && Feature.LAPTOP_CAMERA in state.features,
            )
    if (named) displayPage?.cameraOffered(Feature.LAPTOP_CAMERA in state.features)
    // Act as display too: rebuilt once the laptop has named it.
    val secondBehind =
        screen == Screen.SECOND_SCREEN && named && displayPage?.watches == false && Feature.DISPLAY in state.features
    if (behind || secondBehind) {
        goTo(screen)
    }
    if (frame is Frame.Text && frame.kind == TextKind.UNAVAILABLE.id) displayPage?.reasonChanged()
    // The grid can be open before the laptop has named what it can do.
    if (screen == Screen.MACROS && frame is Frame.Text && frame.kind == TextKind.FEATURES.id) {
        watchMacros()
        // Built before the laptop said it lists apps, so the way into the list was left out.
        goTo(Screen.MACROS)
    }
    if (screen == Screen.APPS && frame is Frame.Text && frame.kind == TextKind.FEATURES.id) listApps()
    if (frame is Frame.Text && frame.kind == TextKind.APP_ADD_STATUS.id) added(state.apps.lastStatus)
    if (sized) controls?.refresh(controlsCapture(), controlsAnnotate())
    if (frame is Frame.Text &&
        (
            frame.kind == TextKind.POWER_STATE.id ||
                frame.kind == TextKind.UNAVAILABLE.id ||
                frame.kind == TextKind.FEATURES.id
        )
    ) {
        powerRedraw?.invoke()
        refreshPowerBanner()
    }
    if (frame is Frame.Text && frame.kind == TextKind.SCREEN_SIZE.id) {
        annotate?.refresh()
        presenter?.refresh()
    }
    if (frame is Frame.Text && frame.kind == TextKind.SIGN_STATUS.id) signed(state.signStatus)
    // The pad decides which of its two modes it is in from this answer, which usually lands a few
    // milliseconds after PAD_ATTACH went out — by then the screen is already up, so it is handed
    // over rather than rebuilt: rebuilding would drop whatever fingers are on the glass.
    if (frame is Frame.Text && frame.kind == TextKind.PAD_STATUS.id) {
        gamepad?.setStatus(state.padStatus)
        // A laptop with no controller driver gets the keyboard preset; the screen is rebuilt once, not each time.
        val wanted = GamepadLayout.forStatus(gamepads.current, state.padStatus, state.guest).name
        if (screen == Screen.GAMEPAD && wanted != playedLayout) goTo(Screen.GAMEPAD)
    }
    // The macro grid is handed what changed rather than built again, which would throw away where
    // TalkBack was and decode every picture over again for each one that arrived.
    val grid = macros
    // A new list clears the open states, and a laptop only reports on change, so a watch already running is
    // asked again: every laptop forgets its last report on a WATCH and says what is open afresh.
    if (watchingMacros && frame is Frame.Text && frame.kind == TextKind.MACROS.id) {
        manager.send(ActionId.MACROS_WATCH.frame())
    }
    if (grid != null && frame is Frame.Text) {
        when (frame.kind) {
            TextKind.MACROS.id -> {
                // The link has already asked for this list's pictures; they arrive as MACRO_ICON frames.
                grid.setMacros(state.macros, state.macrosHeard)
            }

            TextKind.MACRO_ICON.id -> {
                grid.iconArrived(state.lastIcon)
            }

            TextKind.MACRO_OPEN.id -> {
                grid.openChanged()
            }

            TextKind.MACRO_INFO.id, TextKind.MACRO_FOLDERS.id -> {
                grid.infoChanged()
            }
        }
    }
    // The paged list the same way: a page fills the tiles showing, a new list starts the pages over.
    val list = macroList
    if (list != null && frame is Frame.Text) {
        when (frame.kind) {
            TextKind.MACRO_PAGE.id -> list.pageArrived()
            TextKind.MACROS.id -> list.listChanged()
            TextKind.MACRO_ICON.id -> list.iconArrived(state.lastIcon)
            TextKind.MACRO_OPEN.id, TextKind.MACRO_OPEN_MORE.id -> list.openChanged()
            TextKind.MACRO_FOLDERS.id, TextKind.MACRO_PREVIEW.id -> list.foldersChanged()
        }
    }
}

/** The manager has already decided what comes next: [Laptop.reconnecting], or a quick retry on its timer. */
internal fun MainActivity.linkClosed(
    laptop: Laptop,
    closure: LaptopLink.Closure,
) {
    LaptopFollowers.changed()
    refreshBlobLinks()
    syncService()
    refreshAwayBanner()
    refreshBatteries()
    if (laptop === selected && closure.cause == LaptopLink.Cause.REFUSED) {
        window.decorView.buzz(hapticReject)
    }
    if (laptop !== selected) {
        refreshDevices()
        // Unreachable is a laptop that is off, which is nothing to report at every launch; its row says so.
        if (laptop.failed && laptop.idle && closure.cause != LaptopLink.Cause.UNREACHABLE) {
            picker.setMessage(getString(R.string.status_closed_named, laptop.name, describe(closure, laptop)))
        }
        return
    }
    watchingMacros = false
    watchingForeground = false
    dashMask = 0
    listingApps = false
    syncPerm()
    val answering = screen
    // Devices is where the reason is shown, so an attempt that ends at the PIN or a pairing code goes there first.
    if (screen == Screen.PIN || screen == Screen.PAIR_CODE) goTo(Screen.PAIRING)
    when {
        closure.cause == LaptopLink.Cause.ENDED -> {
            if (screen in laptopScreens || screen == Screen.RECONNECTING || screen == Screen.SHARING ||
                screen == Screen.APPS || annotateTrip()
            ) {
                goTo(Screen.PAIRING)
            }
            if (screen == Screen.SETTINGS) {
                if (settingsReturn in laptopScreens) {
                    settingsReturn = Screen.PAIRING
                }
                goTo(Screen.SETTINGS)
            }
            if (screen in LAPTOP_AWARE_PAGES) goTo(screen)
            refreshPicker()
            // Cancelled by the user; the row is the way back in, and the screen they left says so.
            when (answering) {
                Screen.PAIR_CODE -> {
                    picker.setMessage(getString(R.string.pair_cancelled))
                }

                Screen.PIN -> {
                    picker.setMessage(getString(R.string.pin_cancelled))
                }

                else -> {}
            }
        }

        // It was working and dropped on its own, or a retry just failed: say so while the manager tries.
        laptop.reconnecting -> {
            if (screen == Screen.RECONNECTING) {
                updateReconnecting()
            } else {
                // AND-A-2: remember where the user was, so coming back puts them there and not on the surface.
                resumeScreen = screen.takeIf { it in RESUMABLE }
                goTo(Screen.RECONNECTING)
            }
        }

        // The first connect of a tap never reached the laptop: once more before saying anything.
        laptop.retryTimer != null -> {
            refreshPicker()
        }

        else -> {
            // A retry that stopped for good leaves the Reconnecting screen instead of counting on.
            if (screen == Screen.RECONNECTING) goTo(Screen.PAIRING)
            refreshPicker()
            picker.setMessage(getString(R.string.status_closed, describe(closure, laptop)))
        }
    }
}

/**
 * The last moment frames reach [laptop], so everything held on it is let go here: fingers first, then the pad, the
 * overlay and the macro watch, then the screen itself, whose views release what they hold as they detach. A
 * capture still running is left alone: a recording cannot be stopped from here, because Stop is an action and this
 * laptop has stopped being the one actions go to. Its permit stays with its link, and [CaptureInbox.owner] is
 * cleared first so the capture screen closing does not throw away a file on its way in.
 */
internal fun MainActivity.linkDeselecting() {
    CaptureInbox.owner = null
    releaseHeldInput()
    // Controls, battery, clipboard and approvals described the laptop being left; syncPerm brings the new one's.
    sheets.dismissAll()
    sheets.add("permission") { permSheet.dismiss() }
    if (screen == Screen.GAMEPAD) manager.send(ActionId.PAD_DETACH.frame())
    endAnnotate()
    unwatchMacros()
    cancelApps()
    unwatchDash()
    if (screen in laptopScreens) findViewById<ViewGroup>(android.R.id.content).removeAllViews()
}

/** Every screen draws [selected], so the one showing is built again on the new laptop, or left if it cannot be. */
internal fun MainActivity.linkSelected(laptop: Laptop?) {
    // The watch belonged to the laptop before; the new one is asked afresh once it has named its features.
    watchingForeground = false
    dashMask = 0
    syncForegroundWatch()
    syncDashWatch()
    syncPerm()
    refreshBlobLinks()
    // The dials were built on the old laptop's state; dropped here, syncService builds them on the new one.
    floating?.hide()
    floating = null
    syncService()
    refreshAwayBanner()
    CaptureInbox.owner = laptop?.link?.id
    refreshBatteries()
    picker.setRtt(laptop?.rtt?.median() ?: Double.NaN)
    laptop?.let { saved = promoted(saved, setOf(it.id)) }
    val needsLink = screen in laptopScreens || screen == Screen.RECONNECTING
    when {
        screen == Screen.PIN || screen == Screen.PAIR_CODE || (needsLink && !connected) || annotateTrip() -> {
            goTo(Screen.PAIRING)
        }

        // The list belongs to the laptop it was asked of, so it closes rather than showing another laptop's apps.
        screen == Screen.APPS -> {
            goTo(if (connected) Screen.MACROS else Screen.PAIRING)
        }

        screen in laptopScreens -> {
            goTo(screen)
            if (screen == Screen.GAMEPAD) manager.send(ActionId.PAD_ATTACH.frame())
        }

        screen == Screen.RECONNECTING -> {
            goTo(Screen.SURFACE)
        }

        else -> {
            refreshDevices()
        }
    }
}

/** Why an attempt ended, in the user's language. The link names the cause; the words are the app's. */
private fun MainActivity.describe(
    closure: LaptopLink.Closure,
    laptop: Laptop,
): String =
    when (closure.cause) {
        LaptopLink.Cause.ENDED, LaptopLink.Cause.LOST -> getString(R.string.link_lost)
        LaptopLink.Cause.UNREACHABLE -> unreachable(laptop)
        LaptopLink.Cause.REFUSED -> getString(R.string.link_refused)
        LaptopLink.Cause.MISMATCH -> mismatch(closure.detail, laptop)
        LaptopLink.Cause.UNEXPECTED -> unexpected(closure.detail)
        LaptopLink.Cause.NO_PERMISSION -> getString(R.string.link_no_permission)
        LaptopLink.Cause.NO_ANSWER -> getString(R.string.link_no_answer)
        LaptopLink.Cause.PIN_LOCKED -> lockedFor(closure.detail.toIntOrNull() ?: 0)
        LaptopLink.Cause.NOT_PAIRED -> getString(R.string.link_not_paired)
        LaptopLink.Cause.NOT_THIS_LAPTOP -> getString(R.string.link_not_this_laptop)
        LaptopLink.Cause.PAIRING_FAILED -> getString(R.string.link_pairing_failed)
        LaptopLink.Cause.PAIRING_LOCKED -> getString(R.string.link_pairing_locked)
        LaptopLink.Cause.QR_GONE -> getString(R.string.link_qr_gone)
        LaptopLink.Cause.NO_DIRECT_PATH -> getString(R.string.remote_no_direct_path)
        LaptopLink.Cause.LAPTOP_OFFLINE -> getString(R.string.remote_laptop_offline)
    }

/** Bluetooth and the network fail for different reasons, and so ask for different things. */
private fun MainActivity.unreachable(laptop: Laptop): String =
    getString(
        if (laptop.target is Target.Bluetooth) {
            R.string.link_unreachable_bluetooth
        } else {
            R.string.link_unreachable_network
        },
    )

/** What came back is for the log; to the user it is only "not Edgepad". */
private fun MainActivity.unexpected(detail: String): String {
    Log.w("Edgepad", "Unexpected handshake reply: $detail")
    return getString(R.string.link_unexpected)
}

/**
 * A refusal for the version, for as long as it is why a laptop is not connected, or empty. It stays on Devices: the row
 * says only that it could not connect, and nothing but an update changes that.
 */
internal fun MainActivity.versionRefusal(): String {
    val laptop =
        (listOfNotNull(selected) + manager.laptops).firstOrNull { it.lastCause == LaptopLink.Cause.MISMATCH }
            ?: return ""
    val why = mismatch(laptop.lastDetail, laptop)
    return if (laptop === selected) {
        getString(R.string.status_closed, why)
    } else {
        getString(R.string.status_closed_named, laptop.name, why)
    }
}

/** Names the older half when the two protocol numbers say which it is: the higher number is the newer release. */
private fun MainActivity.mismatch(
    theirs: String,
    laptop: Laptop,
): String {
    val name = laptop.state.laptopName?.takeIf { it.isNotEmpty() } ?: laptop.name
    val text =
        when (olderHalf(theirs, ProtocolConstants.VERSION)) {
            OlderHalf.LAPTOP -> R.string.link_mismatch_laptop_older
            OlderHalf.PHONE -> R.string.link_mismatch_phone_older
            OlderHalf.UNKNOWN -> R.string.link_mismatch
        }
    return getString(text, name)
}

/** The lock-out wait as a person reads it: an hour is 60 minutes, not 3600 s. Minutes round up, never down. */
private fun MainActivity.lockedFor(seconds: Int): String {
    if (seconds < SECONDS_PER_MINUTE) {
        return resources.getQuantityString(R.plurals.link_pin_locked_seconds, seconds, seconds)
    }
    val minutes = (seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE
    return resources.getQuantityString(R.plurals.link_pin_locked_minutes, minutes, minutes)
}

internal fun MainActivity.retryNow() {
    selected?.let { manager.retryNow(it.id) }
    updateReconnecting()
}

/**
 * What the lost-link page's Wake button does, or null for no button: the selected laptop shared its hardware address
 * and the phone is on Wi-Fi. It sends the magic packet, then tries again at once; the retries carry on from there.
 */
internal fun MainActivity.wakeAction(): (() -> Unit)? {
    val key = selected?.target?.key ?: return null
    val laptop = saved.firstOrNull { it.id == key && it.mac.isNotEmpty() } ?: return null
    val waker = Waker(this)
    val wifi = waker.wifi() ?: return null
    return {
        waker.wake(wifi, laptop.mac, laptop.hosts)
        retryNow()
    }
}

internal fun MainActivity.stopRetrying() {
    selected?.let { manager.stopRetrying(it.id) }
}

internal fun MainActivity.updateReconnecting() {
    val lost = reconnecting ?: return
    val laptop = selected ?: return
    val most = LaptopConnections.MAX_ATTEMPTS
    val status = reconnectState(settings.reconnect, laptop.link != null, laptop.attempts, laptop.networkWait)
    val seconds = (SystemClock.elapsedRealtime() - laptop.lostAt) / MILLIS_PER_SECOND
    lost.update((laptop.attempts + 1).coerceAtMost(most), most, status, seconds)
}

/**
 * From any screen: the laptop waits for this answer and gives up on its own. While the PIN screen is up
 * the attempt's link is set, so no retry can start a second connect behind it. A laptop that is not [selected]
 * interrupts nothing: [Laptop.asking] shows on its row, and tapping that opens this. If it gives up first, that
 * is a failed connect for that laptop alone.
 */
internal fun MainActivity.linkPinRequest(laptop: Laptop) {
    if (laptop !== selected) {
        refreshDevices()
        return
    }
    // The trust hint, if it was showing, has been answered.
    picker.setMessage("")
    goTo(Screen.PIN)
}

/**
 * A network pairing waits on the laptop's owner typing the code there; the countdown matches the link's wait. A
 * laptop that is not [selected] waits on its row, as in [linkPinRequest].
 */
internal fun MainActivity.linkPairingCode(laptop: Laptop) {
    if (laptop !== selected) {
        refreshDevices()
        return
    }
    picker.setMessage("")
    goTo(Screen.PAIR_CODE)
}

/** The laptop answered the pairing; only the owner's Yes on this screen keeps it ([LaptopLink.answerPairing]). */
internal fun MainActivity.linkPairingConfirm(laptop: Laptop) {
    if (laptop === selected) goTo(Screen.PAIR_CODE) else refreshDevices()
}

internal fun MainActivity.linkRoundTrip(laptop: Laptop) {
    if (laptop === selected) picker.setRtt(laptop.rtt.median())
    settingsRtt[laptop.id]?.text = SettingsScreen.detail(ui, laptop.kind, laptop.rtt.median())
}

/**
 * Builds each connect's transport. The manager keeps this past a rebuild, so [app] is the application context
 * and nothing here may hold an activity. The link id and pairing keys open the first time a network laptop
 * is tried.
 */
internal fun transports(app: Context): (Target, Transport) -> LinkTransport {
    val keys by lazy { LinkKeys.open(app) }
    // Nothing of RemoteDialer or the native library is allocated while remote access is off.
    val away = app.resources.getBoolean(R.bool.remote_enabled)
    val dialer by lazy { RemoteDialer.create(keys) }
    val remote: (ByteArray) -> RelayDial? = { id -> if (away) dialer.dial(id) else null }
    return { target, kind ->
        when (target) {
            is Target.Bluetooth -> {
                BluetoothTransport(target.device) { keys.phoneId }
            }

            is Target.Network -> {
                // Both read on the link thread, not here on the main one: see TcpTransport.handshake.
                TcpTransport(
                    target.hosts,
                    target.port,
                    target.laptopId,
                    { keys },
                    { phoneName(app) },
                    target.pairAgain,
                    target.qrSecret,
                    prefer = kind.takeUnless { it == Transport.BLUETOOTH },
                    remote = remote,
                )
            }
        }
    }
}

/** What the laptop's pairing prompt calls this phone: the name set in the phone's settings, else its model. */
private fun phoneName(context: Context): String =
    Global.getString(context.contentResolver, Global.DEVICE_NAME) ?: Build.MODEL
