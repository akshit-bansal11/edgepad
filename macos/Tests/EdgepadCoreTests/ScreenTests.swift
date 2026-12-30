import XCTest

@testable import EdgepadCore

/// The twin of the C# `MediaWireTests` and the platform-free half of `StreamingTests`.
final class MediaWireTests: XCTestCase {
    private func split(_ line: String) -> (fields: [String], bytes: [UInt8]) {
        let halves = line.split(separator: "=")
        return (halves[0].split(separator: " ").map(String.init), hex(String(halves[1])))
    }

    private func hex(_ text: String) -> [UInt8] {
        let digits = Array(text.filter { $0 != " " })
        return stride(from: 0, to: digits.count, by: 2).compactMap { UInt8(String(digits[$0...($0 + 1)]), radix: 16) }
    }

    private func record(_ fields: [String]) throws -> (type: MediaType, payload: [UInt8], fromSink: Bool) {
        func number(_ i: Int) throws -> Int { try XCTUnwrap(Int(fields[i])) }
        func u16(_ i: Int) throws -> [UInt8] { MediaWire.littleEndian(UInt16(truncatingIfNeeded: try number(i))) }
        func u32(_ i: Int) throws -> [UInt8] { MediaWire.littleEndian(UInt32(truncatingIfNeeded: try number(i))) }
        switch fields[0] {
        case "REQUEST": return (.request, try u16(1) + u16(2), true)
        case "CONFIG": return (.config, try u16(1) + u16(2) + [UInt8(try number(3))], false)
        case "FRAME": return (.frame, try u32(1) + [UInt8(try number(2))] + u16(3) + hex(fields[4]), false)
        case "ACK": return (.ack, try u32(1), true)
        case "KEYFRAME": return (.keyframe, [], true)
        case "STATE": return (.state, [UInt8(try number(1))], false)
        case "ALIVE": return (.alive, [], false)
        case "SOUND": return (.sound, [UInt8(try number(1))], false)
        case "AUDIO": return (.audio, hex(fields[1]), false)
        // A sink's MODE is the choice alone; a source's carries its flags.
        case "MODE":
            return (.mode, try (1..<fields.count).map { UInt8(try number($0)) }, fields.count == 2)
        case "LEVEL": return (.level, [UInt8(try number(1)), UInt8(try number(2))], false)
        case "RATE": return (.rate, [UInt8(try number(1)), UInt8(try number(2))], true)
        default: throw MediaWire.Refused()
        }
    }

    func testTheGoldenRecords() throws {
        for line in try Fixtures.lines("media-vectors.txt") {
            let (fields, whole) = split(line)
            var bytes = whole
            let second = fields.contains("SECOND")
            func next(_ fromSink: Bool) throws -> MediaRecord? {
                try MediaWire.next(&bytes, fromSink: fromSink, phoneScreen: !second, secondScreen: second)
            }
            if fields[0] == "REJECT" {
                // The word names the end that reads, so the record came from the other one.
                XCTAssertThrowsError(try next(fields[1] == "source"), line)
                continue
            }
            // A leading SINK: a record the sink sends that a source also may.
            let words = second ? Array(fields.dropFirst()) : fields
            let bySink = words[0] == "SINK"
            // Control of the phone's screen: a Mac has no window for it, so it refuses these as any record not its own.
            if ["POINTER", "SCROLL", "TEXT", "KEY", "CONTROL"].contains(words[bySink ? 1 : 0]) {
                XCTAssertThrowsError(try next(bySink), line)
                continue
            }

            var expected = try record(bySink ? Array(words.dropFirst()) : words)
            if bySink {
                expected.fromSink = true
            }
            XCTAssertEqual(MediaWire.encode(expected.type, expected.payload), bytes, line)
            XCTAssertEqual(
                try next(expected.fromSink),
                MediaRecord(type: expected.type, payload: expected.payload), line)
            XCTAssertEqual(bytes, [], line)
        }
    }

    func testACutRecordWaitsForTheRest() throws {
        var bytes: [UInt8] = [4, 4, 0, 0, 0, 1]
        XCTAssertNil(try MediaWire.next(&bytes, fromSink: true))
        XCTAssertEqual(bytes.count, 6)
    }

    func testAMediaHelloIsToldFromATransferSocket() {
        let hello = FrameCodec.encode(.mediaHello(version: 7, kind: 1))
        XCTAssertEqual(FirstFrame.classify(Array(hello.dropLast())), .needMore)
        XCTAssertEqual(FirstFrame.classify(hello + [9]), .media(version: 7, stream: 1, rest: [9]))
        XCTAssertEqual(
            FirstFrame.classify(FrameCodec.encode(.bulkHello(version: 7))), .bulk(version: 7, rest: []))
    }
}

final class ScreenRulesTests: XCTestCase {
    func testFitNeverEnlargesAndKeepsSidesEven() {
        let cases = [
            (1920, 1080, 4096, 4096, 1920, 1080), (2560, 1440, 4096, 4096, 1920, 1080),
            (1280, 720, 1920, 1080, 1280, 720), (1366, 767, 1920, 1080, 1366, 766),
            (1920, 1080, 1280, 1280, 1280, 720),
        ]
        for (width, height, maxW, maxH, fitW, fitH) in cases {
            let fit = FrameFit.fit(width, height, maxW, maxH)
            XCTAssertEqual([fit.width, fit.height], [fitW, fitH])
        }
    }

    func testAFrameHoldsItsPlaceUntilItsAck() {
        var window = SendWindow()
        let first = window.sent(captured: 0, now: 5)
        _ = window.sent(captured: 10, now: 10)
        XCTAssertNil(window.ack(99, 30))
        XCTAssertEqual(window.inFlight, 2)
        XCTAssertEqual(window.ack(first, 45)?.delay, 45)
        XCTAssertEqual(window.inFlight, 1)
        XCTAssertNil(window.ack(first, 46))
    }

    private let display = ScreenDisplay(
        id: 1, x: 0, y: 0, width: 1440, height: 900, pixelWidth: 2880, pixelHeight: 1800)
    private let seen = PanelState(
        visible: true, miniaturized: false, onActiveSpace: true, unoccluded: true, onShownScreen: true)

    func testAFrameLeavesOnlyWithThePanelOnTheScreenAndNothingAgainstIt() {
        XCTAssertTrue(ViewGate.mayLeave(stopped: false, locked: false, display: display, panel: seen))
        XCTAssertFalse(ViewGate.mayLeave(stopped: true, locked: false, display: display, panel: seen))
        XCTAssertFalse(ViewGate.mayLeave(stopped: false, locked: true, display: display, panel: seen))
        XCTAssertFalse(ViewGate.mayLeave(stopped: false, locked: false, display: nil, panel: seen))
        XCTAssertFalse(ViewGate.mayLeave(stopped: false, locked: false, display: display, panel: nil))
        var panels = [seen, seen, seen, seen, seen]
        panels[0].visible = false
        panels[1].miniaturized = true
        panels[2].onActiveSpace = false
        panels[3].unoccluded = false
        panels[4].onShownScreen = false
        for panel in panels {
            XCTAssertFalse(ViewGate.mayLeave(stopped: false, locked: false, display: display, panel: panel))
        }
    }

    func testTouchLandsInPointsNotPixels() {
        let second = ScreenDisplay(
            id: 2, x: -1440, y: 100, width: 1440, height: 900, pixelWidth: 2880, pixelHeight: 1800)
        XCTAssertEqual(second.point(0, 0).x, -1440)
        XCTAssertEqual(second.point(65535, 65535).x, -1)
        XCTAssertEqual(second.point(65535, 65535).y, 999)
    }

    func testCoarseTicksStillGiveThirtyPicturesASecond() {
        var pacer = FramePacer(period: 1000.0 / 30)
        var taken = 0
        for now in stride(from: 0.0, to: 3000, by: 15.6) where pacer.due(now) {
            pacer.took(now)
            taken += 1
        }
        XCTAssertTrue((88...91).contains(taken), "\(taken)")
    }

    func testAKeyframeGetsItsParameterSetsInAnnexB() {
        let sets: [[UInt8]] = [[0x67, 1], [0x68, 2]]
        XCTAssertEqual(
            AnnexB.convert([0, 0, 0, 2, 0x65, 9], lengthSize: 4, parameterSets: sets),
            [0, 0, 0, 1, 0x67, 1, 0, 0, 0, 1, 0x68, 2, 0, 0, 0, 1, 0x65, 9])
        XCTAssertEqual(
            AnnexB.convert([0, 0, 0, 1, 0x41], lengthSize: 4, parameterSets: sets), [0, 0, 0, 1, 0x41])
        XCTAssertNil(AnnexB.convert([0, 0, 0, 9, 0x65], lengthSize: 4, parameterSets: sets))
        XCTAssertNil(AnnexB.convert([0, 0, 0, 1, 0x65], lengthSize: 4, parameterSets: []))
        XCTAssertTrue(AnnexB.holds(5, [0, 0, 0, 1, 0x65]))
        XCTAssertFalse(AnnexB.holds(5, [0, 0, 0, 1, 0x41]))
    }
}

final class FakePanel: ViewerPanel {
    var state = PanelState(
        visible: true, miniaturized: false, onActiveSpace: true, unoccluded: true, onShownScreen: true)
    var dismissed = false
    var stop: () -> Void = {}
    var placed = 0

    func place(on display: ScreenDisplay?) { placed += 1 }
    func dismiss() { dismissed = true }
}

final class FakeCapture: ScreenCapturing {
    var hasPicture = true
    var changed = true
    var encodes: [Bool] = []
    var rates: [Int] = []
    var stopped = false
    var events: (CaptureEvent) -> Void = { _ in }

    func encode(keyframe: Bool) -> Bool {
        guard hasPicture, changed || keyframe else { return false }
        changed = false
        encodes.append(keyframe)
        return true
    }

    func setBitrate(_ bitsPerSecond: Int) {}
    func setFps(_ fps: Int) { rates.append(fps) }
    func stop() { stopped = true }
}

final class FakeShare: ScreenShare {
    var permitted = true
    var asked = 0
    var locked = false
    var shown: ScreenDisplay? = ScreenDisplay(
        id: 1, x: 0, y: 0, width: 1440, height: 900, pixelWidth: 2880, pixelHeight: 1800)
    var time = 0
    var ticking = false
    var panels: [FakePanel] = []
    var captures: [FakeCapture] = []

    func askPermission() { asked += 1 }
    func display() -> ScreenDisplay? { shown }
    func now() -> Int { time }

    func every(milliseconds: Int, _ body: @escaping () -> Void) -> () -> Void {
        ticking = true
        return { [weak self] in self?.ticking = false }
    }

    func showPanel(phone: String, onStop: @escaping () -> Void) -> ViewerPanel {
        let panel = FakePanel()
        panel.stop = onStop
        panels.append(panel)
        return panel
    }

    func capture(
        _ display: ScreenDisplay, width: Int, height: Int, fps: Int, bitrate: Int,
        events: @escaping (CaptureEvent) -> Void
    ) -> ScreenCapturing {
        let capture = FakeCapture()
        capture.events = events
        capture.rates = [fps]
        captures.append(capture)
        return capture
    }
}

/// One media socket, from the session that takes it to its end.
final class ScreenViewTests: SessionTestCase {
    private let share = FakeShare()
    private let socket = FakeTransport()
    private let request = MediaWire.encode(.request, [0x80, 7, 0x38, 4])
    private let key: [UInt8] = [0, 0, 0, 1, 0x65]

    private func live(link: String = "Wi-Fi") -> Session {
        dispatcher.screenShare = share
        let session = makeSession(link: link)
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        heldSession = session
        return session
    }

    private func attach(_ session: Session, on transport: Transport? = nil, stream: UInt8 = 1) -> ScreenView? {
        session.attachScreen(
            address: phone, version: ProtocolConstants.version, stream: stream, phone: "Pixel",
            transport: transport ?? socket)
    }

    private func records() throws -> [MediaRecord] {
        // The first send is HELLO_ACK, a frame.
        var bytes = socket.sent.dropFirst().flatMap { $0 }
        var all: [MediaRecord] = []
        while let record = try MediaWire.next(&bytes, fromSink: false) {
            all.append(record)
        }
        return all
    }

    private func states() throws -> [MediaCode] {
        try records().filter { $0.type == .state }.compactMap { MediaCode(rawValue: $0.payload[0]) }
    }

    private func frameCount() throws -> Int {
        try records().filter { $0.type == .frame }.count
    }

    private func tick(_ view: ScreenView, after milliseconds: Int = 40) {
        share.time += milliseconds
        view.tick()
    }

    /// A view with one keyframe sent.
    private func watching(_ session: Session) throws -> ScreenView {
        let view = try XCTUnwrap(attach(session))
        view.receive(request)
        tick(view)
        tick(view)
        share.captures[0].events(.unit(key, capturedAt: share.time))
        return view
    }

    func testOnlyALiveNetworkSessionOfThisPhoneTakesAScreenSocket() {
        dispatcher.screenShare = share
        let session = makeSession(link: "Wi-Fi")
        XCTAssertNil(attach(session))
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        XCTAssertNil(attach(session, stream: 2))
        XCTAssertNil(
            session.attachScreen(
                address: "11:22:33:44:55:66", version: ProtocolConstants.version, stream: 1, phone: "Pixel",
                transport: socket))
        XCTAssertNil(
            session.attachScreen(address: phone, version: 6, stream: 1, phone: "Pixel", transport: socket))
        session.end()
        XCTAssertNil(attach(session))
        XCTAssertEqual(socket.sent, [])
        XCTAssertFalse(share.ticking)
    }

    func testBluetoothIsNeitherOfferedNorServedTheScreen() {
        XCTAssertNil(attach(live(link: "Bluetooth")))
        XCTAssertFalse(
            transport.frames().contains { frame in
                guard case .text(let kind, let value) = frame, kind == TextKind.features.rawValue else { return false }
                return value.split(separator: "/").contains("screen")
            })
        XCTAssertEqual(socket.sent, [])
    }

    func testNothingStartsBeforeAViewIsOpened() {
        _ = live()
        XCTAssertFalse(share.ticking)
        XCTAssertEqual(share.asked, 0)
        XCTAssertEqual(share.panels.count, 0)
    }

    func testARequestOutOfRangeClosesTheSocket() throws {
        let view = try XCTUnwrap(attach(live()))
        view.receive(MediaWire.encode(.request, [159, 0, 0x38, 4]))
        XCTAssertTrue(view.isOver)
        XCTAssertTrue(socket.closed)
        XCTAssertEqual(share.panels.count, 0)
    }

    func testWithoutScreenRecordingItAsksAndSaysNoPermission() throws {
        share.permitted = false
        let session = live()
        let view = try XCTUnwrap(attach(session))
        view.receive(request)
        XCTAssertEqual(share.asked, 1)
        XCTAssertEqual(try states(), [.failed])
        XCTAssertTrue(view.isOver)
        XCTAssertEqual(share.panels.count, 0)
        XCTAssertTrue(
            transport.frames().contains(.text(kind: TextKind.unavailable.rawValue, value: "screen:no-permission")))
    }

    func testAKeyframeGoesOutAfterConfigAndLive() throws {
        _ = try watching(live())
        XCTAssertEqual(share.captures[0].encodes, [true])
        XCTAssertEqual(try records().map(\.type).filter { $0 != .alive }, [.config, .state, .frame])
        XCTAssertEqual(try states(), [.live])
    }

    func testAtMostThreeFramesWaitForAnAck() throws {
        let view = try watching(live())
        let capture = share.captures[0]
        for _ in 0..<5 {
            capture.changed = true
            let before = capture.encodes.count
            tick(view)
            if capture.encodes.count > before {
                capture.events(.unit([0, 0, 0, 1, 0x41], capturedAt: share.time))
            }
        }
        XCTAssertEqual(try frameCount(), 3)
        view.receive(MediaWire.encode(.ack, [1, 0, 0, 0]))
        capture.changed = true
        tick(view)
        XCTAssertEqual(capture.encodes.count, 4)
    }

    func testANewRateIsAnnouncedBeforeAKeyframeWithoutANewCapture() throws {
        let view = try watching(live())
        view.receive(MediaWire.encode(.rate, [30, 1]))
        tick(view)
        share.captures[0].events(.unit(key, capturedAt: share.time))
        XCTAssertEqual(share.captures.count, 1)
        XCTAssertEqual(share.captures[0].rates, [60, 30])
        XCTAssertEqual(share.captures[0].encodes, [true, true])
        XCTAssertEqual(try records().filter { $0.type == .config }.map { $0.payload[4] }, [60, 30])
        XCTAssertEqual(try states(), [.live])
    }

    func testAKeyframeAskOnAStillScreenIsAnsweredAtOnce() throws {
        let view = try watching(live())
        tick(view)
        XCTAssertEqual(share.captures[0].encodes, [true])
        view.receive(MediaWire.encode(.keyframe, []))
        tick(view)
        XCTAssertEqual(share.captures[0].encodes, [true, true])
    }

    func testALockBetweenPictureAndSendingKeepsItBack() throws {
        let view = try watching(live())
        share.captures[0].changed = true
        tick(view)
        share.locked = true
        share.captures[0].events(.unit([0, 0, 0, 1, 0x41], capturedAt: share.time))
        XCTAssertEqual(try frameCount(), 1)
        XCTAssertFalse(view.point(1, 1))
    }

    func testBlockedSaysSoDropsTheCaptureAndComesBackWithAKeyframe() throws {
        let view = try watching(live())
        share.panels[0].state.onActiveSpace = false
        tick(view)
        XCTAssertEqual(try states(), [.live, .blocked])
        XCTAssertTrue(share.captures[0].stopped)
        XCTAssertTrue(input.calls.contains("releaseButtons"))
        share.panels[0].state.onActiveSpace = true
        tick(view)
        tick(view)
        XCTAssertEqual(share.captures[1].encodes, [true])
    }

    func testAChangedDisplayStartsTheCaptureAgain() throws {
        let view = try watching(live())
        share.shown = ScreenDisplay(
            id: 1, x: 0, y: 0, width: 1280, height: 800, pixelWidth: 2560, pixelHeight: 1600)
        tick(view)
        XCTAssertTrue(share.captures[0].stopped)
        XCTAssertEqual(share.captures.count, 2)
        // The dropped capture's late picture goes nowhere.
        share.captures[0].events(.unit(key, capturedAt: share.time))
        XCTAssertEqual(try frameCount(), 1)
    }

    func testTouchNeedsALivePictureAndTheEndLetsGo() throws {
        let session = live()
        let point = FrameCodec.encode(.pointAt(x: 65535, y: 65535))
        session.receive(point)
        XCTAssertEqual(dispatcher.dropped, 1)
        _ = try watching(session)
        session.receive(point)
        XCTAssertTrue(input.calls.contains("moveTo 1439 899"))
        session.end()
        XCTAssertTrue(input.calls.contains("releaseButtons"))
        XCTAssertTrue(socket.closed)
        XCTAssertTrue(share.captures[0].stopped)
        XCTAssertTrue(share.panels[0].dismissed)
        XCTAssertFalse(share.ticking)
        XCTAssertNil(dispatcher.pointAt)
    }

    func testALockedMacIsPressedByNothingButReleasesArrive() throws {
        let session = live()
        _ = try watching(session)
        share.locked = true
        let presses: [Frame] = [
            .move(dx: 1, dy: 1), .scroll(dx: 0, dy: 120), .zoom(delta: 120), .pointerButton(id: 0, down: true),
            .key(code: 0x41, down: true), .text(kind: TextKind.type.rawValue, value: "a"),
            .text(kind: TextKind.macroRun.rawValue, value: "0"), .text(kind: TextKind.sceneRun.rawValue, value: "1"),
            .runAction(id: ActionId.macroBase.rawValue), .runAction(id: ActionId.annotateBegin.rawValue),
            .pen(x: 1, y: 1, state: 0), .pointAt(x: 1, y: 1),
        ]
        let before = input.calls.count
        for (index, frame) in presses.enumerated() {
            session.receive(FrameCodec.encode(frame))
            XCTAssertEqual(dispatcher.dropped, index + 1, "\\(frame)")
        }
        XCTAssertEqual(input.calls.count, before)

        session.receive(FrameCodec.encode(.key(code: 0x41, down: false)))
        session.receive(FrameCodec.encode(.pointerButton(id: 0, down: false)))
        XCTAssertEqual(dispatcher.dropped, presses.count)
        XCTAssertEqual(input.calls.count, before + 2)

        share.locked = false
        session.receive(FrameCodec.encode(.key(code: 0x41, down: true)))
        XCTAssertEqual(dispatcher.dropped, presses.count)
    }

    func testALockBetweenTwoScreenPicturesStopsTheNextOne() {
        var locked = false
        var captures: [([UInt8]?) -> Void] = []
        var sent: [[UInt8]] = []
        let peek = ScreenPeek(
            capture: { captures.append($0) },
            send: { jpeg, done in
                sent.append(jpeg)
                done()
            },
            locked: { locked })
        XCTAssertTrue(peek.ask())
        captures[0]([1])
        XCTAssertTrue(peek.ask())
        locked = true
        captures[1]([1])
        XCTAssertTrue(peek.ask())
        XCTAssertEqual(captures.count, 2)
        XCTAssertEqual(sent, [[1], [], []])
    }

    func testStopLastsForTheSessionWhateverTheSocketDoes() throws {
        let session = live()
        let view = try watching(session)
        // A stalled socket: Stop is remembered before anything is sent.
        socket.alive = false
        share.panels[0].stop()
        XCTAssertTrue(view.isOver)
        XCTAssertTrue(share.captures[0].stopped)

        let again = FakeTransport()
        let next = try XCTUnwrap(attach(session, on: again))
        next.receive(request)
        XCTAssertTrue(next.isOver)
        XCTAssertEqual(again.sent.last, MediaWire.encode(.state, [MediaCode.stopped.rawValue]))
        XCTAssertEqual(share.panels.count, 1)
        XCTAssertEqual(share.captures.count, 1)
    }

    func testASecondSocketReplacesTheFirst() throws {
        let session = live()
        let first = try watching(session)
        let second = try XCTUnwrap(attach(session, on: FakeTransport()))
        XCTAssertTrue(first.isOver)
        XCTAssertFalse(second.isOver)
        XCTAssertNotNil(dispatcher.pointAt)
        XCTAssertEqual(try states(), [.live])
    }

    func testACaptureOrEncoderSilentForThreeSecondsFails() throws {
        let view = try XCTUnwrap(attach(live()))
        view.receive(request)
        tick(view)
        share.captures[0].hasPicture = false
        share.captures[0].events(.started)
        tick(view, after: 3000)
        XCTAssertEqual(try states(), [.failed])
        XCTAssertTrue(view.isOver)
    }

    func testTheTimeBeforeTheStreamStartsIsNotCounted() throws {
        let view = try XCTUnwrap(attach(live()))
        view.receive(request)
        tick(view)
        share.captures[0].hasPicture = false
        tick(view, after: 60_000)
        XCTAssertFalse(view.isOver)
    }

    func testARefusedQuestionSaysNoPermission() throws {
        let view = try XCTUnwrap(attach(live()))
        view.receive(request)
        tick(view)
        share.captures[0].events(.noPermission)
        XCTAssertEqual(try states(), [.failed])
        XCTAssertTrue(view.isOver)
        XCTAssertTrue(
            transport.frames().contains(.text(kind: TextKind.unavailable.rawValue, value: "screen:no-permission")))
    }

    func testThePanelIsPlacedAgainEachSecond() throws {
        let view = try watching(live())
        let before = share.panels[0].placed
        tick(view, after: 1000)
        XCTAssertEqual(share.panels[0].placed, before + 1)
    }

    func testTheMenusStopIsThePanelsStop() throws {
        let session = live()
        XCTAssertFalse(session.isViewed)
        let view = try watching(session)
        XCTAssertTrue(session.isViewed)
        session.stopViewing()
        XCTAssertTrue(view.isOver)
        XCTAssertFalse(session.isViewed)
        XCTAssertEqual(try states().last, .stopped)
    }

    func testASessionThatCannotBeReadIsLocked() {
        let console: [String: Any] = ["kCGSSessionOnConsoleKey": true]
        XCTAssertFalse(ViewGate.locked(console, displayAsleep: false))
        XCTAssertTrue(ViewGate.locked(console, displayAsleep: true))
        XCTAssertTrue(ViewGate.locked(nil, displayAsleep: false))
        XCTAssertTrue(ViewGate.locked([:], displayAsleep: false))
        XCTAssertTrue(
            ViewGate.locked(["kCGSSessionOnConsoleKey": true, "CGSSessionScreenIsLocked": true], displayAsleep: false))
    }

    func testAnEncoderThatGivesNothingFails() throws {
        let view = try XCTUnwrap(attach(live()))
        view.receive(request)
        tick(view)
        tick(view)
        tick(view, after: 3000)
        XCTAssertEqual(try states(), [.failed])
    }
}
