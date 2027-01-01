/// What a RUN_ACTION frame may ask for. Mirrors `protocol/actions.txt`; a test holds them equal.
public enum ActionId: UInt8, CaseIterable {
    case muteToggle = 1
    case playPause = 2
    case nextTrack = 3
    case previousTrack = 4
    case micMuteToggle = 5
    case lock = 6
    /// Power, phone to computer: the phone asks and the computer decides. `sleep` and `hibernate` act at once; `restart` and
    /// `shutDown` start a 60 s cancellable countdown, reported as `TextKind.powerState`, and `powerCancel` stops it.
    case sleep = 7
    case hibernate = 8
    case restart = 9
    case shutDown = 10
    case powerCancel = 11
    case taskView = 20
    case showDesktop = 21
    case search = 22
    case notifications = 23
    case desktopLeft = 24
    case desktopRight = 25
    case appSwitchBegin = 26
    case appSwitchNext = 27
    case appSwitchPrevious = 28
    case appSwitchEnd = 29
    case zoomReset = 30
    case volumeUp = 31
    case volumeDown = 32
    case brightnessUp = 33
    case brightnessDown = 34
    /// Plug in the virtual controller and unplug it again. Actions rather than frame types, because an
    /// action costs no protocol version: a build too old to know them drops them and counts them.
    case padAttach = 35
    case padDetach = 36
    /// The laser tool: the next `pen` stroke is a dot that follows the finger and leaves nothing behind.
    case toolLaser = 37
    /// The trailing laser: `toolLaser` plus a short red trail behind the dot. Both lasers take their size from the pen width.
    case toolLaserTrail = 38
    /// The eraser: the next `pen` strokes remove every stroke they touch. Only with `Feature.annotate2`.
    case toolEraser = 39
    /// The laser pen: the next stroke glows while the finger is down and fades about 1 s after it lifts.
    case toolLaserPen = 14
    /// Asks for one still picture of the screen, answered by `BlobKind.screenPeek`. Only with `Feature.screenPeek`.
    case screenPeek = 15
    /// Phone to computer, no payload: the user disconnected or the app is exiting. Means "do not auto-lock".
    case goodbye = 16
    /// Annotating the screen and signing, which the laptop draws and the phone only steers: begin and end
    /// show and remove the overlay, undo and clear edit the strokes, and the tools pick what the next `pen`
    /// stroke draws. `signBegin` opens a surface that shows nothing and takes only the pen tool, and `signSave`
    /// asks for the export. A build with no overlay drops and counts all of them.
    case annotateBegin = 40
    case annotateEnd = 41
    case annotateUndo = 42
    case annotateClear = 43
    case toolPen = 44
    case toolHighlighter = 45
    case toolLine = 46
    case toolArrow = 47
    case toolRectangle = 48
    case toolEllipse = 49
    case signBegin = 50
    case signSave = 51
    /// Screen capture through the system's own tool: a region, the whole screen, and the toolbar that records.
    /// Actions because the phone only asks; what each one presses is decided here.
    case captureRegion = 52
    case captureScreen = 53
    case captureRecord = 54
    /// The phone left its capture screen: dismiss a capture overlay this computer opened, only if one may still be open.
    case captureCancel = 55
    /// Adding a macro from the phone: `appsList` asks this computer to send the apps it could add, as a `BlobKind.appList`
    /// blob and then a `BlobKind.appIcon` blob each, and `appsCancel` stops that list and its icons.
    case appsList = 56
    case appsCancel = 57
    /// Adding an app profile: asks this computer for the apps open on it, answered by one or more `TextKind.openApps` frames.
    case openAppsList = 63
    /// Back, as a mouse's side button: Cmd+[ on a Mac. Sent only to a computer that announced `Feature.navKeys`.
    case navBack = 12
    /// Forward, as a mouse's side button: Cmd+] on a Mac. Sent only to a computer that announced `Feature.navKeys`.
    case navForward = 13
    /// The macro grid is open and wants to know which macro apps are running: `macrosWatch` starts this computer's survey,
    /// which reports `TextKind.macroOpen` on change only, and `macrosUnwatch` stops it. Forgotten when the session ends.
    case macrosWatch = 58
    case macrosUnwatch = 59
    // 60 to 62 retired in 5.2.0, never reuse: a 5.1 phone would shut a computer down at once.
    /// The first of 32 macro slots, 64 to 95; slot n is `macroBase + n`. The phone sends the index and never
    /// what it launches: this computer's own list decides that, which is the whole security model.
    case macroBase = 64
    /// A reserved block of 32, 96 to 127: close the app macro slot n opens, as its own close button would, never a kill.
    case macroCloseBase = 96

    public static let macroSlots = 32
}

/// What a SET_VALUE frame may set and a STATE frame reports. Mirrors `protocol/actions.txt`.
public enum ControlId: UInt8, CaseIterable {
    case volume = 0
    case brightness = 1
    case micLevel = 2
    case mediaPosition = 3
    /// The value is an index into the `TextKind.refreshRates` list, never a rate in hertz: SET carries a u8
    /// and anything above 100 is dropped, so 120 or 144 could not cross the wire at all.
    case refreshRate = 4
    /// The value is an index into the eight-colour palette in `protocol/actions.txt`. An index of 8 or more is
    /// dropped and counted. A colour outside the palette is `TextKind.penRgb`.
    case penColor = 5
    /// Where a capture ends up, as a `CaptureTarget` value: this Mac keeps it, or sends it to the phone and deletes its
    /// copy once the phone says it saved it.
    case captureTarget = 6
    /// Whether this link shares the clipboard, 1 or 0, phone to computer. Forgotten when the session ends.
    case clipboard = 7
    /// The width of the next pen-tool strokes, 1...100, phone to computer: 0.02% of the screen's height per step, so
    /// 5 is 0.1%, 20 is the default 0.4% and 100 is 2.0%. 0 or more than 100 is dropped and counted.
    case penWidth = 8
    /// The opacity of the next strokes in percent, 10...100, phone to computer. Anything else is dropped and counted.
    case penOpacity = 9
    /// Whether this link forwards the computer's notifications, 1 or 0, phone to computer. Forgotten when the session ends.
    case notify = 10
    /// Whether this link hears the app in front (`TextKind.foregroundApp`), 1 or 0, phone to computer. Anything above 1 is
    /// dropped and counted. Forgotten when the session ends.
    case foregroundWatch = 11
    /// Phone to computer: a bitmask of what the phone draws right now: bit 0 (1) system-number widgets, bit 1 (2) the System
    /// screen, bit 3 (8) an AI widget or screen, bit 5 (32) the Network page. Bits 2 (4) and 4 (16) are reserved (they
    /// were the weather widget and the GitHub screen, removed in 5.2.5) and ignored. 0 to 63; more is dropped and counted.
    /// Forgotten when the session ends.
    case dashWatch = 12
    /// Whether developer mode is on, 1 or 0, phone to computer. Anything above 1 is dropped and counted. Unlike `notify`,
    /// the computer keeps it across sessions.
    case developer = 13
    /// Phone to computer: 1 starts one speed test, 0 cancels the running one. Anything above 1 is dropped and counted.
    case speedTest = 14
    /// Phone to computer: 1 or 0, lock the computer when the link drops without an `ActionId.goodbye`. Only with `Feature.autoLock`.
    case autoLock = 15
}

/// What a TEXT frame carries. Only `type` goes phone to computer; the rest go the other way.
/// Mirrors `protocol/actions.txt`.
public enum TextKind: UInt8, CaseIterable {
    case nowPlaying = 0
    case app = 1
    case timeline = 2
    case type = 3
    /// "60/120/144": the display's available rates, in the order `ControlId.refreshRate` indexes them.
    case refreshRates = 4
    /// "Chrome/Spotify/Notes": this computer's macro names, in the order `ActionId.macroBase` indexes them.
    case macros = 5
    /// One piece of one macro's icon, "slot/chunk/chunks/base64". A kind rather than a frame type, because an
    /// unknown kind is dropped while an unknown type closes the connection.
    case macroIcon = 6
    /// Phone to computer: send the macro icons. Empty payload.
    case wantIcons = 7
    /// Computer to phone: whether a virtual controller can be offered, as one `PadStatus` token.
    case padStatus = 8
    /// Computer to phone: the optional features this Mac has, as `Feature` tokens joined by "/".
    case features = 9
    /// Computer to phone: the primary display in pixels, "1920/1080".
    case screenSize = 10
    /// Computer to phone: how a signature save ended, as one token.
    case signStatus = 11
    /// Computer to phone: why a capture the phone asked for did not reach it, as one `CaptureStatus` token.
    case captureStatus = 12
    /// Computer to phone, once after the handshake: "id/os/name", the id 32 hex digits, the os a `DeviceOs` token.
    case device = 13
    /// Phone to computer: "epoch.index", an index into the app list this computer sent for that epoch.
    case appAdd = 14
    /// Computer to phone: how an `appAdd` ended, as one `AppAddStatus` token.
    case appAddStatus = 15
    /// Computer to phone: one character per macro slot, in `macros` order. "-" not trackable, "0" not running, "1" running,
    /// "2" running and in front. Sent when it changes while watched; an unknown character reads as untracked.
    case macroOpen = 16
    /// Phone to computer: a stroke colour as exactly six hex digits, "RRGGBB". Safe to take from the phone, unlike a
    /// path or a command, because it is only a colour: `PenStyle.parseRgb` accepts those six bytes and nothing else,
    /// and what it returns is a number that can only be drawn with.
    case penRgb = 17
    /// Computer to phone: `blocked` or `ok`. `blocked` means the OS discards this Mac's synthetic input (no
    /// Accessibility trust). Sent after the device text and again on every change; never received reads as `ok`.
    case inputState = 18
    /// Computer to phone: a snapshot of the whole battery list, "kind:level:charging:name" entries joined by "|", the
    /// computer first. Empty means no devices. Never a delta; see docs/PROTOCOL.md for the size rule and cadence.
    case batteries = 19
    /// Computer to phone: the audio output, "kind/name" split on the first "/", kind an `OutputKind` token. Empty means none known.
    case output = 20
    /// Computer to phone: the app in front, "token/name" split on the first "/". Sent only after `ControlId.foregroundWatch` is 1,
    /// on change, and never logged. Empty means nothing known.
    case foregroundApp = 21
    /// Computer to phone: how many macro slots it keeps, in decimal such as "15".
    case macroCap = 22
    /// Computer to phone: a `CaptureStateToken`, `idle` or `recording`. Best effort.
    case captureState = 23
    /// Computer to phone: "feature:reason" entries joined by "/", reason an `UnavailableReason` token. Empty means none.
    case unavailable = 24
    // 25 retired in 5.2.0, never reuse.
    /// Computer to phone: the title line before it is cleaned for `nowPlaying`, sent only when it differs from that text.
    case nowPlayingFull = 26
    /// Computer to phone: "cpu/ram/gpu/vram/down/up/ping/loss/ctemp/gtemp/gpower", -1 unknown. Once a second while `ControlId.dashWatch` has bit 0 or 1.
    case stats = 27
    /// Computer to phone: "cpuName|ramMiB|gpuName|vramMiB|netName". Sent when a watch starts and when it changes.
    case statsInfo = 28
    /// Computer to phone: "label:usedPct:totalGiB:freeGiB" entries joined by "|", at most 6.
    case disks = 29
    /// Computer to phone: "agent:state:title" entries joined by "|", newest first, at most 8. Empty means none.
    case sessions = 30
    /// Phone to computer: exactly "id/a" or "id/d", the id 12 lowercase hex digits.
    case permAnswer = 31
    /// Computer to phone: "id" of an approval answered elsewhere, timed out or dead.
    case permGone = 32
    /// Computer to phone: "agent:window:pct:resetAtMin:measuredAtMin" entries joined by "|"; the window is minutes, `LimitWindow.context` or "~name".
    case limits = 33
    /// Computer to phone: "agent/measuredAtMin/tokToday/centsToday/tokWeek/centsWeek/tokMonth/centsMonth" entries joined by "|".
    case spend = 34
    // 35 is reserved, never reuse (was WEATHER, removed in 5.2.5).
    /// Computer to phone: "kind|band|linkMbps|signalPct|localIp|gateway", -1 unknown, no network name.
    case netInfo = 36
    /// Computer to phone: "state|downKbps|upKbps|latencyMs|jitterMs|atUnixMin|bytes", -1 unknown.
    case speedResult = 37
    // 38 is reserved, never reuse (was GIT_OPEN, removed in 5.2.5).
    /// Computer to phone: the power countdown, a `PowerStateToken` and the seconds left ("restart/60"), or empty for none.
    /// Sent on arm, cancel and expiry only; the phone counts down locally.
    case powerState = 39
    /// Computer to phone: what kind of app is in front, one `AppKindToken`, or empty for none. Sent on change, only while
    /// `ControlId.foregroundWatch` is 1. Never a title.
    case foregroundKind = 40
    /// Computer to phone, the answer to `ActionId.openAppsList`: whole lines "token TAB name", the token what `foregroundApp` reports, at most 40 in all, spread over as many frames as the TEXT limit needs.
    case openApps = 41
    /// Phone to computer: move the playing media by seconds, "+10" or "-15" (sign always written, 1..600).
    case mediaSeek = 42
    /// Phone to computer: this install's device id, 32 lowercase hex, sent once over the encrypted link after the key is proved.
    case deviceId = 43
    /// Computer to phone: kind and folder of each macro in TEXT 5 order, "a0/k2/t12".
    case macroInfo = 44
    /// Computer to phone: the macro folders, one per line, "f" + name or "s" + name for a scene; at most 12.
    case macroFolders = 45
    /// Phone to computer: launch every macro of scene folder n, decimal 1..12.
    case sceneRun = 46
    /// Computer to phone: "index/count", the shown player's 0-based place among the open players.
    case mediaPlayers = 47
    /// Phone to computer: "+" shows the next player, "-" the previous, wrapping.
    case mediaSwitch = 48
    /// Phone to computer: the phone's own feature tokens joined by "/", sent once after the handshake.
    case phoneFeatures = 49
    /// Either way: "files/bytes/name", sent before the first file of a folder.
    case xferFolder = 50
    /// Both ways: a person stopped the transfer it names; empty from the Mac, it understands that.
    case xferStop = 61
    /// Laptop to phone, network links only: the relay as "https://host[:port]"; empty means remote is off.
    case relayAddress = 62
    /// Laptop to phone: "guest", the first frame after HELLO_ACK to a guest.
    case role = 63
    /// Laptop to phone, before every TEXT 9 and also when empty: the features that do not fit it, in its form.
    case featuresMore = 64
    /// Computer to phone: start or stop one of the phone's streams. Network links only.
    case streamAsk = 65
    /// Phone to computer: where an asked stream stands, on every change.
    case streamState = 66
    /// Computer to phone, right after every TEXT 45: per folder in TEXT 45 order, up to four whole-list macro
    /// indexes joined by ",", folders joined by "/".
    case macroPreview = 67
    /// Laptop to phone, empty: the click this phone sent left a text box focused.
    case textBox = 68
    /// Computer to phone: joins this phone to remote access; a Mac does not send it.
    case remoteJoin = 69
    /// Phone to computer: the answer to remoteJoin; a Mac ignores it.
    case remoteJoined = 70
    /// Computer to phone: 12 lowercase hex digits. Never logged. Network links only.
    case macAddress = 51
    /// Computer to phone: "id", a tab, then the reply text, at most 200 code points.
    case notifyReply = 52
    /// Phone to computer: "start/folder/query", folder empty or 0 for all, "h" for home, or 1..12; query at most 40
    /// characters, may be empty.
    case macroListAsk = 53
    /// Computer to phone: "start/total/" then entries "kf", a tab and the name, joined by line feeds.
    case macroPage = 54
    /// Phone to computer: "i" runs macro i, "xi" closes its windows; i indexes the unfiltered list.
    case macroRun = 55
    /// Phone to computer: "side/i,i,...", at most 40 indexes.
    case macroIconsAsk = 56
    /// Computer to phone: "start/states", `macroOpen` for the macros from index start on, past the 255 it holds.
    case macroOpenMore = 57
    /// Phone to computer, over Bluetooth only: the phone's link id, which is its address on a network link. Auto-lock's
    /// alone.
    case linkId = 58
    /// Phone to computer, on Wi-Fi only: asks for a direct link. A Mac does not answer.
    case directAsk = 59
    /// Computer to phone: the direct link on offer. Windows alone sends it.
    case directOffer = 60
}

/// The whole vocabulary of `TextKind.features`: tokens the phone matches on, never prose. The raw value is
/// literally the bytes that cross the wire.
public enum Feature: String, CaseIterable {
    case annotate = "annotate"
    case capture = "capture"
    case clipboard = "clipboard"
    case apps = "apps"
    case running = "running"
    case notify = "notify"
    case foreground = "foreground"
    case stats = "stats"
    case claude = "claude"
    case codex = "codex"
    case developer = "developer"
    case netinfo = "netinfo"
    case gemini = "gemini"
    case opencode = "opencode"
    // Reserved, never reuse (removed in 5.2.5): weather, github, gitlab, gitea, bitbucket, gitee.
    case sleep = "sleep"
    case hibernate = "hibernate"
    case restart = "restart"
    case shutDown = "shutdown"
    case appKind = "appkind"
    case openApps = "openapps"
    case seek = "seek"
    case navKeys = "navkeys"
    case macroFolders = "macrofolders"
    case mediaSwitch = "mediaswitch"
    case annotate2 = "annotate2"
    case screenPeek = "screenpeek"
    case qrPair = "qrpair"
    case bigFiles = "bigfiles"
    case folders = "folders"
    /// Phone only, in TEXT 49.
    case xferStop = "xferstop"
    case macroList = "macrolist"
    case autoLock = "autolock"
    case wake = "wake"
    case phoneNotify = "phonenotify"
    /// Network links only: this computer can show its screen, the phone's screen, or the phone's camera.
    case screen = "screen"
    case phoneScreen = "pscreen"
    case camera = "cam"
    /// Network links only: the phone can watch the computer's camera, stream 4. A Mac does not offer it.
    case laptopCamera = "lapcam"
    /// The computer can act on the second screen's MODE record, stream 5. Windows only.
    case display = "display"
    /// Both ends: the computer says when a click from this phone leaves a text box focused.
    case textBox = "textbox"
}

/// The first field of a `TextKind.netInfo`: a token the phone matches on, never prose. The raw value is literally the
/// bytes that cross the wire.
public enum NetKind: String, CaseIterable {
    case wifi = "wifi"
    case ethernet = "ethernet"
    case cellular = "cellular"
    case other = "other"
    case none = "none"
}

/// The first field of a `TextKind.speedResult`: a token the phone matches on, never prose. The raw value is literally
/// the bytes that cross the wire.
public enum SpeedState: String, CaseIterable {
    case running = "running"
    case done = "done"
    case failed = "failed"
    case cancelled = "cancelled"
    case capped = "capped"
}

/// The whole vocabulary of `TextKind.padStatus`: a token the phone matches on, never prose, so the wording
/// of the app stays changeable. The raw value is literally the bytes that cross the wire.
public enum PadStatus: String, CaseIterable {
    case ready = "ready"
    case noDriver = "no-driver"
    case attachFailed = "attach-failed"
}

/// The whole vocabulary of `TextKind.signStatus`: a token the phone matches on, never prose. The raw value is
/// literally the bytes that cross the wire.
public enum SignStatus: String, CaseIterable {
    /// The signature is on the pasteboard and in the Pictures folder.
    case saved = "saved"
    /// Nothing was drawn, so there was nothing to export.
    case empty = "empty"
    /// The export or the save failed.
    case failed = "failed"
}

/// The values of `ControlId.captureTarget`.
public enum CaptureTarget: UInt8 {
    /// The system's tool saves where it saves, and nothing crosses the link.
    case laptop = 0
    /// Each capture goes to the phone, and the copy here is deleted only once the phone says it saved it.
    case phone = 1
}

/// The whole vocabulary of `TextKind.captureStatus`: why a capture stayed on this Mac. A token the phone matches on,
/// never prose. The raw value is literally the bytes that cross the wire.
public enum CaptureStatus: String, CaseIterable {
    /// The file is over its kind's limit, so it stays here.
    case tooLarge = "too-large"
    /// No new file turned up where the system's tool saves, so nothing was sent and nothing deleted.
    case notFound = "not-found"
    /// The owner does not let phones see the screen. No Mac sends it.
    case screenOff = "screen-off"
    /// The file was found and could not be read or sent.
    case failed = "failed"
}

/// What a FILE_BEGIN may carry. An id, never a MIME string, so the phone writes only these types; this Mac sends only
/// a file whose extension is listed. Mirrors the FILE_TYPE and FILE_LIMIT rows of `protocol/actions.txt`.
public enum FileType: UInt8, CaseIterable {
    case png = 0
    case jpeg = 1
    case mp4 = 2
    case mov = 3
    case webm = 4

    public static let imageLimit = 50 * 1024 * 1024
    public static let videoLimit = 200 * 1024 * 1024

    public var mime: String {
        switch self {
        case .png:
            return "image/png"
        case .jpeg:
            return "image/jpeg"
        case .mp4:
            return "video/mp4"
        case .mov:
            return "video/quicktime"
        case .webm:
            return "video/webm"
        }
    }

    public var fileExtension: String {
        switch self {
        case .png:
            return "png"
        case .jpeg:
            return "jpg"
        case .mp4:
            return "mp4"
        case .mov:
            return "mov"
        case .webm:
            return "webm"
        }
    }

    public var isVideo: Bool { mime.hasPrefix("video/") }

    /// The largest file of this kind that may cross the link, in bytes.
    public var limit: Int { isVideo ? FileType.videoLimit : FileType.imageLimit }

    /// The type a path's extension names, or nil for one that is not in the table.
    public init?(path: String) {
        guard let dot = path.lastIndex(of: "."), !path[dot...].contains("/") else { return nil }
        let ext = path[path.index(after: dot)...].lowercased()
        guard let type = FileType.allCases.first(where: { $0.fileExtension == ext }) else { return nil }
        self = type
    }
}

/// What a FILE_RESULT says. Only `saved` lets this Mac delete its copy. Mirrors `protocol/actions.txt`.
public enum FileStatus: UInt8, CaseIterable {
    /// The file is in the phone's gallery and its SHA-256 matched.
    case saved = 0
    /// Every byte arrived and the SHA-256 did not match.
    case badHash = 1
    /// The phone refused the file: a type, size, name or chunk it will not take.
    case rejected = 2
    /// The phone could not write the file.
    case writeFailed = 3
}

/// The OS token in `TextKind.device`. The raw value is literally the bytes that cross the wire.
public enum DeviceOs: String, CaseIterable {
    case windows = "windows"
    case linux = "linux"
    case macos = "macos"
}

/// The kind token of a `TextKind.batteries` entry. The raw value is literally the bytes that cross the wire.
public enum BatteryKind: String, CaseIterable {
    case laptop = "laptop"
    case headphones = "headphones"
    case keyboard = "keyboard"
    case mouse = "mouse"
    case speaker = "speaker"
    case other = "other"

    /// A token this build does not know reads as `other`.
    public static func of(_ token: String) -> BatteryKind { BatteryKind(rawValue: token) ?? .other }
}

/// The kind token of `TextKind.output`. The raw value is literally the bytes that cross the wire.
public enum OutputKind: String, CaseIterable {
    case speaker = "speaker"
    case headphones = "headphones"
    case monitor = "monitor"
    case other = "other"

    /// A token this build does not know reads as `other`.
    public static func of(_ token: String) -> OutputKind { OutputKind(rawValue: token) ?? .other }
}

/// The whole vocabulary of `TextKind.appAddStatus`: a token the phone matches on, never prose. Only `added` changed
/// the macro list. The raw value is literally the bytes that cross the wire.
public enum AppAddStatus: String, CaseIterable {
    case added = "added"
    case full = "full"
    case duplicate = "duplicate"
    case stale = "stale"
    case failed = "failed"
}

/// What a BLOB_BEGIN carries. The frame holds the raw id, since one this build does not know is read to its end and
/// dropped. Mirrors the BLOB_KIND rows of `protocol/actions.txt`.
public enum BlobKind: UInt8, CaseIterable {
    case clipText = 0
    case clipImage = 1
    case appList = 2
    case appIcon = 3
    case mediaIcon = 4
    case notification = 5
    /// Computer to phone: an approval request. The label is "id/f"; the body is UTF-8 agent, tool and text joined by line feeds.
    case permAsk = 6
    // 7 is reserved, never reuse (was GIT, removed in 5.2.5).
    /// Computer to phone: one JPEG of the screen, long side at most 1280 px, the computer's own annotation ink included (the phone draws over it).
    case screenPeek = 8
    /// Phone to computer: a phone notification. The label is "id/flags" ("r" = has a reply action); the body is "app", "title" and "body" joined by line feeds.
    case phoneNotification = 9
}

/// The reason token of `TextKind.unavailable`: a token the phone matches on, never prose. The raw value is literally
/// the bytes that cross the wire.
public enum UnavailableReason: String, CaseIterable {
    case unsupported = "unsupported"
    case off = "off"
    case noTool = "no-tool"
    case noPermission = "no-permission"
    case asking = "asking"
}

/// The whole vocabulary of `TextKind.powerState`'s first field. The raw value is literally the bytes that cross the wire.
public enum PowerStateToken: String, CaseIterable {
    case restart = "restart"
    case shutDown = "shutdown"
}
/// The whole vocabulary of `TextKind.foregroundKind`. The raw value is literally the bytes that cross the wire.
public enum AppKindToken: String, CaseIterable {
    case media = "media"
    case timeline = "timeline"
    case browser = "browser"
}

/// The whole vocabulary of `TextKind.captureState`. The raw value is literally the bytes that cross the wire.
public enum CaptureStateToken: String, CaseIterable {
    case idle = "idle"
    case recording = "recording"
}

/// The agent of a sessions, limits, spend or approval entry. The raw value is literally the bytes that cross the wire.
public enum AgentToken: String, CaseIterable {
    case claude = "claude"
    case codex = "codex"
    case gemini = "gemini"
    case opencode = "opencode"
}

/// The state in a `TextKind.sessions` entry. The raw value is literally the bytes that cross the wire.
public enum SessionStateToken: String, CaseIterable {
    case busy = "busy"
    case wait = "wait"
    case idle = "idle"
}

/// The non-minute forms of a `TextKind.limits` window. Mirrors the LIMIT_WINDOW rows of `protocol/actions.txt`.
public enum LimitWindow {
    /// The context window of a session, not a time window.
    public static let context = "ctx"
    /// A limit with no duration is this character and a name, such as "~spend_limit".
    public static let namedPrefix = "~"
}
