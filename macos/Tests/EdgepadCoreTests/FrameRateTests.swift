import XCTest

@testable import EdgepadCore

final class FrameRateTests: XCTestCase {
    private var rate = FrameRate()
    private var now = 0

    override func setUp() {
        rate = FrameRate()
        now = 0
        rate.judge(now)
    }

    /// One judged second of 20 pictures, `missed` more left out.
    private func second(missed: Int = 0, trip: Int = 20, work: Int = 2) {
        for _ in 0..<20 {
            rate.sent()
            rate.acked(roundTrip: trip)
            rate.worked(work)
        }
        for _ in 0..<missed {
            rate.missed()
        }
        now += 1000
        rate.judge(now)
    }

    private func calm(_ seconds: Int) {
        for _ in 0..<seconds {
            second()
        }
    }

    func testItStartsAtSixtyOrTheCapAndNeverAboveTheScreen() {
        XCTAssertEqual(rate.fps, 60)
        rate.limit(screen: 50)
        rate.choose(maxFps: 120, fixed: false)
        XCTAssertEqual(rate.fps, 50)
        rate.choose(maxFps: 120, fixed: true)
        XCTAssertEqual(rate.fps, 50)
        rate.limit(screen: 240)
        XCTAssertEqual(rate.fps, 120)
    }

    func testFiveCalmSecondsGiveOneStepUpToTheCap() {
        rate.limit(screen: 144)
        rate.choose(maxFps: 100, fixed: false)
        calm(4)
        XCTAssertEqual(rate.fps, 60)
        calm(1)
        XCTAssertEqual(rate.fps, 90)
        calm(5)
        XCTAssertEqual(rate.fps, 100)
    }

    func testTroubleLowersTheBitRateBeforeTheStep() {
        second(missed: 5)
        XCTAssertEqual(rate.fps, 60)
        XCTAssertEqual(rate.bitrate, 4_500_000)
        second(missed: 5)
        XCTAssertEqual(rate.fps, 60)
        second(missed: 5)
        XCTAssertEqual(rate.fps, 45)
    }

    func testHeavyWorkStepsDownAtOnce() {
        second(work: 15)
        XCTAssertEqual(rate.fps, 45)
        XCTAssertEqual(rate.bitrate, FrameRate.startBitrate)
    }

    func testARoundTripWellOverTheLowestIsTrouble() {
        second(trip: 20)
        second(trip: 60)
        XCTAssertEqual(rate.bitrate, FrameRate.startBitrate)
        second(trip: 61)
        XCTAssertEqual(rate.bitrate, 4_500_000)
    }

    func testAStepUpThatFailsWaitsTwiceAsLong() {
        rate.limit(screen: 120)
        rate.choose(maxFps: 120, fixed: false)
        calm(5)
        XCTAssertEqual(rate.fps, 90)
        second(work: 30)
        XCTAssertEqual(rate.fps, 60)
        calm(9)
        XCTAssertEqual(rate.fps, 60)
        calm(1)
        XCTAssertEqual(rate.fps, 90)
    }

    func testAFixedRateStaysAndOnlyTheBitRateMoves() {
        rate.limit(screen: 120)
        rate.choose(maxFps: 90, fixed: true)
        for _ in 0..<10 {
            second(work: 30)
        }
        XCTAssertEqual(rate.fps, 90)
        XCTAssertEqual(rate.bitrate, FrameRate.startBitrate)
        for _ in 0..<10 {
            second(missed: 10)
        }
        XCTAssertEqual(rate.bitrate, FrameRate.minBitrate)
        calm(200)
        XCTAssertEqual(rate.fps, 90)
        XCTAssertEqual(rate.bitrate, FrameRate.ceiling(90))
    }

    func testFramesOnTheWayFollowRateAndRoundTrip() {
        XCTAssertEqual(rate.inFlight, FrameRate.minInFlight)
        second(trip: 100)
        XCTAssertEqual(rate.inFlight, 7)
        second(trip: 200)
        XCTAssertEqual(rate.inFlight, 6)
    }

    func testASecondWithNoPictureChangesNothing() {
        for _ in 0..<60 {
            now += 1000
            rate.judge(now)
        }
        XCTAssertEqual(rate.fps, 60)
        XCTAssertEqual(rate.bitrate, FrameRate.startBitrate)
    }

    private func few(_ pictures: Int, trip: Int, missed: Int = 0, work: Int = 2) {
        for _ in 0..<pictures {
            rate.sent()
            rate.acked(roundTrip: trip)
            rate.worked(work)
        }
        for _ in 0..<missed {
            rate.missed()
        }
        now += 1000
        rate.judge(now)
    }

    func testANearlyStillScreenWithSlowRoundTripsKeepsItsStepAndBitRate() {
        second(trip: 14)
        for i in 0..<60 {
            few(3, trip: i % 2 == 0 ? 31 : 77)
        }
        XCTAssertEqual(rate.fps, 60)
        XCTAssertEqual(rate.bitrate, FrameRate.startBitrate)
        second(trip: 14)
        second(trip: 14)
        XCTAssertEqual(rate.fps, 60)
        XCTAssertEqual(rate.bitrate, FrameRate.startBitrate)
    }

    func testFewPicturesWithAMissedOneStillLowerTheBitRate() {
        few(3, trip: 20, missed: 1)
        XCTAssertLessThan(rate.bitrate, FrameRate.startBitrate)
    }

    func testFewPicturesThatTakeTooLongStillStepDown() {
        few(3, trip: 20, work: 500)
        XCTAssertEqual(rate.fps, 45)
    }

    func testTenLatePicturesASecondStillLowerTheBitRate() {
        second(trip: 14)
        few(10, trip: 77)
        XCTAssertLessThan(rate.bitrate, FrameRate.startBitrate)
    }
}
