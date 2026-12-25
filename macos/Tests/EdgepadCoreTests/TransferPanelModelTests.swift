import XCTest

@testable import EdgepadCore

final class TransferPanelModelTests: XCTestCase {
    func testFractionFollowsBytes() {
        var model = TransferPanelModel()
        model.update(sending: true, name: "a.zip", done: 25, size: 100, active: true, now: 0)
        XCTAssertEqual(model.fraction, 0.25, accuracy: 0.0001)
        XCTAssertTrue(model.running)
        XCTAssertEqual(model.number, 1)
        XCTAssertEqual(model.total, 1)
    }

    func testEmptyFileHasNoFraction() {
        var model = TransferPanelModel()
        model.update(sending: false, name: "e", done: 0, size: 0, active: true, now: 0)
        XCTAssertEqual(model.fraction, 0)
    }

    func testBatchCountsFilesAndStartsOverWhenIdle() {
        var model = TransferPanelModel()
        model.expect(files: 2)
        model.update(sending: true, name: "a", done: 0, size: 10, active: true, now: 0)
        model.update(sending: true, name: "a", done: 10, size: 10, active: false, now: 1)
        model.update(sending: true, name: "b", done: 0, size: 10, active: true, now: 1)
        XCTAssertEqual(model.number, 2)
        XCTAssertEqual(model.total, 2)
        model.update(sending: true, name: "b", done: 10, size: 10, active: false, now: 2)
        model.expect(files: 1)
        XCTAssertEqual(model.number, 0)
        XCTAssertEqual(model.total, 1)
    }

    func testAFolderHasOneBarThatNeverGoesBack() {
        var model = TransferPanelModel()
        model.expect(files: 2, bytes: 40, folder: "Trip")
        model.update(sending: true, name: "a", done: 0, size: 10, active: true, now: 0)
        model.update(sending: true, name: "a", done: 10, size: 10, active: true, now: 1)
        XCTAssertEqual(model.fraction, 0.25, accuracy: 0.0001)
        model.update(sending: true, name: "a", done: 10, size: 10, active: false, now: 1)
        XCTAssertEqual(model.fraction, 0.25, accuracy: 0.0001)
        model.update(sending: true, name: "b", done: 0, size: 30, active: true, now: 2)
        XCTAssertEqual(model.fraction, 0.25, accuracy: 0.0001)
        model.update(sending: true, name: "b", done: 30, size: 30, active: true, now: 3)
        XCTAssertEqual(model.fraction, 1, accuracy: 0.0001)
        XCTAssertTrue(model.several)
        XCTAssertEqual(model.folder, "Trip")
    }

    func testAFolderJoiningAfterAnotherReachedItsEndMovesTheBarAgain() {
        var model = TransferPanelModel()
        model.expect(files: 2, bytes: 100, folder: "A")
        model.update(sending: false, name: "a", done: 100, size: 100, active: true, now: 0)
        model.update(sending: false, name: "a", done: 100, size: 100, active: false, now: 1)
        XCTAssertEqual(model.fraction, 1, accuracy: 0.0001)
        model.expect(files: 1, bytes: 900, folder: "B")
        XCTAssertEqual(model.fraction, 0.1, accuracy: 0.0001)
    }

    func testAFolderAddedMidSendLowersTheBarToTheNewShare() {
        var model = TransferPanelModel()
        model.expect(files: 2, bytes: 100, folder: "A")
        model.update(sending: true, name: "a", done: 90, size: 100, active: true, now: 0)
        XCTAssertEqual(model.fraction, 0.9, accuracy: 0.0001)
        model.expect(files: 1, bytes: 900, folder: "B")
        XCTAssertEqual(model.fraction, 0.09, accuracy: 0.0001)
    }

    func testAPromiseThatNeverStartedIsReplacedByTheNext() {
        var model = TransferPanelModel()
        model.announced(files: 3, bytes: 300, folder: "A")
        model.announced(files: 1, bytes: 10, folder: "B")
        XCTAssertEqual(model.total, 1)
        XCTAssertEqual(model.folder, "B")
    }

    func testAPromiseDroppedWithItsLinkDoesNotCountIntoTheNextFile() {
        var model = TransferPanelModel()
        model.announced(files: 3, bytes: 300, folder: "A")
        model.batchOver()
        model.update(sending: false, name: "a", done: 0, size: 10, active: true, now: 0)
        XCTAssertEqual(model.total, 1)
        XCTAssertEqual(model.folder, "")
    }

    func testASendStoppedShortDoesNotLeakIntoTheNextOne() {
        var model = TransferPanelModel()
        model.expect(files: 3, bytes: 30, folder: "Trip")
        model.update(sending: true, name: "a", done: 0, size: 10, active: true, now: 0)
        model.update(sending: true, name: "a", done: 0, size: 10, active: false, now: 1)
        model.batchOver()
        model.expect(files: 1, bytes: 5)
        XCTAssertEqual(model.total, 1)
        XCTAssertEqual(model.folder, "")
        XCTAssertFalse(model.several)
    }

    func testShareFallsBackToFilesThenToTheFile() {
        XCTAssertEqual(
            TransferPanelModel.share(batchBytes: 0, batchDone: 0, done: 5, size: 10, number: 2, count: 4), 0.375,
            accuracy: 0.0001)
        XCTAssertEqual(
            TransferPanelModel.share(batchBytes: 0, batchDone: 0, done: 5, size: 10, number: 2, count: 0), 0.5,
            accuracy: 0.0001)
        XCTAssertEqual(
            TransferPanelModel.share(batchBytes: 10, batchDone: 50, done: 0, size: 0, number: 1, count: 1), 1)
    }

    func testSpeedGoesWhenNothingMovesAndComesBack() {
        var model = TransferPanelModel()
        model.update(sending: true, name: "a", done: 0, size: 10_000, active: true, now: 0)
        model.update(sending: true, name: "a", done: 1000, size: 10_000, active: true, now: 1)
        XCTAssertFalse(model.stalled(now: 3.9))
        XCTAssertTrue(model.stalled(now: 4))
        XCTAssertEqual(model.bytesPerSecond, 0)
        model.update(sending: true, name: "a", done: 2000, size: 10_000, active: true, now: 60)
        model.update(sending: true, name: "a", done: 3000, size: 10_000, active: true, now: 61)
        XCTAssertEqual(model.bytesPerSecond, 1000, accuracy: 0.001)
    }

    func testSpeedNeedsAWindowThenSmooths() {
        var model = TransferPanelModel()
        model.update(sending: true, name: "a", done: 0, size: 10_000, active: true, now: 0)
        model.update(sending: true, name: "a", done: 100, size: 10_000, active: true, now: 0.2)
        XCTAssertEqual(model.bytesPerSecond, 0)
        model.update(sending: true, name: "a", done: 1000, size: 10_000, active: true, now: 1)
        XCTAssertEqual(model.bytesPerSecond, 1000, accuracy: 0.001)
        model.update(sending: true, name: "a", done: 3000, size: 10_000, active: true, now: 2)
        XCTAssertEqual(model.bytesPerSecond, 0.7 * 1000 + 0.3 * 2000, accuracy: 0.001)
    }

    func testHoldStopsTheMeterAndEndingClearsIt() {
        var model = TransferPanelModel()
        model.update(sending: true, name: "a", done: 0, size: 10_000, active: true, now: 0)
        model.update(sending: true, name: "a", done: 1000, size: 10_000, active: true, now: 1)
        XCTAssertGreaterThan(model.bytesPerSecond, 0)
        model.setHeld(true, now: 1)
        XCTAssertTrue(model.held)
        XCTAssertEqual(model.bytesPerSecond, 0)
        model.update(sending: true, name: "a", done: 1000, size: 10_000, active: true, now: 5)
        XCTAssertEqual(model.bytesPerSecond, 0)
        model.update(sending: true, name: "a", done: 1000, size: 10_000, active: false, now: 6)
        XCTAssertFalse(model.running)
        XCTAssertFalse(model.held)
    }
}

final class TransferFailureTests: XCTestCase {
    func testEachReceiveOutcomeHasItsReason() {
        XCTAssertEqual(TransferFailure.receive(.badHash), .damaged)
        XCTAssertEqual(TransferFailure.receive(.writeFailed), .writeFailed)
        XCTAssertEqual(TransferFailure.receive(.rejected), .rejected)
        XCTAssertEqual(TransferFailure.receive(.cancelled), .cancelled)
        XCTAssertEqual(TransferFailure.receive(.timedOut), .timedOut)
        XCTAssertEqual(TransferFailure.receive(.sessionEnded), .linkLost)
    }

    func testSavedAndInProgressCodesAreNotFailures() {
        XCTAssertNil(TransferFailure.receive(.saved))
        XCTAssertNil(TransferFailure.receive(.progress))
        XCTAssertNil(TransferFailure.receive(.ready))
    }

    func testTheCardHidesProgressAndSuccessWithTheSwitchOffButNeverAFailure() {
        for on in [true, false] {
            // Running and success are alike: no failure.
            XCTAssertEqual(TransferNotifySetting.shows(failed: false, stoppedHere: false, on: on), on)
            XCTAssertTrue(TransferNotifySetting.shows(failed: true, stoppedHere: false, on: on))
            XCTAssertFalse(TransferNotifySetting.shows(failed: true, stoppedHere: true, on: on))
        }
    }
}

final class BatchFailureTests: XCTestCase {
    func testTheFirstFailureStaysUntilTheCardHasSaidIt() {
        var failure = BatchFailure()
        failure.note("Not sent: it arrived damaged", name: "b")
        failure.fileStarted()
        failure.note("Not sent: it was cancelled", name: "d")
        XCTAssertEqual(failure.name, "b")
        failure.shown()
        failure.fileStarted()
        XCTAssertNil(failure.line)
    }
}

final class StopPressTests: XCTestCase {
    func testANewFileOfThatDirectionForgetsThePress() {
        for sending in [true, false] {
            var press = StopPress()
            press.pressed(sending: sending)
            press.fileStarted(sending: !sending)
            XCTAssertTrue(press.matches(sending: sending))
            press.fileStarted(sending: sending)
            XCTAssertFalse(press.matches(sending: sending))
        }
    }
}

final class HeldHereTests: XCTestCase {
    func testThisMacsHoldIsForgottenWithItsFile() {
        var model = TransferPanelModel()
        model.update(sending: true, name: "a", done: 0, size: 10, active: true, now: 0)
        model.setHeldHere(true)
        model.setHeld(true, now: 1)
        XCTAssertTrue(model.heldHere)
        model.update(sending: true, name: "a", done: 5, size: 10, active: false, now: 2)
        XCTAssertFalse(model.heldHere)
    }
}
