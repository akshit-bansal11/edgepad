package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.blob.MediaIconStore
import me.akshitbansal.edgepad.link.wake.MagicPacket
import me.akshitbansal.edgepad.protocol.AppKindToken
import me.akshitbansal.edgepad.protocol.CaptureStateToken
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.PadStatus
import me.akshitbansal.edgepad.protocol.SignStatus
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.protocol.UnavailableReason
import java.util.Base64

/** One character of TEXT MACRO_OPEN: what the laptop knows of a macro's app. An unknown one reads as [UNTRACKED]. */
enum class OpenState(
    val char: Char,
) {
    /** Nothing the laptop can follow: a link, a folder, a document. */
    UNTRACKED('-'),

    CLOSED('0'),
    OPEN('1'),

    /** Open and in front of everything else. */
    FRONT('2'),
    ;

    val isOpen: Boolean get() = this == OPEN || this == FRONT

    companion object {
        fun of(char: Char): OpenState = entries.firstOrNull { it.char == char } ?: UNTRACKED
    }
}

/**
 * The latest of everything the laptop has reported: levels, mute and play flags, what is playing and
 * where in it. The activity keeps one per laptop, so a control surface built later (reopened, rotated,
 * themed) starts from what the laptop last said instead of from zero. Touched on the UI thread only.
 */
class LaptopState(
    /** Milliseconds since boot, deep sleep included; a test passes a fake. */
    private val clock: () -> Long = PowerState::now,
) {
    private val levels = HashMap<ControlId, Int>()
    private val flags = HashMap<ControlId, Boolean>()

    /**
     * The laptop's identity from TEXT DEVICE. Null until the laptop says so, which is also where a laptop too old
     * to send it stays. [os] is null for a token this build does not know, so an OS-dependent hint is not shown.
     */
    var laptopId: String? = null
        private set

    var laptopName: String? = null
        private set

    var os: DeviceOs? = null
        private set

    var nowPlaying = ""
        private set

    /** The name of the app playing it, as the laptop's taskbar would show it. */
    var app = ""
        private set

    /** The laptop's Stop on the view of its screen: only a tap opens it again, also after a reconnect. */
    var viewStopped = false

    /** The laptop admitted this phone as player 2 (TEXT ROLE): a gamepad and nothing else. Per connection. */
    var guest = false
        private set

    // The last player that was named: what the icons held belong to, kept across the empty text of a pause.
    private var player = ""

    /** Seconds into the track, or -1 when the player reports no timeline. */
    var position = -1
        private set

    /** The track's length in seconds, or 0 when unknown. */
    var duration = 0
        private set

    /**
     * The laptop display's available refresh rates in hertz, in the order a REFRESH_RATE value indexes them.
     * Empty until the laptop names them, which is also what a laptop that cannot change its rate reports.
     */
    var refreshRates: List<Int> = emptyList()
        private set

    /**
     * The names of the laptop's macro slots, in the order MACRO_BASE indexes them. Empty until the laptop
     * names them, which is also what a laptop with no macros configured reports.
     */
    var macros: List<String> = emptyList()
        private set

    /** AND-A-21: whether the laptop has sent its macro list at all, which an empty [macros] cannot say. */
    var macrosHeard = false
        private set

    /**
     * What the laptop last said of each macro slot's app, in [macros] order. Empty until it says, which is also what
     * a laptop that cannot tell leaves it as, so no macro reads as open.
     */
    var macroOpen: List<OpenState> = emptyList()
        private set

    /** TEXT 44: each macro slot's kind and folder, in [macros] order. Empty until a laptop with folders says. */
    var macroInfo: List<MacroInfo> = emptyList()
        private set

    /** TEXT 45: the laptop's macro folders; folder n is entry n - 1. Empty for none. */
    var macroFolders: List<MacroFolder> = emptyList()
        private set

    /** TEXT 67: per folder in [macroFolders] order, the first macro indexes in it. Empty for none. */
    var macroPreview: List<List<Int>> = emptyList()
        private set

    /** TEXT 54: the paged macro list, for a laptop that pages it (FEATURE macrolist on both ends). */
    val macroPages = MacroPages()

    /** TEXT 47: the place of the player on the card among the open ones, and how many are open. */
    var mediaIndex = 0
        private set

    var mediaCount = 0
        private set

    // The last title that named a track: the empty text of a pause is not a new track, so its cover stays.
    private var track = ""

    /**
     * The laptop's last word on whether it can offer a virtual controller, or null while it has said
     * nothing at all — which is also where a laptop too old to know PAD_ATTACH leaves it, since it drops
     * the action and never answers. The gamepad screen reads this to decide whether it is a controller or
     * a keyboard, so it is kept here rather than on the screen: the screen is rebuilt by a rotation and
     * the answer is not sent again.
     */
    var padStatus: PadStatus? = null
        private set

    /**
     * What this laptop says it can do beyond the basics. Empty until the laptop says, which is also what a
     * laptop that predates the list leaves it as, so every optional screen starts hidden.
     */
    var features: Set<Feature> = emptySet()
        private set

    // TEXT 64: what did not fit the TEXT 9 that follows it.
    private var moreFeatures: Set<Feature> = emptySet()

    /**
     * Forgets [features] for a new connection. They are said once a connection and never withdrawn, so the same
     * laptop updated to a build without one, or older than TEXT 9, would otherwise keep offering what it last had.
     */
    fun forgetFeatures() {
        features = emptySet()
        guest = false
        moreFeatures = emptySet()
        padStatus = null
        macroCap = MACRO_SLOTS
        macroPages.forget()
        captureState = CaptureStateToken.IDLE
        unavailable = emptyMap()
        power = null
        nowPlayingFull = ""
        mediaIcons.clear()
        player = ""
        track = ""
        mediaIndex = 0
        mediaCount = 0
        foreground = null
        foregroundKind = null
        openApps = null
        forgetDashboard()
    }

    /** TEXT 27: the last minute of system numbers. */
    val stats = StatsRing()

    /** TEXT 28. */
    var statsInfo: StatsInfo? = null
        private set

    /** TEXT 29. */
    var disks: List<DiskEntry> = emptyList()
        private set

    /** TEXT 30: agent sessions, newest first. */
    var sessions: List<SessionEntry> = emptyList()
        private set

    /** TEXT 33. */
    var limits: List<LimitEntry> = emptyList()
        private set

    /** TEXT 34. */
    var spend: List<SpendEntry> = emptyList()
        private set

    /** TEXT 36: null until the laptop sends one. */
    var netInfo: NetInfo? = null
        private set

    /** TEXT 51: the laptop's hardware address for waking it, null until a well-formed one comes. Never logged. */
    var mac: String? = null
        private set

    /** TEXT 37: the last speed test, null until the laptop sends one. */
    var speed: SpeedResult? = null
        private set

    /** BLOB 6: approvals waiting for an answer, oldest first, at most [MAX_ASKS]. */
    var permAsks: List<PermAsk> = emptyList()
        private set

    // The last MAX_GONE ask ids PERM_GONE ended, oldest first.
    private val goneIds = ArrayDeque<String>()

    /**
     * Adds [ask], replacing one with the same id; the oldest goes when there are more than [MAX_ASKS]. An ask whose
     * PERM_GONE already came (its blob was still on the way) is dropped: nobody waits on it.
     */
    fun addPermAsk(ask: PermAsk) {
        if (ask.id in goneIds) return
        permAsks = (permAsks.filter { it.id != ask.id } + ask).takeLast(MAX_ASKS)
    }

    private fun permGone(id: String) {
        permAsks = permAsks.filter { it.id != id }
        if (id !in goneIds) {
            goneIds.addLast(id)
            while (goneIds.size > MAX_GONE) goneIds.removeFirst()
        }
    }

    private fun forgetDashboard() {
        stats.clear()
        statsInfo = null
        disks = emptyList()
        sessions = emptyList()
        limits = emptyList()
        spend = emptyList()
        netInfo = null
        speed = null
        permAsks = emptyList()
    }

    /**
     * TEXT 18: the laptop's OS discards synthetic input until its owner allows Edgepad (Mac without Accessibility,
     * Linux without /dev/uinput). False until the laptop says `blocked`, which is also where a laptop that never
     * sends it (Windows, an older build) stays.
     */
    var inputBlocked = false
        private set

    /** TEXT 21: the app in front, or null while the laptop has said nothing or sent an empty or malformed one. */
    var foreground: ForegroundApp? = null
        private set

    /** TEXT 40: the kind of app in front, or null for none or a kind this build does not know. */
    var foregroundKind: AppKindToken? = null
        private set

    /** TEXT 41: the apps open on the laptop, the frames of the answer to OPEN_APPS_LIST appended; null until one is heard. */
    var openApps: List<ForegroundApp>? = null
        private set

    /** Forgets the list, so the next ask shows as loading. */
    fun forgetOpenApps() {
        openApps = null
    }

    /** TEXT 22: how many macros the laptop keeps, 1 to [MACRO_SLOTS_MAX]; [MACRO_SLOTS] until it says. */
    var macroCap = MACRO_SLOTS
        private set

    /** TEXT 23: whether the laptop is recording a capture. Best effort; [CaptureStateToken.IDLE] until it says. */
    var captureState = CaptureStateToken.IDLE
        private set

    /** TEXT 24: the features the laptop cannot offer right now, and why. Empty until it says. */
    var unavailable: Map<String, UnavailableReason> = emptyMap()
        private set

    /** TEXT 39: the restart or shut down the laptop has armed, or null for none. */
    var power: PowerState? = null
        private set

    /** TEXT 26: the title line before it was cleaned for [nowPlaying]; empty when it did not differ. */
    var nowPlayingFull = ""
        private set

    /** The media icons the laptop sent, decoded once on arrival. Filled from the link's reading thread. */
    val mediaIcons = MediaIconStore(MediaIconStore.Companion::decodeBitmap)

    /** Forgets [inputBlocked] when a link ends or a new one starts: the laptop says it afresh after HELLO_ACK. */
    fun forgetInputBlocked() {
        inputBlocked = false
        blockedDismissed = false
    }

    /** The card saying input is refused was closed; it stays closed for as long as this refusal lasts. */
    private var blockedDismissed = false

    /** Whether the trackpad's screen should show that card now. */
    val blockedCardDue: Boolean get() = inputBlocked && !blockedDismissed

    fun dismissBlockedCard() {
        blockedDismissed = true
    }

    /** TEXT 19: the laptop's own battery and its peripherals' (whole snapshot). Empty until the laptop says. */
    var batteries: List<BatteryEntry> = emptyList()
        private set

    /** TEXT 20: where the laptop's sound goes. Null until the laptop says, or when it knows no output. */
    var output: Output? = null
        private set

    /** Forgets [batteries] and [output] when a link ends or a new one starts: the laptop says them afresh. */
    fun forgetPower() {
        batteries = emptyList()
        output = null
    }

    /** Forgets [macroOpen] when a link ends or a new one starts: the laptop says it afresh when next watched. */
    fun forgetMacroOpen() {
        macroOpen = emptyList()
    }

    /**
     * The laptop's primary display in pixels as (width, height), or null until it says. The annotate surface
     * is shaped to this ratio. Kept here, not on the screen, because the laptop sends it once and a rotation
     * rebuilds the screen.
     */
    var screenSize: Pair<Int, Int>? = null
        private set

    /** How the last signature save ended, or null while none has been asked for or answered. */
    var signStatus: SignStatus? = null
        private set

    /** TEXT frames of a kind this phone does not know, dropped since this state was made. For tests and logs. */
    var droppedText = 0
        private set

    /**
     * The apps this laptop offered to add as macros. The blobs that fill it come through [AppLinks], which is also what
     * forgets them when the link goes; only the status of an add arrives as a frame, in [take].
     */
    val apps = AppCatalogState()

    /**
     * The slot whose icon a [take] that returned true just finished, or -1. Read straight after that call, so
     * an open grid can redraw that one button rather than decoding every picture it holds over again.
     */
    var lastIcon = -1
        private set

    /**
     * Finished icons by slot. A slot with no entry has none, which is the ordinary case for most of them. Least
     * recently drawn first: past [MAX_ICONS] the paged list's oldest goes, so a thousand macros cost a few pages.
     */
    private val icons = LinkedHashMap<Int, ByteArray>(MAX_ICONS, LOAD_FACTOR, true)

    /** Icons still arriving, by slot: one slot of the array per chunk, filled in as the pieces land. */
    private val parts = HashMap<Int, Array<String?>>()

    /**
     * The PNG for macro slot [slot], or null until the laptop has sent a whole one. Bytes rather than a
     * Bitmap because decoding is Android's and this class is plain Kotlin the unit tests can reach.
     */
    fun macroIcon(slot: Int): ByteArray? = icons[slot]

    /** TEXT 57: "start/states", for the macros past the 255 that TEXT 16 holds. */
    private fun openMore(text: String): Boolean {
        val start = text.substringBefore('/').toIntOrNull()?.takeIf { it in OPEN_FIRST until MACRO_SLOTS_MAX }
        if (start == null || '/' !in text) return false
        heardOpen(start, text.substringAfter('/').take(MACRO_SLOTS_MAX - start), OPEN_MORE)
        return true
    }

    /**
     * [states] are the macros from [start] on. The laptop sends only the part that changed, so the rest of [macroOpen]
     * stays; a part shorter than the [full] one it could be is the last, and nothing after it is left.
     */
    private fun heardOpen(
        start: Int,
        states: String,
        full: Int,
    ) {
        val before = List(start) { macroOpen.getOrElse(it) { OpenState.UNTRACKED } }
        val after = if (states.length == full) macroOpen.drop(start + full) else emptyList()
        macroOpen = before + states.map(OpenState::of) + after
    }

    /** Whether the laptop last said the app of macro slot [slot] is open, in front or not. */
    fun isOpen(slot: Int): Boolean = macroOpen.getOrNull(slot)?.isOpen == true

    /** The last level the laptop reported for [control], or null when it has not reported one. */
    fun level(control: ControlId): Int? = levels[control]

    /** Muted for audio controls, playing for media. */
    fun flag(control: ControlId): Boolean = flags[control] == true

    /** Takes in a frame from the laptop. True when it was state this keeps, so the surface should redraw. */
    fun take(frame: Frame): Boolean {
        when (frame) {
            is Frame.StateReport -> {
                val control = ControlId.of(frame.control) ?: return false
                levels[control] = frame.value.coerceIn(0, MAX_LEVEL)
                flags[control] = (frame.flags and FLAG_BIT) != 0
            }

            is Frame.Text -> {
                if (frame.kind == TextKind.INPUT_STATE.id) return inputState(frame.text)
                when (TextKind.of(frame.kind)) {
                    TextKind.NOW_PLAYING -> heardTitle(frame.text)
                    TextKind.APP -> heardApp(frame.text)
                    TextKind.TIMELINE -> timeline(frame.text)
                    TextKind.REFRESH_RATES -> refreshRates = rates(frame.text)
                    TextKind.MACROS -> heardMacros(frame.text)
                    TextKind.MACRO_OPEN -> heardOpen(0, frame.text, OPEN_FIRST)
                    TextKind.MACRO_OPEN_MORE -> return openMore(frame.text)
                    TextKind.MACRO_ICON -> return iconChunk(frame.text)
                    TextKind.PAD_STATUS -> padStatus = PadStatus.of(frame.text)
                    TextKind.FEATURES_MORE -> moreFeatures = features(frame.text)
                    TextKind.FEATURES -> features = features(frame.text) + moreFeatures
                    TextKind.SCREEN_SIZE -> screenSize = size(frame.text) ?: return false
                    TextKind.SIGN_STATUS -> signStatus = SignStatus.of(frame.text)
                    TextKind.DEVICE -> return device(frame.text)
                    TextKind.APP_ADD_STATUS -> apps.addStatus(frame.text)
                    TextKind.BATTERIES -> batteries = Batteries.parse(frame.text)
                    TextKind.OUTPUT -> output = Output.parse(frame.text)
                    TextKind.MACRO_CAP -> macroCap = cap(frame.text) ?: return false
                    TextKind.CAPTURE_STATE -> captureState = CaptureStateToken.of(frame.text)
                    TextKind.UNAVAILABLE -> unavailable = unavailable(frame.text)
                    TextKind.POWER_STATE -> power = PowerState.parse(frame.text, clock())
                    TextKind.NOW_PLAYING_FULL -> nowPlayingFull = frame.text
                    TextKind.FOREGROUND_APP -> foreground = ForegroundApp.parse(frame.text)
                    TextKind.FOREGROUND_KIND -> foregroundKind = AppKindToken.of(frame.text)
                    TextKind.OPEN_APPS -> openApps = mergeOpenApps(openApps, frame.text)
                    TextKind.STATS -> stats.push(DashWire.stats(frame.text) ?: return false)
                    TextKind.STATS_INFO -> statsInfo = DashWire.statsInfo(frame.text) ?: return false
                    TextKind.DISKS -> disks = DashWire.disks(frame.text)
                    TextKind.SESSIONS -> sessions = DashWire.sessions(frame.text)
                    TextKind.LIMITS -> limits = DashWire.limits(frame.text)
                    TextKind.SPEND -> spend = DashWire.spend(frame.text)
                    TextKind.NET_INFO -> netInfo = DashWire.netInfo(frame.text)
                    TextKind.MAC_ADDRESS -> mac = MagicPacket.mac(frame.text) ?: return false
                    TextKind.SPEED_RESULT -> speed = DashWire.speedResult(frame.text) ?: return false
                    TextKind.PERM_GONE -> permGone(frame.text)
                    TextKind.MACRO_INFO -> macroInfo = MacroMeta.info(frame.text)
                    TextKind.MACRO_FOLDERS -> macroFolders = MacroMeta.folders(frame.text)
                    TextKind.MACRO_PREVIEW -> macroPreview = MacroMeta.preview(frame.text)
                    TextKind.MEDIA_PLAYERS -> if (!heardPlayers(frame.text)) return false
                    TextKind.MACRO_PAGE -> return macroPages.take(frame.text)
                    TextKind.ROLE -> guest = frame.text == GUEST_ROLE
                    // Nothing is kept: the activity acts on the frame itself.
                    TextKind.TEXT_BOX -> Unit
                    null -> return dropText()
                    else -> return false
                }
            }

            else -> {
                return false
            }
        }
        return true
    }

    /** A TEXT kind this phone does not know, from a newer laptop: counted, as the desktop apps count theirs. */
    private fun dropText(): Boolean {
        droppedText++
        return false
    }

    /** `blocked` or `ok`; anything else is ignored and the last word stands. True when the state changed. */
    private fun inputState(text: String): Boolean {
        val blocked =
            when (text) {
                INPUT_BLOCKED -> true
                INPUT_OK -> false
                else -> return false
            }
        if (blocked == inputBlocked) return false
        inputBlocked = blocked
        if (!blocked) blockedDismissed = false
        return true
    }

    /**
     * "idhex/os/name". Malformed text (fewer than two slashes, an id that is not 32 hex digits, an empty name) is
     * ignored and the last good identity stays. The name may contain slashes, so only the first two split.
     */
    private fun device(text: String): Boolean {
        val parts = text.split('/', limit = DEVICE_FIELDS)
        if (parts.size != DEVICE_FIELDS || !ID_HEX.matches(parts[0]) || parts[2].isEmpty()) return false
        laptopId = parts[0]
        os = DeviceOs.of(parts[1])
        laptopName = parts[2]
        return true
    }

    /** "84/227": seconds in, then the length. Anything else means there is no timeline. */
    private fun timeline(text: String) {
        val parts = text.split('/')
        val seconds = parts.getOrNull(0)?.toIntOrNull()
        val length = parts.getOrNull(1)?.toIntOrNull()
        if (parts.size == 2 && seconds != null && length != null && length > 0) {
            position = seconds.coerceIn(0, length)
            duration = length
        } else {
            position = -1
            duration = 0
        }
    }

    /** A token this build does not know is skipped, not an error: a newer laptop may name more. */
    private fun cap(text: String): Int? = text.trim().toIntOrNull()?.coerceIn(1, MACRO_SLOTS_MAX)

    /** TEXT 26 follows TEXT 0 when it differs, so the old full title belongs to the old title. */
    private fun heardTitle(text: String) {
        nowPlaying = text
        nowPlayingFull = ""
        // The title comes before the new track's cover, so the cover that follows is filed under this track.
        if (text.isNotEmpty() && text != track) {
            track = text
            mediaIcons.nowPlaying(player, track)
        }
    }

    /** "1/2"; anything else is ignored and the last word stands. */
    private fun heardPlayers(text: String): Boolean {
        val (index, count) = MacroMeta.players(text) ?: return false
        mediaIndex = index
        mediaCount = count
        return true
    }

    /** A new player is on the card: the old one's icon goes, and the laptop sends the new one. Covers stay filed. */
    private fun heardApp(text: String) {
        // Empty means nothing is playing, and the same player coming back is not sent its icon again.
        if (text.isNotEmpty()) {
            if (text != player) mediaIcons.appChanged()
            player = text
            mediaIcons.nowPlaying(player, track)
        }
        app = text
    }

    private fun unavailable(text: String): Map<String, UnavailableReason> =
        text
            .split('/')
            .mapNotNull { entry ->
                val colon = entry.indexOf(':')
                if (colon <= 0) null else entry.substring(0, colon) to UnavailableReason.of(entry.substring(colon + 1))
            }.toMap()

    private fun features(text: String): Set<Feature> = text.split('/').mapNotNull(Feature::of).toSet()

    /** "1920/1080". Null for anything else, so a malformed size leaves the last good one in place. */
    private fun size(text: String): Pair<Int, Int>? {
        val parts = text.split('/')
        val width = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val height = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return if (parts.size == 2 && width > 0 && height > 0) width to height else null
    }

    /** "60/120/144": the rates a REFRESH_RATE index counts through, in the laptop's own order. */
    private fun rates(text: String): List<Int> {
        val parts = text.split('/').map(String::toIntOrNull)
        // Dropping one unreadable entry would shift every index after it onto the wrong rate, so a list
        // with anything unreadable in it is no list at all and the dial stays where it was.
        return if (parts.any { it == null }) emptyList() else parts.filterNotNull()
    }

    /**
     * One piece of one icon: "slot/chunk/chunks/base64". True only when that piece completed an icon, so the
     * grid is rebuilt once per icon rather than once per frame — thirty-odd redraws for one button would be
     * visible, and every one of them but the last would draw the same thing.
     *
     * Everything about the header is checked before it is used. The laptop is the trusted end of this link
     * and still gets checked, because the numbers here size an array and index into it: a count read out of
     * a corrupted frame would be an allocation this app cannot survive, and the guard costs one comparison.
     */
    private fun iconChunk(text: String): Boolean {
        val fields = text.split('/', limit = ICON_FIELDS)
        if (fields.size < ICON_FIELDS) return false
        val slot = fields[0].toIntOrNull() ?: return false
        val index = fields[1].toIntOrNull() ?: return false
        val count = fields[2].toIntOrNull() ?: return false
        if (slot !in 0 until MACRO_SLOTS_MAX || count !in 1..MAX_CHUNKS || index !in 0 until count) return false
        // The laptop sends one icon whole before the next; pieces of many at once are runs a newer ask cut short.
        if (slot !in parts && parts.size >= MAX_PARTS) parts.clear()
        // A count that disagrees with what is already half-collected means a new icon for the slot — the
        // owner changed it and the laptop is sending again — so the old pieces go rather than being joined
        // to the new ones into something that is neither.
        val pieces =
            parts[slot]?.takeIf { it.size == count }
                ?: arrayOfNulls<String>(count).also { parts[slot] = it }
        pieces[index] = fields[3]
        if (pieces.any { it == null }) return false
        parts.remove(slot)
        val png = decode(pieces.joinToString("")) ?: return false
        icons[slot] = png
        if (icons.size > MAX_ICONS) icons.keys.firstOrNull { it >= MACRO_SLOTS }?.let(icons::remove)
        lastIcon = slot
        return true
    }

    /** Null rather than a throw: a chunk that is not base64 is a frame to drop, not a link to close. */
    private fun decode(encoded: String): ByteArray? =
        try {
            Base64.getDecoder().decode(encoded)
        } catch (e: IllegalArgumentException) {
            null
        }

    /** "Chrome/Spotify/Notes": one name per macro slot, in the order MACRO_BASE indexes them. */
    private fun heardMacros(text: String) {
        macros = macroNames(text)
        macrosHeard = true
        // The list changed on the laptop: a place in the paged list may now hold another macro.
        macroPages.forget()
    }

    private fun macroNames(text: String): List<String> {
        // A blank name keeps its slot rather than being dropped: the phone sends an index, so removing the
        // empty name from "Chrome//Notes" would put Notes where the laptop expects the missing slot and
        // launch the wrong thing. Anything past the reserved block has no action id to reach it.
        val names = text.split('/').take(MACRO_SLOTS).map(String::trim)
        val list = if (names.none { it.isNotEmpty() }) emptyList() else names
        // The cache is keyed by slot and name together: a slot whose macro is deleted, renamed or replaced by
        // another loses its icon, since one kept against the number would end up on whatever moved into it,
        // and one that is unchanged keeps it, so the grid opens with its pictures already there. A macro whose
        // icon alone was edited is sent again after this list (see wantsIcons) and replaces the old one.
        icons.keys.retainAll { slot ->
            val name = list.getOrNull(slot)
            !name.isNullOrEmpty() && name == macros.getOrNull(slot)
        }
        parts.clear()
        // A slot number now means another macro, so what was said of the old one must not stay on it.
        if (list != macros) forgetMacroOpen()
        return list
    }

    companion object {
        /**
         * The grid the phone draws, 5 by 3. The reserved action block 64..95 is wider on purpose, but the
         * laptop never fills past this: fifteen names of sixteen bytes are all one TEXT frame can carry.
         *
         * Public, alone among the numbers here, because it is the ceiling on what a macro slot may be
         * anywhere on the phone: the shapes editor offers slots up to it and
         * [me.akshitbansal.edgepad.surface.Shapes] refuses a stored one past it. A second copy of the
         * number somewhere else would be a second thing to forget when the grid changes size.
         */
        const val MACRO_SLOTS = 15

        /**
         * The most macros a laptop keeps, and so the most TEXT 22 may raise [macroCap] to. Past [MACRO_SLOTS] only the
         * paged list reaches them, by the index TEXT 54 to 56 and an icon chunk carry.
         */
        const val MACRO_SLOTS_MAX = 1000

        /** The macros one TEXT 16 covers, and one TEXT 57. */
        private const val OPEN_FIRST = 255
        private const val OPEN_MORE = 250

        /** Pictures kept at most: the first [MACRO_SLOTS] for good, then a few pages of the paged list's. */
        private const val MAX_ICONS = 90

        /** Icons half-arrived at once before their pieces are let go. */
        private const val MAX_PARTS = 4

        private const val LOAD_FACTOR = 0.75f

        /** The most approvals held at once. */
        const val MAX_ASKS = 4

        /** How many ended approval ids each laptop remembers, so a BLOB 6 that arrives after its PERM_GONE is dropped. */
        const val MAX_GONE = 16

        private const val FLAG_BIT = 1

        private const val INPUT_BLOCKED = "blocked"
        private const val INPUT_OK = "ok"
        private const val GUEST_ROLE = "guest"

        /** "idhex/os/name". */
        private const val DEVICE_FIELDS = 3

        /** A link id: 16 bytes, written as 32 hex digits. */
        private val ID_HEX = Regex("[0-9a-fA-F]{32}")
        private const val MAX_LEVEL = 100

        /** "slot/chunk/chunks/base64". */
        private const val ICON_FIELDS = 4

        /**
         * The most chunks one icon may claim. The laptop caps an icon at ninety-six kilobytes at 512px, which
         * is 547 of them, so this is headroom rather than a limit anything real meets — and a ceiling on what a
         * malformed count can ask this app to allocate.
         *
         * It was 64 while the laptop sent 48px squares capped at six kilobytes. The square grew to 128 in
         * 3.0.1, and this had to grow with it in the same change: a count over the ceiling is refused here,
         * and a refused chunk is an icon that never arrives rather than one that arrives smaller.
         */
        private const val MAX_CHUNKS = 600
    }
}
