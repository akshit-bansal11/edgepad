package me.akshitbansal.edgepad

import android.Manifest
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import me.akshitbansal.edgepad.MainActivity.Companion.BACK_AGAIN_MS
import me.akshitbansal.edgepad.MainActivity.Companion.DISCORD_URL
import me.akshitbansal.edgepad.MainActivity.Companion.GITHUB_URL
import me.akshitbansal.edgepad.MainActivity.Companion.WHATS_NEW_DELAY_MS
import me.akshitbansal.edgepad.MainActivity.Companion.alwaysSideways
import me.akshitbansal.edgepad.MainActivity.Companion.followsPhone
import me.akshitbansal.edgepad.MainActivity.Companion.immersive
import me.akshitbansal.edgepad.MainActivity.Companion.laptopScreens
import me.akshitbansal.edgepad.MainActivity.Companion.secure
import me.akshitbansal.edgepad.MainActivity.Companion.settingsHub
import me.akshitbansal.edgepad.MainActivity.Companion.showsRtt
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import me.akshitbansal.edgepad.hid.HidPairing
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.Target
import me.akshitbansal.edgepad.link.TcpTransport
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.link.nameOf
import me.akshitbansal.edgepad.link.net.LinkKeys
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.protocol.UnavailableReason
import me.akshitbansal.edgepad.screens.AnnotateScreen
import me.akshitbansal.edgepad.screens.AppListScreen
import me.akshitbansal.edgepad.screens.BlockedCard
import me.akshitbansal.edgepad.screens.CaptureScreen
import me.akshitbansal.edgepad.screens.Carry
import me.akshitbansal.edgepad.screens.CarryMath
import me.akshitbansal.edgepad.screens.ControlsPopup
import me.akshitbansal.edgepad.screens.CornersScreen
import me.akshitbansal.edgepad.screens.DataUsesScreen
import me.akshitbansal.edgepad.screens.DeveloperHub
import me.akshitbansal.edgepad.screens.DialFeelScreen
import me.akshitbansal.edgepad.screens.DisplayScreen
import me.akshitbansal.edgepad.screens.GamepadLayoutScreen
import me.akshitbansal.edgepad.screens.GamepadScreen
import me.akshitbansal.edgepad.screens.GestureScreen
import me.akshitbansal.edgepad.screens.GuideScreen
import me.akshitbansal.edgepad.screens.HidScreen
import me.akshitbansal.edgepad.screens.KeyboardScreen
import me.akshitbansal.edgepad.screens.LicencesScreen
import me.akshitbansal.edgepad.screens.OpeningScreen
import me.akshitbansal.edgepad.screens.OverlayLayoutScreen
import me.akshitbansal.edgepad.screens.PairCodeScreen
import me.akshitbansal.edgepad.screens.PinScreen
import me.akshitbansal.edgepad.screens.PowerScreen
import me.akshitbansal.edgepad.screens.PresenterScreen
import me.akshitbansal.edgepad.screens.ProfilesScreen
import me.akshitbansal.edgepad.screens.ReconnectingScreen
import me.akshitbansal.edgepad.screens.SettingKey
import me.akshitbansal.edgepad.screens.SettingPage
import me.akshitbansal.edgepad.screens.SettingsCatalogue
import me.akshitbansal.edgepad.screens.ShapeDrawScreen
import me.akshitbansal.edgepad.screens.ShapesScreen
import me.akshitbansal.edgepad.screens.SharingScreen
import me.akshitbansal.edgepad.screens.SystemHub
import me.akshitbansal.edgepad.screens.Ui
import me.akshitbansal.edgepad.screens.fillCutout
import me.akshitbansal.edgepad.screens.hideBars
import me.akshitbansal.edgepad.screens.keepNavigationBar
import me.akshitbansal.edgepad.screens.padForNavigationBar
import me.akshitbansal.edgepad.screens.secondScreenOffered
import me.akshitbansal.edgepad.surface.ControlSurface
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.TrackpadRecognizer
import me.akshitbansal.edgepad.video.Consent
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.ShareService
import java.net.InetSocketAddress
import java.net.Socket

// Screen routing: building each screen, the way back, and the window it sits in.

/** MEDIA_HELLO's stream number for the laptop's screen. */
private const val SCREEN_STREAM = 1
private const val LAPTOP_CAMERA_STREAM = 4
private const val SECOND_SCREEN_STREAM = 5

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
    // Leaving the keyboard, by any route, is the person closing it.
    if (next != Screen.KEYBOARD) textBox.left()
    if (next == Screen.KEYBOARD && screen != Screen.KEYBOARD) settings.typesOnPhoneKeyboard = false
    // Settings is a trip from a screen and back: what that screen holds on the laptop is kept while the trip lasts, and
    // let go when the trip ends anywhere else.
    val was = if (inSettings(screen)) settingsReturn else screen
    val willBe = if (inSettings(next)) settingsReturn else next
    // The virtual controller is plugged in for exactly as long as the gamepad is on screen or its settings are. Asked
    // for here rather than inside the screen because leaving it is also a way of arriving somewhere else, and because a
    // preset change rebuilds the same screen: that is not a trip out and back.
    if (was == Screen.GAMEPAD && willBe != Screen.GAMEPAD) manager.send(ActionId.PAD_DETACH.frame())
    if (willBe == Screen.GAMEPAD && was != Screen.GAMEPAD) manager.send(ActionId.PAD_ATTACH.frame())
    // Annotating is a session on the laptop: begun on the way in, ended on the way out by any route but Settings.
    if (was == Screen.ANNOTATE && willBe != Screen.ANNOTATE) endAnnotate()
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
    childFrom = childFromAfter(childFrom, next)
    screen = next
    if (!inSettings(next)) ownPage = null
    // The laptop reports the app in front while the Profiles screen is open, even before there is a profile.
    if ((previous == Screen.PROFILES) != (next == Screen.PROFILES)) syncForegroundWatch()
    if (previous != Screen.PROFILES) pickingProfileApp = false
    // A screen under Settings names the one Back leads to; so does the guide opened from the Devices list.
    ui.backOverride =
        if (inSettings(next) && next != Screen.SETTINGS && settings.onboarded) {
            val to = if (next == ownPage) settingsBack() else childFrom ?: settingsParent(next)
            getString(screenTitle(to))
        } else {
            null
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
    blockedCard = null
    // A page can stay on screen while it animates out: a held look stick must not turn from there.
    gamepad?.stopTurning()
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
    val send = watchingClicks(boundSend())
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

            Screen.LICENCES -> {
                LicencesScreen.build(ui, getString(R.string.settings_system)) { navigateBack() }
            }

            Screen.PAIRING -> {
                picker.view.also {
                    refreshPicker()
                    Consents.guard(it, Consent.DEVICES)
                }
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
                page.view.also { Consents.guard(it, Consent.BLUETOOTH_PAIRING) }
            }

            Screen.SHARING -> {
                val page =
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
                        clipboardRow = this@goTo::clipboardRow,
                    )
                page.also { Consents.guard(it, Consent.SHARING_QUESTIONS) }
            }

            Screen.SETTINGS -> {
                settingsRoot()
            }

            Screen.SETTINGS_CONNECTION, Screen.SETTINGS_SHARING, Screen.SETTINGS_TRACKPAD, Screen.SETTINGS_DIALS,
            Screen.SETTINGS_CONTROLS, Screen.SETTINGS_KEYBOARD, Screen.SETTINGS_MACROS, Screen.SETTINGS_CAPTURE,
            Screen.SETTINGS_PRESENTER, Screen.SETTINGS_HELP, Screen.SETTINGS_ABOUT, Screen.ACCESSIBILITY,
            Screen.OVERLAYS,
            -> {
                settingsPage(SettingPage.entries.first { screenOf(it) == next })
            }

            Screen.SETTINGS_APPEARANCE -> {
                appearancePage()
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
                val split = checkNotNull(settingView(SettingsCatalogue.of(SettingKey.DIAL_STYLE), SettingHooks()))
                CornersScreen.build(ui, settings, split) { navigateBack() }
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
                DialFeelScreen.build(ui, settings, state.level(ControlId.VOLUME), { navigateBack() }) { resized ->
                    settingCards(this, SettingPage.DIAL_FEEL, SettingHooks(dialsResized = resized))
                }
            }

            Screen.GAMEPAD_LAYOUT -> {
                GamepadLayoutScreen.build(ui, gamepads, state.guest) { navigateBack() }
            }

            Screen.CAPTURE -> {
                CaptureScreen(ui, settings, state, send, onSettings = { openSettings() }) { navigateBack() }.view
            }

            Screen.ANNOTATE -> {
                AnnotateScreen(
                    ui,
                    settings,
                    state,
                    send,
                    strokes =
                        (annotateStrokes ?: padStrokes().also { annotateStrokes = it }).also { pen ->
                            // Settings edits the stored pen while the session is kept; the stored values win.
                            pen.selectRgb(settings.penRgb)
                            pen.selectWidth(settings.penWidth)
                            pen.selectOpacity(settings.penOpacity)
                        },
                    onSettings = { openSettings() },
                ) { navigateBack() }
                    .also { annotate = it }
                    .view
            }

            Screen.DISPLAY -> {
                val atCamera = displayAtCamera
                val watch = if (!atCamera && Feature.SCREEN in state.features) mediaSocket(SCREEN_STREAM) else null
                val share: (() -> Unit)? =
                    if (!atCamera && (canShare() || ShareService.running)) ({ toggleShare() }) else null
                val laptopState = state
                val why = { laptopState.unavailable[Feature.SCREEN.token] }
                val held = laptopState::viewStopped
                val film =
                    if (atCamera && Feature.LAPTOP_CAMERA in state.features) {
                        mediaSocket(LAPTOP_CAMERA_STREAM)
                    } else {
                        null
                    }
                val page =
                    DisplayScreen(
                        Ui(this, ThemeColours.DARK_INK),
                        watch,
                        film,
                        share,
                        why,
                        held,
                        send,
                        lens = atCamera,
                        screenOff = {
                            getString(R.string.laptop_turn_on, getString(R.string.path_screen))
                                .takeIf { laptopState.unavailable[Feature.SCREEN.token] == UnavailableReason.OFF }
                        },
                    ) { navigateBack() }
                displayPage = page
                // Not while out of sight: onStart opens it then.
                if (started) page.start()
                page.view
            }

            Screen.SECOND_SCREEN -> {
                val offered =
                    secondScreenOffered(
                        state.features,
                        bluetooth = selected?.kind == Transport.BLUETOOTH,
                        away = selected?.link?.relayDial != null,
                    )
                val watch = if (offered) mediaSocket(SECOND_SCREEN_STREAM) else null
                val laptopState = state
                val why = { laptopState.unavailable[Feature.DISPLAY.token] }
                val page =
                    DisplayScreen(
                        Ui(this, ThemeColours.DARK_INK),
                        watch,
                        camera = null,
                        onShare = null,
                        why,
                        this@goTo::secondStopped,
                        send,
                        lens = false,
                        second = true,
                        onMirror = { openDisplays(camera = false) },
                    ) { navigateBack() }
                displayPage = page
                if (started) page.start()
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
                    onSettings = { openSettings() },
                ) { navigateBack() }
                    .also { presenter = it }
                    .view
            }

            Screen.KEYBOARD -> {
                KeyboardScreen.build(
                    ui,
                    settings.keyTextScale,
                    settings.keyboardHeight,
                    settings.keyboardSize,
                    settings.functionKeys,
                    state.os,
                    onKey = sendKey,
                    onAction = { send(it.frame()) },
                    onSettings = { openSettings() },
                    pad = if (settings.keyboardPad) keyboardTrackpad(send) else null,
                    onSwitchPad = {
                        settings.keyboardPad = !settings.keyboardPad
                        goTo(Screen.KEYBOARD)
                    },
                    onTypeText = { settings.typesOnPhoneKeyboard = true },
                    send = send,
                ) { navigateBack() }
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
                    onEdit = {
                        // Part of the trip on the gamepad: the pad stays plugged in while the layout is edited.
                        settingsReturn = Screen.GAMEPAD
                        openFrom(Screen.GAMEPAD, Screen.GAMEPAD_LAYOUT)
                    },
                    onKey = sendKey,
                    onPad = send,
                    pointerSpeed = settings.pointerSpeed,
                    onMouse = send,
                    onBack = { navigateBack() },
                    onSettings = { openSettings() },
                    guest = state.guest,
                ).also { gamepad = it }.view
            }

            Screen.MACROS -> {
                if (macroListOn()) macroListScreen() else macroScreen()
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
                ).view.also { Consents.guard(it, Consent.PIN) }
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
                ).view.also { Consents.guard(it, Consent.PAIR_CODE) }
            }

            Screen.SURFACE -> {
                val pad =
                    ControlSurface(
                        this,
                        settings,
                        state,
                        send,
                        { openSettings() },
                        onOpenControls = this@goTo::openControls,
                        devices = deviceSwitch,
                        batteries = liveBatteries,
                        onOpenBatteries = this@goTo::openBatteries,
                        onDialHold = this@goTo::openDialPopup,
                    ).also {
                        surface = it
                        it.onEdgeChanged = { paintBars() }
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
                FrameLayout(this).also {
                    it.addView(pad)
                    blockedCard = BlockedCard(it, state).apply { refresh() }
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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
    // Every screen hides the bars; an edge swipe shows them for a moment (see hideBars). The trackpad surface keeps
    // the navigation bar when that is on, and everything drawn over it moves clear of it.
    keepNavigationBar = next == Screen.SURFACE && settings.navigationButtons
    window.fillCutout()
    window.hideBars()
    paintBars()
    padForNavigationBar(root, keepNavigationBar)
    updateBack()
}

/**
 * The system bars' icons, and the strip behind a kept navigation bar: the trackpad's background there, black in
 * blackout, and the theme's ground everywhere else.
 */
private fun MainActivity.paintBars() {
    val edge = surface?.takeIf { keepNavigationBar }?.edgeColour
    // Android 15 shows the root through the bar; before it the bar has a colour of its own.
    root.setBackgroundColor(edge ?: Color.TRANSPARENT)
    @Suppress("DEPRECATION")
    window.navigationBarColor = edge ?: ui.palette.background
    val dark = if (edge == null) ui.palette.dark else blackOrWhite(intArrayOf(edge)) == Color.WHITE
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        window.insetsController?.let { bars ->
            val light =
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            bars.setSystemBarsAppearance(if (dark) 0 else light, light)
        }
    } else {
        // Android 10: the same two light-bar flags, set on the decor's own visibility without losing
        // the layout flags fillCutout and hideBars add.
        window.setLegacyBarAppearance(dark)
    }
}

/** A screen that was opened from a Controls tile: which tile, where it was, and the size of the stage then. */
internal class GrownFrom(
    val target: ControlsPopup.Target,
    val screen: Screen,
    val tile: CarryMath.Box,
    val width: Int,
    val height: Int,
)

/**
 * Opens Controls again after Back: with the shrink into the tile, to come in under it, or with no shrink on the next
 * turn of the main thread.
 */
private fun MainActivity.reopenControls() {
    val returned = cameBack
    if (turnPending()) {
        awaitControls(ControlsWish(returned))
        return
    }
    if (shrinking) {
        openControls(returned, arriving = true)
        return
    }
    val run =
        Runnable {
            reopen = null
            if (surface?.isAttachedToWindow == true) openControls(returned)
        }
    reopen = run
    handler.post(run)
}

/** Controls, to open once the window has turned: [target] is the tile Back came from. */
internal class ControlsWish(
    val target: ControlsPopup.Target?,
)

/** How long a turn is waited for before Controls opens as the window stands. */
private const val TURN_WAIT_MS = 1500L

/** Whether the direction asked for, [requested], is still to come. [refusable]: this window may never turn. */
internal fun waitsForTurn(
    requested: Int,
    landscape: Boolean,
    refusable: Boolean,
): Boolean =
    !refusable &&
        (
            (requested == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT && landscape) ||
                (requested == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE && !landscape)
        )

private fun MainActivity.turnPending(): Boolean {
    val config = resources.configuration
    // From Android 16 a large screen ignores the request, and a split screen always has.
    val refusable =
        isInMultiWindowMode ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && config.smallestScreenWidthDp >= TABLET_DP)
    return waitsForTurn(requestedOrientation, config.orientation == Configuration.ORIENTATION_LANDSCAPE, refusable)
}

/**
 * Opens Controls at the first layout in the direction the surface asked for. A turn that rebuilds the activity takes
 * [wish] along in what is retained.
 */
internal fun MainActivity.awaitControls(wish: ControlsWish) {
    val pad = surface ?: return
    controlsWish = wish
    val run =
        Runnable {
            reopen = null
            controlsWish = null
            if (pad.isAttachedToWindow) openControls(wish.target)
        }
    pad.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (reopen === run && !turnPending()) {
            handler.removeCallbacks(run)
            handler.post(run)
        }
    }
    reopen = run
    handler.postDelayed(run, TURN_WAIT_MS)
}

internal fun MainActivity.cancelReopen() {
    controlsWish = null
    val waiting = reopen ?: return
    handler.removeCallbacks(waiting)
    reopen = null
    dropControlsAhead()
}

/**
 * The tile this change of screen grows from or shrinks into, in the stage's coordinates, else null. It also keeps
 * the memory of the tile: set when a tile opens a screen, spent when the surface is reached again.
 */
private fun MainActivity.carriedTile(
    previous: Screen,
    next: Screen,
): CarryMath.Box? {
    val tap = tileTap
    tileTap = null
    cameBack = null
    val from =
        if (tap != null && previous == Screen.SURFACE) {
            val at = IntArray(2)
            stage.getLocationOnScreen(at)
            val box = tap.first
            val inStage = CarryMath.Box(box.l - at[0], box.t - at[1], box.r - at[0], box.b - at[1])
            GrownFrom(tap.second, next, inStage, stage.width, stage.height).also { grownFrom = it }
        } else if (next == Screen.SURFACE || next == Screen.PAIRING) {
            val kept = grownFrom?.takeIf { it.screen == previous && next == Screen.SURFACE && backing }
            grownFrom = null
            cameBack = kept?.target
            kept
        } else {
            null
        }
    // A screen that is about to turn the phone sideways will not have this stage.
    val turns = next in alwaysSideways && stage.width < stage.height
    return from
        ?.takeIf { !turns && CarryMath.fits(it.tile, it.width, it.height, stage.width, stage.height) }
        ?.tile
}

/** The narrowest tablet, by Android's own measure. */
internal const val TABLET_DP = 600

/** The keyboard screen's trackpad: the surface's recogniser with the person's own gestures, and no shapes. */
private fun MainActivity.keyboardTrackpad(send: (Frame) -> Unit): TrackpadRecognizer =
    TrackpadRecognizer(
        resources.displayMetrics.density,
        settings.naturalScroll,
        settings.pointerSpeed,
        settings.scrollSpeed,
        settings::gesture,
        sink = { frame ->
            val navKey =
                frame is Frame.RunAction &&
                    (frame.id == ActionId.NAV_BACK.id || frame.id == ActionId.NAV_FORWARD.id)
            if (!navKey || Feature.NAV_KEYS in state.features) send(frame)
        },
    ).also { pad -> pad.onClicked = { Sounds.click(this) } }

/**
 * Puts [view] on the stage. A rebuild of the same screen is instant. A screen opened from a Controls tile grows out
 * of it, and Back shrinks it in again. A control screen on either side of any other change only cross-fades, so its
 * touch grid is exact from the first frame (UX-28). Any other change slides in from the end edge, and Back slides it
 * away again.
 */
internal fun MainActivity.showScreen(
    view: View,
    previous: Screen,
    next: Screen,
) {
    Carry.cancel()
    cancelReopen()
    shrinking = false
    if (root.parent == null) setContentView(root)
    refreshPowerBanner()
    val tile = carriedTile(previous, next)
    // Back to the surface keeps the popup built ahead, for reopenControls to show; any other change drops it.
    if (!(backing && next == Screen.SURFACE)) dropControlsAhead()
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
        tile = tile,
    )
    shrinking = backing && tile != null && Motion.enabled()
    buildControlsAhead()
}

/**
 * Two answers, not three. The keyboard, the gamepad and its layout editor are drawn sideways and only
 * sideways. Every other screen is held the way the Orientation setting says, so a phone turned mid-edit
 * cannot quietly change a media layout that is stored per orientation since 2.3.0, and a shape is never
 * drawn at a different pad proportion from the one it is saved for. A change rebuilds the activity; the
 * link survives it.
 */
internal fun MainActivity.applyOrientation() {
    // A tablet has room to hold the keyboard and trackpad upright.
    val upright = settings.keyboardPad && resources.configuration.smallestScreenWidthDp >= TABLET_DP
    val turned = screen in alwaysSideways && !(upright && screen == Screen.KEYBOARD)
    val sideways = turned || (inSettings(screen) && settingsReturn in alwaysSideways)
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
internal fun MainActivity.systemBack(): Boolean =
    macroList?.goBack() == true || blockedCard?.dismiss() == true || navigateBack()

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
            // Back while a screen is still shrinking into its tile is Back on Controls: it closes, or does not open.
            val arriving = controls?.takeIf { it.arriving }
            if (reopen != null || arriving != null) {
                cancelReopen()
                arriving?.dismiss()
                Carry.cancel()
                return true
            }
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
            val to = settingsBack()
            goTo(to)
            // Opened from the Controls popup's gear: back lands where the user came from, so it opens again.
            if (to == Screen.SURFACE && settingsFromControls) {
                if (turnPending()) awaitControls(ControlsWish(null)) else surface?.post { openControls() }
            }
        }

        // Every screen under Settings goes back to what opened it: Settings itself, or the page above it.
        Screen.SETTINGS_CONNECTION, Screen.SETTINGS_SHARING, Screen.SETTINGS_TRACKPAD, Screen.SETTINGS_DIALS,
        Screen.SETTINGS_CONTROLS, Screen.SETTINGS_KEYBOARD, Screen.SETTINGS_MACROS, Screen.SETTINGS_CAPTURE,
        Screen.SETTINGS_PRESENTER, Screen.SETTINGS_APPEARANCE, Screen.SETTINGS_HELP, Screen.SETTINGS_ABOUT,
        Screen.ACCESSIBILITY, Screen.GESTURES, Screen.SHAPES, Screen.CORNERS, Screen.DIAL_FEEL, Screen.PROFILES,
        Screen.OVERLAYS, Screen.OVERLAY_LAYOUT, Screen.GAMEPAD_LAYOUT, Screen.GUIDE,
        -> {
            goTo(pageBackTo(screen, childFrom, ownPage, settingsReturn, connected))
        }

        Screen.RECONNECTING -> {
            stopRetrying()
            goTo(Screen.PAIRING)
        }

        // Opened from the Devices list's More ways.
        Screen.HID -> {
            goTo(Screen.PAIRING)
        }

        Screen.LICENCES -> {
            goTo(childBackTo(screen, childFrom))
        }

        // Reached from the first run's guide, or from Settings once that is over.
        Screen.USES -> {
            goTo(if (settings.onboarded) childBackTo(screen, childFrom) else Screen.ONBOARDING)
        }

        // The picker's steps first, as its on-screen back takes them: a system back went straight to Shapes and
        // threw the drawn stroke away (5.4.3, Galaxy M42).
        Screen.SHAPE_DRAW -> {
            if (shapeBack?.invoke() != true) goTo(childBackTo(screen, childFrom))
        }

        // Opened from the macros or their settings, which are only there while the link holds.
        Screen.APPS -> {
            goTo(if (connected) childBackTo(screen, childFrom) else Screen.PAIRING)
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
        Screen.SECOND_SCREEN, Screen.PRESENTER,
        Screen.SYSTEM, Screen.DEVELOPER, Screen.POWER,
        -> {
            // Player 2 has no surface behind the gamepad: back leaves the laptop.
            if (screen == Screen.GAMEPAD && state.guest) {
                selected?.let { manager.disconnect(it.id) }
                goTo(Screen.PAIRING)
                return true
            }
            // A keyboard that opened by itself came from the surface itself, with no popup to go back to.
            val byItself = screen == Screen.KEYBOARD && textBox.opened
            goTo(if (connected) Screen.SURFACE else Screen.PAIRING)
            // AND-A-32: back lands where the user came from, so the popup opens again over the surface.
            if (connected && !byItself) reopenControls()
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

/** Where back from Settings leads, which its back link is also named for. */
internal fun MainActivity.settingsBack(): Screen = settingsBackTo(settingsReturn, connected)

/** A screen under Settings, or the app list opened from one of its pages. */
internal fun MainActivity.inSettings(at: Screen): Boolean =
    at in settingsHub || (at == Screen.APPS && childFrom != null)
