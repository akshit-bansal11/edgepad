import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

/// The PIN gate through the session.
final class SessionPinTests: SessionTestCase {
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
}
