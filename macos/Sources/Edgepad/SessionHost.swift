import EdgepadCore
import Foundation
import Network

/// Every phone's session, however it came: over Bluetooth from `RfcommServer`, or over Wi-Fi or USB from
/// `NetworkServer` once its link has proved itself. One Mac serves one phone, so the phone in use, the connections
/// still in their handshake, the hand-off quiet period and the owner's holds are kept here, once, for both. Everything
/// runs on the main thread, as `Session` requires.
final class SessionHost {
    static let waiting = StatusText.waiting
    private static let pollInterval: TimeInterval = 0.5
    /// Outlasts the phone's own twenty seconds of automatic retries, so after a Forget the trust question can only
    /// come back from someone deliberately tapping this Mac on the phone.
    private static let quietAfterForget: TimeInterval = 30
    /// Outlasts the phone's own automatic retries (ten attempts, two seconds apart), so a phone another one just took
    /// over from stops by itself instead of taking this Mac straight back, and two trusted phones cannot displace
    /// each other for ever through their reconnects.
    private static let quietAfterHandOff: TimeInterval = 30

    private let trust: TrustStore
    private let pin: PinStore
    private let askTrust: (String, Cancellation) -> Bool
    private let identity: LinkIdentity
    private let onStatus: (String) -> Void

    private let speakers = AudioEndpoint(direction: .output)
    private let microphone = AudioEndpoint(direction: .input)
    private let brightness = DisplayBrightness()
    private let display = DisplayModes()
    /// One list for every connection, and for the owner's editor, so a saved change reaches each phone's session.
    let macros = MacroStore.forCurrentUser(
        launcher: WorkspaceMacroLauncher(), icons: WorkspaceMacroIcons(favicons: Favicons.forCurrentUser()),
        windows: WorkspaceMacroWindows())

    /// The apps the phone may add as macros, listed afresh on each APPS_LIST. Its own icon cache: a list is many small
    /// pictures, which would only push the grid's out of the one `macros` holds.
    private let appCatalog = ApplicationsCatalog(icons: WorkspaceMacroIcons())

    /// What Music and Spotify are playing, for every connection: always listening, so a phone that connects mid-song is
    /// told at once. Each connection holds its own view of it.
    private let nowPlaying = NowPlayingHub()
    private let macPower = MacPower()

    /// One pasteboard for every connection, polled on the timer below. The sessions' clipboards are held weakly: a
    /// session that ended has already stopped its own.
    private let pasteboard = PasteboardSurface()
    private let clipboards = NSHashTable<ClipboardSync>.weakObjects()
    private var pollTimer: Timer?
    /// The Mac's own network going away (Wi-Fi off, a cable out) drops the phone's link with no goodbye: it ends here as
    /// the owner's doing, so auto-lock does not take it for a lost phone, as for the menu's own Wi-Fi switch.
    private let pathMonitor = NWPathMonitor()
    private var quietUntil: TimeInterval?
    /// How many owner dialogs (Forget, Security) are open; separate from the quiet period so that ending one cannot
    /// end the other. A count rather than a flag: with two dialogs open, closing the first must not let a phone in
    /// while the second is still on screen, where a connected phone could answer it.
    private var holds = 0
    private var current: Session?
    /// Held for as long as its session is current: an RFCOMM channel only keeps its delegate weakly, and a network
    /// connection is kept by nothing else.
    private var currentTransport: Transport?
    /// The Mac address the phone in use connected on (a network link only), to tell when that interface is gone.
    private var currentLocal: [UInt8]?
    /// Connections still in their handshake, held the same way. None is current until trust has admitted it, so a
    /// phone that merely connects never disturbs the one in use.
    /// With the name and the way each came, which reach `names` and `links` only once trust admits it: a candidate
    /// refused over another link must not relabel the phone in use.
    private var candidates:
        [(session: Session, transport: Transport, shownAs: String?, link: String, local: [UInt8]?)] = []
    /// Every phone that lost this Mac to another one within the quiet period, by lowercased address, and the uptime
    /// at which it may connect again. One entry each, so three trusted phones cannot take turns displacing each other.
    private var handedOff: [String: TimeInterval] = [:]
    /// Held while a session is current, so macOS does not throttle the timers and I/O of a windowless app.
    private var activity: NSObjectProtocol?
    /// What the owner reads for a network phone's address, `link:` and 32 hex digits: its name and the way it came.
    /// Filled only by links that proved themselves, so it grows with this Mac's own phones, not with whoever connects.
    private var names: [String: String] = [:]
    /// The way each admitted phone came, for the status line.
    private var links: [String: String] = [:]
    /// The countdown to locking this Mac after the phone's link is lost, which outlives the session that started it.
    private let autoLock = AutoLockOverlay()
    /// The sessions whose phone sent GOODBYE: their end is never a lost link.
    private var saidGoodbye: Set<ObjectIdentifier> = []
    /// True while this Mac ends its own sessions (quit, a hold, Forget, Wi-Fi off): the owner is here, so nothing
    /// counts down.
    private var endingLocally = false
    /// Whether macOS is discarding this Mac's input (no Accessibility trust); set by the app, read for TEXT 18.
    var inputBlocked: () -> Bool = { false }

    /// Told the final path of each file the phone sent, once it is saved and marked as downloaded.
    var onFileArrived: ((String) -> Void)?

    /// Told how the file in flight with the phone in use stands: direction, the phone as the owner reads it, the file's
    /// name, bytes moved and size, and false once it has ended.
    var onTransfer:
        ((_ sending: Bool, _ phone: String, _ name: String, _ done: UInt64, _ size: UInt64, _ active: Bool) -> Void)?

    /// Told the name and how a file from the phone ended, saved or not.
    var onReceiveEnded: ((_ name: String, _ code: XferCode) -> Void)?

    /// Told how many files the phone says the folder it starts sending holds.
    var onFolderAnnounced: ((_ folder: FolderAnnouncement) -> Void)?
    /// The phone in use left.
    var onLinkEnded: (() -> Void)?

    /// Told when either end starts or stops holding the file in flight.
    var onTransferHeld: ((Bool) -> Void)?

    /// Each session's file sender and receiver, for the panel's buttons.
    private var fileTransfers: [ObjectIdentifier: (sender: TransferSender, receiver: TransferReceiver)] = [:]
    private lazy var again = SendAgain(
        next: { [weak self] address, old in self?.successor(address, of: old) },
        later: { delay, work in DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: work) })

    private func transferTick(
        _ address: String, sending: Bool, _ name: String, _ done: UInt64, _ size: UInt64, _ active: Bool
    ) {
        guard let current, current.address == address else { return }
        onTransfer?(sending, shown(address), name, done, size, active)
    }

    /// Holds the file in flight with the phone in use; false when none is, or it is held already.
    func pauseTransfer(sending: Bool) -> Bool {
        guard let current, let pair = fileTransfers[ObjectIdentifier(current)] else { return false }
        return sending ? pair.sender.pause() : pair.receiver.pause()
    }

    /// Lets go of this Mac's hold on the file in flight; false when the phone holds it, or none is.
    func resumeTransfer(sending: Bool) -> Bool {
        guard let current, let pair = fileTransfers[ObjectIdentifier(current)] else { return false }
        return sending ? pair.sender.resume() : pair.receiver.resume()
    }

    /// Stops the file in flight, and the ones waiting behind it when this Mac is sending.
    func stopTransfer(sending: Bool) {
        if sending {
            again.cancel()
        }
        guard let current, let pair = fileTransfers[ObjectIdentifier(current)] else { return }
        _ = sending ? pair.sender.cancel() : pair.receiver.cancel()
    }

    /// Told the address of each phone as it is admitted, for the Security window's "last connected".
    var onVerified: ((String) -> Void)?

    /// Whether a phone is connected and admitted.
    var hasPhone: Bool { current != nil }

    /// The phone in use as the owner reads it; nil with none.
    var phoneShown: String? { current.map { shown($0.address) } }

    /// The permission changed: tells the phone in use (TEXT 18).
    func inputStateChanged() {
        current?.sendInputState()
    }

    /// Told whenever the owner holds phones off or forgets them, so whatever is still pairing ends with it.
    var onHold: (() -> Void)?

    /// The integrations (stats, Claude Code, Codex, Gemini CLI, OpenCode); each live phone gets its own side of them. Nil
    /// leaves sessions exactly as they were before the dashboard.
    var dashboard: MacDashboard? {
        didSet {
            // A refused Automation prompt is told to the phone through the same TEXT 24 the integrations use.
            dashboard?.extraUnavailable = { [macPower] in macPower.unavailable }
            macPower.onDenied = { [weak self] in self?.dashboardChanged() }
        }
    }

    /// The connected phone's own notification switch is off, as far as it has said.
    var phoneNotifyOffOnPhone: Bool { current?.phoneNotifyOffOnPhone ?? false }

    /// An Integrations switch moved: the phone in use is told what it can show now.
    func dashboardChanged() {
        current?.dashboardChanged()
    }

    /// Shows a phone's notification as `card`, the key its reply comes back by. Handed to a session only while "Show
    /// phone notifications" is on.
    var onPhoneNotification: ((PhoneNotification, String) -> Void)?

    /// Takes down the cards of a session that ended: their replies could no longer reach the phone that sent them.
    var onPhoneCardsGone: (([String]) -> Void)?

    /// Most phone cards kept answerable; past it the oldest goes.
    private static let maxPhoneCards = 20

    /// Each phone card on screen, by its key: the phone's own id and the session that sent it. A reply goes only to
    /// that session, and only while it is the phone in use, so an old card never answers another phone's chat.
    private var phoneCards: [UInt64: (id: String, from: ObjectIdentifier)] = [:]
    private var nextPhoneCard: UInt64 = 0

    /// The handler `session` gets for the switch as it stands: nil while it is off, so the feature is not named.
    private func phoneNotificationHandler(_ session: Session) -> ((PhoneNotification) -> Void)? {
        guard PhoneNotifySetting.isOn() else { return nil }
        return { [weak self, weak session] notification in
            guard let self, let session else { return }
            let card = self.nextPhoneCard
            self.nextPhoneCard += 1
            self.phoneCards[card] = (notification.id, ObjectIdentifier(session))
            if self.phoneCards.count > Self.maxPhoneCards, let oldest = self.phoneCards.keys.min() {
                self.phoneCards[oldest] = nil
                self.onPhoneCardsGone?([String(oldest)])
            }
            self.onPhoneNotification?(notification, String(card))
        }
    }

    /// "Show phone notifications" moved: every session hears it, and a live phone is sent FEATURES afresh.
    func phoneNotifyChanged() {
        if let current {
            current.phoneNotifyChanged(phoneNotificationHandler(current))
        }
        for candidate in candidates {
            candidate.session.phoneNotifyChanged(phoneNotificationHandler(candidate.session))
        }
    }

    /// The owner's reply on phone card `card`: sent only to the session that showed it, while it is the phone in use.
    func replyToPhone(card: String, text: String) {
        guard let key = UInt64(card), let shown = phoneCards.removeValue(forKey: key), let current,
            ObjectIdentifier(current) == shown.from
        else { return }
        current.replyToPhone(id: shown.id, text: text)
    }

    /// `pin` is the store the owner's Security panel changes, so the lockout counts and the check that a PIN changed
    /// mid-answer see one another.
    init(
        trust: TrustStore,
        pin: PinStore,
        askTrust: @escaping (String, Cancellation) -> Bool,
        identity: LinkIdentity,
        onStatus: @escaping (String) -> Void
    ) {
        self.trust = trust
        self.pin = pin
        self.askTrust = askTrust
        self.identity = identity
        self.onStatus = onStatus
        pathMonitor.pathUpdateHandler = { [weak self] path in
            // The whole network is gone, or only the interface the phone came in on (Wi-Fi off with a cable still up).
            DispatchQueue.main.async {
                guard let self else { return }
                if path.status == .unsatisfied || self.currentLocal.map({ !LocalMac.isHeld(local: $0) }) == true {
                    // Around a sleep the network goes down by itself: the phone is left to the silence check, so
                    // auto-lock still waits for it.
                    if !self.autoLock.aroundSleep {
                        self.endNetwork()
                    }
                }
            }
        }
        pathMonitor.start(queue: DispatchQueue(label: "edgepad.network-path"))
        let poll = Timer(timeInterval: Self.pollInterval, repeats: true) { [weak self] _ in
            guard let self else { return }
            self.current?.poll()
            if self.pasteboard.changed() {
                for clipboard in self.clipboards.allObjects {
                    clipboard.localChanged()
                }
            }
        }
        // .common, so it runs while a menu is open.
        RunLoop.main.add(poll, forMode: .common)
        pollTimer = poll
    }

    /// Refuses just `address` for the quiet period of Forget all, so a phone forgotten alone cannot reconnect at once
    /// and raise the trust question under the owner's cursor. Other phones are not touched.
    func stayQuiet(for address: String) {
        handedOff[address.lowercased()] = ProcessInfo.processInfo.systemUptime + Self.quietAfterForget
    }

    /// What the owner reads for `address`: a network phone's name and the way it came, a Bluetooth address as it is.
    func shown(_ address: String) -> String {
        names[address] ?? address
    }

    /// The addresses, lowercased, of the phone in use and of any still being asked about, for the 30-day sweep.
    func connectedAddresses() -> Set<String> {
        var addresses = Set(candidates.filter { !$0.session.isEnded }.map { $0.session.address.lowercased() })
        if let current, !current.isEnded { addresses.insert(current.address.lowercased()) }
        return addresses
    }

    /// True, and logged, when a new connection from `address` is to be turned away before its handshake: a hold or a
    /// quiet period, a phone just taken over from, or one trust would refuse anyway. The phone in use is not touched.
    func refuses(_ address: String) -> Bool {
        if refusing {
            Log.write("Refused \(address): this Mac is forgetting its trusted phones, or just forgot them")
            return true
        }
        if refusesHandedOff(address) {
            return true
        }
        if trust.refuses(address) {
            Log.write(
                "Refused \(address) without disturbing the connected phone: the owner is being asked about a phone "
                    + "or just declined this one, or the trust file cannot be read")
            return true
        }
        return false
    }

    /// Starts the handshake for a phone on `transport`, which delivers its bytes to the session returned. `phone` is
    /// how the owner's trust question names it; `shownAs`, given for a network phone, replaces its address in the
    /// status line. The phone in use is left alone until trust has admitted this one.
    func accept(
        address: String, phone: String, shownAs: String?, link: String, transport: Transport, local: [UInt8]? = nil
    ) -> Session {
        let injector = InputInjector()
        let dispatcher = Dispatcher(
            input: injector, speakers: speakers, microphone: microphone, brightness: brightness, display: display)
        // Per connection, like the injector: a phone that goes takes its overlay down with it (Session.end).
        dispatcher.annotation = Annotator()
        dispatcher.macros = macros
        // Nothing of it runs until this phone opens a view.
        dispatcher.screenShare = MacScreenShare()
        dispatcher.focusedTextBox = { FocusedTextBox.editable() }
        // Observes nothing until a phone sets FOREGROUND_WATCH to 1.
        dispatcher.foreground = WorkspaceForeground()
        // Per connection too: the phone says where captures go each time it connects.
        dispatcher.capture = CaptureToPhone(
            folders: MacCaptureFolders(), lastInput: { [weak dispatcher] in dispatcher?.lastInput ?? 0 })
        // Per connection as well. A network phone is the one the status line names (`shownAs`).
        let sender = BlobSender(
            link: link == "Bluetooth" ? .bluetooth : .network,
            lastInput: { [weak dispatcher] in dispatcher?.lastInput ?? 0 })
        let clipboard = ClipboardSync(surface: pasteboard, sender: sender, allowed: { ClipboardSetting.enabled })
        dispatcher.clipboard = clipboard
        clipboards.add(clipboard)
        // On the same sender, so a list and a clipboard copy queue behind one another: the phone holds one transfer.
        dispatcher.apps = AppPicker(catalog: appCatalog, store: macros, sender: sender)
        dispatcher.media = MacMediaSource(hub: nowPlaying)
        dispatcher.navKeys = true
        dispatcher.mediaBlobs = sender
        // Per connection too: files come in and go out on whichever socket the phone has open.
        let fileReceiver = TransferReceiver(
            destination: MacTransfers.destination, partialFolder: MacTransfers.partialFolder,
            arrived: { [weak self] path in self?.onFileArrived?(path) },
            mark: MacTransfers.markDownloaded,
            bigFiles: { [weak dispatcher] in dispatcher?.bigFilesOn ?? false },
            bluetooth: link == "Bluetooth",
            folders: { [weak dispatcher] in dispatcher?.foldersOn ?? false },
            peer: address, unconfirmed: .shared)
        let fileSender = TransferSender(
            link: link == "Bluetooth" ? .bluetooth : .network,
            lastInput: { [weak dispatcher] in dispatcher?.lastInput ?? 0 },
            bigFiles: { [weak dispatcher] in dispatcher?.bigFilesOn ?? false })
        fileReceiver.tellsStop = { [weak dispatcher] in
            dispatcher?.phoneFeatures.contains(Feature.xferStop.rawValue) ?? false
        }
        fileSender.tellsStop = fileReceiver.tellsStop
        // The panel hears both directions; a session that is not the phone in use stays silent.
        fileReceiver.changed = { [weak self] name, done, size, active in
            self?.transferTick(address, sending: false, name, done, size, active)
        }
        fileSender.changed = { [weak self] name, done, size, active in
            self?.transferTick(address, sending: true, name, done, size, active)
        }
        fileReceiver.ended = { [weak self] name, code in self?.onReceiveEnded?(name, code) }
        fileReceiver.folderAnnounced = { [weak self] folder in self?.onFolderAnnounced?(folder) }
        fileReceiver.pausedChanged = { [weak self] held in self?.onTransferHeld?(held) }
        fileSender.pausedChanged = { [weak self] held in self?.onTransferHeld?(held) }
        dispatcher.transfers = fileReceiver
        dispatcher.sending = fileSender
        // One platform object for the app, so a countdown already up outlives the phone that started it.
        dispatcher.power = PowerControl(platform: macPower)
        let ask = askTrust
        let status = onStatus
        // Made only once the phone is live, so a connection still in its handshake is never counted as a phone.
        var makeDashboard: ((@escaping (Frame) -> Void) -> DashboardLink)?
        var setDeveloper: ((Bool) -> Void)?
        if let dashboard {
            makeDashboard = { send in dashboard.newLink(send: send, blobs: sender) }
            // The settings and the menu belong to the main queue.
            setDeveloper = { on in DispatchQueue.main.async { dashboard.setDeveloper(on) } }
        }
        let session = Session(
            address: address,
            link: link,
            transport: transport,
            trust: trust,
            pin: pin,
            askTrust: { _, ended in ask(phone, ended) },
            // Beside the hello timer below, and for each PIN_REQUEST: the session ignores one whose question was
            // already answered.
            // .common, as every timeout here: a default-mode timer does not fire while a menu or a modal is up.
            schedulePinTimeout: { timedOut in
                let timer = Timer(timeInterval: Session.pinTimeoutSeconds, repeats: false) { _ in timedOut() }
                RunLoop.main.add(timer, forMode: .common)
            },
            dispatcher: dispatcher,
            input: injector,
            speakers: speakers,
            microphone: microphone,
            brightness: brightness,
            display: display,
            identity: identity,
            onStatus: { text in status(shownAs.map { text.replacingOccurrences(of: address, with: $0) } ?? text) },
            inputBlocked: { [weak self] in self?.inputBlocked() ?? false },
            // Per connection: the session sets and clears its `changed`, and a candidate that ends must not clear the
            // one the phone in use set.
            power: MacPowerSource(speakers: speakers),
            onAdmitted: { [weak self] admitted in self?.admit(admitted) ?? false },
            onEnded: { [weak self] ended in self?.sessionEnded(ended) },
            makeDashboard: makeDashboard,
            setDeveloper: setDeveloper,
            wakeOn: { WakeSetting.isOn() },
            // Only a network link has a local address; Bluetooth gives nil, so no MAC goes over it.
            macAddress: { local.flatMap(LocalMac.forLocal) })
        // Set here, so the session names FEATURE autolock; only the phone in use moves the switch.
        dispatcher.autoLock = { [weak self, weak session] on in
            guard let self, let session, self.current === session else { return }
            self.autoLock.setEnabled(on)
        }
        dispatcher.phoneNamed = { [weak self, weak session] address in
            guard let self, let session, self.current === session else { return }
            self.autoLock.named(address)
        }
        // Set here, not before the session is made: each card it shows is tied to this session.
        dispatcher.showPhoneNotification = phoneNotificationHandler(session)
        dispatcher.goodbye = { [weak self, weak session] in
            guard let session else { return }
            self?.saidGoodbye.insert(ObjectIdentifier(session))
        }
        candidates.append((session: session, transport: transport, shownAs: shownAs, link: link, local: local))
        fileTransfers[ObjectIdentifier(session)] = (fileSender, fileReceiver)

        let helloTimeout = Timer(timeInterval: Session.helloTimeoutSeconds, repeats: false) { [weak session] _ in
            session?.helloTimedOut()
        }
        RunLoop.main.add(helloTimeout, forMode: .common)
        return session
    }

    /// Hands the phone's transfer socket to the phone in use, which takes it only if it is that phone's, live, and has
    /// none yet. Nil leaves the socket for the caller to close; nothing here creates, replaces or admits a session.
    func attachBulk(address: String, version: UInt8, transport: Transport) -> BulkLink? {
        current?.attachBulk(address: address, version: version, transport: transport)
    }

    /// Hands the phone's screen media socket to the phone in use, which takes it only if it is that phone's and live
    /// on a network link. Nil leaves the socket for the caller to close.
    func attachScreen(address: String, version: UInt8, stream: UInt8, transport: Transport) -> ScreenView? {
        current?.attachScreen(
            address: address, version: version, stream: stream, phone: shown(address), transport: transport)
    }

    /// The phone watching this Mac's screen, as the owner reads it; nil with none.
    var viewingPhone: String? {
        guard let current, current.isViewed else { return nil }
        return shown(current.address)
    }

    func stopViewing() {
        current?.stopViewing()
    }

    /// Sends the file at `path` to the phone in use and says how it ended.
    func sendFile(_ path: String, finished: @escaping (XferCode) -> Void) {
        guard let current else {
            finished(.sessionEnded)
            return
        }
        current.sendFile(path, finished: sentAgain(path, name: nil, on: current, finished))
    }

    /// `finished`, but a file whose answer the lost link took along is asked for again on the phone's next one.
    private func sentAgain(
        _ path: String, name: String?, on session: Session, _ finished: @escaping (XferCode) -> Void
    ) -> (XferCode) -> Void {
        guard let sender = fileTransfers[ObjectIdentifier(session)]?.sender else { return finished }
        return again.finished(path: path, name: name, address: session.address, sender: sender, finished)
    }

    private func successor(_ address: String, of old: TransferSender) -> TransferSender? {
        guard let current, current.address == address, let sender = fileTransfers[ObjectIdentifier(current)]?.sender,
            sender !== old, sender.tellsStop()
        else { return nil }
        return sender
    }

    /// Whether the phone in use named FEATURE folders too.
    var foldersOn: Bool { current?.foldersOn ?? false }

    /// Sends the files of `plan` to the phone in use and says how each ended, by its index in the plan.
    func sendFolder(_ plan: FolderPlan, finished: @escaping (Int, XferCode) -> Void) {
        guard let current else {
            for index in plan.items.indices {
                finished(index, .sessionEnded)
            }
            return
        }
        let each = plan.items.enumerated().map { index, item in
            sentAgain(item.path, name: item.wireName, on: current) { finished(index, $0) }
        }
        current.sendFolder(plan) { index, code in each[index](code) }
    }

    /// Ends the phone in use and every connection still in its handshake, and stops polling. On quit.
    func stop() {
        pollTimer?.invalidate()
        pollTimer = nil
        endAll()
        endActivity()
    }

    /// Ends the phone in use and every connection still in its handshake.
    private func endAll() {
        endingLocally = true
        defer { endingLocally = false }
        current?.end()
        for candidate in candidates {
            candidate.session.end()
        }
    }

    /// Tells the phone in use this Mac's wake address (TEXT 51) now: the wake switch was turned on while it was linked.
    func announceWake() { current?.announceWake() }

    /// Ends the phone in use if it is on Wi-Fi or USB, before the network server stops or starts again: that closes the
    /// link a moment later, and by then auto-lock would take it for a lost phone.
    func endNetwork() {
        guard let current, links[current.address] == "Wi-Fi" else { return }
        endingLocally = true
        defer { endingLocally = false }
        current.end()
    }

    private func endActivity() {
        if let held = activity {
            ProcessInfo.processInfo.endActivity(held)
            activity = nil
        }
    }

    /// Hangs up and refuses every new connection until each `holdOff()` has had its `resume()`. A phone that is still
    /// trusted reconnects within seconds, so hanging up alone would not keep it out while the owner decides.
    func holdOff() {
        holds += 1
        endAll()
        onHold?()
    }

    /// Ends one `holdOff()`; a quiet period started by `stayQuiet()` runs on.
    func resume() {
        holds = max(0, holds - 1)
    }

    /// Whether new connections are being refused right now; the network server refuses to start a pairing then.
    var isRefusing: Bool { refusing }

    /// Whether new connections are being refused, by a hold or a quiet period.
    private var refusing: Bool {
        holds > 0 || quietUntil.map { $0 > ProcessInfo.processInfo.systemUptime } ?? false
    }

    /// Refuses every new connection for a while: a phone just forgotten would otherwise reconnect by itself and
    /// raise the trust question under the cursor of an owner still clicking in the Forget dialog.
    func stayQuiet() {
        // Nothing should be connected after `holdOff()`, and if something is it must not outlive the Forget. Ended
        // first because it posts the waiting status, which the status below must replace.
        endAll()
        onHold?()
        // Uptime, not the wall clock: a clock stepped backwards must not stretch the quiet period. Never shortens
        // one already running.
        quietUntil = max(quietUntil ?? 0, ProcessInfo.processInfo.systemUptime + Self.quietAfterForget)
        onStatus(
            tr(
                "Status_Forgot", "Forgot the trusted phones; ready for a new one in %1$@ seconds",
                "\(Int(Self.quietAfterForget))"))
        Timer.scheduledTimer(withTimeInterval: Self.quietAfterForget, repeats: false) { [weak self] _ in
            guard let self, self.current == nil else { return }
            self.onStatus(Self.waiting)
        }
    }

    /// True, and logged, when `address` is a phone another one took over from within the quiet period. Expired
    /// entries are dropped first, so the record never outgrows the phones displaced in the last half minute.
    private func refusesHandedOff(_ address: String) -> Bool {
        let now = ProcessInfo.processInfo.systemUptime
        handedOff = handedOff.filter { $0.value > now }
        guard handedOff[address.lowercased()] != nil else { return false }
        Log.write(
            "Refused \(address): another phone took over this Mac less than \(Int(Self.quietAfterHandOff)) seconds "
                + "ago")
        return true
    }

    /// Trust has said yes to `candidate`, which now takes over from the phone in use, if any. False when this Mac
    /// started refusing connections while the owner was being asked, or when the candidate is a phone just taken
    /// over from: a connection it opened just before the hand-off must not take this Mac straight back.
    private func admit(_ candidate: Session) -> Bool {
        guard !refusing, !refusesHandedOff(candidate.address) else { return false }
        guard let index = candidates.firstIndex(where: { $0.session === candidate }) else { return false }
        let admitted = candidates.remove(at: index)
        let transport = admitted.transport
        if let shownAs = admitted.shownAs {
            names[candidate.address] = shownAs
        }
        links[candidate.address] = admitted.link
        let previous = current
        current = candidate
        currentTransport = transport
        currentLocal = admitted.local
        // The same address is the phone replacing its own link: after a drop it reconnects before the old channel
        // has noticed it is dead, and there is no other phone to keep out.
        if let previous, previous.address.caseInsensitiveCompare(candidate.address) != .orderedSame {
            handedOff[previous.address.lowercased()] = ProcessInfo.processInfo.systemUptime + Self.quietAfterHandOff
        }
        // AllowingIdleSystemSleep on purpose, so a connected phone does not keep the Mac awake.
        if activity == nil {
            activity = ProcessInfo.processInfo.beginActivity(
                options: [.userInitiatedAllowingIdleSystemSleep, .latencyCritical],
                reason: "A phone is controlling this Mac")
        }
        previous?.end()
        autoLock.admitted(candidate.address, lastUsed: { [weak candidate] in candidate?.lastUsed ?? 0 })
        // Once per connection: the phone has proved itself and been admitted.
        onVerified?(candidate.address)
        return true
    }

    /// The phone in use ending leaves this Mac waiting. A candidate ending puts back the status of the phone still
    /// in use, which the candidate's question or refusal replaced.
    private func sessionEnded(_ ended: Session) {
        fileTransfers[ObjectIdentifier(ended)] = nil
        let cards = phoneCards.filter { $0.value.from == ObjectIdentifier(ended) }.map(\.key)
        if !cards.isEmpty {
            for card in cards { phoneCards[card] = nil }
            onPhoneCardsGone?(cards.map { String($0) })
        }
        let goodbye = saidGoodbye.remove(ObjectIdentifier(ended)) != nil
        if !endingLocally {
            autoLock.ended(
                address: ended.address, live: ended.isLive, current: current === ended, goodbye: goodbye,
                silent: ended.wentSilent)
        }
        if current === ended {
            current = nil
            onLinkEnded?()
            endActivity()
            currentTransport = nil
            currentLocal = nil
            onStatus(Self.waiting)
            return
        }
        guard let index = candidates.firstIndex(where: { $0.session === ended }) else { return }
        candidates.remove(at: index)
        // Another phone's trust question is still open: its Asking line stays.
        guard !candidates.contains(where: { $0.session.isAsking }) else { return }
        // "Update Edgepad" must not turn into "Waiting" at once: nothing connects until someone does.
        if ended.refusedVersion && current == nil { return }
        onStatus(
            current.map { StatusText.connected(shown($0.address), over: links[$0.address] ?? "Bluetooth") }
                ?? Self.waiting)
    }
}
