package me.akshitbansal.edgepad

import android.Manifest
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import me.akshitbansal.edgepad.MainActivity.Companion.BACK_AGAIN_MS
import me.akshitbansal.edgepad.MainActivity.Companion.DISCORD_URL
import me.akshitbansal.edgepad.MainActivity.Companion.GITHUB_URL
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_WEBCAM
import me.akshitbansal.edgepad.MainActivity.Companion.WHATS_NEW_DELAY_MS
import me.akshitbansal.edgepad.MainActivity.Companion.alwaysSideways
import me.akshitbansal.edgepad.MainActivity.Companion.followsPhone
import me.akshitbansal.edgepad.MainActivity.Companion.immersive
import me.akshitbansal.edgepad.MainActivity.Companion.laptopScreens
import me.akshitbansal.edgepad.MainActivity.Companion.secure
import me.akshitbansal.edgepad.MainActivity.Companion.settingsHub
import me.akshitbansal.edgepad.MainActivity.Companion.settingsOfControls
import me.akshitbansal.edgepad.MainActivity.Companion.settingsPages
import me.akshitbansal.edgepad.MainActivity.Companion.showsRtt
import me.akshitbansal.edgepad.MainActivity.Companion.tripStarts
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import me.akshitbansal.edgepad.hid.HidPairing
import me.akshitbansal.edgepad.link.CaptureInbox
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.Target
import me.akshitbansal.edgepad.link.TcpTransport
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.link.nameOf
import me.akshitbansal.edgepad.link.net.LinkKeys
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.CaptureTarget
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.screens.AccessibilityScreen
import me.akshitbansal.edgepad.screens.AnnotateScreen
import me.akshitbansal.edgepad.screens.AppListScreen
import me.akshitbansal.edgepad.screens.AppearanceScreen
import me.akshitbansal.edgepad.screens.CaptureScreen
import me.akshitbansal.edgepad.screens.CaptureSettingsScreen
import me.akshitbansal.edgepad.screens.Carry
import me.akshitbansal.edgepad.screens.ControlsSettingsScreen
import me.akshitbansal.edgepad.screens.CornersScreen
import me.akshitbansal.edgepad.screens.DataUsesScreen
import me.akshitbansal.edgepad.screens.DeveloperHub
import me.akshitbansal.edgepad.screens.DialFeelScreen
import me.akshitbansal.edgepad.screens.DisplayScreen
import me.akshitbansal.edgepad.screens.GamepadLayoutScreen
import me.akshitbansal.edgepad.screens.GamepadScreen
import me.akshitbansal.edgepad.screens.GamepadSettingsScreen
import me.akshitbansal.edgepad.screens.GestureScreen
import me.akshitbansal.edgepad.screens.GuideScreen
import me.akshitbansal.edgepad.screens.HidScreen
import me.akshitbansal.edgepad.screens.KeyboardScreen
import me.akshitbansal.edgepad.screens.KeyboardSettingsScreen
import me.akshitbansal.edgepad.screens.MacroSettingsScreen
import me.akshitbansal.edgepad.screens.OpeningScreen
import me.akshitbansal.edgepad.screens.OverlayLayoutScreen
import me.akshitbansal.edgepad.screens.OverlaysScreen
import me.akshitbansal.edgepad.screens.PairCodeScreen
import me.akshitbansal.edgepad.screens.PinScreen
import me.akshitbansal.edgepad.screens.PowerScreen
import me.akshitbansal.edgepad.screens.PresenterScreen
import me.akshitbansal.edgepad.screens.PresenterSettingsScreen
import me.akshitbansal.edgepad.screens.ProfilesScreen
import me.akshitbansal.edgepad.screens.ReconnectingScreen
import me.akshitbansal.edgepad.screens.SettingsPages
import me.akshitbansal.edgepad.screens.SettingsScreen
import me.akshitbansal.edgepad.screens.ShapeDrawScreen
import me.akshitbansal.edgepad.screens.ShapesScreen
import me.akshitbansal.edgepad.screens.SharingScreen
import me.akshitbansal.edgepad.screens.SurfaceSettingsScreen
import me.akshitbansal.edgepad.screens.SystemHub
import me.akshitbansal.edgepad.screens.TipCard
import me.akshitbansal.edgepad.screens.WebcamScreen
import me.akshitbansal.edgepad.screens.fillCutout
import me.akshitbansal.edgepad.screens.hideBars
import me.akshitbansal.edgepad.surface.ControlSurface
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.video.ShareService
import java.net.InetSocketAddress
import java.net.Socket

// Screen routing: building each screen, the way back, and the window it sits in.

/** MEDIA_HELLO's stream number for the laptop's screen. */
private const val SCREEN_STREAM = 1
private const val CAMERA_STREAM = 3

private const val MEDIA_CONNECT_MS = 10_000

/**
 * Makes the media socket of [kind] beside the selected laptop's link, or null when that link is not a connected
 * network one. The link's address is read when asked, and nothing is opened here.
 */
internal fun MainActivity.mediaSocket(kind: Int): () -> MediaSocket? = mediaSocket(applicationContext, selected, kind)

/** Opens nothing: the socket is made when asked for, on the link as it is then. */
internal fun mediaSocket(
    app: Context,
    laptop: Laptop?,
    kind: Int,
): () -> MediaSocket? =
    {
        val target = laptop?.target as? Target.Network
        val host = laptop?.link?.peer
        // Only a relayed link has a dial of its own; it has no address to connect to.
        val away = laptop?.link?.relayDial
        if (target == null || (host == null && away == null)) {
            null
        } else {
            MediaSocket(target.laptopId, { LinkKeys.open(app) }, kind, {
                away?.invoke("media") {} ?: Socket().apply {
                    connect(InetSocketAddress(checkNotNull(host), target.port), MEDIA_CONNECT_MS)
                    // As on the control link, so a laptop that sleeps fails a blocked write.
                    keepAlive = true
                    TcpTransport.shortenKeepAlive(this)
                }
            })
        }
    }

internal fun MainActivity.goTo(asked: Screen) {
    val wanted = if (asked == Screen.SURFACE && sharingDue && connected) Screen.SHARING else asked
    // Player 2 has the gamepad, its settings and its layout: every other screen that drives the laptop is the gamepad.
    val driving = wanted == Screen.SHARING || (wanted in laptopScreens && wanted != Screen.GAMEPAD)
    // The editor draws the saved layout, so one with keys is not opened for player 2.
    val barred = driving || (wanted == Screen.GAMEPAD_LAYOUT && gamepads.current.hasKeys)
    val next = if (barred && connected && state.guest) Screen.GAMEPAD else wanted
    // Once: leaving the question unanswered goes on to the controls.
    if (next == Screen.SHARING) sharingDue = false
    // The virtual controller is plugged in for exactly as long as the gamepad is on screen. Asked for
    // here rather than inside the screen because leaving it is also a way of arriving somewhere else,
    // and because a preset change rebuilds the same screen: that is not a trip out and back.
    if (screen == Screen.GAMEPAD && next != Screen.GAMEPAD) manager.send(ActionId.PAD_DETACH.frame())
    if (next == Screen.GAMEPAD && screen != Screen.GAMEPAD) manager.send(ActionId.PAD_ATTACH.frame())
    // Annotating is a session on the laptop: begun on the way in, ended on the way out by any route.
    // The gear's trip to the pen defaults and back keeps the session; leaving them for anything else ends it.
    if (screen == Screen.ANNOTATE && next != Screen.ANNOTATE && next != Screen.CAPTURE_SETTINGS) endAnnotate()
    if (screen == Screen.CAPTURE_SETTINGS && next != Screen.ANNOTATE) endAnnotate()
    // The Presenter's laser is the same session, begun by its switch and ended here by any route out.
    if (screen == Screen.PRESENTER && next != Screen.PRESENTER) endAnnotate()
    if (screen == Screen.MACROS && next != Screen.MACROS) unwatchMacros()
    if (next == Screen.MACROS) watchMacros()
    // The app list is a session on the laptop too: asked for on the way in, cancelled on the way out by any route.
    if (screen == Screen.APPS && next != Screen.APPS) cancelApps()
    if (next == Screen.APPS) listApps()
    if (next == Screen.ANNOTATE && !annotating && connected) {
        annotating = true
        manager.send(ActionId.ANNOTATE_BEGIN.frame())
    }
    // Onto a screen that shows the round trip, the pings speed up now rather than at the next slow tick.
    manager.fastPing = started && next in showsRtt
    if (screen == Screen.SETTINGS_ABOUT && next != Screen.SETTINGS_ABOUT && justUpdated()) {
        settings.seenVersion = getString(R.string.app_version)
    }
    // Settings writes the setting with nothing listening, and every way out of it comes through here. Only on a
    // change, because setting it starts a lost laptop's retry over.
    if (manager.reconnect != settings.reconnect) manager.reconnect = settings.reconnect
    val previous = screen
    // Any way onto a screen other than Devices, or onto Devices from somewhere that is not Settings' Laptops row, ends the trip.
    if (next != Screen.PAIRING) devicesFromSettings = false
    picker.showBack(devicesFromSettings)
    // A page opened from Settings goes back there; clearing it at the pages that start a trip of their own.
    if (next in tripStarts) childFrom = null
    screen = next
    // The laptop reports the app in front while the Profiles screen is open, even before there is a profile.
    if ((previous == Screen.PROFILES) != (next == Screen.PROFILES)) syncForegroundWatch()
    if (previous != Screen.PROFILES) pickingProfileApp = false
    // The bars on a page opened from a row of Settings say so; deeper pages keep their own labels.
    val fromHub = if (next in settingsPages) hubName(childFrom) else null
    val fromDevices = childFrom == Screen.PAIRING && next == Screen.GUIDE
    ui.backOverride =
        when {
            fromHub != null -> getString(fromHub)
            fromDevices -> getString(R.string.pairing_title)
            else -> null
        }
    // Each screen's list keeps its scroll position, so a trip into a sub-page and back lands where it left.
    // A page opened from the surface starts at the top; only a trip into a sub-page and back keeps its place.
    if (previous == Screen.SURFACE) ui.forgetScroll(next.name)
    ui.pageKey = next.name
    statsPhone = false
    syncDashWatch()
    // Only the surface follows the app in front: every settings page edits the defaults.
    settings.activeProfile = if (next == Screen.SURFACE) frontProfile() else null
    surface = null
    gamepad = null
    annotate = null
    presenter = null
    reconnecting = null
    // The phone stops being a keyboard and mouse the moment its page is left, by any route.
    hidPage?.stop()
    hidPage = null
    // The view of the laptop's screen lasts exactly as long as its page.
    displayPage?.stop()
    displayPage = null
    // And the camera: it runs only while its own page is open.
    webcamPage?.stop()
    webcamPage = null
    macros = null
    macroList?.stop()
    macroList = null
    appList = null
    // Nothing of the phone's own is read once the page is left.
    systemHub?.setActive(false)
    systemHub = null
    settingsRtt.clear()
    systemScreen = null
    aiScreen = null
    powerRedraw = null
    controls = null
    shapeBack = null
    handler.removeCallbacks(ticker)
    if (next == Screen.PAIRING) startScan() else stopScan()
    // Whether More ways offers the keyboard and mouse page; asked here, never at app start.
    if (next == Screen.PAIRING) HidPairing.probe(this)
    val send = boundSend()
    val sendKey = { code: Int, down: Boolean -> send(Frame.Key(code, down)) }
    val view: View =
        when (next) {
            Screen.OPENING -> {
                OpeningScreen.build(
                    ui,
                    getString(R.string.app_version),
                    onGithub = { open(GITHUB_URL) },
                    onDiscord = { open(DISCORD_URL) },
                    onContinue = { finishOpening() },
                )
            }

            Screen.ONBOARDING -> {
                GuideScreen.build(ui, settings, intro = true, onFinish = {
                    // Before `onboarded`, or the next launch takes this for an old install; see [SharingMigration].
                    settings.sharingAsked = settings.sharingAsked
                    settings.onboarded = true
                    goTo(Screen.PAIRING)
                    if (settings.reconnect) connectSaved()
                    // Both waited for the guide to end: run now, not at the next start.
                    syncService()
                    if (serviceUp) askNotifications()
                    checkForUpdateIfDue()
                }, onBack = { navigateBack() }, onUses = { goTo(Screen.USES) })
            }

            Screen.GUIDE -> {
                GuideScreen.build(ui, settings, intro = false, onFinish = {}) { navigateBack() }
            }

            Screen.USES -> {
                val from = if (settings.onboarded) R.string.settings_system else R.string.app_name
                DataUsesScreen.build(ui, getString(from)) { navigateBack() }
            }

            Screen.PAIRING -> {
                picker.view.also { refreshPicker() }
            }

            Screen.HID -> {
                val page =
                    HidScreen(
                        ui,
                        settings,
                        onAsk = this@goTo::askHid,
                        onDiscoverable = this@goTo::askDiscoverable,
                        onBluetoothSettings = this@goTo::openBluetoothSettings,
                    ) { navigateBack() }
                hidPage = page
                page.start()
                // Asked on the way in, and only here: never at app start. Once refused, only the page's Allow asks.
                if (!HidPairing.granted(this) && !hidRefused) askHid()
                page.view
            }

            Screen.SHARING -> {
                SharingScreen.build(
                    ui,
                    settings,
                    onChanged = {
                        shareClipboard()
                        syncService()
                    },
                    onContinue = {
                        // Written even if untouched, and first: see [SharingMigration].
                        settings.stayConnected = settings.stayConnected
                        settings.sharingAsked = true
                        goTo(if (connected) Screen.SURFACE else Screen.PAIRING)
                        // Held back until the question was answered; see askNotifications.
                        if (serviceUp) askNotifications()
                    },
                )
            }

            Screen.SETTINGS -> {
                val backLabel =
                    when (settingsBack()) {
                        Screen.SURFACE -> R.string.settings_surface
                        Screen.SURFACE_SETTINGS -> R.string.gestures_title
                        Screen.KEYBOARD_SETTINGS -> R.string.keyboard_title
                        Screen.GAMEPAD_SETTINGS -> R.string.controls_gamepad
                        Screen.MACRO_SETTINGS -> R.string.macros_title
                        Screen.CONTROLS_SETTINGS -> R.string.controls_title
                        else -> R.string.pairing_title
                    }
                settingsDrawn = settingsKey()
                val linked =
                    manager.laptops.filter { it.connected }.map {
                        SettingsScreen.Linked(it.id, it.name, it.kind, it.rtt.median())
                    }
                SettingsScreen.build(
                    ui,
                    getString(backLabel),
                    linked,
                    manager.laptops.size,
                    settingsRtt,
                    SettingsScreen.Routes(
                        devices = {
                            devicesFromSettings = true
                            goTo(Screen.PAIRING)
                        },
                        connection = { goTo(Screen.SETTINGS_CONNECTION) },
                        screens = { goTo(Screen.SETTINGS_SCREENS) },
                        appearance = { goTo(Screen.SETTINGS_APPEARANCE) },
                        accessibility = { openFrom(Screen.SETTINGS, Screen.ACCESSIBILITY) },
                        guide = { goTo(Screen.SETTINGS_HELP) },
                        advanced = { goTo(Screen.SETTINGS_ADVANCED) },
                        about = { goTo(Screen.SETTINGS_ABOUT) },
                        back = { navigateBack() },
                    ),
                )
            }

            Screen.SETTINGS_CONNECTION -> {
                SettingsPages.connection(
                    ui,
                    settings,
                    onClipboard = {
                        shareClipboard()
                        syncService()
                    },
                    onStayConnected = this@goTo::syncService,
                    onNotify = this@goTo::notifyChanged,
                    phoneNotifyAccess = this@goTo::phoneNotifyAccess,
                    onPhoneNotify = this@goTo::phoneNotifyChanged,
                    notificationsBlocked = this@goTo::notificationsBlocked,
                    onNotificationSettings = this@goTo::openNotificationSettings,
                    onListenerSettings = this@goTo::openListenerSettings,
                    autoLockAvailable = manager.laptops.any { it.connected && Feature.AUTO_LOCK in it.state.features },
                    onAutoLock = { manager.autoLock = it },
                ) { navigateBack() }
            }

            Screen.SETTINGS_SCREENS -> {
                SettingsPages.screens(ui, settingsScreens(), connected) { navigateBack() }
            }

            Screen.SETTINGS_APPEARANCE -> {
                SettingsPages.appearance(
                    ui,
                    settings,
                    onSideways = { on ->
                        settings.landscape = on
                        applyOrientation()
                    },
                ) { navigateBack() }
            }

            Screen.SETTINGS_HELP -> {
                SettingsPages.guide(
                    ui,
                    onGuide = { openFrom(Screen.SETTINGS_HELP, Screen.GUIDE) },
                    onDocumentation = { open(getString(R.string.documentation_url)) },
                    onDiscord = { open(DISCORD_URL) },
                    onSupport = { open("mailto:" + getString(R.string.support_email)) },
                ) { navigateBack() }
            }

            Screen.SETTINGS_ADVANCED -> {
                SettingsPages.advanced(
                    ui,
                    developer = developerOn(),
                    editable = connected,
                    onDeveloper = this@goTo::developerChanged,
                ) { navigateBack() }
            }

            Screen.SETTINGS_ABOUT -> {
                SettingsPages.about(
                    ui,
                    settings,
                    versionLine(),
                    SettingsPages.Update(updateSummary()) { view ->
                        // The summary changes with nobody touching it, so a screen reader is told when it does.
                        view.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                        updateSummaryView = view
                    },
                    SettingsPages.AboutRoutes(
                        update = this@goTo::openUpdate,
                        whatsNew = this@goTo::showWhatsNewFrom,
                        uses = { openFrom(Screen.SETTINGS_ABOUT, Screen.USES) },
                        licences = this@goTo::showLicences,
                        source = { open(GITHUB_URL) },
                        crashTime = CrashLog.time(this),
                        copyCrash = this@goTo::copyCrashLog,
                    ),
                ) { navigateBack() }
            }

            Screen.SURFACE_SETTINGS -> {
                SurfaceSettingsScreen.build(ui, settings, getString(R.string.settings_surface), surfaceRoutes())
            }

            Screen.SURFACE_DIALS -> {
                SurfaceSettingsScreen.dials(ui, settings, surfaceRoutes())
            }

            Screen.SURFACE_DISPLAY -> {
                SurfaceSettingsScreen.display(ui, settings, surfaceRoutes())
            }

            Screen.OVERLAYS -> {
                OverlaysScreen.build(
                    ui,
                    settings,
                    developerOn(),
                    OverlaysScreen.Routes(layout = { goTo(Screen.OVERLAY_LAYOUT) }, back = { navigateBack() }),
                )
            }

            Screen.OVERLAY_LAYOUT -> {
                OverlayLayoutScreen.build(ui, settings, developerOn(), seek = Feature.SEEK in state.features) {
                    navigateBack()
                }
            }

            Screen.PROFILES -> {
                profilesBuiltFor = state.foreground?.token
                ProfilesScreen.build(
                    ui,
                    on = settings.profilesOn,
                    setOn = { on ->
                        settings.profilesOn = on
                        syncForegroundWatch()
                        followForeground()
                    },
                    raw = settings.profiles,
                    setRaw = { text ->
                        settings.profiles = text
                        syncForegroundWatch()
                    },
                    current = state.foreground,
                    offered = Feature.OPEN_APPS in state.features,
                    openApps = state.openApps,
                    picking = pickingProfileApp,
                    setPicking = this@goTo::pickProfileApp,
                    supported = Feature.FOREGROUND in state.features,
                    split = settings.splitCorners,
                    autoOn = settings.autoProfiles,
                    setAutoOn = { auto ->
                        settings.autoProfiles = auto
                        syncForegroundWatch()
                        followForeground()
                    },
                    autoRaw = settings.autoProfilesRaw,
                    setAutoRaw = { text ->
                        settings.autoProfilesRaw = text
                        followForeground()
                    },
                    autoSupported = Feature.APP_KIND in state.features,
                    defaults = (0 until Perimeter.CORNERS).map { settings.corner(it) },
                    onBack = { navigateBack() },
                )
            }

            Screen.CORNERS -> {
                CornersScreen.build(
                    ui,
                    settings,
                    {
                        goTo(Screen.CORNERS)
                        syncForegroundWatch()
                        if (settings.splitCorners && settings.profilesOn) {
                            TipCard.notice(
                                stage,
                                null,
                                R.string.profiles_split_off,
                                gravity = Gravity.BOTTOM or Gravity.END,
                            )
                        }
                    },
                ) { navigateBack() }
            }

            Screen.GESTURES -> {
                GestureScreen.build(ui, settings, Feature.NAV_KEYS in state.features) { navigateBack() }
            }

            Screen.SHAPES -> {
                // Rebuilt rather than re-filled after a deletion: the list and the empty state are two
                // different pages, and the last shape going takes the screen from one to the other.
                ShapesScreen.build(
                    ui,
                    settings,
                    state.macros,
                    onDraw = { goTo(Screen.SHAPE_DRAW) },
                    onChanged = { goTo(Screen.SHAPES) },
                    onBack = { navigateBack() },
                )
            }

            Screen.SHAPE_DRAW -> {
                ShapeDrawScreen.build(
                    ui,
                    settings,
                    state.macros,
                    onSaved = { goTo(Screen.SHAPES) },
                    navKeys = Feature.NAV_KEYS in state.features,
                    onBack = { navigateBack() },
                    stepBack = { shapeBack = it },
                )
            }

            Screen.DIAL_FEEL -> {
                DialFeelScreen.build(ui, settings, state.level(ControlId.VOLUME)) { navigateBack() }
            }

            Screen.APPEARANCE -> {
                AppearanceScreen.build(ui, settings, this@goTo::pickImage) { navigateBack() }
            }

            Screen.GAMEPAD_LAYOUT -> {
                GamepadLayoutScreen.build(ui, gamepads, state.guest) { navigateBack() }
            }

            Screen.CAPTURE -> {
                CaptureScreen(
                    ui,
                    settings,
                    state,
                    send,
                    onSettings = { openFrom(Screen.CAPTURE, Screen.CAPTURE_SETTINGS) },
                ) { navigateBack() }.view
            }

            Screen.ANNOTATE -> {
                AnnotateScreen(
                    ui,
                    settings,
                    state,
                    send,
                    strokes =
                        (annotateStrokes ?: padStrokes().also { annotateStrokes = it }).also { pen ->
                            // The gear edits the stored pen while the session is kept; the stored values win.
                            pen.selectRgb(settings.penRgb)
                            pen.selectWidth(settings.penWidth)
                            pen.selectOpacity(settings.penOpacity)
                        },
                    onSettings = { openFrom(Screen.ANNOTATE, Screen.CAPTURE_SETTINGS) },
                ) { navigateBack() }
                    .also { annotate = it }
                    .view
            }

            Screen.DISPLAY -> {
                val watch = if (Feature.SCREEN in state.features) mediaSocket(SCREEN_STREAM) else null
                val share: (() -> Unit)? = if (canShare() || ShareService.running) ({ toggleShare() }) else null
                val laptopState = state
                val why = { laptopState.unavailable[Feature.SCREEN.token] }
                val held = laptopState::viewStopped
                val page = DisplayScreen(ui, watch, share, why, held, send) { navigateBack() }
                displayPage = page
                // Not while out of sight: onStart opens it then.
                if (started) page.start()
                page.view
            }

            Screen.WEBCAM -> {
                val laptop = selected
                val link = laptop?.link
                val page =
                    WebcamScreen(
                        ui,
                        mediaSocket(CAMERA_STREAM),
                        { laptop?.link === link && link?.connected == true },
                        { requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_WEBCAM) },
                        ::openAppSettings,
                    ) { navigateBack() }
                webcamPage = page
                page.view
            }

            Screen.PRESENTER -> {
                PresenterScreen(
                    ui,
                    settings,
                    sendKey,
                    send,
                    onLaser = this@goTo::presenterLaser,
                    screenSize = { state.screenSize },
                    onSettings = { goTo(Screen.PRESENTER_SETTINGS) },
                ) { navigateBack() }
                    .also { presenter = it }
                    .view
            }

            Screen.KEYBOARD -> {
                KeyboardScreen.build(
                    ui,
                    settings.keyTextScale,
                    settings.keyboardSize,
                    settings.functionKeys,
                    state.os,
                    onKey = sendKey,
                    onAction = { send(it.frame()) },
                    onSettings = { goTo(Screen.KEYBOARD_SETTINGS) },
                    send = send,
                ) { navigateBack() }
            }

            Screen.KEYBOARD_SETTINGS -> {
                KeyboardSettingsScreen.build(ui, settings, settingsRoute()) { navigateBack() }
            }

            Screen.GAMEPAD -> {
                val played = GamepadLayout.forStatus(gamepads.current, state.padStatus, state.guest)
                playedLayout = played.name
                GamepadScreen(
                    ui,
                    played,
                    state.padStatus,
                    state.os,
                    GamepadLayout.offered(gamepads.all, state.guest),
                    onPick = { name ->
                        gamepads.choose(name)
                        goTo(Screen.GAMEPAD)
                    },
                    onEdit = { goTo(Screen.GAMEPAD_LAYOUT) },
                    onKey = sendKey,
                    onPad = send,
                    onBack = { navigateBack() },
                    onSettings = { goTo(Screen.GAMEPAD_SETTINGS) },
                    guest = state.guest,
                ).also { gamepad = it }.view
            }

            Screen.GAMEPAD_SETTINGS -> {
                GamepadSettingsScreen.build(
                    ui,
                    GamepadLayout.forStatus(gamepads.current, null, state.guest).name,
                    onEdit = { goTo(Screen.GAMEPAD_LAYOUT) },
                    system = settingsRoute(),
                ) { navigateBack() }
            }

            Screen.MACROS -> {
                if (macroListOn()) macroListScreen() else macroScreen()
            }

            Screen.CONTROLS_SETTINGS -> {
                ControlsSettingsScreen.build(ui, settings, settingsRoute()) { navigateBack() }
            }

            Screen.ACCESSIBILITY -> {
                AccessibilityScreen.build(
                    ui,
                    settings,
                ) { navigateBack() }
            }

            Screen.CAPTURE_SETTINGS -> {
                CaptureSettingsScreen.build(
                    ui,
                    settings,
                    onToPhone = { toPhone ->
                        val target = if (toPhone) CaptureTarget.PHONE else CaptureTarget.LAPTOP
                        CaptureInbox.install(applicationContext, target)
                        if (connected) manager.send(target.frame())
                    },
                    backLabel =
                        if (childFrom == Screen.ANNOTATE) R.string.controls_annotate else R.string.controls_capture,
                    system = settingsRoute(),
                ) { navigateBack() }
            }

            Screen.PRESENTER_SETTINGS -> {
                PresenterSettingsScreen.build(ui, settings, settingsRoute()) { navigateBack() }
            }

            Screen.MACRO_SETTINGS -> {
                MacroSettingsScreen.build(ui, settings, addFromLaptop(), settingsRoute()) { navigateBack() }
            }

            Screen.APPS -> {
                AppListScreen(
                    ui,
                    selected?.name.orEmpty(),
                    state.apps,
                    macroNames = { state.macros },
                    macroCap = { state.macroCap },
                    // Only the token goes: the laptop looks up what it stands for in the list it made.
                    onAdd = { app -> send(TextKind.APP_ADD.frame(app.token)) },
                    onRefresh = this@goTo::refreshApps,
                ) { navigateBack() }.also { appList = it }.view
            }

            Screen.POWER -> {
                PowerScreen.build(
                    ui,
                    features = { state.features },
                    power = { state.power },
                    laptopName = this@goTo::hubLaptopName,
                    send = { action -> manager.send(action.frame()) },
                    onBack = { navigateBack() },
                    onRedraw = { redraw -> powerRedraw = redraw },
                )
            }

            Screen.SYSTEM -> {
                val hub =
                    SystemHub(
                        ui,
                        { state },
                        laptopName = this@goTo::hubLaptopName,
                        devices = hubDevices,
                        onDevice = this@goTo::hubDevice,
                        onSpeed = { on -> manager.send(ControlId.SPEED_TEST.set(if (on) 1 else 0)) },
                    ) { navigateBack() }
                systemHub = hub
                systemScreen = hub.laptop
                hub.view
            }

            Screen.DEVELOPER -> {
                val hub =
                    DeveloperHub(
                        ui,
                        { state },
                        laptopName = this@goTo::hubLaptopName,
                        devices = hubDevices,
                    ) { navigateBack() }
                aiScreen = hub.ai
                hub.view
            }

            Screen.RECONNECTING -> {
                val lost =
                    ReconnectingScreen(
                        ui,
                        selected?.let(::nameOf).orEmpty(),
                        onWake = wakeAction(),
                        onRetry = this@goTo::retryNow,
                    ) {
                        stopRetrying()
                        goTo(Screen.PAIRING)
                    }
                reconnecting = lost
                if (started) handler.post(ticker)
                lost.view
            }

            Screen.PIN -> {
                val attemptsLeft = selected?.pinAttemptsLeft ?: 0
                PinScreen(
                    ui,
                    attemptsLeft,
                    PinScreen.showsWrong(attemptsLeft, selected?.pinSentOnLink == true),
                    selected?.pinAnswered == true,
                    onAnswer = { pin ->
                        selected?.let {
                            it.pinAnswered = true
                            it.pinSentOnLink = true
                            it.link?.answerPin(pin)
                        }
                    },
                    onCancel = { navigateBack() },
                ).view
            }

            Screen.PAIR_CODE -> {
                PairCodeScreen(
                    ui,
                    selected?.pairCode?.display().orEmpty(),
                    selected?.name.orEmpty(),
                    selected?.pairDeadline ?: 0L,
                    selected?.pairAsking == true,
                    onYes = { selected?.link?.answerPairing(true) },
                    onCancel = { navigateBack() },
                    onNewCode = {
                        selected?.let { laptop ->
                            // A new code pairs again over the same transport: never a resume with the old key.
                            val target = (laptop.target as? Target.Network)?.again() ?: laptop.target
                            navigateBack()
                            connect(target, laptop.kind, tapped = true)
                        }
                    },
                ).view
            }

            Screen.SURFACE -> {
                ControlSurface(
                    this,
                    settings,
                    state,
                    send,
                    {
                        childFrom = null
                        goTo(Screen.SURFACE_SETTINGS)
                    },
                    onOpenControls = this@goTo::openControls,
                    devices = deviceSwitch,
                    batteries = liveBatteries,
                    onOpenBatteries = this@goTo::openBatteries,
                ).also {
                    surface = it
                    handler.postDelayed({ showWhatsNew() }, WHATS_NEW_DELAY_MS)
                    if (dialsHidden) it.setDialsHidden(true)
                    if (mediaHidden) it.setMediaHidden(true)
                    // After setMediaHidden, which takes the pill as hidden by its own switch.
                    it.mediaFromFocus = mediaFromFocus
                    it.onHiddenChanged = {
                        dialsHidden = it.userHidden
                        mediaHidden = it.mediaHidden
                        mediaFromFocus = it.mediaFromFocus
                    }
                }
            }
        }
    // No screenshot, screen recording or recents thumbnail of the PIN or pairing code, and only of those screens.
    // Leaving one of them is an instant swap (showScreen), so the secret is off the stage before the flag clears.
    if (next in secure) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    // These are physical: edge rulers, trackpad, swipes, key rows and layout editors say left and right of the
    // phone, so Arabic mirrors the settings pages around them but never them.
    if (next in immersive) view.layoutDirection = View.LAYOUT_DIRECTION_LTR
    showScreen(view, previous, next)
    applyOrientation()
    syncPerm()
    // The bars are see-through over the page, whose own background is the ground, so they take its colour.
    // Left to the default, three-button navigation would lay a translucent scrim over the ground instead.
    window.isNavigationBarContrastEnforced = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        window.insetsController?.let { bars ->
            val light =
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            bars.setSystemBarsAppearance(if (ui.palette.dark) 0 else light, light)
        }
    } else {
        // Android 10: the same two light-bar flags, set on the decor's own visibility without losing
        // the layout flags fillCutout and hideBars add.
        window.setLegacyBarAppearance(ui.palette.dark)
    }
    // Every screen hides the bars; an edge swipe shows them for a moment (see hideBars).
    window.fillCutout()
    window.hideBars()
    updateBack()
}

/**
 * Puts [view] on the stage. A rebuild of the same screen is instant. A control screen on either side of the change
 * only cross-fades, so its touch grid is exact from the first frame (UX-28). Any other change slides in from the
 * end edge, and Back slides it away again.
 */
internal fun MainActivity.showScreen(
    view: View,
    previous: Screen,
    next: Screen,
) {
    Carry.cancel()
    if (root.parent == null) setContentView(root)
    refreshPowerBanner()
    // A secret screen never animates in or out: a carry would keep the PIN or code drawn while FLAG_SECURE flips.
    if (next == previous || previous in secure || next in secure) {
        stage.removeAllViews()
        stage.addView(view)
        return
    }
    Carry.swap(
        stage,
        view,
        stage.getChildAt(stage.childCount - 1),
        forward = !backing,
        crossFadeOnly = next in immersive || previous in immersive,
    )
}

/**
 * Two answers, not three. The keyboard, the gamepad and its layout editor are drawn sideways and only
 * sideways. Every other screen is held the way the Orientation setting says, so a phone turned mid-edit
 * cannot quietly change a media layout that is stored per orientation since 2.3.0, and a shape is never
 * drawn at a different pad proportion from the one it is saved for. A change rebuilds the activity; the
 * link survives it.
 */
internal fun MainActivity.applyOrientation() {
    val sideways = screen in alwaysSideways || (screen in settingsHub && settingsReturn in alwaysSideways)
    requestedOrientation =
        when {
            sideways || (settings.landscape && screen !in followsPhone) -> {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }

            screen in followsPhone -> {
                ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            }

            else -> {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
}

/**
 * From Android 16 back arrives only through a callback; it is registered while there is a screen to go
 * back from.
 */
internal fun MainActivity.updateBack() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return
    val callback =
        backCallback as? OnBackInvokedCallback
            ?: OnBackInvokedCallback { systemBack() }.also { backCallback = it }
    onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
    if ((screen != Screen.PAIRING || devicesFromSettings) && screen != Screen.ONBOARDING) {
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
    }
}

/** The system's Back, not a bar's: an open macro search closes first. */
internal fun MainActivity.systemBack(): Boolean = macroList?.closeSearch() == true || navigateBack()

/** One step back through the app. False at the first screen, where back leaves the app as usual. */
internal fun MainActivity.navigateBack(): Boolean {
    backing = true
    try {
        return stepBack()
    } finally {
        backing = false
    }
}

internal fun MainActivity.stepBack(): Boolean {
    when (screen) {
        // AND-A-18: a stray edge swipe while sliding a dial must not drop the user on Devices;
        // the second back does.
        Screen.SURFACE -> {
            val now = SystemClock.uptimeMillis()
            if (now - lastSurfaceBack <= BACK_AGAIN_MS) {
                lastSurfaceBack = 0L
                goTo(Screen.PAIRING)
            } else {
                lastSurfaceBack = now
                Toast.makeText(this, R.string.surface_back_again, Toast.LENGTH_SHORT).show()
            }
        }

        Screen.OPENING -> {
            finishOpening()
        }

        // Opened from Settings' Laptops row: back goes there. Anywhere else Devices is the home screen and back leaves.
        Screen.PAIRING -> {
            if (!devicesFromSettings) return false
            goTo(Screen.SETTINGS)
        }

        Screen.SETTINGS -> {
            goTo(settingsBack())
        }

        // The pages under Settings go back to it.
        Screen.SETTINGS_CONNECTION, Screen.SETTINGS_SCREENS, Screen.SETTINGS_APPEARANCE, Screen.SETTINGS_HELP,
        Screen.SETTINGS_ADVANCED, Screen.SETTINGS_ABOUT,
        -> {
            goTo(Screen.SETTINGS)
        }

        Screen.RECONNECTING -> {
            stopRetrying()
            goTo(Screen.PAIRING)
        }

        // The surface's own pages go back to the surface's settings, which they are reached from.
        Screen.GESTURES, Screen.SHAPES, Screen.SURFACE_DIALS, Screen.SURFACE_DISPLAY -> {
            goTo(Screen.SURFACE_SETTINGS)
        }

        Screen.CORNERS, Screen.DIAL_FEEL, Screen.PROFILES -> {
            goTo(Screen.SURFACE_DIALS)
        }

        Screen.APPEARANCE, Screen.OVERLAYS -> {
            goTo(Screen.SURFACE_DISPLAY)
        }

        Screen.OVERLAY_LAYOUT -> {
            goTo(Screen.OVERLAYS)
        }

        Screen.GUIDE -> {
            goTo(childFrom ?: Screen.SETTINGS)
        }

        // Opened from the Devices list's More ways.
        Screen.HID -> {
            goTo(Screen.PAIRING)
        }

        // Reached from the first run's guide, or from Settings once that is over.
        Screen.USES -> {
            goTo(if (settings.onboarded) childFrom ?: Screen.SETTINGS else Screen.ONBOARDING)
        }

        // The picker's steps first, as its on-screen back takes them: a system back went straight to Shapes and
        // threw the drawn stroke away (5.4.3, Galaxy M42).
        Screen.SHAPE_DRAW -> {
            if (shapeBack?.invoke() != true) goTo(Screen.SHAPES)
        }

        Screen.GAMEPAD_LAYOUT -> {
            goTo(Screen.GAMEPAD_SETTINGS)
        }

        Screen.KEYBOARD_SETTINGS -> {
            goTo(childFrom ?: Screen.KEYBOARD)
        }

        Screen.GAMEPAD_SETTINGS -> {
            goTo(childFrom ?: Screen.GAMEPAD)
        }

        Screen.MACRO_SETTINGS -> {
            goTo(childFrom ?: Screen.MACROS)
        }

        Screen.PRESENTER_SETTINGS -> {
            goTo(childFrom ?: Screen.PRESENTER)
        }

        // Accessibility opens from Settings, Capture's settings from the Capture screen's gear.
        Screen.ACCESSIBILITY, Screen.CAPTURE_SETTINGS -> {
            goTo(childFrom ?: Screen.SETTINGS)
        }

        // From the Controls popup's gear it returns there; from Settings, to Settings.
        Screen.CONTROLS_SETTINGS -> {
            val from = childFrom
            if (from != null) {
                goTo(from)
            } else {
                goTo(if (connected) Screen.SURFACE else Screen.PAIRING)
                // AND-A-32: back lands where the user came from, so the popup opens again over the surface.
                if (connected) surface?.post { openControls() }
            }
        }

        // Opened from the macros, which are only there while the link holds.
        Screen.APPS -> {
            goTo(if (connected) Screen.MACROS else Screen.PAIRING)
        }

        // Back is Cancel: the attempt ends, and onClosed takes the screen to Devices.
        Screen.PIN, Screen.PAIR_CODE -> {
            val laptop = selected
            if (laptop?.link != null) {
                manager.disconnect(laptop.id)
            } else {
                goTo(Screen.PAIRING)
            }
        }

        // These are opened from the Controls popup over the surface, so back returns to it.
        Screen.KEYBOARD, Screen.GAMEPAD, Screen.MACROS, Screen.CAPTURE, Screen.ANNOTATE, Screen.DISPLAY,
        Screen.WEBCAM, Screen.PRESENTER,
        Screen.SYSTEM, Screen.DEVELOPER, Screen.POWER,
        -> {
            // Player 2 has no surface behind the gamepad: back leaves the laptop.
            if (screen == Screen.GAMEPAD && state.guest) {
                selected?.let { manager.disconnect(it.id) }
                goTo(Screen.PAIRING)
                return true
            }
            goTo(if (connected) Screen.SURFACE else Screen.PAIRING)
            // AND-A-32: back lands where the user came from, so the popup opens again over the surface.
            if (connected) surface?.post { openControls() }
        }

        // From the Settings page's Surface row it goes back there; from the surface's gear, to the surface, which
        // is only there while the link holds.
        Screen.SURFACE_SETTINGS -> {
            goTo(childFrom ?: if (connected) Screen.SURFACE else Screen.PAIRING)
        }

        // Left unanswered, so the question comes again at the next connection.
        Screen.SHARING -> {
            goTo(if (connected) Screen.SURFACE else Screen.PAIRING)
        }

        else -> {
            return false
        }
    }
    return true
}

/**
 * Where back from Settings leads, which its back link is also named for: the surface's settings or the
 * Devices list it was opened from, or the surface once a link made from there holds, and the Devices
 * list once it no longer does.
 */
internal fun MainActivity.settingsBack(): Screen =
    if ((settingsReturn == Screen.SURFACE || settingsReturn in settingsOfControls) && !connected) {
        Screen.PAIRING
    } else {
        settingsReturn
    }
