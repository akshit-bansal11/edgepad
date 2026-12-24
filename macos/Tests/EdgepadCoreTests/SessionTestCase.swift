import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

final class SessionBox {
    var session: Session?
}

/// The fixture every Session test group shares. It holds no tests, so the subclasses do not run any twice.
class SessionTestCase: XCTestCase {
    let phone = "AA:BB:CC:DD:EE:FF"
    let input = FakeInput()
    let transport = FakeTransport()
    let speakers = FakeLevel(level: Level(percent: 40, muted: true))
    let microphone = FakeLevel(level: Level(percent: 30, muted: false))
    let brightness = FakeBrightness(level: 70)
    let display = FakeDisplay(rates: [60, 120], current: 1)
    let directory = FileManager.default.temporaryDirectory
        .appendingPathComponent("edgepad-session-\(UUID().uuidString)")

    var statuses: [String] = []
    var ended: [Session] = []
    /// What the server answers when trust admits a phone, and how many frames had been sent each time it was asked.
    var admits = true
    var admissions: [Int] = []
    /// The PIN timeouts the session asked for, one per PIN_REQUEST, fired by hand.
    var timeouts: [() -> Void] = []
    /// The session's end, as the owner's question was handed it.
    var askedWith: Cancellation?
    /// Seconds on the PIN store's clock, moved by hand.
    var time: TimeInterval = 0
    /// False runs each icon turn as soon as it is scheduled; true holds them here until `runIconTurns`.
    var holdsIcons = false
    var iconTurns: [() -> Void] = []
    /// The macro survey's next ticks, as the session armed them, fired by hand.
    var watchTicks: [(seconds: TimeInterval, tick: () -> Void)] = []
    /// A blob's next tick, as its sender armed it, fired by hand.
    var blobTicks: [() -> Void] = []
    /// The app list's next icon, as its picker armed it, fired by hand.
    var appTicks: [() -> Void] = []
    /// Keeps a session alive as `SessionHost` does: its writers hold it weakly, so a test that drops it has no link.
    var heldSession: Session?

    lazy var trust = TrustStore(path: directory.appendingPathComponent("trust").path)
    /// One iteration, as in PinStoreTests: the real work factor would take most of a second per answer.
    lazy var pins = PinStore(
        directory: directory.path, now: { [weak self] in self?.time ?? 0 }, iterations: 1)
    lazy var dispatcher = Dispatcher(
        input: input,
        speakers: speakers,
        microphone: microphone,
        brightness: brightness,
        display: display
    )

    override func setUpWithError() throws {
        AppPicker.resetEpochs()
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: directory)
    }

    func makeSession(
        address: String? = nil,
        link: String = "Bluetooth",
        ask: @escaping (String) -> Bool = { _ in true },
        inputBlocked: (() -> Bool)? = nil,
        power: PowerSource? = nil,
        makeDashboard: ((@escaping (Frame) -> Void) -> DashboardLink)? = nil,
        setDeveloper: ((Bool) -> Void)? = nil,
        wakeOn: @escaping () -> Bool = { false },
        macAddress: @escaping () -> String? = { nil }
    ) -> Session {
        Session(
            address: address ?? phone,
            link: link,
            transport: transport,
            trust: trust,
            pin: pins,
            askTrust: { [weak self] address, ended in
                self?.askedWith = ended
                return ask(address)
            },
            schedulePinTimeout: { [weak self] timedOut in self?.timeouts.append(timedOut) },
            dispatcher: dispatcher,
            input: input,
            speakers: speakers,
            microphone: microphone,
            brightness: brightness,
            display: display,
            identity: LinkIdentity(id: Array(UInt8(16)..<32), name: "Mac"),
            onStatus: { [weak self] status in self?.statuses.append(status) },
            inputBlocked: inputBlocked,
            power: power,
            onAdmitted: { [weak self] _ in self?.admitted() ?? false },
            onEnded: { [weak self] session in self?.ended.append(session) },
            schedule: { [weak self] turn in
                guard let self, self.holdsIcons else { return turn() }
                self.iconTurns.append(turn)
            },
            scheduleAfter: { [weak self] seconds, tick in self?.watchTicks.append((seconds, tick)) },
            makeDashboard: makeDashboard,
            setDeveloper: setDeveloper,
            wakeOn: wakeOn,
            macAddress: macAddress
        )
    }

    /// Runs each held icon turn in order, including the turns those queue.
    func runIconTurns() {
        while !iconTurns.isEmpty {
            iconTurns.removeFirst()()
        }
    }

    func admitted() -> Bool {
        admissions.append(transport.sent.count)
        return admits
    }

    func connectedSession() -> Session {
        let session = makeSession()
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        return session
    }

    /// Only ever handed six digits written into the test, so the unwrap cannot fail.
    func answer(_ text: String) -> [UInt8] {
        FrameCodec.encode(.pinAnswer(Pin(digits: text.compactMap { $0.wholeNumberValue }.map { UInt8($0) })!))
    }

    func setLevel(_ level: Int) {
        XCTAssertTrue(pins.setPin(Pin(digits: [1, 2, 3, 4, 5, 6])!))
        XCTAssertTrue(pins.setLevel(level))
    }

    /// The frames sent since `count` had been.
    func framesSince(_ count: Int) -> [Frame] {
        Array(transport.frames().dropFirst(count))
    }

    func question(_ attemptsLeft: UInt8, locked: UInt16 = 0) -> Frame {
        .pinRequest(attemptsLeft: attemptsLeft, lockedSeconds: locked)
    }

    func logSize() -> Int {
        (try? Data(contentsOf: URL(fileURLWithPath: Log.filePath)))?.count ?? 0
    }

    /// What the log gained after it was `offset` bytes long; all of it if it was rotated meanwhile.
    func logSince(_ offset: Int) -> String {
        let data = (try? Data(contentsOf: URL(fileURLWithPath: Log.filePath))) ?? Data()
        return String(decoding: data.count >= offset ? data.dropFirst(offset) : data, as: UTF8.self)
    }

    func watchFrame(_ action: ActionId) -> [UInt8] {
        FrameCodec.encode(.runAction(id: action.rawValue))
    }

    /// A live session with sharing turned on and `content` on the clipboard, about to be sent.
    func sharing(_ content: [UInt8]) -> (Session, ClipboardSync, FakeClipboard) {
        let surface = FakeClipboard()
        surface.current = ClipboardContent(kind: .clipText, data: content)
        let clipboard = ClipboardSync(
            surface: surface,
            sender: BlobSender(
                link: .bluetooth,
                schedule: { [weak self] _, tick in self?.blobTicks.append(tick) },
                lastInput: { -.infinity }
            ),
            allowed: { true },
            schedule: { _, work in work() }
        )
        dispatcher.clipboard = clipboard
        let session = connectedSession()
        heldSession = session
        session.receive(FrameCodec.encode(.setValue(control: ControlId.clipboard.rawValue, value: 1)))
        return (session, clipboard, surface)
    }
}
