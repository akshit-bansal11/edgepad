import Foundation

/// One connected phone: handshake, trust check (asking the owner, through `askTrust`, about a phone not trusted
/// yet), the PIN at security levels 2 and 3, the server's word through `onAdmitted`, then each frame straight into
/// the dispatcher. The Mac's own state (volume, mute, brightness) goes back as STATE frames: a snapshot after the
/// handshake, then every change `poll` finds, so the phone's dials show what the Mac is really at.
///
/// Transport-agnostic and single-threaded: the app calls every method on the main thread.
public final class Session {
    private static let mutedFlag: UInt8 = 1
    /// How long a connection may stay silent before the app's timer calls `helloTimedOut`. The timer and the
    /// log line read this one number, so they cannot disagree.
    public static let helloTimeoutSeconds: TimeInterval = 10
    /// How long a phone has to answer each PIN_REQUEST: the same minute the owner gets for the trust question.
    public static let pinTimeoutSeconds: TimeInterval = 60
    /// How often the macro apps are surveyed while the phone's grid is open.
    private static let macroSurveySeconds: TimeInterval = 1

    private enum Stage {
        case hello
        /// PIN_REQUEST sent; only PIN_ANSWER is legal until HELLO_ACK.
        case awaitingPin
        case live
    }

    public let address: String
    /// True once HELLO_ACK was sent.
    public var isLive: Bool { stage == .live }
    public private(set) var isEnded = false
    /// The phone stopped sending and this end closed the session: not the same as a link that broke, see auto-lock.
    public private(set) var wentSilent = false
    /// Takes TEXT 43 DEVICE_ID on a network link: the network server sets it, since only it knows the pairing this link
    /// proved. Only the first one after HELLO_ACK counts; nil (Bluetooth) or any later one, or a malformed one, is
    /// dropped silently and counted in `droppedDeviceIds`. Never logged.
    public var onDeviceId: ((String) -> Void)?
    /// TEXT 43 frames not acted on.
    public private(set) var droppedDeviceIds = 0
    private var deviceIdTaken = false

    private var stage = Stage.hello
    /// Counts the PIN_REQUESTs sent, so a timer armed for an earlier question cannot end the wait for a later one.
    private var questions = 0

    private let transport: Transport
    private let trust: TrustStore
    private let pin: PinStore
    /// Handed the session's end, so a question still open when a hold or a hang-up ends the session is withdrawn.
    private let askTrust: (String, Cancellation) -> Bool
    /// Arms the app's timer for one PIN_REQUEST: the closure it is handed ends the session if that question is still
    /// unanswered when called. Session keeps no timers of its own, so a test can fire the timeout by hand.
    private let schedulePinTimeout: (@escaping () -> Void) -> Void
    private let dispatcher: Dispatcher
    private let input: InputSink
    private let speakers: LevelControl
    private let microphone: LevelControl
    private let brightness: BrightnessControl
    private let display: DisplayRates
    private let identity: LinkIdentity
    private let onStatus: (String) -> Void
    /// Refused for its protocol version: the line saying so stays up after the session ends.
    public private(set) var refusedVersion = false
    /// Whether the OS discards this Mac's input right now; nil where the build does not report it.
    private let inputBlocked: (() -> Bool)?
    /// The TEXT 18 payload last sent, so the phone hears only a change.
    private var lastInputState: String?
    /// Where the batteries and the output come from; nil sends the phone neither.
    private let power: PowerSource?
    /// The TEXT 19 and TEXT 20 payloads last sent, so the phone hears only a change.
    private var lastBatteries: String?
    private var lastOutput: String?
    /// Polls since the batteries were last read. `poll()` runs twice a second, so this many is a minute.
    private var pollsSincePower = 0
    private static let pollsPerBatteryRead = 120
    /// Polls since any bytes arrived from the phone. At the app's two polls a second, `pollsBeforeSilence` is 30 s, matching
    /// `SilenceWatch.PhoneSilence` on Windows and Linux. No timer: `poll()` already runs on the app's clock.
    private var pollsSinceFrame = 0
    private static let pollsBeforeSilence = 60
    /// What the status line calls the way this phone came: "Bluetooth", "Wi-Fi" or "USB".
    private let link: String
    /// Called once trust has said yes, just before HELLO_ACK: the server decides there whether this phone may take
    /// over the Mac from the one in use. False ends the session with nothing sent.
    private let onAdmitted: (Session) -> Bool
    private let onEnded: (Session) -> Void
    /// Runs one macro icon's turn. The main queue by default, so frames that arrive meanwhile are read between
    /// icons rather than after all of them. Tests pass `{ $0() }` so the icons follow `receive` directly.
    private let schedule: (@escaping () -> Void) -> Void
    /// Runs the macro survey's next tick, or an icon waiting on the link, after a delay, once. Tests hold the ticks and
    /// fire them by hand.
    private let scheduleAfter: (TimeInterval, @escaping () -> Void) -> Void

    /// One answer to WANT_ICONS, whose icons may span many turns.
    private struct IconRun {
        let id: Int
        let macros: MacroStore
        let revision: Int
        let size: Int
        /// The macro indexes to send, in order; `from` in the send turns is a position in this list.
        let slots: [Int]
        /// The second pass, after every icon there was: site icons fetched for link macros, one at a time.
        var fetching = false
    }

    /// Which icon run may still send: each WANT_ICONS moves it on, and a run that sees it moved stops.
    private var iconRun = 0
    /// Which macro watch may still survey: a watch that starts or stops moves it on, and a tick that sees it moved
    /// stops.
    private var macroSurveyRun = 0
    /// Whether a survey's next tick is armed, so a repeated MACROS_WATCH does not survey again.
    private var isWatchingMacros = false
    /// The states the phone was last told, so it hears only a change.
    private var lastMacroOpen: String?

    private var reader = FrameReader()

    /// The owner's question is a modal one that can take a minute, during which more bytes can arrive and
    /// `receive` can be entered again. They wait here, so they are read after HELLO_ACK and not before it.
    public private(set) var isAsking = false
    private var pending: [UInt8] = []
    /// A healthy phone sends almost nothing before HELLO_ACK, so this is generous. Without it an untrusted
    /// paired device could stream megabytes during the question and have them all handled in one run.
    private static let maxPendingBytes = 64 * 1024

    private var lastVolume: Level?
    private var lastMicrophone: Level?
    private var lastBrightness: Int?
    /// The label list's subscription, kept so `end()` can let go of it and a dead session is not written to.
    private var macroWatch: MacroWatch?
    /// The app-in-front subscription, alive only while the phone asks to hear it; `end()` lets go of it.
    private var foregroundWatch: ForegroundWatch?
    /// The kind of the app in front, alive only while the foreground watch is on.
    private var appKind: ForegroundKind?
    /// The media texts and state last sent, so the phone hears only a change. The icon is sent once per app.
    private var lastMedia: (nowPlaying: String, full: String, app: String, timeline: String)?
    private var lastMediaState: [UInt8]?
    private var lastIconApp = ""
    /// The TEXT MEDIA_PLAYERS last sent, so the phone hears only a change.
    private var lastPlayerPlace: String?
    /// Answers SCREEN_PEEK one picture at a time, where this Mac can take one.
    private var screenPeek: ScreenPeek?
    private var textBoxes: TextBoxWatch?
    /// The phone's transfer socket, while it has one. It is this session's and nobody else's: see `attachBulk`.
    private var bulk: BulkLink?
    /// The phone's screen media socket, while it has one: this session's and nobody else's.
    private var view: ScreenView?
    /// macOS refused Screen Recording when the phone asked to view; told in TEXT UNAVAILABLE.
    private var screenDenied = false
    /// Cancelled by `end()`, so the owner's question about this phone is never put, or is withdrawn if it is open.
    private let ended = Cancellation()
    /// Makes this phone's side of the dashboard once it is live, handed the session's own way to send; nil where the app
    /// has no dashboard, and then nothing about it is sent.
    private let makeDashboard: ((@escaping (Frame) -> Void) -> DashboardLink)?
    /// Turns developer mode on or off when the phone asks (CONTROL 13); nil where the app has no dashboard.
    private let setDeveloper: ((Bool) -> Void)?
    /// The wake switch, read when the phone goes live: on, TEXT 9 names wake.
    private let wakeOn: () -> Bool
    /// This Mac's hardware address on a network link, nil on Bluetooth or when none is found. Sent as TEXT 51.
    private let macAddress: () -> String?
    private var dashboard: DashboardLink?
    /// The FEATURES tokens of this build, without the dashboard's, so a switch that moves can send the list again.
    private var baseFeatures: [String] = []

    public init(
        address: String,
        link: String = "Bluetooth",
        transport: Transport,
        trust: TrustStore,
        pin: PinStore,
        askTrust: @escaping (String, Cancellation) -> Bool,
        schedulePinTimeout: @escaping (@escaping () -> Void) -> Void,
        dispatcher: Dispatcher,
        input: InputSink,
        speakers: LevelControl,
        microphone: LevelControl,
        brightness: BrightnessControl,
        display: DisplayRates,
        identity: LinkIdentity,
        onStatus: @escaping (String) -> Void,
        inputBlocked: (() -> Bool)? = nil,
        power: PowerSource? = nil,
        onAdmitted: @escaping (Session) -> Bool,
        onEnded: @escaping (Session) -> Void,
        schedule: @escaping (@escaping () -> Void) -> Void = { DispatchQueue.main.async(execute: $0) },
        scheduleAfter: @escaping (TimeInterval, @escaping () -> Void) -> Void = { seconds, work in
            DispatchQueue.main.asyncAfter(deadline: .now() + seconds, execute: work)
        },
        makeDashboard: ((@escaping (Frame) -> Void) -> DashboardLink)? = nil,
        setDeveloper: ((Bool) -> Void)? = nil,
        wakeOn: @escaping () -> Bool = { false },
        macAddress: @escaping () -> String? = { nil }
    ) {
        self.address = address
        self.link = link
        self.transport = transport
        self.trust = trust
        self.pin = pin
        self.askTrust = askTrust
        self.schedulePinTimeout = schedulePinTimeout
        self.dispatcher = dispatcher
        self.input = input
        self.speakers = speakers
        self.microphone = microphone
        self.brightness = brightness
        self.display = display
        self.identity = identity
        self.onStatus = onStatus
        self.inputBlocked = inputBlocked
        self.power = power
        self.onAdmitted = onAdmitted
        self.onEnded = onEnded
        self.schedule = schedule
        self.scheduleAfter = scheduleAfter
        self.makeDashboard = makeDashboard
        self.setDeveloper = setDeveloper
        self.wakeOn = wakeOn
        self.macAddress = macAddress
    }

    /// Bytes from the phone, in arrival order.
    public func receive(_ bytes: [UInt8]) {
        guard !isEnded else { return }
        pollsSinceFrame = 0
        if isAsking {
            guard pending.count + bytes.count <= Session.maxPendingBytes else {
                Log.write("Session with \(address) ended: it sent too much while the owner was being asked")
                end()
                return
            }
            pending.append(contentsOf: bytes)
            return
        }
        process(bytes)
    }

    /// The app calls this once the connection has been open for ten seconds. A paired device that connects and
    /// says nothing would otherwise hold the one session this Mac serves for as long as the link stayed up.
    /// A phone that has reached the PIN question is not ended here: its own timeout covers it.
    public func helloTimedOut() {
        guard stage == .hello, !isEnded, !isAsking else { return }
        Log.write("Refused \(address): no HELLO within \(Int(Session.helloTimeoutSeconds)) s")
        end()
    }

    /// The app calls this twice a second. A change made on the Mac itself reaches the phone's dials here.
    public func poll() {
        guard isLive, !isEnded else { return }
        bulk?.tick(held: dispatcher.transfers?.holding == true || dispatcher.sending?.holding == true)
        pollsSinceFrame += 1
        if pollsSinceFrame >= Session.pollsBeforeSilence {
            Log.write("Session with \(address) ended: no frame for 30 s")
            wentSilent = true
            end()
            return
        }
        if let level = speakers.read(), level != lastVolume {
            lastVolume = level
            sendLevel(.volume, level)
        }
        if let level = microphone.read(), level != lastMicrophone {
            lastMicrophone = level
            sendLevel(.micLevel, level)
        }
        if let percent = brightness.read(), percent != lastBrightness {
            lastBrightness = percent
            sendBrightness(percent)
        }
        pollsSincePower += 1
        if pollsSincePower >= Session.pollsPerBatteryRead { sendPower() }
        sendMedia()
    }

    /// TEXT 19 and TEXT 20: rereads both and sends whichever differs from what the phone was last told.
    private func sendPower() {
        guard let power, !isEnded, stage == .live else { return }
        pollsSincePower = 0
        let batteries = PowerText.encodeBatteries(power.batteries())
        if batteries != lastBatteries {
            lastBatteries = batteries
            send(.text(kind: TextKind.batteries.rawValue, value: batteries))
        }
        guard !isEnded else { return }
        let output = PowerText.encodeOutput(power.output())
        if output != lastOutput {
            lastOutput = output
            send(.text(kind: TextKind.output.rawValue, value: output))
        }
    }

    /// TEXT 0, 1, 2 and 26 and the position STATE, each only on a change, then the icon once per app. The player's
    /// own notifications call this, and so does `poll()` for the extrapolated position: no timer of its own.
    private func sendMedia() {
        guard let source = dispatcher.media, !isEnded, stage == .live else { return }
        let info = source.read()
        let nowPlaying = info.identity.isEmpty ? "" : TitleCleaner.nowPlaying(title: info.title, artist: info.artist)
        let artist = info.artist.trimmingCharacters(in: .whitespacesAndNewlines)
        let line = artist.isEmpty ? info.title : info.title + " - " + info.artist
        let full = line != nowPlaying ? line : ""
        let timeline = info.durationSeconds > 0 ? "\(info.positionSeconds)/\(info.durationSeconds)" : ""
        let was = lastMedia
        lastMedia = (nowPlaying, full, info.app, timeline)
        if nowPlaying != was?.nowPlaying { send(.text(kind: TextKind.nowPlaying.rawValue, value: nowPlaying)) }
        guard !isEnded else { return }
        if full != was?.full && !(was == nil && full.isEmpty) {
            send(.text(kind: TextKind.nowPlayingFull.rawValue, value: full))
        }
        guard !isEnded else { return }
        if info.app != was?.app { send(.text(kind: TextKind.app.rawValue, value: info.app)) }
        guard !isEnded else { return }
        if timeline != was?.timeline { send(.text(kind: TextKind.timeline.rawValue, value: timeline)) }
        guard !isEnded else { return }
        let percent = info.durationSeconds > 0 ? Percent.clamp(info.positionSeconds * 100 / info.durationSeconds) : 0
        let state = [UInt8(percent), info.playing ? 1 : 0]
        if state != lastMediaState {
            lastMediaState = state
            send(.state(control: ControlId.mediaPosition.rawValue, value: state[0], flags: state[1]))
        }
        if source.switchesPlayers {
            let place = source.playerPlace
            if place != lastPlayerPlace {
                lastPlayerPlace = place
                send(.text(kind: TextKind.mediaPlayers.rawValue, value: place))
            }
            guard !isEnded else { return }
        }
        appKind?.setPlaying(info.playingBundle)
        sendMediaIcon(info, from: source)
    }

    private func sendMediaIcon(_ info: MediaInfo, from source: MediaSource) {
        guard !info.identity.isEmpty, info.app != lastIconApp, let blobs = dispatcher.mediaBlobs else { return }
        lastIconApp = info.app
        guard let png = source.icon(forApp: info.app) else { return }
        blobs.send(.mediaIcon, label: info.app, data: png)
    }

    /// Idempotent. Anything still held down is lifted first: a link dropped mid-gesture must never leave
    /// Command or a mouse button stuck with nothing left alive to release it.
    public func end() {
        guard !isEnded else { return }
        isEnded = true
        ended.cancel()
        input.releaseAll()
        dispatcher.padStatusReply = nil
        dispatcher.macroWatch = nil
        dispatcher.macroListAsk = nil
        dispatcher.macroIconsAsk = nil
        dispatcher.foregroundWatch = nil
        dispatcher.openApps = nil
        dispatcher.mediaSwitch = nil
        dispatcher.screenPeek = nil
        screenPeek = nil
        dispatcher.clicked = nil
        if let failures = textBoxes?.failures, failures > 0 {
            Log.write("Text box checks with no answer: \(failures)")
        }
        textBoxes = nil
        foregroundWatch?.cancel()
        foregroundWatch = nil
        appKind?.stop()
        appKind = nil
        macroWatch?.cancel()
        macroWatch = nil
        power?.changed = nil
        dispatcher.media?.changed = nil
        // Only the callback: a countdown already up keeps running, and a phone that reconnects is told of it.
        dispatcher.power?.stateChanged = nil
        // The overlay goes with the session: a phone that vanishes mid-drawing must leave no layer on the screen.
        dispatcher.annotation?.end()
        dispatcher.capture?.end()
        dispatcher.clipboard?.end()
        dispatcher.transfers?.end()
        dispatcher.sending?.end()
        bulk?.close()
        view?.end()
        dispatcher.apps?.end()
        dispatcher.appAddReply = nil
        dispatcher.dashWatch = nil
        dispatcher.stopKnown = nil
        dispatcher.speedTest = nil
        dispatcher.permAnswer = nil
        // Stops counting this phone before its host goes, so an approval waiting on it goes back to the agent.
        dashboard?.dispose()
        dashboard = nil
        if dispatcher.dropped > 0 {
            Log.write("Session with \(address): \(dispatcher.dropped) frames dropped")
        }
        transport.close()
        onEnded(self)
    }

    private func process(_ bytes: [UInt8]) {
        let frames: [Frame]
        do {
            frames = try reader.append(bytes)
        } catch {
            Log.write("Session with \(address) ended: \(error)")
            end()
            return
        }

        for frame in frames {
            guard !isEnded else { return }
            switch stage {
            case .hello:
                greet(frame)
            case .awaitingPin:
                answerPin(frame)
            case .live:
                handleLive(frame)
            }
        }

        // After the rest of this read, so nothing is handled out of arrival order. Bytes held while the owner was
        // asked reach the PIN question too, where anything but PIN_ANSWER ends the session.
        if stage != .hello, !isEnded, !pending.isEmpty {
            let waiting = pending
            pending = []
            process(waiting)
        }
    }

    private func greet(_ frame: Frame) {
        guard case .hello(let version) = frame else {
            Log.write("Refused \(address): no valid HELLO")
            end()
            return
        }

        guard version == ProtocolConstants.version else {
            refusedVersion = true
            // Answered with this Mac's version, so the phone can say which side needs updating.
            send(.helloAck(version: ProtocolConstants.version))
            Log.write("Refused \(address): it speaks protocol \(version), this Mac \(ProtocolConstants.version)")
            onStatus(
                StatusText.mismatch(name: address, phoneVersion: version, laptopVersion: ProtocolConstants.version))
            end()
            return
        }

        // A phone locked out by wrong PINs is told so and closed before the owner is asked anything, so
        // guessing cannot also be a way to keep the trust question on the owner's screen.
        if lockedOut() {
            onStatus(tr("Status_RefusedLockedOut", "Refused a phone locked out after wrong PINs"))
            end()
            return
        }

        // HELLO_ACK waits on the owner's answer, and a refusal closes the link without one: the same
        // bytes a phone it did not trust has always been sent, so no phone needs to learn anything new.
        //
        // A session ended before the question (a hold for the owner's Security panel, a hang-up) is never asked
        // about, and one ended while it is open has its answer ignored, a yes included. Both throw rather than
        // answer no, so the owner is not recorded as having declined a phone they never answered about.
        isAsking = true
        let admission: TrustStore.Admission
        do {
            admission = try trust.admission(address) {
                try ended.check()
                let yes = askTrust(address, ended)
                try ended.check()
                return yes
            }
        } catch {
            isAsking = false
            Log.write("Refused \(address): its session ended before the owner answered")
            end()
            return
        }
        isAsking = false
        guard !isEnded else { return }
        guard admission == .admitted else {
            refused(admission)
            end()
            return
        }

        // The PIN at levels 2 and 3, and still before onAdmitted: a phone that has not given it must never be able
        // to end the connected phone's session. Level 1 sends nothing here, as before there was a PIN.
        guard pin.required(address) else {
            admit()
            return
        }
        // Checked again here, not only before the trust question: another connection from the same address may
        // have used up the tries while the owner was answering.
        if lockedOut() {
            onStatus(tr("Status_RefusedPin", "Refused a phone that did not give the right PIN"))
            end()
            return
        }
        askForPin(attemptsLeft: pin.attemptsLeft(address))
    }

    /// Logs and says why trust turned the phone away. With another phone's question open the status line is left
    /// alone: it is asking the owner something, and that line is the one that matters.
    private func refused(_ admission: TrustStore.Admission) {
        switch admission {
        case .admitted, .declined:
            // A count, not the list: the log is plain text anyone with the user's files can read, and the trusted
            // phones' identities are the one thing it must not hand out. The menu shows the list to the owner.
            Log.write("Refused \(address): not trusted; this Mac trusts \(trust.trustedPhones.count) phone(s)")
            onStatus(tr("Status_RefusedUntrusted", "Refused a phone it does not trust"))
        case .otherQuestionOpen:
            Log.write("Refused \(address): the owner is being asked about another phone")
        case .unreadable:
            Log.write("Refused \(address): the trusted phones cannot be read")
            onStatus(tr("Core_RefusedUnreadable", "Refused a phone: the trusted phones cannot be read"))
        case .notForgotten:
            Log.write("Refused \(address): it was forgotten, but could not be removed from the trusted phones")
            onStatus(tr("Core_RefusedForgotten", "Refused a phone that was forgotten here"))
        }
    }

    /// The phone's answer to PIN_REQUEST. The check runs PBKDF2 on the main thread, hundreds of milliseconds at the
    /// real work factor; it happens once per question, and the session has nothing else to do while it waits.
    private func answerPin(_ frame: Frame) {
        guard case .pinAnswer(let answer) = frame else {
            // A protocol error, like a bad flag byte: the phone was asked one question and answered another.
            Log.write("Session with \(address) ended: it sent another frame instead of the PIN")
            end()
            return
        }

        switch pin.check(address, answer) {
        case .accepted:
            Log.write("PIN accepted for \(address)")
            admit()
        case .wrong(let attemptsLeft):
            Log.write("PIN rejected for \(address)")
            askForPin(attemptsLeft: attemptsLeft)
        case .locked(let seconds):
            send(.pinRequest(attemptsLeft: 0, lockedSeconds: UInt16(clamping: seconds)))
            Log.write("PIN rejected for \(address): locked out for \(seconds) s")
            onStatus(tr("Status_RefusedPin", "Refused a phone that did not give the right PIN"))
            end()
        case .unavailable:
            // Unreadable settings, no PIN, or the PIN or level changed while this answer was being hashed. Not the
            // phone's fault, so not counted against it; but nothing proved it may come in either, and it is closed
            // without HELLO_ACK to connect again under whatever is now in force.
            Log.write("Refused \(address): its PIN could not be checked against the current security settings")
            onStatus(tr("Status_RefusedPin", "Refused a phone that did not give the right PIN"))
            end()
        }
    }

    /// Sends PIN_REQUEST and arms its timeout. Armed for each question, so a phone gets a full minute for every try
    /// rather than a minute for all five.
    private func askForPin(attemptsLeft: Int) {
        send(.pinRequest(attemptsLeft: UInt8(clamping: attemptsLeft), lockedSeconds: 0))
        guard !isEnded else { return }
        stage = .awaitingPin
        questions += 1
        let question = questions
        schedulePinTimeout { [weak self] in self?.pinTimedOut(question) }
    }

    private func pinTimedOut(_ question: Int) {
        guard stage == .awaitingPin, question == questions, !isEnded else { return }
        Log.write("Refused \(address): no PIN within \(Int(Session.pinTimeoutSeconds)) s")
        end()
    }

    /// Sends the lock-out reply and returns true when this phone is locked out. Only where a PIN is required, so
    /// level 1 never sends a PIN frame, even with failures still counted from before the level was lowered.
    private func lockedOut() -> Bool {
        guard pin.required(address), let wait = pin.lockedFor(address) else { return false }
        // Rounded up and kept in the frame's u16, so a phone told to wait is never let back early.
        let seconds = UInt16(clamping: max(1, Int(wait.rounded(.up))))
        send(.pinRequest(attemptsLeft: 0, lockedSeconds: seconds))
        Log.write("Refused \(address): locked out after wrong PINs for \(seconds) s more")
        return true
    }

    /// Hands the phone to the server and, if it is taken, sends HELLO_ACK and goes live.
    private func admit() {
        guard onAdmitted(self) else {
            Log.write("Refused \(address): trusted, but not taken now: phones are being forgotten, or it lost the Mac")
            end()
            return
        }

        send(.helloAck(version: ProtocolConstants.version))
        guard !isEnded else { return }
        stage = .live
        Log.write("Connected \(address)")
        onStatus(StatusText.connected(address, over: link))
        reportState()
    }

    private func handleLive(_ frame: Frame) {
        dispatcher.transfers?.heard()
        switch frame {
        case .ping(let time):
            send(.pong(time: time))
        case .text(let kind, let value) where kind == TextKind.wantIcons.rawValue:
            // Not a frame the dispatcher should count as dropped, whether or not there is anything to send.
            startIcons(size: MacroIconChunks.snap(value, max: MacroIconChunks.largestSize), asked: nil)
        case .text(let kind, let value) where kind == TextKind.deviceId.rawValue:
            // The link's business, not the dispatcher's.
            guard let take = onDeviceId, !deviceIdTaken, PairedLinks.isDeviceId(value) else {
                droppedDeviceIds += 1
                return
            }
            deviceIdTaken = true
            take(value)
        case .xferBegin, .xferChunk, .xferEnd:
            // The phone sends a file here only once it has no transfer socket: the one held is dead to it, and an
            // answer written there would be lost.
            bulk?.close()
            dispatcher.handle(frame)
        default:
            dispatcher.handle(frame)
        }
    }

    /// TEXT 18: tells a live phone when input is blocked or allowed again. Called after the device text and whenever
    /// the app sees the permission change; sends nothing when the phone already has that state.
    public func sendInputState() {
        guard let inputBlocked, !isEnded, stage == .live else { return }
        let state = inputBlocked() ? "blocked" : "ok"
        guard state != lastInputState else { return }
        let changed = lastInputState != nil
        lastInputState = state
        send(.text(kind: TextKind.inputState.rawValue, value: state))
        // Auto-lock types the lock shortcut, so a grant or a revoke changes whether autolock is named.
        if changed, dispatcher.autoLock != nil, !isEnded {
            sendFeatures(liveFeatures())
        }
    }

    /// FEATURE autolock: the app's auto-lock takes CONTROL 15 and this Mac can type the lock shortcut now. Without
    /// Accessibility or event posting the lock would silently not happen, so the phone is not offered the switch.
    private var canAutoLock: Bool { dispatcher.autoLock != nil && !(inputBlocked?() ?? false) }

    /// What the phone's dials start from, in the order docs/PROTOCOL.md describes.
    private func reportState() {
        send(.text(kind: TextKind.device.rawValue, value: identity.deviceText))
        sendInputState()
        if let level = speakers.read() {
            lastVolume = level
            sendLevel(.volume, level)
        }
        if let level = microphone.read() {
            lastMicrophone = level
            sendLevel(.micLevel, level)
        }
        if let percent = brightness.read() {
            lastBrightness = percent
            sendBrightness(percent)
        }

        // The rate list goes first because the level is an index into it. A display that offers nothing
        // sends an empty list, and the phone's dial then has no travel.
        display.refresh()
        let rates = display.rates.map { String($0) }.joined(separator: "/")
        send(.text(kind: TextKind.refreshRates.rawValue, value: rates))
        if let current = display.current {
            send(.state(control: ControlId.refreshRate.rawValue, value: UInt8(clamping: current), flags: 0))
        }

        // Written like a PONG and not like a watcher's report: a dead link here should end the session. The
        // opening answer is sent before the phone can ask, so it can hide the pad rather than offer a button
        // that quietly does nothing.
        // A capture or a blob on its way writes through the session, so a dead link ends the session here as for any
        // send.
        let write: (Frame) -> Bool = { [weak self] frame in
            guard let self, !self.isEnded else { return false }
            self.send(frame)
            return !self.isEnded
        }
        let backlog: () -> Int = { [weak self] in self?.transport.backlog ?? 0 }
        dispatcher.capture?.send = write
        dispatcher.capture?.backlog = backlog
        dispatcher.clipboard?.sender.output = write
        dispatcher.clipboard?.sender.backlog = backlog
        dispatcher.apps?.sender.output = write
        dispatcher.apps?.sender.backlog = backlog
        dispatcher.mediaBlobs?.output = write
        dispatcher.mediaBlobs?.backlog = backlog
        dispatcher.transfers?.reply = { [weak self] frame in _ = self?.sendTransfer(frame) }
        dispatcher.sending?.output = { [weak self] frame in self?.sendTransfer(frame) ?? false }
        dispatcher.sending?.backlog = { [weak self] in self?.bulk?.backlog ?? self?.transport.backlog ?? 0 }
        dispatcher.sending?.onBulkSocket = { [weak self] in self?.bulk != nil }
        dispatcher.sending?.outputBulk = { [weak self] bytes in self?.sendTransfer(bytes: bytes) ?? false }
        dispatcher.stopKnown = { [weak self] in
            self?.send(.text(kind: TextKind.xferStop.rawValue, value: ""))
        }
        dispatcher.padStatusReply = { [weak self] status in
            self?.send(.text(kind: TextKind.padStatus.rawValue, value: status))
        }
        send(.text(kind: TextKind.padStatus.rawValue, value: PadStatus.noDriver.rawValue))

        // Only what this build can do: the phone hides a feature that is not named, so naming one that is not
        // here would be a button that quietly does nothing.
        var features = [Feature.capture.rawValue]
        if let annotation = dispatcher.annotation {
            features.insert(Feature.annotate.rawValue, at: 0)
            // Written like the pad's status, for the same reason: a dead link here should end the session.
            annotation.signStatusReply = { [weak self] status in
                self?.send(.text(kind: TextKind.signStatus.rawValue, value: status))
            }
            annotation.screenSizeChanged = { [weak self] in self?.sendScreenSize() }
        }
        if dispatcher.apps != nil {
            features.append(Feature.apps.rawValue)
            // Written like the pad's status, for the same reason: a dead link here should end the session.
            dispatcher.appAddReply = { [weak self] status in
                self?.send(.text(kind: TextKind.appAddStatus.rawValue, value: status))
            }
        }
        if dispatcher.macros?.seesApps == true {
            features.append(Feature.running.rawValue)
            dispatcher.macroWatch = { [weak self] open in self?.watchMacroApps(open) }
        }
        if dispatcher.foreground?.available == true {
            features.append(Feature.foreground.rawValue)
            features.append(Feature.appKind.rawValue)
            features.append(Feature.openApps.rawValue)
            dispatcher.openApps = { [weak self] in self?.sendOpenApps() ?? false }
            dispatcher.foregroundWatch = { [weak self] on in self?.watchForeground(on) }
        }
        if dispatcher.clipboard?.isAllowed == true {
            features.append(Feature.clipboard.rawValue)
        }
        if dispatcher.navKeys {
            features.append(Feature.navKeys.rawValue)
        }
        if dispatcher.media?.seeksBySeconds == true {
            features.append(Feature.seek.rawValue)
        }
        if let control = dispatcher.power {
            features += PowerControl.features(control.caps)
            control.stateChanged = { [weak self] state in
                self?.send(.text(kind: TextKind.powerState.rawValue, value: state))
            }
        }
        // Every media source reports its changes.
        dispatcher.media?.changed = { [weak self] in self?.sendMedia() }
        features += newFeatures()
        // A click of this phone's may leave a text box focused; only this phone hears of it, and only "yes".
        if let probe = dispatcher.focusedTextBox {
            let watch = TextBoxWatch(
                probe: probe,
                found: { [weak self] in self?.send(.text(kind: TextKind.textBox.rawValue, value: "")) },
                after: scheduleAfter,
                main: schedule)
            textBoxes = watch
            dispatcher.clicked = { [weak watch] in watch?.clicked() }
            features.append(Feature.textBox.rawValue)
        }
        baseFeatures = features
        // Only for a session still live: one that already ended never disposes a link made now, and the phone would
        // stay counted with approvals waiting on it.
        if let makeDashboard, !isEnded {
            let link = makeDashboard { [weak self] frame in self?.send(frame) }
            dashboard = link
            features += link.features()
            dispatcher.dashWatch = { [weak link] mask in link?.onWatch(mask) }
            dispatcher.speedTest = { [weak link] start in link?.onSpeedTest(start) }
            dispatcher.developer = setDeveloper
            dispatcher.permAnswer = { [weak link] wire in link?.answer(wire) ?? false }
        }
        sendFeatures(features)
        // TEXT 51, once: this admitted phone, a network link only (nil on Bluetooth), never logged.
        if features.contains(Feature.wake.rawValue), let mac = macAddress() {
            send(.text(kind: TextKind.macAddress.rawValue, value: mac))
        }
        if let state = dispatcher.power?.currentState(), !state.isEmpty {
            send(.text(kind: TextKind.powerState.rawValue, value: state))
        }
        if let link = dashboard, !isEnded {
            if !unavailableTokens().isEmpty {
                sendUnavailable()
            }
            link.start()
        }
        send(.text(kind: TextKind.macroCap.rawValue, value: String(MacroStore.maxMacros)))
        // Best effort, and this Mac does not record on its own: it is idle until it does.
        send(.text(kind: TextKind.captureState.rawValue, value: CaptureStateToken.idle.rawValue))
        sendScreenSize()
        power?.changed = { [weak self] in self?.sendPower() }
        sendPower()
        sendMedia()

        // Watched rather than sent once, so a macro the owner adds while the phone is connected reaches it. With
        // no store the list is empty, and the phone then says to add some on the Mac instead of drawing a broken
        // grid.
        if let macros = dispatcher.macros {
            macroWatch = macros.watch { [weak self, weak macros] names in
                guard let self else { return }
                self.send(.text(kind: TextKind.macros.rawValue, value: names))
                // The folders, then each named macro's kind and folder, after the names they describe: a phone that
                // starts over on a new list has the names by then.
                guard let macros, !self.isEnded else { return }
                let folders = macros.folders
                self.send(.text(kind: TextKind.macroFolders.rawValue, value: MacroWire.folders(folders)))
                guard !self.isEnded else { return }
                self.send(
                    .text(
                        kind: TextKind.macroPreview.rawValue,
                        value: MacroWire.preview(macros.macros, folders: folders)))
                // A phone that pages the list (FEATURE macrolist) is not sent the old grid's kinds; it asks by TEXT 53.
                guard !self.isEnded, !self.dispatcher.macroListOn else { return }
                let info = MacroWire.info(macros.macros, folders: folders, count: MacroWire.count(ofNames: names))
                self.send(.text(kind: TextKind.macroInfo.rawValue, value: info))
            }
            dispatcher.macroListAsk = { [weak self, weak macros] start, folder, query in
                guard let self, let macros, !self.isEnded else { return }
                let page = MacroWire.page(
                    macros.macros, folders: macros.folders, start: start, folder: folder, query: query)
                self.send(.text(kind: TextKind.macroPage.rawValue, value: page))
            }
            dispatcher.macroIconsAsk = { [weak self] side, indexes in
                self?.startIcons(size: MacroIconChunks.snap(side, max: MacroIconChunks.largestSize), asked: indexes)
            }
        } else {
            send(.text(kind: TextKind.macros.rawValue, value: ""))
        }
    }

    /// The 5.4.0 tokens, each only where this Mac can do what it names, with what each needs wired up. A phone that
    /// does not know a token ignores it.
    private func newFeatures() -> [String] {
        var features: [String] = []
        if let annotation = dispatcher.annotation {
            // The eraser and the laser pen are the board's own, so every overlay has them.
            features.append(Feature.annotate2.rawValue)
            if annotation.canPeek, let blobs = dispatcher.mediaBlobs {
                let peek = ScreenPeek(
                    capture: { [weak annotation] done in
                        guard let annotation else {
                            done(nil)
                            return
                        }
                        annotation.peek(done)
                    },
                    send: { [weak blobs] jpeg, sent in
                        guard let blobs else {
                            sent()
                            return
                        }
                        blobs.send(.screenPeek, label: "", data: jpeg, finished: { _ in sent() })
                    },
                    // No share to ask is locked.
                    locked: { [weak self] in self?.dispatcher.screenShare?.locked ?? true })
                screenPeek = peek
                // Only while Annotate is open on this Mac: outside it the ask is dropped and counted.
                dispatcher.screenPeek = { [weak peek, weak annotation] in
                    guard annotation?.annotating == true, let peek else { return false }
                    return peek.ask()
                }
                features.append(Feature.screenPeek.rawValue)
            }
        }
        if dispatcher.macros != nil {
            features.append(Feature.macroFolders.rawValue)
            // Up to 1000 macros, paged by TEXT 53 to 56 when the phone names it too; else the first-15 grid.
            features.append(Feature.macroList.rawValue)
            dispatcher.offersMacroList = true
        }
        // The phone sends AUTO_LOCK only to a Mac that names it, and only the app's auto-lock can take it.
        if canAutoLock {
            features.append(Feature.autoLock.rawValue)
        }
        // Files past 2 GiB on Wi-Fi and USB, checked a block at a time; in force only when the phone names it too.
        if dispatcher.transfers != nil {
            features.append(Feature.bigFiles.rawValue)
            features.append(Feature.folders.rawValue)
        }
        if dispatcher.media?.switchesPlayers == true {
            features.append(Feature.mediaSwitch.rawValue)
            // After a switch the new card goes at once, so the phone keeps nothing of the other players.
            dispatcher.mediaSwitch = { [weak self] delta in
                guard let self, let source = self.dispatcher.media, source.switchPlayer(delta) else { return false }
                self.sendMedia()
                return true
            }
        }
        // This screen on the phone: a media socket, so never over Bluetooth.
        if dispatcher.screenShare != nil && self.link != "Bluetooth" {
            features.append(Feature.screen.rawValue)
        }
        // The menu's "Pair a phone" shows a QR code a phone can pair by.
        features.append(Feature.qrPair.rawValue)
        // Only while "Show phone notifications" is on: the app sets the handler then and clears it when it goes off.
        if dispatcher.showPhoneNotification != nil {
            features.append(Feature.phoneNotify.rawValue)
        }
        // Wake-on-LAN, only while the menu's wake switch is on.
        if wakeOn() {
            features.append(Feature.wake.rawValue)
        }
        return features
    }

    /// "Show phone notifications" moved: `show` is the handler while it is on, nil while off. A live phone is sent
    /// FEATURES afresh, so it starts or stops sending without a reconnect.
    public func phoneNotifyChanged(_ show: ((PhoneNotification) -> Void)?) {
        dispatcher.showPhoneNotification = show
        guard isLive, !isEnded else { return }
        baseFeatures.removeAll { $0 == Feature.phoneNotify.rawValue }
        if show != nil {
            baseFeatures.append(Feature.phoneNotify.rawValue)
        }
        sendFeatures(liveFeatures())
    }

    /// The phone named its features and not phonenotify: its switch, or its access, is off.
    public var phoneNotifyOffOnPhone: Bool {
        !dispatcher.phoneFeatures.isEmpty && !dispatcher.phoneFeatures.contains(Feature.phoneNotify.rawValue)
    }

    /// The wake switch moved: a live phone is sent FEATURES afresh and, turned on, TEXT 51: a network link only, never
    /// logged.
    public func wakeChanged() {
        guard isLive, !isEnded else { return }
        sendFeatures(liveFeatures())
        guard !isEnded, wakeOn(), let mac = macAddress() else { return }
        send(.text(kind: TextKind.macAddress.rawValue, value: mac))
    }

    /// Sends the owner's reply to the phone's notification `id` as TEXT NOTIFY_REPLY, only while phonenotify is in
    /// force; the phone drops an id it no longer holds.
    public func replyToPhone(id: String, text: String) {
        guard isLive, !isEnded, dispatcher.phoneNotifyOn else { return }
        send(.text(kind: TextKind.notifyReply.rawValue, value: PhoneNotification.reply(id: id, text: text)))
    }

    /// TEXT 64 and TEXT 9, the pair that names what this Mac has.
    private func sendFeatures(_ tokens: [String]) {
        FeatureList.frames(tokens).forEach(send)
    }

    /// FEATURES as they stand now: the power tokens follow what is allowed now (a denied restart or shutdown goes), not
    /// what HELLO said, and the dashboard's are added.
    private func liveFeatures() -> [String] {
        let power = Set(PowerControl.features([.sleep, .hibernate, .restart, .shutDown]))
        let autoLock = Feature.autoLock.rawValue
        let clipboard = Feature.clipboard.rawValue
        let wake = Feature.wake.rawValue
        let kept = baseFeatures.filter { !power.contains($0) && $0 != autoLock && $0 != clipboard && $0 != wake }
        return kept + (canAutoLock ? [autoLock] : []) + (dispatcher.clipboard?.isAllowed == true ? [clipboard] : [])
            + (wakeOn() ? [wake] : [])
            + PowerControl.features(dispatcher.power?.caps ?? []) + (dashboard?.features() ?? [])
    }

    /// An Integrations switch moved: the dashboard is made again on what is on now, and the phone is sent FEATURES and
    /// UNAVAILABLE afresh, so a tile appears or goes without a reconnect.
    public func dashboardChanged() {
        guard isLive, !isEnded, let link = dashboard else { return }
        link.rebuild()
        sendFeatures(liveFeatures())
        guard !isEnded else { return }
        sendUnavailable()
    }

    /// TEXT UNAVAILABLE replaces the last one, so the dashboard's and the screen's go together.
    private func unavailableTokens() -> [String] {
        let screen = Feature.screen.rawValue + ":" + UnavailableReason.noPermission.rawValue
        return (dashboard?.unavailable() ?? []) + (screenDenied ? [screen] : []) + switchedOff()
    }

    /// This Mac's switches that are off, so the phone does not show them as missing. Said beside the dashboard's.
    private func switchedOff() -> [String] {
        guard dashboard != nil else { return [] }
        var off: [String] = []
        if dispatcher.clipboard?.isAllowed == false {
            off.append(Feature.clipboard.rawValue + ":" + UnavailableReason.off.rawValue)
        }
        if dispatcher.showPhoneNotification == nil {
            off.append(Feature.phoneNotify.rawValue + ":" + UnavailableReason.off.rawValue)
        }
        return off
    }

    private func sendUnavailable() {
        send(.text(kind: TextKind.unavailable.rawValue, value: unavailableTokens().joined(separator: "/")))
    }

    /// Whether this phone's view has its panel up.
    public var isViewed: Bool { view?.isShowing ?? false }

    /// The menu's Stop: the panel's, for a keyboard, which cannot reach a panel that never takes focus.
    public func stopViewing() {
        view?.stopPressed()
    }

    /// Takes the phone's screen media socket, answering HELLO_ACK on it: only for this version, this live session's
    /// address, over the network, and only stream 1. It never asks trust, takes a PIN or admits. A view already open is
    /// ended and replaced. Nil, with the socket left for the caller to close, in every other case.
    public func attachScreen(
        address from: String, version: UInt8, stream: UInt8, phone: String, transport socket: Transport
    ) -> ScreenView? {
        guard isLive, !isEnded, version == ProtocolConstants.version, stream == 1, link != "Bluetooth",
            from.caseInsensitiveCompare(address) == .orderedSame, let share = dispatcher.screenShare
        else { return nil }
        view?.end()
        guard socket.send(FrameCodec.encode(.helloAck(version: ProtocolConstants.version))) else { return nil }
        let opened = ScreenView(
            share: share, transport: socket, input: input, phone: phone,
            stopped: { [weak self] in self == nil },
            permission: { [weak self] granted in
                guard let self, self.screenDenied == granted else { return }
                self.screenDenied = !granted
                self.sendUnavailable()
            })
        opened.onEnded = { [weak self, weak opened] in
            guard let self, self.view === opened else { return }
            self.view = nil
            self.dispatcher.pointAt = nil
            self.dispatcher.inputHeld = nil
        }
        view = opened
        dispatcher.pointAt = { [weak opened] x, y in opened?.point(x, y) ?? false }
        dispatcher.inputHeld = { [weak opened] in opened?.inputHeld ?? false }
        return opened
    }

    /// The phone started or stopped hearing the app in front. The source is asked only now, so a Mac nobody watches runs
    /// no observer. A repeated start replaces the watch, which sends the current app afresh.
    private func watchForeground(_ on: Bool) {
        foregroundWatch?.cancel()
        foregroundWatch = nil
        appKind?.stop()
        appKind = nil
        guard on, !isEnded, let source = dispatcher.foreground else { return }
        let kind = ForegroundKind(
            samePlayer: { $0.caseInsensitiveCompare($1) == .orderedSame },
            send: { [weak self] text in
                guard let self, !self.isEnded else { return }
                self.send(.text(kind: TextKind.foregroundKind.rawValue, value: text))
            })
        appKind = kind
        // What already plays counts from the first report, not from the next media change.
        if let info = dispatcher.media?.read() { kind.setPlaying(info.playingBundle) }
        kind.start()
        foregroundWatch = source.watch { [weak self] app in
            guard let self, !self.isEnded else { return }
            self.send(.text(kind: TextKind.foregroundApp.rawValue, value: app))
            // The part before the slash is the token; "" when nothing is known.
            kind.setForeground(String(app.prefix { $0 != "/" }))
        }
    }

    /// OPEN_APPS_LIST: one answer, built now from what the source sees and the macros already added.
    private func sendOpenApps() -> Bool {
        guard !isEnded, let source = dispatcher.foreground else { return false }
        let targets = (dispatcher.macros?.macros ?? []).map(\.target)
        for chunk in OpenApps.chunks(OpenApps.body(source.openApps(macroTargets: targets))) {
            send(.text(kind: TextKind.openApps.rawValue, value: chunk))
        }
        return true
    }

    /// The phone's macro grid opened or closed. Each opening hears the state afresh, whatever was last sent: at once
    /// when no survey is running, and from the next tick when one is, since the phone also sends MACROS_WATCH each time
    /// its macro list changes and a survey is the dear part.
    private func watchMacroApps(_ open: Bool) {
        lastMacroOpen = nil
        if open && isWatchingMacros {
            return
        }
        isWatchingMacros = open
        macroSurveyRun += 1
        if open {
            surveyMacroApps(run: macroSurveyRun)
        }
    }

    /// One survey, one send if it changed anything, and the next tick. `end()` stops it through `isEnded`.
    private func surveyMacroApps(run: Int) {
        guard !isEnded, run == macroSurveyRun, let macros = dispatcher.macros else { return }
        let states = macros.openStates()
        let texts = MacroWire.openTexts(states, previous: lastMacroOpen)
        lastMacroOpen = states
        for text in texts {
            send(.text(kind: text.kind.rawValue, value: text.value))
        }
        scheduleAfter(Session.macroSurveySeconds) { [weak self] in self?.surveyMacroApps(run: run) }
    }

    /// Every macro icon the app can supply, one icon per scheduled turn and none inline: the phone asks as soon as
    /// it connects and whenever the list changes, so a macro tapped then would otherwise wait behind every icon. A
    /// newer WANT_ICONS supersedes this run, and `end()` stops it.
    /// `asked` is a TEXT MACRO_ICONS_ASK's indexes, or nil for WANT_ICONS (the old grid).
    private func startIcons(size: Int, asked: [Int]?) {
        guard let macros = dispatcher.macros else { return }
        iconRun += 1
        let slots = MacroIconChunks.slots(count: macros.macros.count, asked: asked)
        sendIcons(from: 0, IconRun(id: iconRun, macros: macros, revision: macros.revision, size: size, slots: slots))
    }

    /// False once the session ended, a newer WANT_ICONS came, or a save swapped the list: a chunk of the old list would
    /// land on whatever moved into its slot, and the phone asks again for the new one.
    private func mayContinue(_ run: IconRun) -> Bool {
        !isEnded && iconRun == run.id && run.macros.revision == run.revision
    }

    /// The icon at `position` in the run's slots, then the next one's turn. An icon that cannot be had is simply not
    /// sent and its button keeps its label.
    private func sendIcons(from position: Int, _ run: IconRun) {
        schedule { [weak self] in
            guard let self, self.mayContinue(run) else { return }
            guard position < run.slots.count else {
                var second = run
                second.fetching = true
                self.fetchIcons(from: 0, second)
                return
            }
            let slot = run.slots[position]
            let png = run.macros.icon(at: slot, size: run.size)
            let chunks = png.map { MacroIconChunks.chunks(slot: slot, png: $0) } ?? []
            self.sendIconChunks(chunks, from: 0, position: position, run)
        }
    }

    /// The second pass: a link macro whose site icon is not kept yet has it fetched, and sent once it is; the next
    /// slot waits for that, so one site at a time is asked. Never blocks the read loop: the fetch answers later.
    private func fetchIcons(from position: Int, _ run: IconRun) {
        guard mayContinue(run), position < run.slots.count else { return }
        let slot = run.slots[position]
        let started = run.macros.fetchIcon(at: slot) { [weak self] fetched in
            self?.schedule { [weak self] in
                guard let self, self.mayContinue(run) else { return }
                let png = fetched ? run.macros.icon(at: slot, size: run.size) : nil
                let chunks = png.map { MacroIconChunks.chunks(slot: slot, png: $0) } ?? []
                self.sendIconChunks(chunks, from: 0, position: position, run)
            }
        }
        if !started {
            fetchIcons(from: position + 1, run)
        }
    }

    /// One icon's pieces from `first` on. An icon can outweigh the transport's outbox, which drains only on later turns
    /// of the main queue, so the rest waits for a tick whenever the link holds `maxBacklog`.
    private func sendIconChunks(_ chunks: [String], from first: Int, position: Int, _ run: IconRun) {
        for index in first..<chunks.count {
            guard mayContinue(run) else { return }
            guard transport.backlog < CaptureToPhone.maxBacklog else {
                scheduleAfter(CaptureToPhone.tick) { [weak self] in
                    self?.sendIconChunks(chunks, from: index, position: position, run)
                }
                return
            }
            send(.text(kind: TextKind.macroIcon.rawValue, value: chunks[index]))
        }
        if run.fetching {
            fetchIcons(from: position + 1, run)
        } else {
            sendIcons(from: position + 1, run)
        }
    }

    /// The phone maps its pad onto this aspect ratio. Nothing is sent without an overlay, so an older phone and a
    /// Mac with no screen both leave the Annotate tile off.
    private func sendScreenSize() {
        guard let size = dispatcher.annotation?.screenSize, size.width > 0, size.height > 0 else { return }
        send(.text(kind: TextKind.screenSize.rawValue, value: "\(size.width)/\(size.height)"))
    }

    private func sendLevel(_ control: ControlId, _ level: Level) {
        let flags = level.muted ? Session.mutedFlag : 0
        send(.state(control: control.rawValue, value: percentByte(level.percent), flags: flags))
    }

    private func sendBrightness(_ percent: Int) {
        send(.state(control: ControlId.brightness.rawValue, value: percentByte(percent), flags: 0))
    }

    private func percentByte(_ percent: Int) -> UInt8 {
        UInt8(clamping: Percent.clamp(percent))
    }

    /// Takes the phone's second socket for file transfers, answering HELLO_ACK on it. It attaches to nothing but this
    /// live session, for exactly this address, and never asks trust, takes a PIN, admits or ends a session. A transfer
    /// socket already held is closed and replaced: the phone only opens another when that one is dead to it. Nil, with
    /// the socket left for the caller to close, in every other case.
    public func attachBulk(address from: String, version: UInt8, transport socket: Transport) -> BulkLink? {
        guard isLive, !isEnded, version == ProtocolConstants.version,
            from.caseInsensitiveCompare(address) == .orderedSame
        else { return nil }
        bulk?.close()
        let link = BulkLink(
            address: address, transport: socket,
            onFrame: { [weak self] frame in self?.dispatcher.handle(frame) },
            onClosed: { [weak self] in self?.bulk = nil })
        bulk = link
        guard link.start() else { return nil }
        return link
    }

    /// Sends the file at `path` to the phone, one at a time, and says how it ended.
    public func sendFile(_ path: String, finished: @escaping (XferCode) -> Void) {
        guard isLive, !isEnded, let sending = dispatcher.sending else {
            finished(.sessionEnded)
            return
        }
        sending.send(path: path, finished: finished)
    }

    /// When someone last used the phone's pointer or keys, in system uptime.
    public var lastUsed: TimeInterval { dispatcher.lastUsed }

    /// Whether the phone named FEATURE folders too, so a folder may be sent.
    public var foldersOn: Bool { dispatcher.foldersOn }

    /// Sends the files of `plan` to the phone, TEXT XFER_FOLDER just before the first, one at a time; `finished` is
    /// told the index of each file and how it ended. Only when `foldersOn`: otherwise every file ends as rejected.
    public func sendFolder(_ plan: FolderPlan, finished: @escaping (Int, XferCode) -> Void) {
        guard isLive, !isEnded, foldersOn, let sending = dispatcher.sending, let top = plan.top else {
            for index in plan.items.indices {
                finished(index, .rejected)
            }
            return
        }
        let announced = FolderAnnouncement(files: plan.items.count, bytes: plan.bytes, name: top)
        for (index, item) in plan.items.enumerated() {
            sending.send(path: item.path, name: item.wireName, announce: index == 0 ? announced : nil) {
                finished(index, $0)
            }
        }
    }

    /// Everything this Mac says about a file goes down the transfer socket while one is attached, else the control one.
    private func sendTransfer(_ frame: Frame) -> Bool {
        sendTransfer(bytes: FrameCodec.encode(frame))
    }

    /// Whole encoded frames, as `sendTransfer`. A transfer socket that will not take them closes, and they go on the
    /// control link: the phone takes chunks from either by their offset.
    private func sendTransfer(bytes: [UInt8]) -> Bool {
        if let bulk, bulk.sendRaw(bytes) {
            return true
        }
        guard !isEnded else { return false }
        write(bytes)
        return !isEnded
    }

    /// A send that finds the link dead ends the session, so nothing after it writes to a closed link.
    private func send(_ frame: Frame) {
        write(FrameCodec.encode(frame))
    }

    private func write(_ bytes: [UInt8]) {
        guard !isEnded else { return }
        if !transport.send(bytes) {
            Log.write("Session with \(address) ended: the link stopped taking data")
            end()
        }
    }
}
