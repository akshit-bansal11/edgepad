package me.akshitbansal.edgepad

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.gamepad.GamepadStore
import me.akshitbansal.edgepad.hid.HidPairing
import me.akshitbansal.edgepad.link.AppLinks
import me.akshitbansal.edgepad.link.BlobRoutes
import me.akshitbansal.edgepad.link.ClipboardShare
import me.akshitbansal.edgepad.link.Discovery
import me.akshitbansal.edgepad.link.Found
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.LaptopConnections
import me.akshitbansal.edgepad.link.LaptopLink
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.LingerAction
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.LinkNotice
import me.akshitbansal.edgepad.link.LinkSession
import me.akshitbansal.edgepad.link.MainScheduler
import me.akshitbansal.edgepad.link.PhoneBattery
import me.akshitbansal.edgepad.link.PhoneNetworks
import me.akshitbansal.edgepad.link.ShareTarget
import me.akshitbansal.edgepad.link.StreamAsks
import me.akshitbansal.edgepad.link.Sweep
import me.akshitbansal.edgepad.link.TetherProbe
import me.akshitbansal.edgepad.link.TextBoxOpener
import me.akshitbansal.edgepad.link.TileStatus
import me.akshitbansal.edgepad.link.WifiAwake
import me.akshitbansal.edgepad.link.clipboardShare
import me.akshitbansal.edgepad.link.decodeSaved
import me.akshitbansal.edgepad.link.encodeSaved
import me.akshitbansal.edgepad.link.forgotten
import me.akshitbansal.edgepad.link.laptopLinks
import me.akshitbansal.edgepad.link.lingerAction
import me.akshitbansal.edgepad.link.net.Sas
import me.akshitbansal.edgepad.link.notify.PermNotifier
import me.akshitbansal.edgepad.link.notify.PhoneNotifier
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.link.xfer.XferSnapshot
import me.akshitbansal.edgepad.overlay.FloatingDials
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.screens.AiScreen
import me.akshitbansal.edgepad.screens.AnnotateScreen
import me.akshitbansal.edgepad.screens.AppListScreen
import me.akshitbansal.edgepad.screens.AwayBanner
import me.akshitbansal.edgepad.screens.BatterySheet
import me.akshitbansal.edgepad.screens.BlockedCard
import me.akshitbansal.edgepad.screens.Carry
import me.akshitbansal.edgepad.screens.CarryMath
import me.akshitbansal.edgepad.screens.ClipboardSheet
import me.akshitbansal.edgepad.screens.ControlsPopup
import me.akshitbansal.edgepad.screens.DeviceRef
import me.akshitbansal.edgepad.screens.DeviceSource
import me.akshitbansal.edgepad.screens.DisplayScreen
import me.akshitbansal.edgepad.screens.GamepadScreen
import me.akshitbansal.edgepad.screens.HidScreen
import me.akshitbansal.edgepad.screens.LiveBatteries
import me.akshitbansal.edgepad.screens.MacroListScreen
import me.akshitbansal.edgepad.screens.MacroScreen
import me.akshitbansal.edgepad.screens.PermissionSheet
import me.akshitbansal.edgepad.screens.PickerScreen
import me.akshitbansal.edgepad.screens.PopupKey
import me.akshitbansal.edgepad.screens.PowerBanner
import me.akshitbansal.edgepad.screens.PresenterScreen
import me.akshitbansal.edgepad.screens.QrScanScreen
import me.akshitbansal.edgepad.screens.ReconnectingScreen
import me.akshitbansal.edgepad.screens.SendSheet
import me.akshitbansal.edgepad.screens.SheetRegistry
import me.akshitbansal.edgepad.screens.SystemHub
import me.akshitbansal.edgepad.screens.SystemScreen
import me.akshitbansal.edgepad.screens.ThemeReveal
import me.akshitbansal.edgepad.screens.Ui
import me.akshitbansal.edgepad.screens.WhatsNewSheet
import me.akshitbansal.edgepad.screens.XferCard
import me.akshitbansal.edgepad.screens.hideBars
import me.akshitbansal.edgepad.screens.openingDue
import me.akshitbansal.edgepad.surface.ConnectedLaptops
import me.akshitbansal.edgepad.surface.ControlSurface
import me.akshitbansal.edgepad.surface.Strokes
import me.akshitbansal.edgepad.update.UpdateChoice
import me.akshitbansal.edgepad.update.Updates
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.RemoteStreams
import me.akshitbansal.edgepad.video.pageWindow
import java.lang.ref.WeakReference
import android.provider.Settings as SystemSettings

/**
 * One activity for every screen: the guide on the first run and from Settings, the Devices list, the
 * control surface, the settings pages, the keyboard, the gamepad, the macros, the two layout editors, the
 * laptop's PIN, and the connection-lost screen that retries after a link drops on its own. [Screen] is the
 * whole set and [goTo] the only way between them — there are no fragments and no back stack, so
 * [navigateBack] is where every screen's way out is written down.
 *
 * The links and what each laptop has reported live in [manager], which outlives the activity across a
 * rotation or a theme change, through [onRetainNonConfigurationInstance]. That matters because changing the
 * theme or the orientation setting rebuilds the activity, and a link dropped there would make every settings
 * change look like a disconnection.
 *
 * Several laptops stay connected at once, and every screen draws and sends to [selected]. A laptop's events
 * reach the screens only while it is selected; any other shows on its row in Devices and nowhere else, so
 * losing it never means RECONNECTING and its PIN or pairing code waits there until the row is tapped. A
 * change of selection goes through [onDeselecting] then [onSelected]: the first lets go of everything on
 * the old laptop while frames still reach it, and the second rebuilds the screen on the new one. A view
 * left over from before a change is built on [boundSend], so nothing late can land on the wrong laptop.
 *
 * The links against the activity's lifecycle, which is the whole of it:
 *
 * - Started (onStart to onStop): the links are used; the selected one is pinged every
 *   [LaptopConnections.PING_FAST_MS] on a screen that shows the round trip, and the rest every
 *   [LaptopConnections.PING_SLOW_MS], where the ping only proves the link is still there.
 * - Stopped, and not for a rebuild: whatever a finger holds is let go at once ([releaseHeldInput]). The links
 *   stay up, pinged slowly, in one of two ways. With Stay connected on and a laptop connected, [LinkService] is
 *   running and holds the process, so they stay up for as long as it runs and nothing is scheduled; it is started
 *   only in the foreground ([syncService]), since Android refuses to start one from the background, and it
 *   stops with the last link. Otherwise they stay for [LINGER_MS]. The image picker, Bluetooth settings, the
 *   documentation in a browser and the screen going off are all a stop, and until 3.2 every one of them dropped
 *   the link.
 * - Started again inside [LINGER_MS], or with the service running: nothing happened; the links carry on.
 * - [LINGER_MS] passes: every link closes as [LaptopLink.Cause.ENDED], which is what onStop did at once
 *   before 3.2. A service that stops while the app is away leaves whatever links remain to the same wait.
 * - Destroyed, and not for a rebuild (backed out of, finished, or swiped from the recent apps): closed at
 *   once, and the service stopped.
 * - Rebuilt: [manager] is handed over in [Retained] and its events swapped in onCreate. It reads them when
 *   each event is delivered on the main thread, so nothing lands on the old activity.
 */
class MainActivity :
    Activity(),
    LaptopConnections.Events {
    internal enum class Screen {
        OPENING,
        ONBOARDING,
        GUIDE,
        USES,
        LICENCES,
        PAIRING,
        SHARING,
        SETTINGS,
        SETTINGS_CONNECTION,
        SETTINGS_SHARING,
        SETTINGS_TRACKPAD,
        SETTINGS_DIALS,
        SETTINGS_CONTROLS,
        SETTINGS_KEYBOARD,
        SETTINGS_MACROS,
        SETTINGS_CAPTURE,
        SETTINGS_PRESENTER,
        SETTINGS_APPEARANCE,
        SETTINGS_HELP,
        SETTINGS_ABOUT,
        CORNERS,
        GESTURES,
        SHAPES,
        SHAPE_DRAW,
        DIAL_FEEL,
        PROFILES,
        OVERLAYS,
        OVERLAY_LAYOUT,
        GAMEPAD_LAYOUT,
        ACCESSIBILITY,
        CAPTURE,
        ANNOTATE,
        DISPLAY,
        SECOND_SCREEN,
        PRESENTER,
        SYSTEM,
        DEVELOPER,
        POWER,
        KEYBOARD,
        GAMEPAD,
        MACROS,
        APPS,
        SURFACE,
        RECONNECTING,
        PIN,
        PAIR_CODE,
        HID,
    }

    /** A page's search text, where the page was scrolled to when it began, and whether it searches all settings. */
    internal class PageSearch(
        var query: String = "",
        var left: Int = 0,
        var all: Boolean = false,
    )

    /**
     * What survives the activity being rebuilt for a rotation or a theme change. Never the PIN: the digits
     * typed so far go with the screen that held them, and the person types them again.
     */
    private class Retained(
        val manager: LaptopConnections,
        val clipboard: ClipboardShare,
        val apps: AppLinks,
        val screen: Screen,
        val settingsReturn: Screen,
        val resumeScreen: Screen?,
        val childFrom: Screen?,
        val ownPage: Screen?,
        val settingsFromControls: Boolean,
        val searches: Map<Screen, PageSearch>,
        val scrolled: Map<String, Int>,
        val devicesFromSettings: Boolean,
        val dialsHidden: Boolean,
        val mediaHidden: Boolean,
        val mediaFromFocus: Boolean,
        /** An Annotate session kept open behind Settings, and its drawing. */
        val annotating: Boolean,
        val annotateStrokes: Strokes?,
        val controlsWish: ControlsWish?,
    )

    internal val handler = Handler(Looper.getMainLooper())

    internal val textBox = TextBoxOpener()
    internal val textBoxSilent = Runnable { textBoxUnanswered() }
    internal lateinit var settings: Settings
    internal lateinit var ui: Ui
    internal lateinit var picker: PickerScreen

    /** The Scan QR page while it is open; null otherwise, and the camera is only ever bound while it is not. */
    internal var scanner: QrScanScreen? = null
    internal lateinit var manager: LaptopConnections

    /** The shared clipboard, kept with [manager] since the links it is wired to outlive the activity. */
    internal lateinit var clipboard: ClipboardShare

    /** Every laptop's app list, kept with [manager] for the same reason: it is wired to the links' blob routes. */
    internal lateinit var apps: AppLinks

    /** What the screens read while no laptop is selected. */
    private val noLaptop = LaptopState()
    internal val selected: Laptop? get() = manager.selected
    internal val state: LaptopState get() = selected?.state ?: noLaptop
    internal val connected: Boolean get() = selected?.connected == true
    internal var surface: ControlSurface? = null

    /** The "input refused" card over [surface]. */
    internal var blockedCard: BlockedCard? = null

    /** The dials over other apps; built on first use, and shown only while the app is away. */
    internal var floating: FloatingDials? = null

    /**
     * What the Devices dial moves through: a step selects another connected laptop, which runs [onDeselecting] and
     * rebuilds the surface like any change of selection, so a slide in flight is cancelled by that and not here.
     */
    internal val deviceSwitch by lazy { ConnectedLaptops(manager) { goTo(Screen.PAIRING) } }

    /** What the Stats and Developer hubs' device dropdown lists and selects: the same switch path as the dial. */
    internal val hubDevices by lazy {
        DeviceSource(
            laptops = {
                manager.laptops
                    .filter { it.connected }
                    .map { DeviceRef(it.id, it.state.laptopName?.takeIf { name -> name.isNotEmpty() } ?: it.name) }
            },
            selectedId = { manager.selected?.id },
            select = manager::select,
        )
    }

    /** The gamepad while it is the screen, so the laptop's answer about its controller can reach it. */
    internal var gamepad: GamepadScreen? = null

    /** The layout the gamepad on screen is playing, which differs from the chosen one in keyboard mode. */
    internal var playedLayout = ""

    /** The control screen that was up when the link dropped, to return to on reconnect; null otherwise. */
    internal var resumeScreen: Screen? = null

    // A first connection that landed on a settings page skipped the sharing question: it comes with the controls.
    internal var sharingDue = false

    /** The annotate screen while it is the screen, so a changed laptop display can redraw its pad. */
    internal var annotate: AnnotateScreen? = null

    /** True from ANNOTATE_BEGIN until the one ANNOTATE_END that answers it, however the screen is left. */
    internal var annotating = false

    /** The pad's strokes while the session is open, so the gear's trip to the pen defaults keeps the undo history. */
    internal var annotateStrokes: Strokes? = null

    /** What Settings' status card was drawn from: the connected laptops' ids, then how many the phone knows. */
    internal var settingsDrawn: Pair<List<String>, Int>? = null

    internal fun settingsKey() = manager.laptops.filter { it.connected }.map { it.id } to knownLaptopCount()

    /** The Presenter screen while it is the screen: the volume keys step its slides, and only while it is. */
    internal var presenter: PresenterScreen? = null

    /** The Bluetooth keyboard and mouse page while it is the screen: registered with the system only then. */
    internal var hidPage: HidScreen? = null
    internal var displayPage: DisplayScreen? = null

    /** That page was opened by the Camera tile, or was last looking at the camera. */
    internal var displayAtCamera = false

    /** The laptop's Stop ended Act as display: asked for again only from its tile. */
    internal var secondStopped = false

    /** The "Let this laptop turn on the camera?" question while it is up. */
    internal var consentDialog: AlertDialog? = null

    /** The "Show this phone's screen on this laptop?" question while it is up. */
    internal var screenDialog: AlertDialog? = null

    /** The "Reach this laptop from away?" question while it is up. */
    internal var remoteJoinDialog: AlertDialog? = null

    /** The metered-network data warning before the first remote screen view while it is up. */
    internal var meteredDialog: AlertDialog? = null

    /** The page's permissions were refused once: Allow then opens the app's system settings instead. */
    internal var hidRefused = false

    /** The System and Developer pages while they are the screen, so a new sample or list can be handed to them. */
    internal var systemHub: SystemHub? = null
    internal var systemScreen: SystemScreen? = null
    internal var aiScreen: AiScreen? = null

    /** Redraws the Power page; set while that page shows. */
    internal var powerRedraw: (() -> Unit)? = null

    /** The surface's Hide dials switch, kept here because the surface is rebuilt and the switch is on Dials. */
    internal var dialsHidden = false
    internal var mediaHidden = false

    /** Whether the Focus gesture hid the media, so that bringing the dials back brings it back too. */
    internal var mediaFromFocus = false

    /** Whether Stats looks at this phone, which needs nothing from the laptop. */
    internal var statsPhone = false

    /** What DASH_WATCH last told the selected laptop (0: nothing). The laptop forgets it at session end. */
    internal var dashMask = 0

    /** The AI approval sheet, over any screen, and the notice that stands in for it while the app is away. */
    internal lateinit var permSheet: PermissionSheet
    internal lateinit var permNotifier: PermNotifier
    internal var reconnecting: ReconnectingScreen? = null

    /** The macro grid while it is the screen, so a new list or a finished icon can be handed to it. */
    internal var macros: MacroScreen? = null

    /** The paged macro list while it is the screen, for a laptop that pages it (FEATURE macrolist on both ends). */
    internal var macroList: MacroListScreen? = null

    /** True from MACROS_WATCH until the one MACROS_UNWATCH that answers it, however the grid is left. */
    internal var watchingMacros = false

    /** True from FOREGROUND_WATCH 1 until the 0 that answers it; the laptop forgets it when the session ends. */
    internal var watchingForeground = false

    /** The app in front when the Profiles screen was last built, so a different one rebuilds it. */
    internal var profilesBuiltFor: String? = null

    /** Whether Profiles shows the laptop's open apps; kept so the rebuild when their list lands still shows it. */
    internal var pickingProfileApp = false

    /** The laptop's app list while it is the screen, so a new list or a finished icon can be handed to it. */
    internal var appList: AppListScreen? = null
    internal var lastSurfaceBack = 0L

    /** True from APPS_LIST until the one APPS_CANCEL that answers it, however the list is left. */
    internal var listingApps = false

    /** The Controls popup over the surface, while it is open. */
    internal var controls: ControlsPopup? = null

    /** The tile tapped in Controls, its rectangle on screen, until the screen it opens is put up. */
    internal var tileTap: Pair<CarryMath.Box, ControlsPopup.Target>? = null

    /** The tile the screen grew from, for Back; the control Back last came from; and whether it is shrinking. */
    internal var grownFrom: GrownFrom? = null
    internal var cameBack: ControlsPopup.Target? = null
    internal var shrinking = false

    /** Controls, waiting to open again after Back. */
    internal var reopen: Runnable? = null
    internal var controlsWish: ControlsWish? = null

    /** The popup Back will show, built ahead while a screen opened from a tile is up, and the wait to build it. */
    internal var controlsAhead: Pair<PopupKey, ControlsPopup>? = null
    internal var controlsAheadDue: Runnable? = null
    internal val phoneBattery by lazy { PhoneBattery(this) }
    internal val liveBatteries by lazy { LiveBatteries(manager, phoneBattery, getString(R.string.battery_this_phone)) }
    internal var batterySheet: BatterySheet? = null
    internal var whatsNewSheet: WhatsNewSheet? = null
    internal var clipboardSheet: ClipboardSheet? = null
    internal var sendSheet: SendSheet? = null

    /** Everything open that is bound to the selected laptop; a switch of laptop closes all of it. */
    internal val sheets = SheetRegistry()
    internal var phoneWatch: AutoCloseable? = null
    internal var screen = Screen.PAIRING
    internal var settingsReturn = Screen.PAIRING

    /** Settings was opened from the Controls popup over the surface, so back opens it again. */
    internal var settingsFromControls = false

    /** The settings page a screen's own settings button opened, while that trip lasts. */
    internal var ownPage: Screen? = null

    /** What each page of Settings has in its search field, until Settings is opened anew. */
    internal val searches = HashMap<Screen, PageSearch>()

    /** What opened a screen under Settings, when it was not the page above it; null otherwise. */
    internal var childFrom: Screen? = null

    /** True while the Devices list was opened from Settings' Laptops row, so back returns there instead of leaving the app. */
    internal var devicesFromSettings = false

    /** The floating transfer card; rebuilt from [Transfers.progress] on every start, never retained. */
    internal var xferCard: XferCard? = null

    // This activity's own listener: added in onStart, removed in onStop, leaving the share screen's alone.
    internal val cardListener: (XferSnapshot) -> Unit = { showCard(it) }

    /** Holds the screen on show and, for the length of a carry, the one leaving. */
    internal val stage by lazy { FrameLayout(this) }

    /** Shown above every screen while the selected laptop is connected from away. */
    internal val awayBanner by lazy { AwayBanner(ui) { disconnectAway() } }

    /** The armed restart or shut down, on every screen the phone shows while connected. */
    internal val powerBanner by lazy { PowerBanner(ui) { manager.send(ActionId.POWER_CANCEL.frame()) } }

    /** The stage with the away header above it and the power banner over it. */
    internal val root by lazy {
        val content =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    awayBanner.view,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )
                addView(
                    stage,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
                )
            }
        FrameLayout(this).apply {
            addView(
                content,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            val params =
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP,
                )
            params.marginStart = ui.dp(Space.PAGE)
            params.marginEnd = ui.dp(Space.PAGE)
            addView(powerBanner.view, params)
        }
    }

    /** True while [navigateBack] runs its synchronous [goTo], so the change plays in reverse. */
    internal var backing = false
    internal lateinit var gamepads: GamepadStore

    // Volatile: the update check's worker reads it to tell a stopped app from a shown one.
    @Volatile internal var started = false

    /** [LinkService] is running, as far as this activity knows; a rebuilt one starts again and finds out in onStart. */
    internal var serviceUp = false

    /** What the service's notification says now, so it is only rewritten when it changes. */
    internal var shownNotice: LinkNotice? = null

    internal var backCallback: Any? = null

    /** The shape screen's own step back (picker to canvas, group to groups); true when it took the step. */
    internal var shapeBack: (() -> Boolean)? = null

    /** Paired devices of every kind in the list, not only the ones that say they are computers. */
    internal var showAllDevices = false

    /** Nearby devices has been asked for once by this activity; after that only a tap asks again. */
    internal var askedPermission = false

    /** A check with GitHub is in flight, or the last one got no answer. Neither outlives the activity. */
    internal var checkingUpdate = false

    /** Skip and Later for the update notice; also read by the daily check's worker. */
    internal val updateChoice by lazy { UpdateChoice(applicationContext) }
    internal var updateCheckFailed = false

    /** The Updates row's summary while the About page is showing, rewritten in place as a check finishes. */
    internal var updateSummaryView: TextView? = null

    /** The Settings page's connected laptops' detail lines, by laptop, so a new round trip is written into its line. */
    internal val settingsRtt = HashMap<String, TextView>()

    /** The system's permission prompt is up, so the Devices list offers no way round it underneath. */
    internal var permissionPending = false

    /** Why the prompt that is up was asked, said on the list behind it. */
    internal var permissionReason = R.string.permission_needed

    /** The local-network permission has been asked for once, so the list offers the way back and does not nag. */
    internal var askedLocalNetwork = false

    /** Notifications have been asked for once; a refusal is fine, as the service runs and Android still lists it. */
    internal var askedNotifications = false

    /** Laptops found by NsdManager and by the tether probe, and by the last address typed; the picker merges them. */
    internal var wifiFound: List<Found> = emptyList()
    internal var usbFound: List<Found> = emptyList()

    /** What the last sweep saw and whether a USB cable is in; the Devices list says both under the list. */
    internal var sweep: Sweep? = null

    /** The Wi-Fi has been swept once since the Devices list opened or Refresh was pressed. */
    internal var swept = false
    internal var usbCable = false
    internal var discovery: Discovery? = null

    /** The network probe's pass under way, a fresh one each time; null when none is, or [stopScan] abandoned it. */
    internal var probe: TetherProbe? = null

    /** Rescans every [SCAN_EVERY_MS] while the Devices list is on screen, and only then. */
    internal val rescan =
        object : Runnable {
            override fun run() {
                if (!started || screen != Screen.PAIRING) return
                discovery?.start()
                usbCable = usbCableIn()
                probeTether()
                refreshPicker()
                handler.postDelayed(this, SCAN_EVERY_MS)
            }
        }

    // A share still going over the link holds it until the transfer ends; the transfer is paced and has an end.
    // No GOODBYE goes out, on purpose, whatever took Edgepad off the screen: the phone cannot tell another app from a
    // pocket, so an auto-lock laptop counts it as a lost link (docs/USER-GUIDE.md, Lock laptop when the phone drops).
    // The laptop does not lock at once: it shows a 30 second countdown that its own mouse stops, and Stay connected
    // avoids it.
    internal val linger =
        object : Runnable {
            override fun run() {
                // A live camera holds the link as a share does; once it stops, the usual wait ends it.
                val camera = if (RemoteStreams.asks.holdsLink) 1 else 0
                when (lingerAction(LinkHooks.sharing.get() + camera)) {
                    LingerAction.WAIT -> handler.postDelayed(this, SHARE_RECHECK_MS)
                    LingerAction.CLOSE -> manager.closeAll(LaptopLink.Cause.ENDED, goodbye = false)
                }
            }
        }

    internal val ticker =
        object : Runnable {
            override fun run() {
                updateReconnecting()
                handler.postDelayed(this, TICK_MS)
            }
        }

    // The Theme and the language, where this Android cannot keep them for the app; see withAppLook.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLook())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        Motion.removed = settings.removeAnimations
        if (settings.seenVersion.isEmpty()) settings.seenVersion = getString(R.string.app_version)
        // A fresh install has nothing new to say; an update does, once.
        if (settings.whatsNewVersion.isEmpty() && !settings.onboarded) {
            settings.whatsNewVersion = getString(R.string.app_version)
        }
        gamepads = GamepadStore(this)
        Type.load(this)
        ui = Ui(this)
        permSheet = PermissionSheet(ui) { _, text -> manager.send(TextKind.PERM_ANSWER.frame(text)) }
        sheets.add("permission") { permSheet.dismiss() }
        permNotifier = PermNotifier(applicationContext)
        picker =
            PickerScreen(
                ui,
                onTap = this::tapDevice,
                onVia = { device, transport -> connectTo(device.row, transport) },
                onMakeActive = { device -> device.row.laptop?.let { manager.select(it.id) } },
                onDisconnect = { device -> disconnectRow(device.row) },
                onForget = { device -> forgetLaptop(device.row.laptops, device.row.keys) },
                onPairAgain = { device -> connectTo(device.row, device.row.via, pairAgain = true) },
                onOpenControls = { goTo(Screen.SURFACE) },
                onBluetoothSettings = this::openBluetoothSettings,
                onSettings = { openSettings() },
                onBack = { navigateBack() },
                onRefresh = {
                    // The one thing that asks the Wi-Fi to be searched again; see [probeTether].
                    swept = false
                    refreshPicker()
                    startScan()
                },
                onShowAll = { all ->
                    showAllDevices = all
                    refreshPicker()
                },
                onAddAddress = this::askAddress,
                onScanQr = this::askScan,
                onUsbHelp = this::openTetherSettings,
                hidOffered = { HidPairing.supported },
                onHid = { goTo(Screen.HID) },
                onDisconnectAll = this::disconnectAll,
                onUpdate = this::openUpdate,
                onSkip = {
                    updateChoice.skip(settings.latestVersion)
                    updateChanged()
                },
                onLater = {
                    updateChoice.later(System.currentTimeMillis())
                    updateChanged()
                },
            )
        discovery =
            Discovery(this) { list ->
                handler.post {
                    // A pass posted just before stopScan() must not refill what it cleared.
                    if (!started || screen != Screen.PAIRING) return@post
                    wifiFound = list
                    refreshPicker()
                }
            }
        val retained = lastNonConfigurationInstance as? Retained
        // Or the links an activity Android destroyed by itself left behind, with Stay connected on; see onDestroy.
        val kept = retained?.let { LinkSession.Kept(it.manager, it.clipboard, it.apps) } ?: LinkSession.kept
        LinkSession.kept = null
        manager =
            kept?.manager?.also { it.events = this }
                ?: LaptopConnections(
                    laptopLinks(transports(applicationContext)),
                    MainScheduler(),
                    this,
                    PhoneNetworks(applicationContext),
                    RemoteStreams.asks,
                    WifiAwake(applicationContext),
                )
        // The toggle is read through a Settings of its own, so the retained clipboard never holds this activity.
        val owner = Settings(applicationContext)
        // The service ends every link through this and holds nothing of the activity: only the manager, which survives
        // a rebuild, so the new activity sets the same thing again.
        val links = manager
        LinkHooks.disconnectAll = {
            // The service is ending, so links kept for a later activity are not held either.
            LinkSession.kept = null
            links.disconnectAll()
            // As Disconnect on a row: nothing reconnects by itself until the laptop is tapped.
            owner.savedLaptops = encodeSaved(decodeSaved(owner.savedLaptops).map { it.copy(autoConnect = false) })
        }
        if (kept != null) {
            clipboard = kept.clipboard
            apps = kept.apps
        } else {
            // One set of routes, so a link's blobs reach the clipboard or the app list by their kind.
            val routes = BlobRoutes()
            clipboard = clipboardShare(applicationContext, routes) { owner.clipboardSync }
            apps =
                AppLinks(
                    routes,
                    notifier = PhoneNotifier(applicationContext),
                    notifyEnabled = { owner.notifyForward },
                )
        }
        // A laptop's media icon arrived: the surface redraws its Now playing. Cleared in onDestroy with the events.
        apps.onMediaIcon = { laptop ->
            if (laptop === selected) surface?.stateChanged()
            nowPlayingChanged()
        }
        apps.onPermAsk = { laptop -> if (laptop === selected) syncPerm() }
        // A picture of the laptop's screen that Annotate asked for. Cleared in onDestroy with the others.
        apps.onScreenPeek = { laptop, data -> if (laptop === selected) annotate?.peek(data) }
        // As above, over the retained pieces alone: what another app shares goes to the selected, connected laptop.
        val shares = clipboard.links
        LinkHooks.shareTarget = {
            links.selected?.takeIf { it.connected && !it.state.guest }?.let { laptop ->
                val file = Transfers.link(laptop)
                ShareTarget(
                    laptop.name,
                    shares.activeSync(laptop)?.let { it::sendNow },
                    file?.let { link -> { uris -> link.sendAll(uris)?.allSent != false } },
                    shares.tappedSender(laptop),
                )
            }
        }
        // The tile and the notification's actions, over the manager alone: the selected laptop if it is connected.
        LinkHooks.sendToSelected = { frame ->
            val link = links.selected?.takeIf { it.connected && !it.state.guest }?.link
            link?.send(frame)
            link != null
        }
        LinkHooks.tileStatus = {
            links.selected?.takeIf { it.connected && !it.state.guest }?.let { TileStatus(it.name) }
        }
        LinkHooks.selectedState = { links.selected?.takeIf { it.connected }?.state }
        apps.events =
            AppLinks.Events { laptop, token ->
                if (laptop === selected) {
                    if (token == null) appList?.listChanged() else appList?.iconArrived(token)
                }
            }
        if (retained != null) {
            settingsReturn = retained.settingsReturn
            // Or a rotation on a page opened from Settings sends back to the feature screen, which needs the link.
            childFrom = retained.childFrom
            ownPage = retained.ownPage
            settingsFromControls = retained.settingsFromControls
            searches.putAll(retained.searches)
            ui.scrolled.putAll(retained.scrolled)
            // And a rotation on Devices opened from Settings keeps Back going to Settings.
            devicesFromSettings = retained.devicesFromSettings
            dialsHidden = retained.dialsHidden
            mediaHidden = retained.mediaHidden
            mediaFromFocus = retained.mediaFromFocus
            annotating = retained.annotating
            annotateStrokes = retained.annotateStrokes
            // Or a rotation on Reconnecting forgets the screen to go back to, and returns to the surface instead.
            resumeScreen = retained.resumeScreen
            // Carried over, or the readout would stand blank after a rotation and then restart from one sample.
            picker.setRtt(selected?.rtt?.median() ?: Double.NaN)
        }
        val opening = openingDue(retained != null, settings.openingVersion, getString(R.string.app_version))
        if (opening) holdSplash()
        goTo(
            when {
                opening -> Screen.OPENING
                !settings.onboarded -> Screen.ONBOARDING
                retained != null -> retained.screen
                else -> Screen.PAIRING
            },
        )
        retained?.controlsWish?.let(::awaitControls)
        ThemeReveal.play(this, root)
    }

    /** Keeps the Android 12 launch screen up for its whole pop (760 ms, themes.xml), only on the opening's open. */
    private fun holdSplash() {
        // The launch screen and its logo pop are Android 12's; before that there is nothing to hold.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val decor = window.decorView
        val until = SystemClock.uptimeMillis() + SPLASH_MS
        decor.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (SystemClock.uptimeMillis() < until) return false
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
        decor.postDelayed({ decor.invalidate() }, SPLASH_MS)
    }

    override fun onRetainNonConfigurationInstance(): Any =
        Retained(
            manager,
            clipboard,
            apps,
            screen,
            settingsReturn,
            resumeScreen,
            childFrom,
            ownPage,
            settingsFromControls,
            searches,
            ui.scrolled,
            devicesFromSettings,
            dialsHidden,
            mediaHidden,
            mediaFromFocus,
            annotating,
            annotateStrokes,
            controlsWish,
        )

    override fun onStart() {
        super.onStart()
        afterStart()
        openControlPage()
    }

    override fun onResume() {
        super.onResume()
        Consents.returned()
        // Android 9 has no "top resumed": only one activity is resumed at a time there, so resume and pause say it.
        // Posted, so that a relaunch under a question, which resumes and pauses at once, never counts as on top.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) main.post(resumedOnTop)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Already in front, so no onStart follows; else onStart does it.
        if (started) openControlPage()
        // Not on top yet: onTopResumedActivityChanged opens it then.
        if (onTop) openBrightnessPage()
    }

    // The brightness notice's button. Once, as the switch below. Only while on top: asked for earlier, the return to
    // Edgepad's own screen would count as the answer and let the laptop onto Android's page.
    private fun openBrightnessPage() {
        if (!intent.getBooleanExtra(EXTRA_OPEN_BRIGHTNESS, false)) return
        intent.removeExtra(EXTRA_OPEN_BRIGHTNESS)
        val page = Intent(SystemSettings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", packageName, null))
        try {
            Consents.systemAsked(SystemSettings.ACTION_MANAGE_WRITE_SETTINGS)
            startActivity(page)
        } catch (e: ActivityNotFoundException) {
            Log.w("Edgepad", "No page for system settings on this phone", e)
            Consents.systemAnswered(SystemSettings.ACTION_MANAGE_WRITE_SETTINGS)
        }
    }

    // The share notification's way to the switch. Once: a rebuild must not jump there again.
    private fun openControlPage() {
        if (!intent.getBooleanExtra(EXTRA_OPEN_CONTROL, false)) return
        intent.removeExtra(EXTRA_OPEN_CONTROL)
        openSettings(page = Screen.SETTINGS)
        openSettingsPage(Screen.SETTINGS_SHARING)
    }

    /** Not over the guide: a first-time user has not been told yet that the app ever goes online. */
    internal fun checkForUpdateIfDue() {
        val sinceCheck = System.currentTimeMillis() - settings.lastUpdateCheck
        val due = settings.autoUpdateCheck && sinceCheck >= Updates.CHECK_EVERY_MS
        if (!inIntro() && due && resources.getBoolean(R.bool.updater_enabled)) checkForUpdate()
    }

    override fun onPause() {
        super.onPause()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            main.removeCallbacks(resumedOnTop)
            topChanged(false)
        }
        gamepad?.stopTurning()
        // The camera runs only while the scanner is on screen and the app is in front.
        scanner?.close()
        scanner = null
    }

    override fun onStop() {
        super.onStop()
        afterStop()
    }

    private var onTop = false

    // A relaunch under a system question resumes, but is never on top, so this is what says the question went.
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        topChanged(isTopResumedActivity)
    }

    private val main = Handler(Looper.getMainLooper())
    private val resumedOnTop = Runnable { topChanged(true) }

    private fun topChanged(isTopResumedActivity: Boolean) {
        Consents.onTop(isTopResumedActivity)
        onTop = isTopResumedActivity
        if (isTopResumedActivity) openBrightnessPage()
    }

    // A copy made in another app is readable only once this window has focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) pageWindow = WeakReference(window.decorView)
            Consents.returned()
            window.hideBars()
            clipboard.bridge.focused()
        }
    }

    // A finger on the page ends a grow into or out of a tile at once, and drops the popup still to open.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            cancelReopen()
            Carry.endGrow()
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        dropControlsAhead()
    }

    override fun onDestroy() {
        super.onDestroy()
        afterDestroy()
    }

    /**
     * Lets go of every key, button and stick a finger is holding on the screen, by handing the screen the
     * cancel a finger taken away mid-press produces. The platform usually sends one itself when the app loses
     * the screen; this does not rely on it. Before 3.2 it did not matter, because the link closed on the spot
     * and the laptop let go of everything with it. A link kept through a detour would instead leave a held
     * key repeating on the laptop for as long as the detour lasted.
     */
    internal fun releaseHeldInput() {
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        window.decorView.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    // Before Android 16 the back key still arrives here; from 16 it goes to the callback in updateBack().
    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent?,
    ): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && systemBack()) return true
        // The volume keys turn slides on the Presenter screen alone; everywhere else they keep the system's job.
        val volume = keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (screen == Screen.PRESENTER && volume && settings.presenterVolumeKeys) {
            if (event?.repeatCount == 0) presenter?.step(if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent?,
    ): Boolean {
        val volume = keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        return (screen == Screen.PRESENTER && volume && settings.presenterVolumeKeys) || super.onKeyUp(keyCode, event)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // An ask turned away because another is still up comes back empty: it ends its own, and the other stands.
        Consents.systemAnswered(requestCode)
        if (requestCode >= StreamAsks.FIRST_CODE) {
            sharePermissionAnswered(requestCode, grantResults)
        } else {
            permissionsResult(requestCode, grantResults)
        }
    }

    @Deprecated("The platform result API; the app has no library that wraps it.")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        Consents.systemAnswered(requestCode)
        if (requestCode >= StreamAsks.FIRST_CODE) {
            captureAnswered(requestCode, resultCode, data)
        } else {
            activityResult(requestCode, resultCode, data)
        }
    }

    override fun onConnecting(laptop: Laptop) {
        linkConnecting(laptop)
    }

    override fun onConnected(laptop: Laptop) {
        linkConnected(laptop)
    }

    // The row says it is waiting; a second copy under the list would only repeat it.
    override fun onAwaitingLaptop(laptop: Laptop) {
        refreshDevices()
    }

    override fun onPinRequest(laptop: Laptop) {
        linkPinRequest(laptop)
    }

    override fun onPairingCode(
        laptop: Laptop,
        code: Sas,
    ) {
        linkPairingCode(laptop)
    }

    override fun onPairingConfirm(laptop: Laptop) {
        linkPairingConfirm(laptop)
    }

    override fun onRoundTrip(
        laptop: Laptop,
        ms: Double,
    ) {
        linkRoundTrip(laptop)
    }

    override fun onFrame(
        laptop: Laptop,
        frame: Frame,
    ) {
        linkFrame(laptop, frame)
    }

    override fun onRemoteJoin(
        laptop: Laptop,
        accountId: String,
        laptopDev: String,
    ) {
        linkRemoteJoin(laptop, accountId, laptopDev)
    }

    override fun onClosed(
        laptop: Laptop,
        closure: LaptopLink.Closure,
    ) {
        linkClosed(laptop, closure)
    }

    override fun onDeselecting(laptop: Laptop) {
        linkDeselecting()
    }

    override fun onSelected(laptop: Laptop?) {
        linkSelected(laptop)
    }

    /**
     * Off the remembered list and the manager's, and a network laptop's pairing key with it: the next tap pairs afresh,
     * which is also the way out for a laptop that no longer knows this phone. Android's own Bluetooth pairing is not
     * ours to remove. If it was selected, the next connected laptop is, or none.
     */
    private fun forgetLaptop(
        laptops: List<Laptop>,
        keys: Set<String>,
    ) {
        saved = forgotten(saved, keys)
        laptops.forEach { manager.forget(it.id) }
        keys.forEach(RemoteStreams.asks::forgotten)
        keys.forEach(settings.sceneIcons::forget)
        dropPairingKeys(keys)
        syncService()
        refreshDevices()
    }

    internal companion object {
        const val GITHUB_URL = "https://github.com/akshit-bansal11/edgepad"
        const val DISCORD_URL = "https://discord.gg/3TmAEYzX5"

        /** The launch screen's pop, android:windowSplashScreenAnimationDuration in themes.xml. */
        const val SPLASH_MS = 760L

        /**
         * Screens that show a secret (the PIN, a pairing code) or a picture of the laptop, which the app switcher would
         * keep: FLAG_SECURE, and never carried.
         */
        val secure = setOf(Screen.PIN, Screen.PAIR_CODE, Screen.DISPLAY, Screen.SECOND_SCREEN, Screen.ANNOTATE)

        val immersive =
            setOf(
                Screen.SURFACE,
                Screen.KEYBOARD,
                Screen.GAMEPAD,
                Screen.CAPTURE,
                Screen.ANNOTATE,
                Screen.DISPLAY,
                Screen.SECOND_SCREEN,
                Screen.PRESENTER,
                Screen.OVERLAY_LAYOUT,
                Screen.GAMEPAD_LAYOUT,
                Screen.SHAPE_DRAW,
            )

        /** Drawn sideways whatever the phone is doing, because they are laid out for a wide screen and nothing else. */
        val alwaysSideways =
            setOf(
                Screen.KEYBOARD,
                Screen.GAMEPAD,
                Screen.GAMEPAD_LAYOUT,
                // The pad is the laptop's screen in its own shape, so it is widest sideways (5.4.0).
                Screen.ANNOTATE,
                // The laptop's screen is wider than tall.
                Screen.DISPLAY,
            )

        /** Pages that only read: they turn with the phone, whatever the Orientation setting says. */
        val followsPhone =
            setOf(
                Screen.OPENING,
                Screen.ONBOARDING,
                Screen.GUIDE,
                Screen.USES,
                Screen.LICENCES,
                Screen.PAIRING,
                Screen.SHARING,
                Screen.RECONNECTING,
                Screen.PIN,
                Screen.PAIR_CODE,
                // A monitor is held wide or upright, whichever the person likes.
                Screen.SECOND_SCREEN,
            )

        /** Settings and every screen under it: what a trip from another screen into its settings passes through. */
        val settingsHub =
            setOf(
                Screen.SETTINGS,
                Screen.SETTINGS_CONNECTION,
                Screen.SETTINGS_SHARING,
                Screen.SETTINGS_TRACKPAD,
                Screen.SETTINGS_DIALS,
                Screen.SETTINGS_CONTROLS,
                Screen.SETTINGS_KEYBOARD,
                Screen.SETTINGS_MACROS,
                Screen.SETTINGS_CAPTURE,
                Screen.SETTINGS_PRESENTER,
                Screen.SETTINGS_APPEARANCE,
                Screen.SETTINGS_HELP,
                Screen.SETTINGS_ABOUT,
                Screen.ACCESSIBILITY,
                Screen.GESTURES,
                Screen.SHAPES,
                Screen.SHAPE_DRAW,
                Screen.CORNERS,
                Screen.DIAL_FEEL,
                Screen.PROFILES,
                Screen.OVERLAYS,
                Screen.OVERLAY_LAYOUT,
                Screen.GAMEPAD_LAYOUT,
                Screen.GUIDE,
                Screen.USES,
                Screen.LICENCES,
            )

        /** Arriving at any of these forgets what opened the last screen under Settings. */
        val tripStarts =
            setOf(
                Screen.SETTINGS,
                Screen.SURFACE,
                Screen.KEYBOARD,
                Screen.GAMEPAD,
                Screen.MACROS,
                Screen.PAIRING,
            )

        /** The control screens a dropped link returns to; Annotate is not here because the laptop ends that session. */
        val RESUMABLE =
            setOf(
                Screen.KEYBOARD,
                Screen.GAMEPAD,
                Screen.MACROS,
                Screen.CAPTURE,
                Screen.DISPLAY,
                Screen.SECOND_SCREEN,
                Screen.SYSTEM,
                Screen.DEVELOPER,
                Screen.POWER,
            )

        /** The screens built on one laptop's state and sending to it: a change of selection rebuilds them. */
        val laptopScreens =
            setOf(
                Screen.SURFACE,
                Screen.KEYBOARD,
                Screen.GAMEPAD,
                Screen.MACROS,
                Screen.CAPTURE,
                Screen.ANNOTATE,
                Screen.DISPLAY,
                Screen.SECOND_SCREEN,
                Screen.PRESENTER,
                Screen.SYSTEM,
                Screen.DEVELOPER,
                Screen.POWER,
            )

        /** What a laptop names when it can answer DASH_WATCH: one of these, or the phone never sends it. */
        val DASH_FEATURES = setOf(Feature.STATS, Feature.NETINFO, Feature.CLAUDE, Feature.CODEX)

        const val REQUEST_BLUETOOTH = 1
        const val REQUEST_IMAGE = 2
        const val REQUEST_LOCAL_NETWORK = 3
        const val REQUEST_NOTIFICATIONS = 4
        const val REQUEST_FILE = 5
        const val REQUEST_CAMERA = 6
        const val REQUEST_SPEECH = 7
        const val REQUEST_FOLDER = 8
        const val REQUEST_HID = 9
        const val REQUEST_DISCOVERABLE = 10
        const val REQUEST_REMOTE_CAMERA = 14

        /** Most files one pick queues. */
        const val MAX_FILES = 100

        /** How often the Devices list looks again for laptops on the network while it is showing. */
        const val SCAN_EVERY_MS = 10_000L

        /**
         * The screens that show the round trip live: Devices, beside the connected laptop, and Settings, in its
         * status card. Everywhere else a ping only has to prove the link is still there.
         */
        val showsRtt = setOf(Screen.PAIRING, Screen.SETTINGS)

        /** How long a link outlives the app leaving the screen: a trip to the picker, a glance at the lock screen. */
        const val LINGER_MS = 30_000L

        /** How often a linger that found a share still going looks again. */
        const val SHARE_RECHECK_MS = 5_000L
        const val TICK_MS = 1_000L

        const val MILLIS_PER_SECOND = 1_000L

        /** AND-A-18: the window in which a second back on the surface leaves it for Devices. */
        const val BACK_AGAIN_MS = 2_000L

        /** The surface settles on screen before the what's-new sheet opens over it. */
        const val WHATS_NEW_DELAY_MS = 600L

        const val SECONDS_PER_MINUTE = 60

        /**
         * The largest background image accepted. A phone camera's photo is a few megabytes and a panorama
         * perhaps twenty; past this it is a file that happens to be an image, and it would be decoded, sampled
         * down to the screen and kept, all for a picture the size of the phone.
         */
        const val MAX_IMAGE_MB = 50
        const val BYTES_PER_MB = 1024L * 1024L

        /** The half-copied image, beside the real one until it is whole. */
        const val PART_SUFFIX = ".part"
    }
}
