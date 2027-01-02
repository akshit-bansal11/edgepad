import Foundation

/// Turns frames from the trusted phone into input and control changes. Every id is checked against the
/// protocol's own enums: an id this Mac does not know is dropped and counted, never guessed at. The phone
/// can name an action; only this table decides what it does.
public final class Dispatcher {
    private static let maxButton: UInt8 = 2
    private static let zoomStep = Int(ScrollAccumulator.wireUnitsPerNotch)
    private static let brightnessStep = 10
    /// Lock Screen, for the phone's LOCK and for the app's auto-lock alike.
    public static let lockChord: [MacKey] = [.control, .command, .q]

    private let input: InputSink
    private let speakers: LevelControl
    private let microphone: LevelControl
    private let brightness: BrightnessControl
    private let display: DisplayRates

    /// Zoom arrives as wheel units; a Mac zooms by key chord, so the units add up until a whole step is owed.
    private var zoomSum = 0

    /// Whether a capture crosshair or toolbar may still be open, so the next capture action can close it first.
    private var overlay = CaptureOverlay()

    /// Frames that asked for something unknown, out of range, or unavailable on this Mac.
    public private(set) var dropped = 0

    /// Where the answer to PAD_ATTACH and PAD_DETACH goes. Set by the session once it has a link to write to:
    /// this class deliberately holds no reference to the connection, for the same reason PONG is answered in
    /// the session and not here.
    public var padStatusReply: ((String) -> Void)?

    /// The overlay that takes the pen and the annotate actions. Nil where there is none, and then every one of
    /// them is dropped and counted. A property and not an initialiser argument because the session reads it too.
    public var annotation: AnnotationSink?

    /// The macro list the slots index into. Nil where the app has none, and then every slot is dropped and counted.
    /// A property for the same reason as `annotation`: the session reads it too.
    public var macros: MacroStore?

    /// Told when the phone's macro grid opens (true) and closes (false). Set by the session on a Mac that can see
    /// apps, like `padStatusReply`; without one, MACROS_WATCH and MACROS_UNWATCH are dropped and counted.
    public var macroWatch: ((Bool) -> Void)?

    /// The FEATURE tokens the phone named in TEXT PHONE_FEATURES. Empty for a phone that never sent it, an old phone.
    public private(set) var phoneFeatures: Set<String> = []

    /// Whether this Mac names FEATURE macrolist in its FEATURES. Set by the session that names it; until then the paged
    /// list stays off whatever the phone says.
    public var offersMacroList = false

    /// FEATURE macrolist is in force: both sides named it. The phone then pages the list (TEXT MACRO_LIST_ASK to
    /// MACRO_ICONS_ASK) and is no longer sent the old grid's TEXT MACRO_INFO. Off, those three are dropped and counted.
    public var macroListOn: Bool { offersMacroList && phoneFeatures.contains(Feature.macroList.rawValue) }

    /// FEATURE bigfiles is in force: a Mac with file transfers always names it, so it is the phone's say. The link kind
    /// then decides the cap.
    public var bigFilesOn: Bool { phoneFeatures.contains(Feature.bigFiles.rawValue) }

    /// FEATURE folders is in force: a Mac with file transfers always names it, so it is the phone's say.
    public var foldersOn: Bool { phoneFeatures.contains(Feature.folders.rawValue) }

    /// Shows a phone notification (BLOB PHONE_NOTIFICATION). Set by the session only while this Mac's own switch is
    /// on, which is also when it names FEATURE phonenotify; the blob is taken only once the phone named it too.
    /// Otherwise it is drained, dropped and counted.
    public var showPhoneNotification: ((PhoneNotification) -> Void)?

    /// FEATURE phonenotify is in force: this Mac's switch is on (`showPhoneNotification` is set) and the phone named
    /// it.
    public var phoneNotifyOn: Bool {
        showPhoneNotification != nil && phoneFeatures.contains(Feature.phoneNotify.rawValue)
    }

    /// Phone notification blobs, kept apart from the clipboard's. The cap is nil while phonenotify is not in force, so
    /// such a blob is drained before a byte of it is kept.
    private lazy var notifications = BlobReceiver(
        cap: { [unowned self] _ in self.phoneNotifyOn ? PhoneNotification.maxBytes : nil },
        completed: { [unowned self] _, data, _ in
            guard self.phoneNotifyOn, let show = self.showPhoneNotification,
                let notification = PhoneNotification.decode(label: self.notificationLabel, data: data)
            else { return false }
            show(notification)
            return true
        })

    /// The blob in progress is a phone notification, so its chunks and end go to `notifications`.
    private var notificationBlob = false

    /// The label of the notification blob in progress, held only until its end.
    private var notificationLabel = ""

    /// Answers a TEXT MACRO_LIST_ASK (start, folder, query) with one TEXT MACRO_PAGE. Set by the session, which holds
    /// the list, like `openApps`; without one the ask is dropped and counted.
    public var macroListAsk: ((Int, Int, String) -> Void)?

    /// Sends the icons a TEXT MACRO_ICONS_ASK asked for (side, macro indexes), through the same chunks as WANT_ICONS.
    /// Set by the session; without one the ask is dropped and counted.
    public var macroIconsAsk: ((Int, [Int]) -> Void)?

    /// Says which app is in front. Set by the app on a Mac that can tell, like `macros`; without one, FOREGROUND_WATCH is
    /// dropped and counted and the feature is not listed.
    public var foreground: ForegroundSource?

    /// Told when the phone starts (true) or stops (false) hearing the app in front. Set by the session once it lists the
    /// feature, like `macroWatch`.
    public var foregroundWatch: ((Bool) -> Void)?

    /// Answers OPEN_APPS_LIST with one TEXT OPEN_APPS and says whether it could. Set by the session once it lists the
    /// feature, like `foregroundWatch`; without one, the action is dropped and counted.
    public var openApps: (() -> Bool)?

    /// Sends captures to the phone when it asks for that. Set by the app per connection; without one,
    /// CAPTURE_TARGET and FILE_RESULT are dropped and counted.
    public var capture: CaptureToPhone?

    /// Shares the clipboard when the phone asks for that. Set by the app per connection, like `capture`; without one,
    /// SET CLIPBOARD and the blob frames are dropped and counted.
    public var clipboard: ClipboardSync?

    /// Offers this Mac's apps to the phone as macros. Set by the app per connection, like `clipboard`; without one,
    /// APPS_LIST, APPS_CANCEL and APP_ADD are dropped and counted. It is given a token, never a target.
    public var apps: AppPicker?

    /// Where the answer to APP_ADD goes, one `AppAddStatus` token. Set by the session once it has a link to write to,
    /// like `padStatusReply`.
    public var appAddReply: ((String) -> Void)?

    /// Whether this Mac answers NAV_BACK and NAV_FORWARD, by Command+[ and Command+]. Set by the app, like `macros`;
    /// the session lists `Feature.navKeys` for it, and a Dispatcher with none set (a test) lists nothing.
    public var navKeys = false

    /// What is playing, for MEDIA_POSITION. Set by the app per connection, like `capture`; without one, MEDIA_POSITION and
    /// it is dropped and counted.
    public var media: MediaSource?

    /// Where the media icon goes, on the same sender as the clipboard so the phone's one transfer is not interrupted.
    public var mediaBlobs: BlobSender?

    /// Switches the media card to the next (+1) or previous (-1) player and says whether it did. Set by the session
    /// on a Mac that can; without one, TEXT MEDIA_SWITCH is dropped and counted.
    public var mediaSwitch: ((Int) -> Bool)?

    /// Answers SCREEN_PEEK with one picture of the screen; false when one is already on its way. Set by the session on
    /// a Mac that can; without one, the action is dropped and counted.
    public var screenPeek: (() -> Bool)?

    /// Asks whether the focused element is a text box; nil when it gave no answer. Set by the app; without it textbox
    /// is not named.
    public var focusedTextBox: (() -> Bool?)?

    /// Told of each left click the phone finished, while the phone names textbox. Set by the session.
    public var clicked: (() -> Void)?

    /// This Mac's screen for the phone. Set by the app per connection; without one, FEATURE screen is not listed and a
    /// screen's media socket is refused.
    public var screenShare: ScreenShare?

    /// A touch on the screen the phone is viewing. Set by the session while a view is open; false, and the frame is
    /// dropped and counted, unless its picture is live.
    public var pointAt: ((UInt16, UInt16) -> Bool)?

    /// A view is open and the screen is locked: what the phone presses, points or starts is dropped; releases pass. Set
    /// by the session while a view is open, and asked before each such frame.
    public var inputHeld: (() -> Bool)?

    /// Sleep, hibernate, restart and shut down, with the restart and shut down countdown. Set by the app per
    /// connection; without one, those ids are dropped and counted and the features are not listed.
    public var power: PowerControl?

    /// Receives the phone's files, on either socket. Set by the app per connection, like `capture`; without one,
    /// XFER_BEGIN, XFER_CHUNK and XFER_END are dropped and counted.
    public var transfers: TransferReceiver?

    /// Sends files to the phone and takes its answers. Set by the app per connection; without one, the phone's
    /// XFER_STATUS is dropped and counted.
    public var sending: TransferSender?

    /// Told the phone's SPEED_TEST, true to start one test and false to cancel the running one. Set by the session;
    /// without one, or for a larger value, SPEED_TEST is dropped and counted.
    public var speedTest: ((Bool) -> Void)?

    /// Told the phone's AUTO_LOCK, true for 1 and false for 0. Set by the app, which then names FEATURE autolock;
    /// without one, or for a larger value, AUTO_LOCK is dropped and counted.
    public var autoLock: ((Bool) -> Void)?

    /// Told the `link:` address a phone on Bluetooth says it has on a network link (TEXT LINK_ID). Set by the app;
    /// without one, or for a malformed id, the frame is dropped and counted. The phone's own word, so it is never used
    /// for trust.
    public var phoneNamed: ((String) -> Void)?

    /// Told when the phone sends GOODBYE, so its session ends as a goodbye and never as a lost link. Set by the app;
    /// without one, GOODBYE is dropped and counted.
    public var goodbye: (() -> Void)?

    /// Told the phone's DASH_WATCH, 0 to 63. Set by the session once it names a dashboard feature; without one, or for
    /// a larger value, DASH_WATCH is dropped and counted.
    public var dashWatch: ((Int) -> Void)?

    /// The phone named FEATURE xferstop: the session tells it this Mac understands TEXT XFER_STOP too.
    public var stopKnown: (() -> Void)?

    /// Told the phone's DEVELOPER, true for 1 and false for 0. Set by the session; without one, or for a larger value,
    /// DEVELOPER is dropped and counted.
    public var developer: ((Bool) -> Void)?

    /// Takes the phone's PERM_ANSWER and says whether an approval waited for it. Set by the session like `dashWatch`;
    /// without one, or for an answer nothing waits for, the frame is dropped and counted.
    public var permAnswer: ((String) -> Bool)?

    /// When the phone last sent input, by system uptime: a capture on its way slows down for it.
    public private(set) var lastInput: TimeInterval = 0

    /// When someone last used the phone's pointer or keys, by system uptime; zero before any. Text does not count, as
    /// it does for `lastInput`: the phone sends some on its own, as soon as it connects.
    public private(set) var lastUsed: TimeInterval = 0

    /// Held while the Mac asks something that gives rights: what the phone presses, points or starts is dropped too.
    private let prompts: PromptGate
    private var promptWatch: PromptGate.Watch?

    public init(
        input: InputSink,
        speakers: LevelControl,
        microphone: LevelControl,
        brightness: BrightnessControl,
        display: DisplayRates,
        prompts: PromptGate = .shared
    ) {
        self.prompts = prompts
        self.input = input
        self.speakers = speakers
        self.microphone = microphone
        self.brightness = brightness
        self.display = display
        promptWatch = prompts.onOpen { [weak self] in self?.input.releaseAll() }
    }

    public func handle(_ frame: Frame) {
        switch frame {
        case .move, .scroll, .pointerButton, .zoom, .key, .pen, .pointAt:
            lastInput = ProcessInfo.processInfo.systemUptime
            lastUsed = lastInput
        case .text:
            lastInput = ProcessInfo.processInfo.systemUptime
        default:
            break
        }
        if (presses(frame) && (prompts.held || inputHeld?() == true)) || !carry(frame) {
            dropped += 1
        }
    }

    /// Whether the frame presses, points, types or starts something. Releases and calling something off do not.
    private func presses(_ frame: Frame) -> Bool {
        switch frame {
        case .move, .scroll, .zoom, .pen, .pointAt:
            return true
        case .pointerButton(_, let down), .key(_, let down):
            return down
        case .text(let kind, _):
            return [TextKind.type, .macroRun, .sceneRun].contains { $0.rawValue == kind }
        case .runAction(let id):
            let letsGo: [ActionId] = [
                .goodbye, .appSwitchEnd, .annotateEnd, .captureCancel, .powerCancel, .padDetach, .macrosWatch,
                .macrosUnwatch, .appsList, .openAppsList, .appsCancel,
                // The picture asks about the lock itself and tells the phone.
                .screenPeek,
            ]
            return !letsGo.contains { $0.rawValue == id }
        default:
            return false
        }
    }

    private func carry(_ frame: Frame) -> Bool {
        switch frame {
        case .move(let dx, let dy):
            input.move(dx: Int(dx), dy: Int(dy))
            return true
        case .scroll(let dx, let dy):
            input.scroll(dx: Int(dx), dy: Int(dy))
            return true
        case .pointerButton(let id, let down):
            guard id <= Dispatcher.maxButton else { return false }
            input.button(id, down: down)
            if id == 0 && !down && !prompts.held && inputHeld?() != true
                && phoneFeatures.contains(Feature.textBox.rawValue)
            {
                clicked?()
            }
            return true
        case .zoom(let delta):
            zoom(Int(delta))
            return true
        case .runAction(let id):
            return run(id)
        case .setValue(let control, let value):
            guard Int(value) <= Percent.max else { return false }
            return set(control, Int(value))
        case .text(let kind, let value):
            if kind == TextKind.penRgb.rawValue {
                // A colour and only a colour: held to exactly six hex digits here, before the overlay sees it.
                guard let rgb = PenStyle.parseRgb(value) else { return false }
                return annotation?.setRgb(rgb) ?? false
            }
            if kind == TextKind.appAdd.rawValue {
                // The one phone string that can end in a macro, and it is only ever a token: see `AppPicker`.
                return addApp(value)
            }
            if kind == TextKind.permAnswer.rawValue {
                // Exactly `id/a` or `id/d` for an approval still waiting; the broker refuses anything else.
                return permAnswer?(value) ?? false
            }
            if kind == TextKind.mediaSeek.rawValue {
                // Signed whole seconds, 1 to 600, and nothing else; the source moves what it already reports.
                guard let seconds = MediaSeek.parse(value) else { return false }
                return media?.seek(bySeconds: seconds) ?? false
            }
            if kind == TextKind.sceneRun.rawValue {
                // A folder number and nothing else; the store decides what that scene opens.
                guard let folder = MacroWire.parseScene(value) else { return false }
                return macros?.launchScene(folder) ?? false
            }
            if kind == TextKind.phoneFeatures.rawValue {
                phoneFeatures = Set(value.split(separator: "/").map(String.init))
                if phoneFeatures.contains(Feature.xferStop.rawValue) { stopKnown?() }
                return true
            }
            if kind == TextKind.xferStop.rawValue {
                // A person on the phone stopped a transfer: only the one of that id, in whichever direction.
                guard let id = XferStop.parse(value) else { return false }
                let sent = sending?.takeStop(id: id) ?? false
                let received = transfers?.takeStop(id: id) ?? false
                return sent || received
            }
            if kind == TextKind.linkId.rawValue {
                guard let phoneNamed, PairedLinks.isDeviceId(value) else { return false }
                phoneNamed(PairedLinks.addressOf(value))
                return true
            }
            if kind == TextKind.xferFolder.rawValue {
                // What the sender promises about the folder whose files follow; the receiver holds to its own caps.
                return transfers?.takeFolder(value) ?? false
            }
            if kind == TextKind.macroRun.rawValue {
                // A macro by its index in the whole list, and only once both sides named macrolist.
                guard macroListOn, let macros, let asked = MacroWire.parseRun(value) else { return false }
                return asked.close ? macros.close(asked.index) : macros.run(asked.index, input: input)
            }
            if kind == TextKind.macroListAsk.rawValue {
                guard macroListOn, let macroListAsk, let asked = MacroWire.parseAsk(value) else { return false }
                macroListAsk(asked.start, asked.folder, asked.query)
                return true
            }
            if kind == TextKind.macroIconsAsk.rawValue {
                guard macroListOn, let macroIconsAsk, let asked = MacroWire.parseIconsAsk(value) else { return false }
                macroIconsAsk(asked.side, asked.indexes)
                return true
            }
            if kind == TextKind.mediaSwitch.rawValue {
                // Only "+" or "-".
                guard value == "+" || value == "-", let mediaSwitch else { return false }
                return mediaSwitch(value == "+" ? 1 : -1)
            }
            guard kind == TextKind.type.rawValue else { return false }
            input.type(value)
            return true
        case .key(let code, let down):
            return key(code, down: down)
        case .pen(let x, let y, let state):
            return annotation?.pen(x: x, y: y, state: state) ?? false
        case .fileResult(let status):
            // The phone's answer to a capture this Mac sent it. Only the transfer waiting for one takes it.
            return capture?.take(status: status) ?? false
        case .blobBegin(let kind, let size, let label):
            // A new blob ends any notification blob in progress, as `BlobReceiver` does; this one goes apart from the
            // clipboard.
            notifications.reset()
            notificationBlob = kind == BlobKind.phoneNotification.rawValue
            notificationLabel = notificationBlob ? label : ""
            return notificationBlob
                ? notifications.take(kind: kind, size: size, label: label)
                : clipboard?.take(kind: kind, size: size, label: label) ?? false
        case .blobChunk(let seq, let data):
            return notificationBlob
                ? notifications.take(seq: seq, data: data) : clipboard?.take(seq: seq, data: data) ?? false
        case .blobEnd(let sha256):
            guard notificationBlob else { return clipboard?.take(sha256: sha256) ?? false }
            notificationBlob = false
            let taken = notifications.take(sha256: sha256)
            notificationLabel = ""
            return taken
        case .xferBegin(let id, let size, let name):
            return transfers?.take(begin: id, size: size, name: name) ?? false
        case .xferChunk(let id, let offset, let data):
            return transfers?.take(chunk: id, offset: offset, data: data) ?? false
        case .xferEnd(let id, let sha256):
            return transfers?.take(end: id, sha256: sha256) ?? false
        case .xferStatus(let id, let status, let offset):
            // Both ends of the pair see it: the sender takes its answers, the receiver the sender's CANCELLED.
            let answered = sending?.take(status: status, id: id, offset: offset) ?? false
            let cancelled = transfers?.take(status: status, id: id) ?? false
            return answered || cancelled
        case .pointAt(let x, let y):
            return pointAt?(x, y) ?? false
        case .hello, .helloAck, .ping, .pong, .state, .padState, .pinRequest, .pinAnswer, .fileBegin, .fileChunk,
            .fileEnd, .bulkHello, .mediaHello:
            // A Mac has no virtual controller to give a pad frame to, and the rest are not the phone's to send
            // once the session is live.
            return false
        }
    }

    /// Hands the phone's token to the picker, which answers it. Dropped and counted with no picker.
    private func addApp(_ token: String) -> Bool {
        guard let apps else { return false }
        // A phone with only the old grid would never show a macro past it, so to that phone the list is full there.
        let cap = macroListOn ? MacroStore.maxMacros : MacroStore.legacySlots
        appAddReply?(apps.add(token, cap: cap).rawValue)
        return true
    }

    /// A Mac has no Ctrl+wheel zoom, so zoom is Command-plus and Command-minus, one press per whole step.
    private func zoom(_ delta: Int) {
        zoomSum += delta
        while zoomSum >= Dispatcher.zoomStep {
            input.chord([.command, .equal])
            zoomSum -= Dispatcher.zoomStep
        }
        while zoomSum <= -Dispatcher.zoomStep {
            input.chord([.command, .minus])
            zoomSum += Dispatcher.zoomStep
        }
    }

    private func key(_ code: UInt16, down: Bool) -> Bool {
        guard let target = KeyMap.target(forWindows: code) else { return false }
        switch target {
        case .key(let key):
            input.key(key, down: down)
        case .media(let media):
            // A media key is a press, not a held key: the release would fire it a second time.
            if down {
                input.media(media)
            }
        case .chord(let keys):
            // Like a media key, a chord is a press: the release has nothing to undo.
            if down {
                input.chord(keys)
            }
        }
        return true
    }

    private func run(_ id: UInt8) -> Bool {
        // Macros are a block of ids, not one each. The slot is all that is taken from the frame: what it launches
        // is the store's, so a slot past the list, or no store, is dropped and counted like any unknown id.
        // The block reaches the old grid only; a macro past it is run by TEXT MACRO_RUN.
        let macroStart = Int(ActionId.macroBase.rawValue)
        if (macroStart..<(macroStart + MacroStore.legacySlots)).contains(Int(id)) {
            // The session's own keyboard, for a Shortcut or Text macro.
            return macros?.run(Int(id) - macroStart, input: input) ?? false
        }
        // The close block on the same terms: a slot, and this Mac decides what that slot is.
        let closing = Int(id) - Int(ActionId.macroCloseBase.rawValue)
        if (0..<MacroStore.legacySlots).contains(closing) {
            return macros?.close(closing) ?? false
        }
        guard let action = ActionId(rawValue: id) else { return false }

        switch action {
        case .muteToggle:
            input.media(.mute)
        case .playPause:
            input.media(.play)
        case .nextTrack:
            input.media(.next)
        case .previousTrack:
            input.media(.previous)
        case .micMuteToggle:
            return microphone.toggleMute()
        case .lock:
            input.chord(Self.lockChord)
        case .taskView:
            // Mission Control.
            input.chord([.control, .upArrow])
        case .showDesktop:
            input.chord([.f11])
        case .search:
            // Spotlight.
            input.chord([.command, .space])
        case .notifications:
            // Notification Center: Fn+N, the default since macOS 12. HW: verify; a Mac with the shortcut off or
            // older than 12 does nothing, and no TEXT 24 feature token names this control.
            input.chord([.fn, .n])
        case .macroBase, .macroCloseBase:
            // The macro blocks are handled before this switch; their cases are here only so it stays exhaustive.
            return false
        case .sleep, .hibernate, .restart, .shutDown, .powerCancel:
            return power?.run(action) ?? false
        case .appsList:
            return apps?.list() ?? false
        case .openAppsList:
            return openApps?() ?? false
        case .appsCancel:
            return apps?.cancel() ?? false
        case .macrosWatch, .macrosUnwatch:
            guard let macroWatch else { return false }
            macroWatch(action == .macrosWatch)
        case .annotateBegin, .annotateEnd, .annotateUndo, .annotateClear, .toolPen, .toolHighlighter, .toolLine,
            .toolArrow, .toolRectangle, .toolEllipse, .toolLaser, .toolLaserTrail, .toolEraser, .toolLaserPen,
            .signBegin, .signSave:
            // With no overlay behind them these are dropped, which is the honest answer.
            return annotation?.run(action) ?? false
        case .screenPeek:
            return screenPeek?() ?? false
        case .goodbye:
            guard let goodbye else { return false }
            goodbye()
        case .navBack:
            // The mouse's Back button: browsers, Finder and most apps read Command+[ as Back.
            input.chord([.command, .leftBracket])
        case .navForward:
            input.chord([.command, .rightBracket])
        case .desktopLeft:
            input.chord([.control, .leftArrow])
        case .desktopRight:
            input.chord([.control, .rightArrow])
        case .appSwitchBegin:
            // Command stays down across frames, exactly as a three-finger swipe keeps the switcher open.
            input.hold(.command)
            input.chord([.tab])
        case .appSwitchNext:
            // Without Command held this would be a bare Tab into whatever has focus.
            guard input.isHeld(.command) else { return false }
            input.chord([.tab])
        case .appSwitchPrevious:
            guard input.isHeld(.command) else { return false }
            input.chord([.shift, .tab])
        case .appSwitchEnd:
            input.release(.command)
        case .zoomReset:
            input.chord([.command, .zero])
            zoomSum = 0
        case .volumeUp:
            input.media(.soundUp)
        case .volumeDown:
            input.media(.soundDown)
        case .brightnessUp:
            return stepBrightness(Dispatcher.brightnessStep, fallback: .brightnessUp)
        case .brightnessDown:
            return stepBrightness(-Dispatcher.brightnessStep, fallback: .brightnessDown)
        case .captureRegion, .captureScreen, .captureRecord:
            // The capture lists its folders before the shortcut is pressed, so the press can be told apart from them.
            guard let capture else { return pressCapture(action) }
            return capture.run(action) { pressCapture(action) }
        case .captureCancel:
            if overlay.cancel() {
                input.chord([.escape])
            }
            capture?.cancel()
        case .padAttach, .padDetach:
            // Answered even though a Mac cannot offer a controller: the phone draws a different screen
            // depending on the token, and one that heard nothing could not say why.
            padStatusReply?(PadStatus.noDriver.rawValue)
        }
        return true
    }

    /// The system's own screenshot tools, which is why there is no capture code of ours to maintain.
    private func pressCapture(_ action: ActionId) -> Bool {
        switch action {
        case .captureRegion:
            dismissCapture(opensOverlay: true)
            input.chord([.command, .shift, .four])
        case .captureScreen:
            // Takes the shot at once and leaves no overlay open.
            dismissCapture(opensOverlay: false)
            input.chord([.command, .shift, .three])
        default:
            // Command+Shift+5 opens the capture toolbar, where recording is one click. Escape closes the toolbar,
            // but not a recording that has started: that is stopped from the menu bar, which we do not drive.
            dismissCapture(opensOverlay: true)
            input.chord([.command, .shift, .five])
        }
        return true
    }

    /// Presses Escape and waits a moment when the last capture action may have left an overlay open.
    private func dismissCapture(opensOverlay: Bool) {
        if overlay.begin(opensOverlay: opensOverlay) {
            input.chord([.escape])
            Thread.sleep(forTimeInterval: CaptureOverlay.dismissWait)
        }
    }

    /// Steps the panel from its own level when this Mac will say it; otherwise falls back to the brightness
    /// key, which works on every Mac but cannot be measured.
    private func stepBrightness(_ delta: Int, fallback: MediaKey) -> Bool {
        guard let level = brightness.read() else {
            input.media(fallback)
            return true
        }
        return brightness.set(Percent.clamp(level + delta))
    }

    private func set(_ control: UInt8, _ value: Int) -> Bool {
        guard let id = ControlId(rawValue: control) else { return false }
        switch id {
        case .volume:
            return speakers.setLevel(value)
        case .micLevel:
            return microphone.setLevel(value)
        case .brightness:
            return brightness.set(value)
        case .mediaPosition:
            return media?.seek(percent: Percent.clamp(value)) ?? false
        case .penColor:
            // The value is a palette index; the board rejects one it does not have.
            return annotation?.setColour(value) ?? false
        case .penWidth:
            // As the phone sent it; the board refuses what is out of range, 0 included.
            return annotation?.setWidth(value) ?? false
        case .penOpacity:
            return annotation?.setOpacity(value) ?? false
        case .refreshRate:
            // The value is an index into the rate list, never hertz.
            return value < display.rates.count ? display.select(value) : false
        case .captureTarget:
            return capture?.setTarget(value) ?? false
        case .clipboard:
            return clipboard?.setShared(value) ?? false
        case .notify:
            // Not built on the Mac yet, so it is dropped and counted.
            return false
        case .foregroundWatch:
            // Only 0 or 1; anything else is dropped and counted, as is a watch with no source behind it.
            guard let foregroundWatch, value <= 1 else { return false }
            foregroundWatch(value == 1)
            return true
        case .dashWatch:
            // A bit mask of what the phone draws; anything over 63 is dropped and counted.
            guard let dashWatch, value <= 63 else { return false }
            dashWatch(value)
            return true
        case .developer:
            guard let developer, value <= 1 else { return false }
            developer(value == 1)
            return true
        case .speedTest:
            guard let speedTest, value <= 1 else { return false }
            speedTest(value == 1)
            return true
        case .autoLock:
            guard let autoLock, value <= 1 else { return false }
            autoLock(value == 1)
            return true
        }
    }
}

/// The phone's TEXT MEDIA_SEEK: a signed number of whole seconds, "+10" or "-15", and where that lands in a track.
public enum MediaSeek {
    public static let maxSeconds = 600

    /// Reads "+10" or "-15": the sign always written, then 1 to 600 plain ASCII digits. Anything else (no sign, "+0",
    /// "+1e2", a space, "+601") is nil, and the frame is dropped and counted.
    public static func parse(_ text: String) -> Int? {
        let bytes = Array(text.utf8)
        guard (2...4).contains(bytes.count), bytes[0] == UInt8(ascii: "+") || bytes[0] == UInt8(ascii: "-") else {
            return nil
        }
        var magnitude = 0
        for byte in bytes.dropFirst() {
            guard (UInt8(ascii: "0")...UInt8(ascii: "9")).contains(byte) else { return nil }
            magnitude = magnitude * 10 + Int(byte - UInt8(ascii: "0"))
        }
        guard (1...maxSeconds).contains(magnitude) else { return nil }
        return bytes[0] == UInt8(ascii: "-") ? -magnitude : magnitude
    }

    /// Where a move of `delta` seconds from `position` lands, kept inside 0 to `duration`; nil with no track length.
    public static func target(position: Int, duration: Int, delta: Int) -> Int? {
        duration > 0 ? min(max(position + delta, 0), duration) : nil
    }
}
