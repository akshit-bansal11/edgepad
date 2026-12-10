package me.akshitbansal.edgepad

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import me.akshitbansal.edgepad.link.migrateSaved
import me.akshitbansal.edgepad.screens.ControlsPlan
import me.akshitbansal.edgepad.screens.FnMode
import me.akshitbansal.edgepad.screens.KeyboardSize
import me.akshitbansal.edgepad.surface.ClockHours
import me.akshitbansal.edgepad.surface.CornerSlots
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.Gesture
import me.akshitbansal.edgepad.surface.GestureAction
import me.akshitbansal.edgepad.surface.KeyValues
import me.akshitbansal.edgepad.surface.LookCodec
import me.akshitbansal.edgepad.surface.MediaPiece
import me.akshitbansal.edgepad.surface.NO_DIAL
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayCatalogue
import me.akshitbansal.edgepad.surface.OverlayFont
import me.akshitbansal.edgepad.surface.OverlayKeys
import me.akshitbansal.edgepad.surface.OverlayLayout
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayLookMigration
import me.akshitbansal.edgepad.surface.OverlayRules
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.Profile
import me.akshitbansal.edgepad.surface.Seek
import me.akshitbansal.edgepad.surface.Strokes
import me.akshitbansal.edgepad.surface.SurfaceWidget
import me.akshitbansal.edgepad.surface.resolveStoredDial
import java.io.File
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Everything the app remembers between launches. The theme is applied through the system's own per-app night
 * mode; [theme] only remembers which of the three was chosen, since the system offers no way to read it back.
 */
class Settings(
    context: Context,
) {
    /** What fills the control surface behind everything else. */
    enum class Background { THEME, COLOR, GRADIENT, IMAGE }

    /** A repeating pattern drawn over the background. */
    enum class Pattern { NONE, SQUARES, DOTS, CHECKER }

    /** The Theme setting: follow the phone, or always one of the two. */
    enum class Theme { SYSTEM, DARK, LIGHT }

    private val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private val prefValues =
        object : KeyValues {
            override fun has(k: String): Boolean = prefs.contains(k)

            override fun int(
                k: String,
                d: Int,
            ): Int = prefs.getInt(k, d)

            override fun float(
                k: String,
                d: Float,
            ): Float = prefs.getFloat(k, d)
        }

    /** Where an imported background image is kept; absent until one has been imported. */
    val backgroundImage: File = File(context.filesDir, IMAGE_FILE)

    init {
        // Both orientations shared one media layout until 2.3.0. Landscape starts as a copy of it, so an
        // update moves nothing.
        if (!prefs.contains(LANDSCAPE + KEY_MEDIA_SCALE)) {
            val edit = prefs.edit()
            edit.putFloat(LANDSCAPE + KEY_MEDIA_SCALE, prefs.getFloat(KEY_MEDIA_SCALE, OverlayRules.DEFAULT_SCALE))
            for (piece in MediaPiece.entries) {
                for (key in listOf(pieceKey(piece, "x"), pieceKey(piece, "y"))) {
                    if (prefs.contains(key)) edit.putFloat(LANDSCAPE + key, prefs.getFloat(key, 0f))
                }
            }
            edit.apply()
        }
        // The media size was one number for all media pieces; each piece now has its own. The old keys stay.
        if (!prefs.getBoolean(KEY_OVERLAYS_MIGRATED, false)) {
            val edit = prefs.edit()
            val sizes = OverlayRules.migratedScales(prefs::contains) { prefs.getFloat(it, OverlayRules.DEFAULT_SCALE) }
            for ((key, scale) in sizes) edit.putFloat(key, scale)
            edit.putBoolean(KEY_OVERLAYS_MIGRATED, true).apply()
        }
        // The overlay style lists were rebuilt; each stored old style moves to the new style that looks the same.
        if (!prefs.contains(OverlayLookMigration.FLAG)) {
            val edit = prefs.edit()
            val looks = OverlayLookMigration.plan(prefs::contains, prefs::getInt, DateFormat.is24HourFormat(context))
            for ((key, value) in looks) {
                when (value) {
                    is Int -> edit.putInt(key, value)
                    is Float -> edit.putFloat(key, value)
                    is Boolean -> edit.putBoolean(key, value)
                    else -> edit.remove(key)
                }
            }
            edit.apply()
        }
        // Stay connected and Share clipboard used to come on by themselves; they are asked for now and start off.
        // An install that already used the app keeps what it had, which for a key never written was on.
        if (!prefs.contains(KEY_SHARING_ASKED) && prefs.getBoolean("onboarded", false)) {
            val edit = prefs.edit().putBoolean(KEY_SHARING_ASKED, true)
            for (key in listOf("stayConnected", "clipboardSync")) {
                if (!prefs.contains(key)) edit.putBoolean(key, true)
            }
            edit.apply()
        }
        // One remembered laptop until the phone could hold several. One edit, so neither key changes without the other.
        prefs.getString(KEY_LAPTOP, null)?.let { old ->
            prefs
                .edit()
                .putString(KEY_SAVED_LAPTOPS, migrateSaved(savedLaptops, old))
                .remove(KEY_LAPTOP)
                .apply()
        }
    }

    /** The laptops to remember, in the text [me.akshitbansal.edgepad.link.encodeSaved] writes; the first was active. */
    var savedLaptops: String
        get() = prefs.getString(KEY_SAVED_LAPTOPS, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SAVED_LAPTOPS, value).apply()

    /**
     * The shapes the user has drawn and what each one runs, in the text [me.akshitbansal.edgepad.surface.Shapes]
     * encodes. Kept as one string rather than a key per shape because the whole set is read and written
     * together, the way the gamepad's layout is, and because a half-saved set is worse than none.
     */
    var shapes: String
        get() = prefs.getString(KEY_SHAPES, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SHAPES, value).apply()

    /**
     * Whether the laptop is asked which app is in front, so the dials and gestures can follow it. On by default since
     * 5.2.0, so automatic profiles work without setup (owner, 2026-11-27); a stored "off" is kept.
     */
    var profilesOn by flag("profilesOn", true)

    /** Whether the dials follow the kind of app in front when it has no profile of its own; needs [profilesOn]. */
    var autoProfiles by flag("autoProfiles", true)

    /** The automatic profiles in the text [me.akshitbansal.edgepad.surface.Profiles] encodes, keyed by kind token. */
    var autoProfilesRaw: String
        get() = prefs.getString(KEY_AUTO_PROFILES, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_AUTO_PROFILES, value).apply()

    /** The per-app profiles in the text [me.akshitbansal.edgepad.surface.Profiles] encodes, as [shapes] is. */
    var profiles: String
        get() = prefs.getString(KEY_PROFILES, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PROFILES, value).apply()

    /**
     * The profile of the app in front, while the surface is showing and [profilesOn]; never stored. Set, it wins over
     * the stored corners and gestures below. Null everywhere else, so the settings pages always edit the defaults.
     */
    var activeProfile: Profile? = null

    var onboarded by flag("onboarded", false)

    /** Not now was said to the Devices notice about Nearby devices, so a Bluetooth-only user is not shown it again. */
    var localNetworkHintDismissed by flag("localNetworkHintDismissed", false)

    /** The one short screen after the first connection, about Share clipboard and Stay connected, was answered. */
    var sharingAsked by flag(KEY_SHARING_ASKED, false)

    /**
     * Two dials a corner, one on each edge it joins, in place of one. It only chooses which keys are read:
     * the `corner.*` keys are never written by the toggle, so turning it off gives back the unsplit surface.
     */
    var splitCorners by flag("splitCorners", false)

    /** Connect to the remembered laptops when the app opens, and retry after a dropped link. */
    var reconnect by flag("reconnect", true)

    /**
     * Keep the links up while the app is minimized, through a foreground service and its notification. Off, they close
     * after a short linger once the app leaves the screen, as before the service existed.
     */
    var stayConnected by flag("stayConnected", false)

    /** Every buzz in the app (the Accessibility page); [Haptics.on] mirrors it. */
    var haptics by flag("haptics", true)

    /** A tick on taps, buttons and dial steps at the Media volume (the Accessibility page); [Sounds.on] mirrors it. */
    var sounds by flag("sounds", false)

    /** Remove animations: nothing in the app moves; MainActivity mirrors it into [Motion.removed]. */
    var removeAnimations by flag("reduceMotion", false)

    init {
        Sounds.on = sounds
        Haptics.on = haptics
    }

    /** Share the clipboard with the selected laptop, when it offers to. Each laptop's own switch must be on too. */
    var clipboardSync by flag("clipboardSync", false)

    /** Forward the laptop's notifications to this phone, when the laptop offers to. */
    var notifyForward by flag("notifyForward", false)

    /** Round volume, brightness and mic to a multiple of 5 when the finger lifts. */
    var snap by flag("snap", false)

    /** Content follows the fingers, as on Windows' own touchpads; off scrolls the other way. */
    var naturalScroll by flag("naturalScroll", true)

    /**
     * One finger held still draws a shape instead of dragging (Settings > Trackpad > One-finger hold). Off by default,
     * for everyone: a hold drags (owner, 2026-12-02). Stored values are kept as they are, so a user who turned it on
     * keeps it on. Tap, then press and hold drags in both modes. It does nothing until a shape is drawn.
     */
    var shapeHold by flag("shapeHold", false)

    /** The Presenter screen turns slides with the volume keys; off leaves them to the system there too. */
    var presenterVolumeKeys by flag("presenterVolumeKeys", true)

    /** Gesture hints on the trackpad. Off by default (owner, 2026-11-18); Settings turns them on. */
    var hints by flag("hints", false)

    /** Issue #56: the surface goes black and dims the window when left idle, so nothing static burns into an OLED. */
    var blackout by flag("blackout", false)

    /** Tilting the phone moves the pointer while a finger rests on the trackpad. Read only then, and only if on. */
    var airMouse by flag("airMouse", false)

    /** Pointer travel per turn of the phone, as a multiple of the base rate. */
    var airSensitivity by bounded(
        KEY_AIR_SENSITIVITY,
        DEFAULT_AIR_SENSITIVITY,
        MIN_AIR_SENSITIVITY,
        MAX_AIR_SENSITIVITY,
    )

    /** The turn rate, in radians a second, under which the phone counts as still. */
    var airDeadZone by bounded(KEY_AIR_DEAD_ZONE, DEFAULT_AIR_DEAD_ZONE, MIN_AIR_DEAD_ZONE, MAX_AIR_DEAD_ZONE)

    /** The corner dials drawn over other apps while this one is away. Needs the draw-over-apps permission. */
    var floatingDials by flag("floatingDials", false)

    /** Bit per trackpad hint already earned by using the gesture (see HintFade); switching hints on again clears it. */
    var hintsSeen by pref({ prefs.getInt("hintsSeen", 0) }) { putInt("hintsSeen", it) }

    /**
     * Macro buttons carry their name under the picture. Off shows the picture alone, which is roomier and
     * reads faster once the grid is familiar; a slot the laptop sent no picture for keeps its name either
     * way, because the alternative is a blank button.
     */
    var macroLabels by flag("macroLabels", true)

    /** How much of the room a macro tile gives its picture the picture fills, from 0.4 to 1. */
    var macroIconZoom by bounded(KEY_MACRO_ICON_ZOOM, DEFAULT_ICON_ZOOM, MIN_ICON_ZOOM, MAX_ICON_ZOOM)

    /**
     * Captures go to this phone's gallery rather than staying where the laptop's own tool saved them. Set on the
     * Capture screen and sent to the laptop on every connection.
     */
    var captureToPhone by flag("captureToPhone", false)

    /** The pen's colour on the Annotate and Sign surface, 0xRRGGBB: one of the eight stock colours or a picked one. */
    var penRgb by pref({ prefs.getInt(KEY_PEN_RGB, Strokes.DEFAULT_RGB) and PEN_RGB_MASK }) {
        putInt(KEY_PEN_RGB, it and PEN_RGB_MASK)
    }

    /** The pen's width on the wire's scale, as [me.akshitbansal.edgepad.protocol.ControlId.PEN_WIDTH] sends it. */
    var penWidth by pref({ prefs.getInt(KEY_PEN_WIDTH, Strokes.DEFAULT_WIDTH).coerceIn(PEN_WIDTHS) }) {
        putInt(KEY_PEN_WIDTH, it.coerceIn(PEN_WIDTHS))
    }

    /**
     * The laser's size on the wire's PEN_WIDTH scale, for the Presenter and Annotate: one of [LaserSizes.STEPS]. A
     * saved Small, Medium or Large (10, 15, 20) reads as step 2, 3 or 4; any other old save as the nearest step.
     */
    var laserSize by pref({ LaserSizes.nearest(prefs.getInt(KEY_LASER_SIZE, LaserSizes.DEFAULT)) }) {
        putInt(KEY_LASER_SIZE, LaserSizes.nearest(it))
    }

    /** The Presenter laser leaves a short red trail behind the dot. */
    var laserTrail by flag("laserTrail", false)

    /** Whether the one-time tip [key] has been shown; see [TipCard][me.akshitbansal.edgepad.screens.TipCard]. */
    fun tipSeen(key: String): Boolean = prefs.getBoolean(TIP_PREFIX + key, false)

    /** Marks the tip [key] seen, for good. */
    fun setTipSeen(key: String) = prefs.edit().putBoolean(TIP_PREFIX + key, true).apply()

    /** The pen's opacity in percent, as [me.akshitbansal.edgepad.protocol.ControlId.PEN_OPACITY] sends it. */
    var penOpacity by pref({ prefs.getInt(KEY_PEN_OPACITY, Strokes.DEFAULT_OPACITY).coerceIn(PEN_OPACITIES) }) {
        putInt(KEY_PEN_OPACITY, it.coerceIn(PEN_OPACITIES))
    }

    /** Ask GitHub once a day, as the app opens, whether a newer release exists. */
    var autoUpdateCheck by flag("autoUpdateCheck", true)

    /** When GitHub last answered, in milliseconds since the epoch; 0 before it ever has. */
    var lastUpdateCheck by pref({ prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L) }) { putLong(KEY_LAST_UPDATE_CHECK, it) }

    /**
     * Why the last update did not go in, kept until the next try: 0 for nothing amiss, -1 for a download that failed,
     * else the status the system's installer gave.
     */
    var updateFailure by pref({ prefs.getInt(KEY_UPDATE_FAILURE, 0) }) { putInt(KEY_UPDATE_FAILURE, it) }

    /** The version this phone last showed the "Updated to" note for; empty on a first install. */
    var seenVersion by pref({ prefs.getString(KEY_SEEN_VERSION, "").orEmpty() }) { putString(KEY_SEEN_VERSION, it) }

    /** The version the What's new sheet was last opened for; set at once on a first install, which has nothing new. */
    var whatsNewVersion by pref({ prefs.getString(KEY_WHATS_NEW, "").orEmpty() }) { putString(KEY_WHATS_NEW, it) }

    /** The version the opening screen was last shown for; empty before the first launch. */
    var openingVersion by pref({ prefs.getString(KEY_OPENING, "").orEmpty() }) { putString(KEY_OPENING, it) }

    /** The newest release the last answer named, such as "3.2.1"; empty before any answer. */
    var latestVersion by pref({ prefs.getString(KEY_LATEST_VERSION, "").orEmpty() }) {
        putString(KEY_LATEST_VERSION, it)
    }

    /**
     * How large the on-screen keyboard draws its key labels, as a multiple of the base size. A ceiling the
     * keyboard may lower, never raise: a label that would not fit inside its key is drawn smaller instead.
     */
    var keyTextScale by bounded(KEY_KEY_TEXT_SCALE, DEFAULT_KEY_TEXT_SCALE, MIN_KEY_TEXT_SCALE, MAX_KEY_TEXT_SCALE)

    /** Which of the six boards the keyboard draws. */
    var keyboardSize: KeyboardSize
        get() = enum(KEY_KEYBOARD_SIZE, DEFAULT_KEYBOARD_SIZE)
        set(value) = prefs.edit().putString(KEY_KEYBOARD_SIZE, value.name).apply()

    /** Whether the top row does what is printed on it, with Fn for F1 to F12, or the reverse. */
    var functionKeys: FnMode
        get() = enum(KEY_FUNCTION_KEYS, DEFAULT_FUNCTION_KEYS)
        set(value) = prefs.edit().putString(KEY_FUNCTION_KEYS, value.name).apply()

    /**
     * Held sideways on every screen except the keyboard, the gamepad and its layout editor, which are always
     * sideways. Before 4.0 this setting held only the control surface and the media layout editor, and the
     * rest of the app followed the phone; now it is the app's orientation, not just the pad's.
     */
    var landscape by flag("landscape", false)

    /** The guide as one scrolling page rather than steps. */
    var guideScroll by flag("guideScroll", false)

    /**
     * The last Developer-mode state a laptop reported (its FEATURES); a cache for when no laptop is connected, never
     * written from a tap.
     */
    var developerMode by flag("developerMode", false)

    /** Half a corner ruler's length along the edge, in dp. */
    var dialLength by bounded(KEY_DIAL_LENGTH, DEFAULT_DIAL_LENGTH, MIN_DIAL_LENGTH, MAX_DIAL_LENGTH)

    /** How tall the ticks stand, as a multiple of the base height. */
    var dialHeight by bounded(KEY_DIAL_HEIGHT, DEFAULT_DIAL_HEIGHT, MIN_DIAL_HEIGHT, MAX_DIAL_HEIGHT)

    /** How much a dial moves per dp of slide, as a multiple of the base rate. The fallback for every corner. */
    var sensitivity by bounded(KEY_SENSITIVITY, DEFAULT_SENSITIVITY, MIN_SENSITIVITY, MAX_SENSITIVITY)

    /** How far the laptop's pointer travels per unit of finger travel, as a multiple of the base rate. */
    var pointerSpeed by bounded(KEY_POINTER_SPEED, DEFAULT_SPEED, MIN_SPEED, MAX_SPEED)

    /** How much wheel one dp of two-finger drag is worth, as a multiple of the base rate. */
    var scrollSpeed by bounded(KEY_SCROLL_SPEED, DEFAULT_SPEED, MIN_SPEED, MAX_SPEED)

    /** The colour every control is drawn in, or null for whatever reads on the background. */
    var controlColor: Int?
        get() = if (prefs.contains(KEY_CONTROL_COLOR)) prefs.getInt(KEY_CONTROL_COLOR, 0) else null
        set(value) {
            val edit = prefs.edit()
            if (value == null) edit.remove(KEY_CONTROL_COLOR) else edit.putInt(KEY_CONTROL_COLOR, value)
            edit.apply()
        }

    var background: Background
        get() = enum(KEY_BACKGROUND, Background.THEME)
        set(value) = prefs.edit().putString(KEY_BACKGROUND, value.name).apply()

    var backgroundColor by color(KEY_BACKGROUND_COLOR, DEFAULT_BACKGROUND)

    /** Whether the imported background image is mostly dark, measured when it was decoded. */
    var backgroundImageDark by flag(KEY_BACKGROUND_IMAGE_DARK, false)

    /** The second colour of a gradient; the first is [backgroundColor]. */
    var gradientEnd by color(KEY_GRADIENT_END, DEFAULT_GRADIENT_END)

    /** The gradient's direction in degrees: 0 left to right, 90 top to bottom. */
    var gradientAngle by bounded(KEY_GRADIENT_ANGLE, DEFAULT_GRADIENT_ANGLE, 0f, MAX_ANGLE)

    var pattern: Pattern
        get() = enum(KEY_PATTERN, Pattern.SQUARES)
        set(value) = prefs.edit().putString(KEY_PATTERN, value.name).apply()

    /** The last Theme chosen, or null before 3.2, whose Dark and Light were set without being written down. */
    var theme: Theme?
        get() = prefs.getString(KEY_THEME, null)?.let { name -> Theme.entries.firstOrNull { it.name == name } }
        set(value) = prefs.edit().putString(KEY_THEME, value?.name).apply()

    /** Whether the skip buttons jump by seconds, with a laptop that can seek; off, they change track. */
    var seekBySeconds: Boolean
        get() = prefs.getBoolean("seekBySeconds", false)
        set(value) = prefs.edit().putBoolean("seekBySeconds", value).apply()

    /** Seconds the skip-back button jumps, with a laptop that can seek. */
    var seekBack: Int
        get() = Seek.stepped(prefs.getInt("seekBack", Seek.DEFAULT_BACK))
        set(value) = prefs.edit().putInt("seekBack", Seek.stepped(value)).apply()

    /** Seconds the skip-forward button jumps, with a laptop that can seek. */
    var seekForward: Int
        get() = Seek.stepped(prefs.getInt("seekForward", Seek.DEFAULT_FORWARD))
        set(value) = prefs.edit().putInt("seekForward", Seek.stepped(value)).apply()

    /** The pattern's cell size, in dp. */
    var patternSize by bounded(KEY_PATTERN_SIZE, DEFAULT_PATTERN_SIZE, MIN_PATTERN_SIZE, MAX_PATTERN_SIZE)

    var patternColor by color(KEY_PATTERN_COLOR, DEFAULT_PATTERN_COLOR)

    /** The pattern's opacity, 0 to 1. */
    var patternOpacity by bounded(KEY_PATTERN_OPACITY, DEFAULT_PATTERN_OPACITY, 0f, 1f)

    /** The dial in [corner] (0 top-left, clockwise), or null for none. */
    fun corner(corner: Int): DialKind? {
        val stored =
            resolveStoredDial(prefs.getString("corner.$corner", null)) {
                DialKind.entries.firstOrNull { it.defaultCorner == corner }
            }
        // A profile that sets no dial in this corner says so with null, so null must not fall through to the default.
        val profile = activeProfile ?: return stored
        return profile.corner(corner, stored)
    }

    fun setCorner(
        corner: Int,
        kind: DialKind?,
    ) {
        prefs.edit().putString("corner.$corner", kind?.name ?: NONE).apply()
    }

    /**
     * The dial in [slot] (two a corner, see [CornerSlots]), or null for none. A slot never set takes what its
     * corner holds if it is the corner's inherited half, so splitting changes nothing until a slot is picked;
     * the other half starts empty.
     */
    fun slot(slot: Int): DialKind? =
        resolveStoredDial(prefs.getString("slot.$slot", null)) {
            CornerSlots.fallbackFor(slot)?.let { corner(it) }
        }

    fun setSlot(
        slot: Int,
        kind: DialKind?,
    ) {
        prefs.edit().putString("slot.$slot", kind?.name ?: NONE).apply()
    }

    /**
     * Before the first switch to eight dials: stores the eight slots [CornerSlots.seed] gives, so the four dials
     * already placed stay and the four new edges hold the first unused dials. Never again once any slot is stored,
     * so each layout comes back as it was left, and a phone already in eight dials keeps what it has.
     */
    fun seedSlotsOnce() {
        if (prefs.all.keys.any { it.startsWith("slot.") }) return
        // The stored corners, never an app profile's: one may be in force while the Corners page is open.
        val held = activeProfile
        activeProfile = null
        val stored = (0 until Perimeter.CORNERS).map { corner(it) }
        activeProfile = held
        CornerSlots.seed(stored, DialKind.entries).forEachIndexed { slot, kind -> setSlot(slot, kind) }
    }

    /**
     * Whether Dial feel lists a speed for each dial. Until it is stored, on when any dial already has a speed of its
     * own. Off only hides the list; the stored speeds stay.
     */
    var eachDialSpeed: Boolean
        get() = prefs.getBoolean(KEY_EACH_DIAL_SPEED, DialKind.entries.any { hasOwnSensitivity(it) })
        set(value) = prefs.edit().putBoolean(KEY_EACH_DIAL_SPEED, value).apply()

    /**
     * The order a deck ([deck] names which) shows its tiles in, as the keys DeckLayout.keys gives them.
     * Joined by newlines: a macro's name cannot hold a control character, so no key can hold one.
     */
    fun deckOrder(deck: String): List<String> =
        prefs.getString("deck.$deck.order", null)?.split('\n')?.filter { it.isNotEmpty() } ?: emptyList()

    fun setDeckOrder(
        deck: String,
        keys: List<String>,
    ) {
        prefs.edit().putString("deck.$deck.order", keys.joinToString("\n")).apply()
    }

    /** The keys of the tiles the person hid from a deck, stored the same way as [deckOrder]. */
    fun deckHidden(deck: String): Set<String> {
        val stored = prefs.getString("deck.$deck.hidden", null) ?: return emptySet()
        return stored.split('\n').filter { it.isNotEmpty() }.toSet()
    }

    fun setDeckHidden(
        deck: String,
        keys: Set<String>,
    ) {
        prefs.edit().putString("deck.$deck.hidden", keys.joinToString("\n")).apply()
    }

    /**
     * How much of a Controls tile its picture fills, in percent. Before the slider the size was Small, Medium or
     * Large under [KEY_CONTROLS_ICON_SIZE]; a choice made then reads as 40, 50 or 65, until a new one is stored.
     */
    var controlsIconPercent: Int
        get() = prefs.getInt(KEY_CONTROLS_ICON_PERCENT, legacyIconPercent()).coerceIn(ControlsPlan.ICON_PERCENT)
        set(value) {
            prefs
                .edit()
                .putInt(KEY_CONTROLS_ICON_PERCENT, value.coerceIn(ControlsPlan.ICON_PERCENT))
                .remove(KEY_CONTROLS_ICON_SIZE)
                .apply()
        }

    private fun legacyIconPercent(): Int =
        when (prefs.getString(KEY_CONTROLS_ICON_SIZE, null)) {
            "SMALL" -> LEGACY_SMALL_PERCENT
            "LARGE" -> LEGACY_LARGE_PERCENT
            else -> ControlsPlan.DEFAULT_ICON_PERCENT
        }

    /** Whether the Controls popup's tiles carry their names. */
    var controlsLabels by flag("controlsLabels", true)

    /** How many tiles one page of the Controls popup shows; the rest continue on more pages. */
    var controlsPerPage: Int
        get() = prefs.getInt(KEY_CONTROLS_PER_PAGE, ControlsPlan.DEFAULT_PER_PAGE).coerceIn(ControlsPlan.PER_PAGE)
        set(value) {
            prefs.edit().putInt(KEY_CONTROLS_PER_PAGE, value.coerceIn(ControlsPlan.PER_PAGE)).apply()
        }

    /** How many rows a page of the Controls popup has: 0 lets the popup choose, 1 to 6 holds it. */
    var controlsRows: Int
        get() = prefs.getInt(KEY_CONTROLS_ROWS, 0).coerceIn(ControlsPlan.ROWS)
        set(value) {
            prefs.edit().putInt(KEY_CONTROLS_ROWS, value.coerceIn(ControlsPlan.ROWS)).apply()
        }

    /** How many macros one page of the macro screen shows; the rest of the laptop's continue on the next page. */
    var macrosPerPage: Int
        get() = prefs.getInt(KEY_MACROS_PER_PAGE, MAX_MACROS_PER_PAGE).coerceIn(PER_PAGE_RANGE)
        set(value) {
            prefs.edit().putInt(KEY_MACROS_PER_PAGE, value.coerceIn(PER_PAGE_RANGE)).apply()
        }

    /**
     * How many rows the macro grid has, or [AUTO_MACRO_ROWS] to let the screen pick whatever makes the biggest
     * buttons. Only a row count [DeckLayout.choices] offers for the current page size is used; anything else,
     * such as a value left over from a larger page size, reads as Auto.
     */
    var macroRows: Int
        get() = prefs.getInt(KEY_MACRO_ROWS, AUTO_MACRO_ROWS)
        set(value) {
            prefs.edit().putInt(KEY_MACRO_ROWS, value).apply()
        }

    /**
     * How fast [kind]'s ruler moves, as a multiple of the base rate. Volume wants a slower ruler than the
     * app switcher does, so each kind may override [sensitivity]; none does until the user sets one, and
     * clearing an override puts the kind back on the shared value rather than on a second default. With
     * [eachDialSpeed] off every dial turns at the shared value; the overrides stay stored for when it is on again.
     */
    fun sensitivityOf(kind: DialKind): Float {
        val speed = if (eachDialSpeed) prefs.getFloat(sensitivityKey(kind), sensitivity) else sensitivity
        return speed.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY)
    }

    fun setSensitivityOf(
        kind: DialKind,
        value: Float?,
    ) {
        val edit = prefs.edit()
        val key = sensitivityKey(kind)
        if (value == null) edit.remove(key) else edit.putFloat(key, value.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY))
        edit.apply()
    }

    /** True when [kind] has a sensitivity of its own rather than following [sensitivity]. */
    fun hasOwnSensitivity(kind: DialKind): Boolean = prefs.contains(sensitivityKey(kind))

    private fun sensitivityKey(kind: DialKind): String = "sensitivity.${kind.name}"

    /**
     * Whether a slide raises a dial by the same plain rule on every edge (right or up raises) rather than by following
     * the edge clockwise, as a knob turns. Off is the way dials have always worked.
     */
    var simpleDials by flag("simpleDials", false)

    /** Whether [kind] runs against the direction [simpleDials] gives it. */
    fun reversedDial(kind: DialKind): Boolean = prefs.getBoolean(reverseKey(kind), false)

    fun setReversedDial(
        kind: DialKind,
        reversed: Boolean,
    ) {
        val edit = prefs.edit()
        if (reversed) edit.putBoolean(reverseKey(kind), true) else edit.remove(reverseKey(kind))
        edit.apply()
    }

    private fun reverseKey(kind: DialKind): String = "reverse.${kind.name}"

    fun gesture(gesture: Gesture): GestureAction {
        val name = prefs.getString("gesture.${gesture.name}", null)
        val stored = GestureAction.entries.firstOrNull { it.name == name } ?: gesture.default
        return activeProfile?.gesture(gesture, stored) ?: stored
    }

    fun setGesture(
        gesture: Gesture,
        action: GestureAction,
    ) {
        prefs.edit().putString("gesture.${gesture.name}", action.name).apply()
    }

    /**
     * Where a media piece sits, as fractions of the surface's width and height. Portrait and landscape each
     * keep their own layout, chosen by [landscape], because a spot that suits one rarely suits the other.
     */
    fun piece(piece: MediaPiece): Pair<Float, Float> {
        val defaultY = if (landscape) piece.landscapeY else piece.defaultY
        return prefs.getFloat(layoutKey(pieceKey(piece, "x")), piece.defaultX).coerceIn(0f, 1f) to
            prefs.getFloat(layoutKey(pieceKey(piece, "y")), defaultY).coerceIn(0f, 1f)
    }

    /** Moves [piece] in the current orientation's layout only. */
    fun setPiece(
        piece: MediaPiece,
        x: Float,
        y: Float,
    ) {
        prefs
            .edit()
            .putFloat(layoutKey(pieceKey(piece, "x")), x.coerceIn(0f, 1f))
            .putFloat(layoutKey(pieceKey(piece, "y")), y.coerceIn(0f, 1f))
            .apply()
    }

    /** Whether [piece] is drawn on the surface. On until switched off; shared by both orientations. */
    fun pieceOn(piece: MediaPiece): Boolean = prefs.getBoolean("piece.${piece.name}.on", true)

    fun setPieceOn(
        piece: MediaPiece,
        on: Boolean,
    ) {
        prefs.edit().putBoolean("piece.${piece.name}.on", on).apply()
    }

    /** Whether [o] is drawn on the surface, through its widget or piece switch. */
    fun overlayOn(o: Overlay): Boolean = o.widget?.let(::widgetOn) ?: pieceOn(checkNotNull(o.piece))

    fun setOverlayOn(
        o: Overlay,
        on: Boolean,
    ) {
        o.widget?.let { setWidgetOn(it, on) } ?: setPieceOn(checkNotNull(o.piece), on)
    }

    /** Whether [widget] is drawn behind the trackpad. Off until switched on. */
    fun widgetOn(widget: SurfaceWidget): Boolean = prefs.getBoolean(widgetKey(widget, "on"), false)

    fun setWidgetOn(
        widget: SurfaceWidget,
        on: Boolean,
    ) {
        prefs.edit().putBoolean(widgetKey(widget, "on"), on).apply()
    }

    /**
     * Where a widget sits, as fractions of the surface's width and height, in the current orientation's layout. An
     * orientation that was never edited starts from that orientation's own default.
     */
    fun widget(widget: SurfaceWidget): Pair<Float, Float> {
        val x = if (landscape) widget.landscapeX else widget.portraitX
        val y = if (landscape) widget.landscapeY else widget.portraitY
        return prefs.getFloat(layoutKey(widgetKey(widget, "x")), x).coerceIn(0f, 1f) to
            prefs.getFloat(layoutKey(widgetKey(widget, "y")), y).coerceIn(0f, 1f)
    }

    /** Moves [widget] in the current orientation's layout only. */
    fun setWidget(
        widget: SurfaceWidget,
        x: Float,
        y: Float,
    ) {
        prefs
            .edit()
            .putFloat(layoutKey(widgetKey(widget, "x")), x.coerceIn(0f, 1f))
            .putFloat(layoutKey(widgetKey(widget, "y")), y.coerceIn(0f, 1f))
            .apply()
    }

    /** How large [o] is drawn, as a multiple of its base box, in the current orientation's layout. */
    fun overlayScale(o: Overlay): Float =
        OverlayRules.scale(prefs.getFloat(layoutKey(OverlayKeys.scale(o)), OverlayRules.DEFAULT_SCALE))

    /** Sizes [o] in the current orientation's layout only. */
    fun setOverlayScale(
        o: Overlay,
        scale: Float,
    ) {
        prefs.edit().putFloat(layoutKey(OverlayKeys.scale(o)), OverlayRules.scale(scale)).apply()
    }

    /** Which of [o]'s looks is drawn; shared by both orientations. */
    fun overlayStyle(o: Overlay): Int =
        OverlayRules.style(o, prefs.getInt(OverlayKeys.style(o), OverlayCatalogue.defaultStyle(o)))

    /** Chooses [style] of [o], and with it the layout that style starts in. */
    fun setOverlayStyle(
        o: Overlay,
        style: Int,
    ) {
        val clean = OverlayRules.style(o, style)
        prefs
            .edit()
            .putInt(OverlayKeys.style(o), clean)
            .putInt(OverlayKeys.layout(o), OverlayCatalogue.defaultLayout(o, clean).ordinal)
            .apply()
    }

    fun setOverlayFont(
        o: Overlay,
        font: OverlayFont,
    ) {
        prefs.edit().putInt(OverlayKeys.font(o), font.id).apply()
    }

    fun setOverlayFontSize(
        o: Overlay,
        size: Float,
    ) {
        prefs.edit().putFloat(OverlayKeys.fontSize(o), OverlayRules.fontSize(size)).apply()
    }

    fun setOverlayLayout(
        o: Overlay,
        layout: OverlayLayout,
    ) {
        prefs.edit().putInt(OverlayKeys.layout(o), layout.ordinal).apply()
    }

    fun setOverlayHours(
        o: Overlay,
        hours: ClockHours,
    ) {
        prefs.edit().putInt(OverlayKeys.hours(o), hours.stored).apply()
    }

    /** Stores colour [value] for the [index]th colour of [o]; 0 puts the part's own colour back. */
    fun setOverlayColour(
        o: Overlay,
        index: Int,
        value: Int,
    ) {
        val key = OverlayKeys.colour(o, OverlayCatalogue.colours(o)[index].key)
        val edit = prefs.edit()
        if (value == 0) edit.remove(key) else edit.putInt(key, value)
        edit.apply()
    }

    fun resetOverlayColours(o: Overlay) {
        val edit = prefs.edit()
        removeColours(edit, o)
        edit.apply()
    }

    private fun removeColours(
        edit: SharedPreferences.Editor,
        o: Overlay,
    ) {
        for (colour in OverlayCatalogue.colours(o)) edit.remove(OverlayKeys.colour(o, colour.key))
    }

    /** The parts of [o] that are hidden, as a bit set in [Overlay.hideable] order; shared by both orientations. */
    fun overlayHidden(o: Overlay): Int = OverlayRules.clean(o, prefs.getInt(OverlayKeys.hidden(o), 0))

    fun setOverlayHidden(
        o: Overlay,
        hidden: Int,
    ) {
        val clean = OverlayRules.clean(o, hidden)
        val edit = prefs.edit()
        if (clean == 0) edit.remove(OverlayKeys.hidden(o)) else edit.putInt(OverlayKeys.hidden(o), clean)
        edit.apply()
    }

    fun overlayLook(o: Overlay): OverlayLook = LookCodec.read(o, OverlayKeys.prefix(o), overlayScale(o), prefValues)

    /** Where [o] sits, as fractions of the surface, in the current orientation's layout. */
    fun overlayAt(o: Overlay): Pair<Float, Float> = o.widget?.let(::widget) ?: piece(checkNotNull(o.piece))

    fun setOverlayAt(
        o: Overlay,
        x: Float,
        y: Float,
    ) {
        o.widget?.let { setWidget(it, x, y) } ?: setPiece(checkNotNull(o.piece), x, y)
    }

    /** Puts [o]'s place and size back in this orientation, and its style and hidden parts in both. */
    fun resetOverlay(o: Overlay) {
        val edit = prefs.edit()
        removePlace(edit, o)
        edit.remove(OverlayKeys.style(o))
        edit.remove(OverlayKeys.hidden(o))
        edit.remove(OverlayKeys.font(o))
        edit.remove(OverlayKeys.fontSize(o))
        edit.remove(OverlayKeys.layout(o))
        edit.remove(OverlayKeys.hours(o))
        removeColours(edit, o)
        edit.apply()
    }

    /** Puts every overlay's place and size back, in the current orientation's layout only. */
    fun resetOverlays() {
        val edit = prefs.edit()
        for (o in Overlay.entries) removePlace(edit, o)
        edit.apply()
    }

    private fun removePlace(
        edit: SharedPreferences.Editor,
        o: Overlay,
    ) {
        val widget = o.widget
        val piece = o.piece
        if (widget != null) {
            edit.remove(layoutKey(widgetKey(widget, "x")))
            edit.remove(layoutKey(widgetKey(widget, "y")))
        }
        if (piece != null) {
            edit.remove(layoutKey(pieceKey(piece, "x")))
            edit.remove(layoutKey(pieceKey(piece, "y")))
        }
        edit.remove(layoutKey(OverlayKeys.scale(o)))
    }

    /** A widget's portrait key; the landscape layout adds its prefix through [layoutKey]. */
    private fun widgetKey(
        widget: SurfaceWidget,
        part: String,
    ): String = "widget.${widget.name}.$part"

    /** A media piece's portrait key; portrait keeps the keys from before the orientations were split. */
    private fun pieceKey(
        piece: MediaPiece,
        axis: String,
    ): String = "piece.${piece.name}.$axis"

    /** [key] as the current orientation stores it. */
    private fun layoutKey(key: String): String = if (landscape) LANDSCAPE + key else key

    private inline fun <reified E : Enum<E>> enum(
        key: String,
        default: E,
    ): E {
        val name = prefs.getString(key, null) ?: return default
        return enumValues<E>().firstOrNull { it.name == name } ?: default
    }

    /**
     * One stored setting. Nothing is cached on either side: every read goes to SharedPreferences and
     * every write is flushed on assignment, so a screen rebuilt straight after a change reads back what
     * was just stored. Writes stay on apply() rather than commit(), which lint rejects on a UI thread.
     */
    private fun <T> pref(
        read: () -> T,
        write: SharedPreferences.Editor.(T) -> Unit,
    ) = object : ReadWriteProperty<Any?, T> {
        override fun getValue(
            thisRef: Any?,
            property: KProperty<*>,
        ): T = read()

        override fun setValue(
            thisRef: Any?,
            property: KProperty<*>,
            value: T,
        ) {
            val edit = prefs.edit()
            edit.write(value)
            edit.apply()
        }
    }

    private fun flag(
        key: String,
        default: Boolean,
    ) = pref({ prefs.getBoolean(key, default) }) { putBoolean(key, it) }

    /** A number kept inside its range on the way in and on the way out, so an old stored value cannot escape it. */
    private fun bounded(
        key: String,
        default: Float,
        min: Float,
        max: Float,
    ) = pref({ prefs.getFloat(key, default).coerceIn(min, max) }) { putFloat(key, it.coerceIn(min, max)) }

    private fun color(
        key: String,
        default: Int,
    ) = pref({ prefs.getInt(key, default) }) { putInt(key, it) }

    companion object {
        const val MIN_SPEED = 0.4f
        const val MAX_SPEED = 3f
        const val DEFAULT_SPEED = 1f
        const val MIN_AIR_SENSITIVITY = 0.5f
        const val MAX_AIR_SENSITIVITY = 3f
        const val DEFAULT_AIR_SENSITIVITY = 1f
        const val MIN_AIR_DEAD_ZONE = 0f
        const val MAX_AIR_DEAD_ZONE = 0.2f
        const val DEFAULT_AIR_DEAD_ZONE = 0.04f
        const val MIN_SENSITIVITY = 0.5f
        const val MAX_SENSITIVITY = 2.5f
        const val DEFAULT_SENSITIVITY = 1.4f
        const val MIN_DIAL_LENGTH = 60f
        const val MAX_DIAL_LENGTH = 320f
        const val DEFAULT_DIAL_LENGTH = 100f
        const val MIN_DIAL_HEIGHT = 0.4f
        const val MAX_DIAL_HEIGHT = 1.8f
        const val DEFAULT_DIAL_HEIGHT = 0.6f
        const val MIN_KEY_TEXT_SCALE = 0.6f
        const val MAX_KEY_TEXT_SCALE = 2f
        const val DEFAULT_KEY_TEXT_SCALE = 1f
        val DEFAULT_KEYBOARD_SIZE = KeyboardSize.SEVENTY_FIVE
        val DEFAULT_FUNCTION_KEYS = FnMode.WITH_FN
        const val MIN_MACROS_PER_PAGE = 2
        const val MAX_MACROS_PER_PAGE = 10
        const val AUTO_MACRO_ROWS = 0
        const val MIN_ICON_ZOOM = 0.4f
        const val MAX_ICON_ZOOM = 1f
        const val DEFAULT_ICON_ZOOM = 1f
        private val PER_PAGE_RANGE = MIN_MACROS_PER_PAGE..MAX_MACROS_PER_PAGE
        private val PEN_WIDTHS = Strokes.MIN_WIDTH..Strokes.MAX_WIDTH
        private val PEN_OPACITIES = Strokes.MIN_OPACITY..Strokes.MAX_OPACITY
        private const val PEN_RGB_MASK = 0xFFFFFF
        const val MAX_ANGLE = 360f
        const val DEFAULT_GRADIENT_ANGLE = 90f
        const val MIN_PATTERN_SIZE = 8f
        const val MAX_PATTERN_SIZE = 96f
        const val DEFAULT_PATTERN_SIZE = 35f
        const val DEFAULT_PATTERN_OPACITY = 0.15f
        const val DEFAULT_BACKGROUND = 0xFF0F0F12.toInt()
        const val DEFAULT_GRADIENT_END = 0xFF2B2B33.toInt()
        const val DEFAULT_PATTERN_COLOR = 0xFF84848C.toInt()
        private const val NAME = "edgepad"
        private const val NONE = NO_DIAL
        private const val IMAGE_FILE = "background.img"
        private const val KEY_LAPTOP = "laptop"
        private const val KEY_SHARING_ASKED = "sharingAsked"
        private const val KEY_UPDATE_FAILURE = "updateFailure"
        private const val KEY_SAVED_LAPTOPS = "savedLaptops"
        private const val KEY_SHAPES = "shapes"
        private const val KEY_PROFILES = "profiles"
        private const val KEY_AUTO_PROFILES = "autoProfilesRaw"
        private const val KEY_LAST_UPDATE_CHECK = "lastUpdateCheck"
        private const val KEY_LATEST_VERSION = "latestVersion"
        private const val KEY_SEEN_VERSION = "seenVersion"
        private const val KEY_OPENING = "openingVersion"
        private const val KEY_WHATS_NEW = "whatsNewVersion"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_AIR_SENSITIVITY = "airSensitivity"
        private const val KEY_AIR_DEAD_ZONE = "airDeadZone"
        private const val KEY_EACH_DIAL_SPEED = "eachDialSpeed"
        private const val KEY_POINTER_SPEED = "pointerSpeed"
        private const val KEY_SCROLL_SPEED = "scrollSpeed"
        private const val KEY_MACROS_PER_PAGE = "macrosPerPage"
        private const val KEY_CONTROLS_ICON_SIZE = "controlsIconSize"
        private const val KEY_CONTROLS_ICON_PERCENT = "controlsIconPercent"
        private const val LEGACY_SMALL_PERCENT = 40
        private const val LEGACY_LARGE_PERCENT = 65
        private const val KEY_CONTROLS_PER_PAGE = "controlsPerPage"
        private const val KEY_CONTROLS_ROWS = "controlsRows"
        private const val KEY_MACRO_ROWS = "macroRows"
        private const val KEY_MACRO_ICON_ZOOM = "macroIconZoom"
        private const val KEY_DIAL_LENGTH = "dialLength"
        private const val KEY_DIAL_HEIGHT = "dialHeight"
        private const val KEY_CONTROL_COLOR = "controlColor"
        private const val KEY_BACKGROUND = "background"
        private const val KEY_BACKGROUND_COLOR = "backgroundColor"
        private const val KEY_BACKGROUND_IMAGE_DARK = "backgroundImageDark"
        private const val KEY_GRADIENT_END = "gradientEnd"
        private const val KEY_GRADIENT_ANGLE = "gradientAngle"
        private const val KEY_PATTERN = "pattern"
        private const val KEY_THEME = "theme"
        private const val KEY_MEDIA_SCALE = "mediaScale"
        private const val KEY_OVERLAYS_MIGRATED = "overlaysMigrated"
        private const val KEY_KEY_TEXT_SCALE = "keyTextScale"
        private const val KEY_KEYBOARD_SIZE = "keyboardSize"
        private const val KEY_FUNCTION_KEYS = "functionKeys"
        private const val KEY_PATTERN_SIZE = "patternSize"
        private const val KEY_PATTERN_COLOR = "patternColor"
        private const val KEY_PATTERN_OPACITY = "patternOpacity"
        private const val KEY_PEN_RGB = "penRgb"
        private const val KEY_PEN_WIDTH = "penWidth"
        private const val KEY_LASER_SIZE = "laserSize"
        private const val TIP_PREFIX = "tip."
        private const val KEY_PEN_OPACITY = "penOpacity"

        /** Prefixes a media layout key to make its landscape twin. */
        private const val LANDSCAPE = "landscape."
    }
}
