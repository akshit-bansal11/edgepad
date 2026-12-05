import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

private final class SessionBox {
    var session: Session?
}

final class SessionTests: XCTestCase {
    private let phone = "AA:BB:CC:DD:EE:FF"
    private let input = FakeInput()
    private let transport = FakeTransport()
    private let speakers = FakeLevel(level: Level(percent: 40, muted: true))
    private let microphone = FakeLevel(level: Level(percent: 30, muted: false))
    private let brightness = FakeBrightness(level: 70)
    private let display = FakeDisplay(rates: [60, 120], current: 1)
    private let directory = FileManager.default.temporaryDirectory
        .appendingPathComponent("edgepad-session-\(UUID().uuidString)")

    private var statuses: [String] = []
    private var ended: [Session] = []
    /// What the server answers when trust admits a phone, and how many frames had been sent each time it was asked.
    private var admits = true
    private var admissions: [Int] = []
    /// The PIN timeouts the session asked for, one per PIN_REQUEST, fired by hand.
    private var timeouts: [() -> Void] = []
    /// The session's end, as the owner's question was handed it.
    private var askedWith: Cancellation?
    /// Seconds on the PIN store's clock, moved by hand.
    private var time: TimeInterval = 0
    /// False runs each icon turn as soon as it is scheduled; true holds them here until `runIconTurns`.
    private var holdsIcons = false
    private var iconTurns: [() -> Void] = []
    /// The macro survey's next ticks, as the session armed them, fired by hand.
    private var watchTicks: [(seconds: TimeInterval, tick: () -> Void)] = []
    /// A blob's next tick, as its sender armed it, fired by hand.
    private var blobTicks: [() -> Void] = []
    /// The app list's next icon, as its picker armed it, fired by hand.
    private var appTicks: [() -> Void] = []
    /// Keeps a session alive as `SessionHost` does: its writers hold it weakly, so a test that drops it has no link.
    private var heldSession: Session?

    private lazy var trust = TrustStore(path: directory.appendingPathComponent("trust").path)
    /// One iteration, as in PinStoreTests: the real work factor would take most of a second per answer.
    private lazy var pins = PinStore(
        directory: directory.path, now: { [weak self] in self?.time ?? 0 }, iterations: 1)
    private lazy var dispatcher = Dispatcher(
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

    private func makeSession(
        address: String? = nil,
        ask: @escaping (String) -> Bool = { _ in true },
        inputBlocked: (() -> Bool)? = nil,
        power: PowerSource? = nil,
        makeDashboard: ((@escaping (Frame) -> Void) -> DashboardLink)? = nil,
        setDeveloper: ((Bool) -> Void)? = nil
    ) -> Session {
        Session(
            address: address ?? phone,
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
            setDeveloper: setDeveloper
        )
    }

    /// Runs each held icon turn in order, including the turns those queue.
    private func runIconTurns() {
        while !iconTurns.isEmpty {
            iconTurns.removeFirst()()
        }
    }

    private func admitted() -> Bool {
        admissions.append(transport.sent.count)
        return admits
    }

    private func connectedSession() -> Session {
        let session = makeSession()
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        return session
    }

    /// Only ever handed six digits written into the test, so the unwrap cannot fail.
    private func answer(_ text: String) -> [UInt8] {
        FrameCodec.encode(.pinAnswer(Pin(digits: text.compactMap { $0.wholeNumberValue }.map { UInt8($0) })!))
    }

    private func setLevel(_ level: Int) {
        XCTAssertTrue(pins.setPin(Pin(digits: [1, 2, 3, 4, 5, 6])!))
        XCTAssertTrue(pins.setLevel(level))
    }

    /// The frames sent since `count` had been.
    private func framesSince(_ count: Int) -> [Frame] {
        Array(transport.frames().dropFirst(count))
    }

    private func question(_ attemptsLeft: UInt8, locked: UInt16 = 0) -> Frame {
        .pinRequest(attemptsLeft: attemptsLeft, lockedSeconds: locked)
    }

    private func logSize() -> Int {
        (try? Data(contentsOf: URL(fileURLWithPath: Log.filePath)))?.count ?? 0
    }

    /// What the log gained after it was `offset` bytes long; all of it if it was rotated meanwhile.
    private func logSince(_ offset: Int) -> String {
        let data = (try? Data(contentsOf: URL(fileURLWithPath: Log.filePath))) ?? Data()
        return String(decoding: data.count >= offset ? data.dropFirst(offset) : data, as: UTF8.self)
    }

    func testAFirstFrameThatIsNotHelloEndsTheSessionWithNothingSent() {
        let session = makeSession()

        session.receive(FrameCodec.encode(.ping(time: 1)))

        XCTAssertTrue(session.isEnded)
        XCTAssertEqual(transport.sent.count, 0)
    }

    func testAWrongVersionIsAnsweredWithThisSidesVersionAndEnded() {
        let session = makeSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version + 1)))

        XCTAssertEqual(transport.frames(), [.helloAck(version: ProtocolConstants.version)])
        XCTAssertTrue(session.isEnded)
        XCTAssertFalse(session.isLive)
    }

    func testAnUntrustedPhoneTheOwnerRefusesGetsNoHelloAck() {
        let session = makeSession(ask: { _ in false })

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(transport.sent.count, 0)
        XCTAssertTrue(session.isEnded)
        XCTAssertEqual(statuses, ["Refused a phone it does not trust"])
    }

    func testAPhoneRefusedForAnotherPhonesQuestionLeavesTheStatusLineAlone() {
        var second: Session?
        let first = makeSession(ask: { [weak self] _ in
            guard let self else { return false }
            // Not trusted yet, so it would be asked; the first question is still open.
            second = self.makeSession(address: "(11:22:33:44:55:66)", ask: { _ in true })
            second?.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
            return false
        })

        first.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(second?.isEnded, true)
        XCTAssertEqual(statuses, ["Refused a phone it does not trust"])
    }

    func testAnAcceptedPhoneIsGivenHelloAckThenTheStateReport() {
        let session = connectedSession()

        XCTAssertTrue(session.isLive)
        XCTAssertEqual(
            transport.frames(),
            [
                .helloAck(version: ProtocolConstants.version),
                .text(kind: TextKind.device.rawValue, value: "101112131415161718191a1b1c1d1e1f/macos/Mac"),
                .state(control: ControlId.volume.rawValue, value: 40, flags: 1),
                .state(control: ControlId.micLevel.rawValue, value: 30, flags: 0),
                .state(control: ControlId.brightness.rawValue, value: 70, flags: 0),
                .text(kind: TextKind.refreshRates.rawValue, value: "60/120"),
                .state(control: ControlId.refreshRate.rawValue, value: 1, flags: 0),
                .text(kind: TextKind.padStatus.rawValue, value: "no-driver"),
                .text(kind: TextKind.features.rawValue, value: "capture/qrpair"),
                .text(kind: TextKind.macroCap.rawValue, value: "15"),
                .text(kind: TextKind.captureState.rawValue, value: "idle"),
                .text(kind: TextKind.macros.rawValue, value: ""),
            ]
        )
    }

    func testAnOverlayIsOfferedAsAFeatureWithTheScreenSizeAndTakenDownWithTheSession() {
        let annotation = FakeAnnotation()
        dispatcher.annotation = annotation

        let session = connectedSession()
        let frames = transport.frames()

        XCTAssertTrue(
            frames.contains(.text(kind: TextKind.features.rawValue, value: "annotate/capture/annotate2/qrpair")))
        XCTAssertTrue(frames.contains(.text(kind: TextKind.screenSize.rawValue, value: "1920/1080")))
        annotation.signStatusReply?(SignStatus.saved.rawValue)
        XCTAssertEqual(transport.frames().last, .text(kind: TextKind.signStatus.rawValue, value: "saved"))

        session.end()
        XCTAssertEqual(annotation.endCount, 1)
    }

    func testAScreenPictureIsTakenOnlyWhileAnnotateIsOpen() {
        let annotation = FakeAnnotation()
        annotation.canPeek = true
        dispatcher.annotation = annotation
        dispatcher.mediaBlobs = BlobSender(link: .bluetooth, lastInput: { 0 })
        let session = connectedSession()
        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "annotate/capture/annotate2/screenpeek/qrpair")))

        session.receive(watchFrame(.screenPeek))
        XCTAssertEqual(annotation.peeks, 0)
        XCTAssertEqual(dispatcher.dropped, 1)

        annotation.annotating = true
        session.receive(watchFrame(.screenPeek))
        XCTAssertEqual(annotation.peeks, 1)
        XCTAssertEqual(dispatcher.dropped, 1)
    }

    func testAnAcceptedPhoneIsReportedAsConnected() {
        _ = connectedSession()

        XCTAssertEqual(statuses, ["Connected to \(phone) · Bluetooth"])
    }

    func testAPhoneOtherThanTheTrustedOneIsAsked() {
        var asked = false
        _ = trust.admit("11:22:33:44:55:66") { true }
        let session = makeSession(ask: { _ in
            asked = true
            return true
        })

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertTrue(asked)
        XCTAssertTrue(session.isLive)
    }

    func testAnAdmittedPhoneIsHandedToTheServerOnceBeforeHelloAck() {
        let session = connectedSession()

        XCTAssertEqual(admissions, [0])
        XCTAssertEqual(transport.frames().first, .helloAck(version: ProtocolConstants.version))
        XCTAssertTrue(session.isLive)
    }

    func testARefusedPhoneIsNeverHandedToTheServer() {
        let session = makeSession(ask: { _ in false })

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(admissions, [])
        XCTAssertTrue(session.isEnded)
    }

    func testAPhoneTheServerWillNotTakeEndsWithNoHelloAck() {
        admits = false
        let session = makeSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(admissions, [0])
        XCTAssertEqual(transport.sent.count, 0)
        XCTAssertTrue(session.isEnded)
        XCTAssertFalse(session.isLive)
        XCTAssertEqual(ended.count, 1)
    }

    func testPingIsAnsweredWithTheSameTime() {
        let session = connectedSession()

        session.receive(FrameCodec.encode(.ping(time: 12345)))

        XCTAssertEqual(transport.frames().last, .pong(time: 12345))
    }

    func testGarbageBytesEndTheSession() {
        let session = makeSession()

        session.receive([0xFF, 0xFF, 0xFF])

        XCTAssertTrue(session.isEnded)
    }

    func testAHelloSplitAcrossTwoReceivesStillConnects() {
        let session = makeSession()
        let hello = FrameCodec.encode(.hello(version: ProtocolConstants.version))

        session.receive(Array(hello.prefix(1)))
        session.receive(Array(hello.dropFirst()))

        XCTAssertTrue(session.isLive)
    }

    func testBytesThatArriveWhileTheOwnerIsBeingAskedAreHandledAfterHelloAck() {
        let box = SessionBox()
        let session = makeSession(ask: { _ in
            box.session?.receive(FrameCodec.encode(.ping(time: 9)))
            return true
        })
        box.session = session

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        let frames = transport.frames()
        XCTAssertEqual(frames.first, .helloAck(version: ProtocolConstants.version))
        XCTAssertEqual(frames.last, .pong(time: 9))
    }

    func testMoreThanTheCapBufferedWhileTheOwnerIsBeingAskedEndsTheSession() {
        let box = SessionBox()
        var asked = 0
        var endedAtTheCap = true
        let cap = 64 * 1024
        let session = makeSession(ask: { _ in
            asked += 1
            box.session?.receive([UInt8](repeating: 0, count: cap))
            endedAtTheCap = box.session?.isEnded ?? false
            box.session?.receive([0])
            return true
        })
        box.session = session

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertFalse(endedAtTheCap)
        XCTAssertTrue(session.isEnded)
        XCTAssertEqual(asked, 1)
        XCTAssertEqual(transport.sent.count, 0)
        XCTAssertEqual(transport.closeCount, 1)
    }

    func testEndingReleasesAllInputAndClosesTheTransportOnce() {
        let session = connectedSession()

        session.end()
        session.end()

        XCTAssertEqual(input.calls.filter { $0 == "releaseAll" }.count, 1)
        XCTAssertEqual(transport.closeCount, 1)
        XCTAssertEqual(ended.count, 1)
    }

    func testADeadTransportEndsTheSession() {
        let session = makeSession()
        transport.alive = false

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertTrue(session.isEnded)
        XCTAssertFalse(session.isLive)
    }

    func testASessionThatEndsWhileGoingLiveMakesNoDashboardSoNoPhoneStaysCounted() {
        let phones = LinkedPhones()
        var made = 0
        let session = makeSession(makeDashboard: { _ in
            made += 1
            return DashboardLink(
                phones: phones,
                makeHost: {
                    IntegrationHost(
                        send: { _ in }, blobs: nil, settings: IntegrationSettings(path: "/dev/null/none"),
                        parts: DashboardParts(), onMain: { $0() })
                })
        })
        display.onRefresh = { [transport] in transport.alive = false }

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertTrue(session.isEnded)
        XCTAssertEqual(made, 0)
        XCTAssertFalse(phones.any)
    }

    func testDeveloperModeIsNamedInFeaturesAndThePhoneCanSetIt() {
        let settings = IntegrationSettings(path: directory.path + "/developer.txt")
        settings.setFlag(IntegrationSettings.developer, true)
        var asked: [Bool] = []
        let session = makeSession(
            makeDashboard: { _ in
                DashboardLink(
                    phones: LinkedPhones(),
                    makeHost: {
                        IntegrationHost(
                            send: { _ in }, blobs: nil, settings: settings, parts: DashboardParts(), onMain: { $0() })
                    })
            },
            setDeveloper: { asked.append($0) })

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        session.receive(FrameCodec.encode(.setValue(control: ControlId.developer.rawValue, value: 1)))
        session.receive(FrameCodec.encode(.setValue(control: ControlId.developer.rawValue, value: 0)))
        session.receive(FrameCodec.encode(.setValue(control: ControlId.developer.rawValue, value: 2)))

        let named = transport.frames().contains { frame in
            if case .text(let kind, let value) = frame, kind == TextKind.features.rawValue {
                return value.split(separator: "/").contains(Substring(Feature.developer.rawValue))
            }
            return false
        }
        XCTAssertTrue(named)
        XCTAssertEqual(asked, [true, false])
    }

    func testInputStateIsSentAfterTheDeviceTextAndOnlyOnAChange() {
        var blocked = true
        let session = makeSession(inputBlocked: { blocked })
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        let frames = transport.frames()
        XCTAssertEqual(frames[2], .text(kind: TextKind.inputState.rawValue, value: "blocked"))

        session.sendInputState()
        XCTAssertEqual(transport.frames().count, frames.count)

        blocked = false
        session.sendInputState()
        XCTAssertEqual(transport.frames().last, .text(kind: TextKind.inputState.rawValue, value: "ok"))
    }

    func testALiveSessionEndsOnTheSixtiethPollWithNoFrame() {
        let session = connectedSession()
        for _ in 0..<59 { session.poll() }
        XCTAssertFalse(session.isEnded)
        session.poll()
        XCTAssertTrue(session.isEnded)
    }

    func testAFrameResetsTheSilenceCount() {
        let session = connectedSession()
        for _ in 0..<59 { session.poll() }
        session.receive(FrameCodec.encode(.ping(time: 1)))
        for _ in 0..<59 { session.poll() }
        XCTAssertFalse(session.isEnded)
    }

    func testATransferSocketAttachesOnlyToTheLiveSessionOfItsAddressAndOnlyOnce() {
        let early = makeSession()
        let socket = FakeTransport()
        XCTAssertNil(early.attachBulk(address: phone, version: ProtocolConstants.version, transport: socket))
        XCTAssertTrue(socket.sent.isEmpty)

        let session = connectedSession()
        let wrongPhone = FakeTransport()
        let version = ProtocolConstants.version
        XCTAssertNil(session.attachBulk(address: "11:22:33:44:55:66", version: version, transport: wrongPhone))
        XCTAssertNil(session.attachBulk(address: phone, version: version &+ 1, transport: wrongPhone))
        XCTAssertTrue(wrongPhone.sent.isEmpty)

        let first = FakeTransport()
        XCTAssertNotNil(session.attachBulk(address: phone, version: ProtocolConstants.version, transport: first))
        XCTAssertEqual(first.sent, [FrameCodec.encode(.helloAck(version: ProtocolConstants.version))])
        let second = FakeTransport()
        XCTAssertNil(session.attachBulk(address: phone, version: ProtocolConstants.version, transport: second))
        XCTAssertTrue(second.sent.isEmpty)
        // Nothing here asked the owner, admitted anything or ended anyone.
        XCTAssertEqual(admissions.count, 1)
        XCTAssertFalse(session.isEnded)
    }

    func testATransferSocketThatSendsAnythingButTransferFramesClosesAloneAndLeavesTheSession() {
        let session = connectedSession()
        let socket = FakeTransport()
        let link = session.attachBulk(address: phone, version: ProtocolConstants.version, transport: socket)
        link?.receive(FrameCodec.encode(.ping(time: 1)))
        XCTAssertTrue(socket.closed)
        XCTAssertFalse(session.isEnded)
        XCTAssertFalse(transport.closed)
        // A closed socket leaves room for the next one.
        XCTAssertNotNil(
            session.attachBulk(address: phone, version: ProtocolConstants.version, transport: FakeTransport()))
    }

    func testTheSessionEndingClosesItsTransferSocket() {
        let session = connectedSession()
        let socket = FakeTransport()
        _ = session.attachBulk(address: phone, version: ProtocolConstants.version, transport: socket)
        session.end()
        XCTAssertTrue(socket.closed)
    }

    func testATransferSocketGoesOnTheSixtiethPollWithNoFrameButNotTheSession() {
        let session = connectedSession()
        let socket = FakeTransport()
        _ = session.attachBulk(address: phone, version: ProtocolConstants.version, transport: socket)
        pollAlive(session, 59)
        XCTAssertFalse(socket.closed)
        pollAlive(session, 2)
        XCTAssertTrue(socket.closed)
        XCTAssertFalse(session.isEnded)
    }

    /// Polls `count` times with a ping now and then, so the silence limit never ends the session.
    private func pollAlive(_ session: Session, _ count: Int) {
        for i in 0..<count {
            if i % 50 == 0 { session.receive(FrameCodec.encode(.ping(time: 1))) }
            session.poll()
        }
    }

    private func powerTexts() -> [Frame] {
        transport.frames().filter {
            if case .text(let kind, _) = $0 {
                return kind == TextKind.batteries.rawValue || kind == TextKind.output.rawValue
            }
            return false
        }
    }

    func testPowerIsSentOnceAndOnlyOnAChange() {
        let power = FakePower()
        power.list = [BatteryEntry(kind: .laptop, level: 80, charging: false, name: "Mac")]
        power.out = (.speaker, "Speakers")
        let session = makeSession(power: power)
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        XCTAssertEqual(
            powerTexts(),
            [
                .text(kind: TextKind.batteries.rawValue, value: "laptop:80:0:-:-:Mac"),
                .text(kind: TextKind.output.rawValue, value: "speaker/Speakers"),
            ])

        power.changed?()
        XCTAssertEqual(powerTexts().count, 2)

        power.list = [BatteryEntry(kind: .laptop, level: 79, charging: false, name: "Mac")]
        power.changed?()
        XCTAssertEqual(powerTexts().count, 3)
        XCTAssertEqual(powerTexts().last, .text(kind: TextKind.batteries.rawValue, value: "laptop:79:0:-:-:Mac"))

        pollAlive(session, 120)
        XCTAssertEqual(powerTexts().count, 3)
    }

    func testPowerIsRereadEveryMinuteOfPolls() {
        let power = FakePower()
        let session = makeSession(power: power)
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        power.list = [BatteryEntry(kind: .mouse, level: 10, charging: true, name: "Mouse")]

        pollAlive(session, 119)
        XCTAssertEqual(powerTexts().count, 2)
        session.poll()
        XCTAssertEqual(powerTexts().last, .text(kind: TextKind.batteries.rawValue, value: "mouse:10:1:-:-:Mouse"))
    }

    func testNoPowerSourceSendsNeitherTextAndEndLetsGo() {
        let session = connectedSession()
        XCTAssertTrue(powerTexts().isEmpty)

        let power = FakePower()
        let other = makeSession(power: power)
        other.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        XCTAssertNotNil(power.changed)
        other.end()
        XCTAssertNil(power.changed)
        _ = session
    }

    func testPollSendsNothingWhenNothingChanged() {
        let session = connectedSession()
        let before = transport.sent.count

        session.poll()

        XCTAssertEqual(transport.sent.count, before)
    }

    func testPollSendsTheNewVolumeWhenItChanged() {
        let session = connectedSession()
        speakers.level = Level(percent: 55, muted: false)

        session.poll()

        XCTAssertEqual(transport.frames().last, .state(control: ControlId.volume.rawValue, value: 55, flags: 0))
    }

    func testPollSendsTheNewBrightnessWhenItChanged() {
        let session = connectedSession()
        brightness.level = 20

        session.poll()

        XCTAssertEqual(transport.frames().last, .state(control: ControlId.brightness.rawValue, value: 20, flags: 0))
    }

    func testPollDoesNothingBeforeTheHandshake() {
        let session = makeSession()

        session.poll()

        XCTAssertEqual(transport.sent.count, 0)
    }

    func testHelloTimedOutEndsASilentSession() {
        let session = makeSession()

        session.helloTimedOut()

        XCTAssertTrue(session.isEnded)
    }

    func testHelloTimedOutLeavesALiveSessionAlone() {
        let session = connectedSession()

        session.helloTimedOut()

        XCTAssertFalse(session.isEnded)
    }

    func testASessionEndedWhileTheOwnerIsBeingAskedSendsNoHelloAck() {
        let box = SessionBox()
        let session = makeSession(ask: { _ in
            box.session?.end()
            return true
        })
        box.session = session

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(transport.sent.count, 0)
        XCTAssertFalse(session.isLive)
    }

    func testASessionEndedBeforeItsHelloIsHandledIsNeverAsked() {
        var asked = 0
        let session = makeSession(ask: { _ in
            asked += 1
            return true
        })

        session.end()
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(asked, 0)
        XCTAssertTrue(admissions.isEmpty)
        XCTAssertEqual(transport.sent.count, 0)
        // Not taken as the owner declining it, and not left asking: the next phone is asked as usual.
        XCTAssertFalse(trust.refuses(phone))
    }

    func testASessionEndedUnderAnOpenQuestionIsRefusedEvenOnAYes() {
        let box = SessionBox()
        var asked = 0
        let session = makeSession(ask: { _ in
            asked += 1
            box.session?.end()
            return true
        })
        box.session = session

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(asked, 1)
        XCTAssertEqual(askedWith?.isCancelled, true)
        XCTAssertTrue(admissions.isEmpty)
        XCTAssertEqual(transport.sent.count, 0)
        XCTAssertTrue(trust.trustedPhones.isEmpty)
        XCTAssertFalse(trust.refuses(phone))
    }

    func testTheHelloTimeoutWhileTheOwnerIsBeingAskedDoesNotEndTheSession() {
        let box = SessionBox()
        let session = makeSession(ask: { _ in
            box.session?.helloTimedOut()
            return true
        })
        box.session = session

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertTrue(session.isLive)
        XCTAssertFalse(session.isEnded)
    }

    func testMalformedBytesThatArrivedDuringTheQuestionEndTheSessionAfterHelloAck() {
        let box = SessionBox()
        let session = makeSession(ask: { _ in
            box.session?.receive([0xFF])
            return true
        })
        box.session = session

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(transport.frames().first, .helloAck(version: ProtocolConstants.version))
        XCTAssertTrue(session.isEnded)
    }

    func testASecondHelloOnALiveSessionIsDroppedAndCounted() {
        let session = connectedSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(dispatcher.dropped, 1)
        XCTAssertFalse(session.isEnded)
    }

    func testAProtocolErrorMidSessionReleasesAllInput() {
        let session = connectedSession()

        session.receive([0xFF])

        XCTAssertTrue(session.isEnded)
        XCTAssertTrue(input.calls.contains("releaseAll"))
    }

    func testAskingForIconsIsNotCountedAsDropped() {
        let session = connectedSession()

        session.receive(FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: "")))

        XCTAssertEqual(dispatcher.dropped, 0)
        XCTAssertFalse(session.isEnded)
    }

    private func macroStore(icons: MacroIconSource? = nil, windows: MacroWindows? = nil) -> MacroStore {
        let path = directory.appendingPathComponent("macros.txt").path
        let store = MacroStore(path: path, icons: icons, windows: windows)
        dispatcher.macros = store
        return store
    }

    /// The tick armed last, as the timer would fire it.
    private func fireWatchTick() {
        let ticks = watchTicks
        watchTicks = []
        for armed in ticks {
            armed.tick()
        }
    }

    private func macroOpenTexts() -> [String] {
        transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.macroOpen.rawValue else { return nil }
            return value
        }
    }

    private func watchFrame(_ action: ActionId) -> [UInt8] {
        FrameCodec.encode(.runAction(id: action.rawValue))
    }

    private func foregroundTexts() -> [String] {
        transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.foregroundApp.rawValue else { return nil }
            return value
        }
    }

    private func setForeground(_ session: Session, _ value: UInt8) {
        session.receive(FrameCodec.encode(.setValue(control: ControlId.foregroundWatch.rawValue, value: value)))
    }

    func testForegroundIsListedOnlyWithASourceAndNothingIsWatchedUntilAskedFor() {
        let source = FakeForeground()
        dispatcher.foreground = source
        _ = connectedSession()

        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "capture/foreground/appkind/openapps/qrpair")))
        XCTAssertEqual(source.watches, 0)
        XCTAssertEqual(foregroundTexts(), [])
    }

    func testForegroundIsNotListedWithNoSource() {
        _ = connectedSession()

        XCTAssertTrue(transport.frames().contains(.text(kind: TextKind.features.rawValue, value: "capture/qrpair")))
    }

    func testAWatchSendsTheAppAtOnceAndEachChangeAndStopsOnOff() {
        let source = FakeForeground()
        dispatcher.foreground = source
        let session = connectedSession()

        setForeground(session, 1)
        source.change(to: "other.app/Other")
        XCTAssertEqual(foregroundTexts(), ["fake.app/Fake", "other.app/Other"])

        setForeground(session, 0)
        source.change(to: "late.app/Late")
        XCTAssertEqual(foregroundTexts().count, 2)
        XCTAssertEqual(source.cancels, 1)
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    private func kindTexts() -> [String] {
        transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.foregroundKind.rawValue else { return nil }
            return value
        }
    }

    func testAPlayingSpotifyInFrontIsMediaOnceAndChromeIsABrowser() {
        let source = FakeForeground()
        let media = FakeMedia()
        media.info = MediaInfo(
            title: "Song", artist: "", app: "Spotify", identity: "Spotify|Song", playing: true, positionSeconds: 10,
            durationSeconds: 120)
        dispatcher.foreground = source
        dispatcher.media = media
        let session = connectedSession()
        setForeground(session, 1)
        XCTAssertEqual(kindTexts(), [])

        source.change(to: "com.spotify.client/Spotify")
        media.changed?()
        XCTAssertEqual(kindTexts(), ["media"])

        source.change(to: "com.google.Chrome/Chrome")
        XCTAssertEqual(kindTexts(), ["media", "browser"])
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testTheKindIsNotSentOnceTheWatchIsOff() {
        let source = FakeForeground()
        dispatcher.foreground = source
        let session = connectedSession()
        setForeground(session, 1)
        setForeground(session, 0)

        source.change(to: "com.google.Chrome/Chrome")

        XCTAssertEqual(kindTexts(), [])
    }

    func testTheSessionsEndCancelsTheForegroundWatch() {
        let source = FakeForeground()
        dispatcher.foreground = source
        let session = connectedSession()
        setForeground(session, 1)

        session.end()

        XCTAssertEqual(source.cancels, 1)
        XCTAssertNil(dispatcher.foregroundWatch)
    }

    func testRunningIsNamedOnlyWhereThisMacCanSeeApps() {
        _ = macroStore(windows: FakeWindows())
        _ = connectedSession()

        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "capture/running/macrofolders/qrpair")))
    }

    func testRunningIsNotNamedWhereThisMacCannotSeeApps() {
        let windows = FakeWindows()
        windows.available = false
        _ = macroStore(windows: windows)
        let session = connectedSession()

        session.receive(watchFrame(.macrosWatch))

        XCTAssertTrue(
            transport.frames().contains(.text(kind: TextKind.features.rawValue, value: "capture/macrofolders/qrpair")))
        XCTAssertEqual(macroOpenTexts(), [])
        XCTAssertEqual(dispatcher.dropped, 1)
    }

    /// A picker over two apps with a small icon each, on the session's dispatcher. The icons' ticks wait in `appTicks`.
    private func appPicker(store: MacroStore) -> AppPicker {
        let catalog = FakeCatalog()
        catalog.apps = [
            AppEntry(name: "Mail", target: "/Applications/Mail.app"),
            AppEntry(name: "Notes", target: "/Applications/Notes.app"),
        ]
        catalog.iconFor = { _ in [1, 2, 3] }
        let picker = AppPicker(
            catalog: catalog,
            store: store,
            sender: BlobSender(link: .bluetooth, schedule: { _, work in work() }, lastInput: { -.infinity }),
            schedule: { $0() },
            background: { $0() },
            scheduleAfter: { [weak self] _, tick in self?.appTicks.append(tick) }
        )
        dispatcher.apps = picker
        return picker
    }

    func testAppsIsNamedAfterCaptureAndBeforeRunning() {
        let store = macroStore(windows: FakeWindows())
        _ = appPicker(store: store)
        _ = connectedSession()

        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "capture/apps/running/macrofolders/qrpair")))
    }

    func testAnAppListAndAnAddGoOutAndBackOnTheLink() {
        let store = macroStore()
        _ = appPicker(store: store)
        let session = connectedSession()
        heldSession = session

        session.receive(FrameCodec.encode(.runAction(id: ActionId.appsList.rawValue)))
        let listSize = UInt32("1.0\tMail\n1.1\tNotes\n".utf8.count)
        let frames = transport.frames()
        XCTAssertTrue(frames.contains(.blobBegin(kind: BlobKind.appList.rawValue, size: listSize, label: "")))
        XCTAssertTrue(frames.contains(.blobBegin(kind: BlobKind.appIcon.rawValue, size: 3, label: "1.0")))

        session.receive(FrameCodec.encode(.text(kind: TextKind.appAdd.rawValue, value: "1.1")))

        XCTAssertEqual(store.macros.map(\.name), ["Notes"])
        XCTAssertTrue(transport.frames().contains(.text(kind: TextKind.appAddStatus.rawValue, value: "added")))
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testAnAddThatNamesNoRowIsAnsweredStaleAndChangesNothing() {
        let store = macroStore()
        _ = appPicker(store: store)
        let session = connectedSession()
        heldSession = session

        session.receive(FrameCodec.encode(.text(kind: TextKind.appAdd.rawValue, value: "7.7")))

        XCTAssertEqual(store.macros, [])
        XCTAssertTrue(transport.frames().contains(.text(kind: TextKind.appAddStatus.rawValue, value: "stale")))
    }

    func testTheSessionsEndStopsAnAppListOnItsWay() {
        let store = macroStore()
        _ = appPicker(store: store)
        let session = connectedSession()
        heldSession = session
        session.receive(FrameCodec.encode(.runAction(id: ActionId.appsList.rawValue)))
        let sent = transport.sent.count
        XCTAssertFalse(appTicks.isEmpty)

        session.end()
        for tick in appTicks {
            tick()
        }

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testTheWatchSendsOneCharacterPerSlotAtOnceAndOnlyAChangeAfter() {
        let windows = FakeWindows()
        windows.state = { $0.name == "Mail" ? .front : .closed }
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        let session = connectedSession()
        XCTAssertEqual(macroOpenTexts(), [])

        session.receive(watchFrame(.macrosWatch))
        XCTAssertEqual(macroOpenTexts(), ["20"])
        XCTAssertEqual(watchTicks.map { $0.seconds }, [1])

        fireWatchTick()
        XCTAssertEqual(macroOpenTexts(), ["20"])

        windows.state = { _ in .open }
        fireWatchTick()
        XCTAssertEqual(macroOpenTexts(), ["20", "11"])
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testUnwatchStopsTheSurveyAndAWatchHearsTheStateAfresh() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))

        session.receive(watchFrame(.macrosUnwatch))
        windows.state = { _ in .open }
        fireWatchTick()
        XCTAssertEqual(macroOpenTexts(), ["0"])
        XCTAssertTrue(watchTicks.isEmpty)

        windows.state = { _ in .closed }
        session.receive(watchFrame(.macrosWatch))
        XCTAssertEqual(macroOpenTexts(), ["0", "0"])
    }

    func testAnEndedSessionSurveysNoMore() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))
        session.end()
        let surveys = windows.surveys

        fireWatchTick()

        XCTAssertEqual(windows.surveys, surveys)
        XCTAssertTrue(watchTicks.isEmpty)
        XCTAssertNil(dispatcher.macroWatch)
    }

    func testARepeatedWatchSkipsTheSurveyAndTheNextTickReportsAfresh() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))
        let surveys = windows.surveys

        session.receive(watchFrame(.macrosWatch))
        session.receive(watchFrame(.macrosWatch))

        XCTAssertEqual(windows.surveys, surveys)
        XCTAssertEqual(watchTicks.count, 1)
        XCTAssertEqual(macroOpenTexts(), ["0"])

        fireWatchTick()
        XCTAssertEqual(windows.surveys, surveys + 1)
        XCTAssertEqual(macroOpenTexts(), ["0", "0"])
        XCTAssertEqual(watchTicks.count, 1)
    }

    func testAWatchAfterAnUnwatchInTheSameTickSurveysAtOnceWithOneTickArmed() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))

        session.receive(watchFrame(.macrosUnwatch))
        session.receive(watchFrame(.macrosWatch))
        XCTAssertEqual(macroOpenTexts(), ["0", "0"])

        fireWatchTick()
        XCTAssertEqual(watchTicks.count, 1)
    }

    func testTheMacroNamesAreSentAtTheHandshakeAndAgainWhenTheyChange() {
        let store = macroStore()
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()

        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])

        let names = transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.macros.rawValue else { return nil }
            return value
        }
        XCTAssertEqual(names, ["Mail", "Mail/Code"])
        XCTAssertFalse(session.isEnded)
    }

    func testTheFoldersThenEachMacrosKindAndFolderFollowTheNames() {
        let store = macroStore()
        store.save(
            [Macro(name: "Mail", target: "Mail.app", folder: "Chill"), Macro(name: "Hi", target: "x", kind: .text)],
            folders: [MacroFolder(name: "Chill", scene: true)])
        _ = connectedSession()

        let kinds = [TextKind.macros.rawValue, TextKind.macroFolders.rawValue, TextKind.macroInfo.rawValue]
        let texts = transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kinds.contains(kind) else { return nil }
            return value
        }
        XCTAssertEqual(texts, ["Mail/Hi", "sChill", "a1/t0"])
    }

    func testASceneRunReachesTheStoreAndJunkIsDropped() {
        let store = macroStore()
        store.save([], folders: [MacroFolder(name: "Plain")])
        let session = connectedSession()

        // Folder 1 is not a scene, and "x" is not a number: both dropped and counted, the session goes on.
        session.receive(FrameCodec.encode(.text(kind: TextKind.sceneRun.rawValue, value: "1")))
        session.receive(FrameCodec.encode(.text(kind: TextKind.sceneRun.rawValue, value: "x")))

        XCTAssertEqual(dispatcher.dropped, 2)
        XCTAssertFalse(session.isEnded)
    }

    func testAnEndedSessionHearsNoMoreChanges() {
        let store = macroStore()
        let session = connectedSession()
        session.end()
        let sent = transport.sent.count

        store.save([Macro(name: "Mail", target: "Mail.app")])

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testAskingForIconsSendsEachSlotsChunks() {
        let png = [UInt8](repeating: 7, count: 400)
        let store = macroStore(icons: FakeIcons(bytes: png))
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        let session = connectedSession()
        let before = transport.frames().count

        session.receive(FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: "")))

        let expected = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: png) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), expected)
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testAFrameAfterAskingForIconsIsHandledBeforeAnyIconAndANewerAskSupersedes() {
        let png = [UInt8](repeating: 7, count: 400)
        let store = macroStore(icons: FakeIcons(bytes: png))
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        holdsIcons = true
        let session = connectedSession()
        let before = transport.frames().count
        let wantIcons = FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: ""))

        session.receive(wantIcons)
        session.receive(FrameCodec.encode(.ping(time: 3)))
        XCTAssertEqual(framesSince(before), [.pong(time: 3)])

        // The first run's turn is still queued; only the second run's icons may go out, once each.
        session.receive(wantIcons)
        runIconTurns()

        let icons = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: png) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), [.pong(time: 3)] + icons)
    }

    func testAnEndedSessionSendsNoQueuedIcon() {
        let store = macroStore(icons: FakeIcons(bytes: [UInt8](repeating: 7, count: 400)))
        store.save([Macro(name: "Mail", target: "Mail.app")])
        holdsIcons = true
        let session = connectedSession()
        session.receive(FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: "")))
        session.end()
        let sent = transport.sent.count

        runIconTurns()

        XCTAssertEqual(transport.sent.count, sent)
    }

    /// A live session on a link capped like the real outboxes, with two macros whose icons each outweigh it unpaced.
    private func connectedOverACappedLink(png: [UInt8]) -> Session {
        let store = macroStore(icons: FakeIcons(bytes: png))
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        let session = connectedSession()
        heldSession = session
        transport.cap = 64 * 1024
        return session
    }

    private func wantIcons(_ size: Int) -> [UInt8] {
        FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: String(size)))
    }

    /// Lets the link drain and fires the ticks armed, until none is.
    private func drainTheLink() {
        while !watchTicks.isEmpty {
            transport.backlog = 0
            fireWatchTick()
        }
    }

    func testAnIconHeavierThanTheOutboxIsPacedAndArrivesWhole() {
        let png = [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512))
        let session = connectedOverACappedLink(png: png)
        let before = transport.frames().count

        session.receive(wantIcons(512))

        XCTAssertFalse(session.isEnded)
        XCTAssertEqual(watchTicks.map { $0.seconds }, [CaptureToPhone.tick])
        XCTAssertLessThan(transport.backlog, 64 * 1024)
        drainTheLink()

        XCTAssertFalse(session.isEnded)
        let icons = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: png) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), icons)
    }

    func testANewerAskSupersedesARunWaitingOnTheLink() {
        let old = [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512))
        let session = connectedOverACappedLink(png: old)
        let before = transport.frames().count
        session.receive(wantIcons(512))
        let partWay = framesSince(before)

        session.receive(wantIcons(512))
        drainTheLink()

        let whole = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: old) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), partWay + whole)
        XCTAssertFalse(session.isEnded)
    }

    func testTheSessionsEndStopsARunWaitingOnTheLink() {
        let session = connectedOverACappedLink(png: [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512)))
        session.receive(wantIcons(512))
        XCTAssertFalse(watchTicks.isEmpty)
        session.end()
        let sent = transport.sent.count

        drainTheLink()

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testASaveStopsARunWaitingOnTheLink() {
        let session = connectedOverACappedLink(png: [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512)))
        session.receive(wantIcons(512))
        dispatcher.macros?.save([Macro(name: "Mail", target: "Mail.app")])
        let sent = transport.sent.count

        drainTheLink()

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testAFullLinkHoldsABlobBackUntilItDrains() {
        let data: [UInt8] = [1, 2, 3]
        let (_, clipboard, _) = sharing(data)
        transport.backlog = CaptureToPhone.maxBacklog

        clipboard.localChanged()

        XCTAssertEqual(blobTicks.count, 1)
        XCTAssertEqual(transport.frames().last, .blobBegin(kind: BlobKind.clipText.rawValue, size: 3, label: ""))

        transport.backlog = 0
        blobTicks.removeFirst()()

        XCTAssertEqual(transport.frames().last, .blobEnd(sha256: Array(SHA256.hash(data: data))))
    }

    func testAskingForIconsWithNoPictureSendsNothing() {
        _ = macroStore()
        let session = connectedSession()
        let before = transport.frames().count

        session.receive(FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: "")))

        XCTAssertEqual(framesSince(before), [])
    }

    // The PIN gate: the cases of the Windows PinGateTests, through the session.

    func testLevelOneSendsNoPinFrameAndArmsNoTimeout() {
        let session = connectedSession()

        // The rest of what is sent is pinned down by testAnAcceptedPhoneIsGivenHelloAckThenTheStateReport.
        XCTAssertEqual(transport.frames().first, .helloAck(version: ProtocolConstants.version))
        XCTAssertTrue(timeouts.isEmpty)
        XCTAssertTrue(session.isLive)
    }

    func testLevelThreeAsksForThePinEveryTimeBeforeTheServerOrHelloAck() {
        setLevel(3)
        for _ in 0..<2 {
            let before = transport.frames().count
            let session = makeSession()

            session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
            XCTAssertEqual(framesSince(before), [question(5)])
            XCTAssertFalse(session.isLive)

            session.receive(answer("123456"))
            XCTAssertTrue(session.isLive)
            XCTAssertEqual(framesSince(before).dropFirst().first, .helloAck(version: ProtocolConstants.version))
        }
        XCTAssertEqual(admissions.count, 2)
    }

    func testLevelTwoAsksOnce() {
        setLevel(2)
        let first = makeSession()
        first.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        first.receive(answer("123456"))
        XCTAssertTrue(first.isLive)

        let before = transport.frames().count
        _ = connectedSession()

        XCTAssertEqual(framesSince(before).first, .helloAck(version: ProtocolConstants.version))
    }

    func testAWrongPinIsAskedAgainWithFewerTriesAndARightOneProceeds() {
        setLevel(3)
        let session = makeSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        session.receive(answer("654321"))
        session.receive(answer("654321"))
        session.receive(answer("123456"))

        XCTAssertEqual(
            Array(transport.frames().prefix(4)),
            [question(5), question(4), question(3), .helloAck(version: ProtocolConstants.version)])
        XCTAssertTrue(session.isLive)
        XCTAssertEqual(pins.attemptsLeft(phone), 5)
    }

    func testFiveWrongPinsLockAndCloseUntilTheLockRunsOut() {
        setLevel(3)
        var asked = 0
        let ask: (String) -> Bool = { _ in
            asked += 1
            return true
        }
        let session = makeSession(ask: ask)

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        for _ in 0..<5 {
            session.receive(answer("654321"))
        }

        XCTAssertEqual(
            transport.frames(),
            [question(5), question(4), question(3), question(2), question(1), question(0, locked: 30)])
        XCTAssertTrue(session.isEnded)
        XCTAssertEqual(admissions, [])
        XCTAssertEqual(statuses.last, "Refused a phone that did not give the right PIN")

        // The next connection is turned away before the trust question, with what is left of the wait.
        time += 10
        var before = transport.frames().count
        let refused = makeSession(ask: ask)
        refused.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        XCTAssertEqual(framesSince(before), [question(0, locked: 20)])
        XCTAssertTrue(refused.isEnded)
        XCTAssertEqual(asked, 1)
        XCTAssertEqual(statuses.last, "Refused a phone locked out after wrong PINs")

        time += 20
        before = transport.frames().count
        let again = makeSession(ask: ask)
        again.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        again.receive(answer("123456"))

        XCTAssertEqual(framesSince(before).first, question(5))
        XCTAssertTrue(again.isLive)
    }

    func testALockOutLeftFromAHigherLevelSendsNothingAtLevelOne() {
        setLevel(3)
        let session = makeSession()
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        for _ in 0..<5 {
            session.receive(answer("654321"))
        }
        XCTAssertTrue(pins.setLevel(1))

        let before = transport.frames().count
        _ = connectedSession()

        XCTAssertEqual(framesSince(before).first, .helloAck(version: ProtocolConstants.version))
    }

    func testAnyOtherFrameWhileWaitingForThePinEndsTheSession() {
        setLevel(3)
        let session = makeSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        session.receive(FrameCodec.encode(.ping(time: 1)))

        XCTAssertEqual(transport.frames(), [question(5)])
        XCTAssertTrue(session.isEnded)
        XCTAssertEqual(admissions, [])
        XCTAssertEqual(pins.attemptsLeft(phone), 5)
    }

    func testNoAnswerWithinTheTimeoutEndsTheSession() {
        setLevel(3)
        let session = makeSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        XCTAssertEqual(timeouts.count, 1)
        timeouts[0]()

        XCTAssertTrue(session.isEnded)
        XCTAssertFalse(session.isLive)
    }

    func testEachQuestionGetsItsOwnTimeout() {
        setLevel(3)
        let session = makeSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        session.receive(answer("654321"))
        XCTAssertEqual(timeouts.count, 2)

        // The first question was answered, so its timer firing late changes nothing.
        timeouts[0]()
        XCTAssertFalse(session.isEnded)
        timeouts[1]()
        XCTAssertTrue(session.isEnded)
    }

    func testTheHelloTimeoutDoesNotEndTheWaitForThePin() {
        setLevel(3)
        let session = makeSession()

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        session.helloTimedOut()

        XCTAssertFalse(session.isEnded)
    }

    func testUnreadableSettingsCloseWithoutCountingTheAnswer() throws {
        setLevel(3)
        let session = makeSession()
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        try "nonsense\n".write(
            toFile: directory.appendingPathComponent("security.txt").path, atomically: true, encoding: .utf8)
        session.receive(answer("123456"))

        XCTAssertEqual(transport.frames(), [question(5)])
        XCTAssertTrue(session.isEnded)
        XCTAssertEqual(pins.attemptsLeft(phone), 5)
    }

    func testAPinAnswerAfterHelloAckIsDroppedAndCounted() {
        setLevel(3)
        let session = makeSession()
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        session.receive(answer("123456"))

        session.receive(answer("123456"))

        XCTAssertEqual(dispatcher.dropped, 1)
        XCTAssertFalse(session.isEnded)
    }

    func testBytesThatArriveWhileTheOwnerIsBeingAskedReachThePinQuestionInArrivalOrder() {
        setLevel(3)
        let box = SessionBox()
        let pinThenPing = answer("123456") + FrameCodec.encode(.ping(time: 9))
        let session = makeSession(ask: { _ in
            box.session?.receive(pinThenPing)
            return true
        })
        box.session = session

        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        let frames = transport.frames()
        XCTAssertEqual(Array(frames.prefix(2)), [question(5), .helloAck(version: ProtocolConstants.version)])
        XCTAssertEqual(frames.last, .pong(time: 9))
        XCTAssertTrue(session.isLive)
    }

    /// A live session with sharing turned on and `content` on the clipboard, about to be sent.
    private func sharing(_ content: [UInt8]) -> (Session, ClipboardSync, FakeClipboard) {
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

    func testABlobGoesOutThroughTheSession() {
        let data: [UInt8] = [1, 2, 3]
        let (_, clipboard, _) = sharing(data)

        clipboard.localChanged()

        XCTAssertEqual(
            Array(transport.frames().suffix(3)),
            [
                .blobBegin(kind: BlobKind.clipText.rawValue, size: 3, label: ""),
                .blobChunk(seq: 0, data: data),
                .blobEnd(sha256: Array(SHA256.hash(data: data))),
            ]
        )
    }

    func testABlobFromThePhoneReachesTheClipboardThroughTheSession() {
        let (session, _, surface) = sharing([1])
        let data = Array("hi".utf8)

        session.receive(FrameCodec.encode(.blobBegin(kind: BlobKind.clipText.rawValue, size: 2, label: "")))
        session.receive(FrameCodec.encode(.blobChunk(seq: 0, data: data)))
        session.receive(FrameCodec.encode(.blobEnd(sha256: Array(SHA256.hash(data: data)))))

        XCTAssertEqual(surface.writes.map(\.data), [data])
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testADeadLinkEndsTheSessionWhenABlobIsSent() {
        let (session, clipboard, _) = sharing([UInt8](repeating: 7, count: 100 * FrameCodec.maxChunkBytes))
        transport.alive = false

        clipboard.localChanged()

        XCTAssertTrue(session.isEnded)
        XCTAssertTrue(blobTicks.isEmpty)
    }

    func testTheSessionsEndStopsABlobOnItsWay() {
        let (session, clipboard, _) = sharing([UInt8](repeating: 7, count: 100 * FrameCodec.maxChunkBytes))
        clipboard.localChanged()
        let sent = transport.sent.count

        session.end()
        for tick in blobTicks {
            tick()
        }

        XCTAssertEqual(transport.sent.count, sent)
    }

    private func mediaTexts() -> [Frame] {
        transport.frames().filter {
            if case .text(let kind, _) = $0 {
                let media: [TextKind] = [.nowPlaying, .nowPlayingFull, .app, .timeline]
                return media.map(\.rawValue).contains(kind)
            }
            return false
        }
    }

    func testWhatIsPlayingIsSentCleanedWithTheOriginalOnlyWhenItDiffersAndOnlyOnAChange() {
        let media = FakeMedia()
        dispatcher.media = media
        dispatcher.mediaBlobs = BlobSender(link: .bluetooth, lastInput: { 0 })
        media.info = MediaInfo(
            title: "Song (Live)", artist: "Artist", app: "Music", identity: "Music|Song (Live) - Artist", playing: true,
            positionSeconds: 30, durationSeconds: 120)
        let session = connectedSession()

        XCTAssertEqual(
            mediaTexts(),
            [
                .text(kind: TextKind.nowPlaying.rawValue, value: "Song - Artist"),
                .text(kind: TextKind.nowPlayingFull.rawValue, value: "Song (Live) - Artist"),
                .text(kind: TextKind.app.rawValue, value: "Music"),
                .text(kind: TextKind.timeline.rawValue, value: "30/120"),
            ])
        XCTAssertTrue(
            transport.frames().contains(.state(control: ControlId.mediaPosition.rawValue, value: 25, flags: 1)))
        XCTAssertEqual(media.iconApps, ["Music"])

        session.poll()
        XCTAssertEqual(mediaTexts().count, 4)

        media.info = MediaInfo(
            title: "Plain", artist: "", app: "Music", identity: "Music|Plain", playing: true, positionSeconds: 31,
            durationSeconds: 120)
        media.changed?()
        XCTAssertEqual(
            mediaTexts().suffix(3),
            [
                .text(kind: TextKind.nowPlaying.rawValue, value: "Plain"),
                .text(kind: TextKind.nowPlayingFull.rawValue, value: ""),
                .text(kind: TextKind.timeline.rawValue, value: "31/120"),
            ])
        XCTAssertEqual(media.iconApps, ["Music"])
    }

    func testSeekIsDroppedWithNoMediaSource() {
        _ = connectedSession()

        dispatcher.handle(.setValue(control: ControlId.mediaPosition.rawValue, value: 50))

        XCTAssertEqual(dispatcher.dropped, 1)
    }

    func testNoLogLineHoldsTheDigits() {
        setLevel(3)
        let offset = logSize()

        let first = makeSession()
        first.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        first.receive(answer("654321"))
        first.receive(answer("123456"))
        let second = makeSession()
        second.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        for _ in 0..<5 {
            second.receive(answer("654321"))
        }

        let log = logSince(offset)
        XCTAssertTrue(log.contains("PIN rejected for \(phone)"))
        XCTAssertFalse(log.contains("123456"))
        XCTAssertFalse(log.contains("654321"))
    }
}
