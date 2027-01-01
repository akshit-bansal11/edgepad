import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

final class SessionTests: SessionTestCase {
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
                .text(kind: TextKind.featuresMore.rawValue, value: ""),
                .text(kind: TextKind.features.rawValue, value: "capture/qrpair"),
                .text(kind: TextKind.macroCap.rawValue, value: "1000"),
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
        dispatcher.screenShare = FakeShare()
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

    func testASwitchTurnedOffIsSaidAndTakenBackWhenItGoesOn() {
        let session = makeSession(makeDashboard: { _ in
            DashboardLink(
                phones: LinkedPhones(),
                makeHost: {
                    IntegrationHost(
                        send: { _ in }, blobs: nil, settings: IntegrationSettings(path: "/dev/null/none"),
                        parts: DashboardParts(), onMain: { $0() })
                })
        })
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        func saidOff() -> Bool {
            for case .text(let kind, let value) in transport.frames().reversed()
            where kind == TextKind.unavailable.rawValue {
                return value.split(separator: "/").contains("phonenotify:off")
            }
            return false
        }

        XCTAssertTrue(saidOff())
        session.phoneNotifyChanged { _ in }
        session.dashboardChanged()
        XCTAssertFalse(saidOff())
        session.phoneNotifyChanged(nil)
        session.dashboardChanged()
        XCTAssertTrue(saidOff())
    }

    // The switches that are off are for an admitted phone alone: one still at the PIN is told of none.
    func testAPhoneNotYetAdmittedIsToldNoSwitch() {
        setLevel(3)
        let session = makeSession(makeDashboard: { _ in
            DashboardLink(
                phones: LinkedPhones(),
                makeHost: {
                    IntegrationHost(
                        send: { _ in }, blobs: nil, settings: IntegrationSettings(path: "/dev/null/none"),
                        parts: DashboardParts(), onMain: { $0() })
                })
        })
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))

        session.phoneNotifyChanged(nil)
        session.dashboardChanged()

        XCTAssertFalse(
            transport.frames().contains { frame in
                if case .text(let kind, _) = frame { return kind == TextKind.unavailable.rawValue }
                return false
            })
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

    func testAutoLockIsNamedOnlyWhileInputWorksAndAChangeIsAdvertised() {
        var blocked = true
        dispatcher.autoLock = { _ in }
        let session = makeSession(inputBlocked: { blocked })
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        XCTAssertFalse(lastFeatures().contains(Substring(Feature.autoLock.rawValue)))

        blocked = false
        session.sendInputState()
        XCTAssertTrue(lastFeatures().contains(Substring(Feature.autoLock.rawValue)))

        blocked = true
        session.sendInputState()
        XCTAssertFalse(lastFeatures().contains(Substring(Feature.autoLock.rawValue)))
    }

    /// The tokens of the newest FEATURES the session sent.
    private func lastFeatures() -> [Substring] {
        for frame in transport.frames().reversed() {
            if case .text(let kind, let value) = frame, kind == TextKind.features.rawValue {
                return value.split(separator: "/")
            }
        }
        return []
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

    func testATransferSocketAttachesOnlyToTheLiveSessionOfItsAddressAndReplacesTheOneHeld() {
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
        XCTAssertNotNil(session.attachBulk(address: phone, version: ProtocolConstants.version, transport: second))
        XCTAssertEqual(second.sent, [FrameCodec.encode(.helloAck(version: ProtocolConstants.version))])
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

    func testAFrameTheTransferSocketWillNotTakeGoesOnTheControlLink() {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        dispatcher.transfers = TransferReceiver(
            destination: root.appendingPathComponent("saved").path,
            partialFolder: root.appendingPathComponent("partial").path,
            background: { $0() }, foreground: { $0() })
        let session = connectedSession()
        let socket = FakeTransport()
        let link = session.attachBulk(address: phone, version: ProtocolConstants.version, transport: socket)
        socket.alive = false

        link?.receive(FrameCodec.encode(.xferBegin(id: 1, size: 3, name: "a.txt")))

        XCTAssertTrue(socket.closed)
        XCTAssertFalse(session.isEnded)
        let ready = FrameCodec.encode(.xferStatus(id: 1, status: XferCode.ready.rawValue, offset: 0))
        XCTAssertEqual(transport.sent.last, ready)
    }

    func testAFileFrameOnTheControlLinkDropsTheTransferSocketAndIsAnsweredThere() {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        dispatcher.transfers = TransferReceiver(
            destination: root.appendingPathComponent("saved").path,
            partialFolder: root.appendingPathComponent("partial").path,
            background: { $0() }, foreground: { $0() })
        let session = connectedSession()
        let frames: [Frame] = [
            .xferBegin(id: 1, size: 3, name: "a.txt"), .xferChunk(id: 1, offset: UInt64.max, data: [0]),
            .xferEnd(id: 1, sha256: [UInt8](repeating: 0, count: 32)),
        ]
        for frame in frames {
            let socket = FakeTransport()
            _ = session.attachBulk(address: phone, version: ProtocolConstants.version, transport: socket)
            session.receive(FrameCodec.encode(frame))
            XCTAssertTrue(socket.closed)
            XCTAssertEqual(socket.sent.count, 1)
        }
        // A status is also said on the control link while the socket is good: it stays.
        let kept = FakeTransport()
        _ = session.attachBulk(address: phone, version: ProtocolConstants.version, transport: kept)
        session.receive(FrameCodec.encode(.xferStatus(id: 1, status: XferCode.paused.rawValue, offset: 0)))
        XCTAssertFalse(kept.closed)
        XCTAssertFalse(session.isEnded)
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
}
