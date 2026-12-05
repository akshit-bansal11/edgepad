import XCTest

@testable import EdgepadCore

/// 5.4.0's Annotate: the eraser, the laser pen's fade, the shared glow table, the media swipe's pin and the screen
/// picture's one-at-a-time rule. The numbers match the C# and Kotlin twins.
final class Annotate2Tests: XCTestCase {
    private let up: UInt8 = 0
    private let down: UInt8 = 1
    private let move: UInt8 = 2

    private var now: Int64 = 0

    private func started() -> StrokeBoard {
        let board = StrokeBoard(clock: { self.now })
        board.begin(.annotate)
        return board
    }

    private func line(_ board: StrokeBoard, _ fromX: UInt16, _ fromY: UInt16, _ toX: UInt16, _ toY: UInt16) {
        XCTAssertTrue(board.pen(x: fromX, y: fromY, state: down))
        XCTAssertTrue(board.pen(x: toX, y: toY, state: move))
        XCTAssertTrue(board.pen(x: toX, y: toY, state: up))
    }

    func testTheEraserRemovesOnlyTheStrokesItsPathTouches() {
        let board = started()
        line(board, 1000, 1000, 9000, 1000)
        line(board, 1000, 30000, 9000, 30000)
        XCTAssertTrue(board.run(.toolEraser))

        // Crosses the first line, comes nowhere near the second.
        line(board, 5000, 0, 5000, 5000)

        XCTAssertEqual(board.strokes.count, 1)
        XCTAssertEqual(board.strokes[0].points.first, NormPoint(1000, 30000))
        XCTAssertNil(board.active)
    }

    func testTheEraserReachesAboutOnePercentEitherSide() {
        let stroke = Stroke(tool: .pen, style: .default, points: [NormPoint(0, 1000), NormPoint(9000, 1000)])

        XCTAssertTrue(stroke.touches(NormPoint(5000, 1600), NormPoint(5000, 1600), reach: StrokeBoard.eraseReach))
        XCTAssertFalse(stroke.touches(NormPoint(5000, 1700), NormPoint(5000, 1700), reach: StrokeBoard.eraseReach))
    }

    func testAShapeIsHitOnItsOutline() {
        let box = Stroke(tool: .rectangle, style: .default, points: [NormPoint(1000, 1000), NormPoint(9000, 9000)])

        XCTAssertTrue(box.touches(NormPoint(9000, 5000), NormPoint(9000, 5000), reach: 10))
        XCTAssertFalse(box.touches(NormPoint(5000, 5000), NormPoint(5000, 5000), reach: 10))
    }

    func testUndoBringsBackWhatOneEraserPassRemovedWhereItStood() {
        let board = started()
        line(board, 1000, 1000, 9000, 1000)
        line(board, 1000, 2000, 9000, 2000)
        line(board, 1000, 30000, 9000, 30000)
        XCTAssertTrue(board.run(.toolEraser))
        line(board, 5000, 0, 5000, 3000)
        XCTAssertEqual(board.strokes.count, 1)

        XCTAssertTrue(board.undo())

        XCTAssertEqual(board.strokes.map { $0.points.first?.y }, [1000, 2000, 30000])
        // Then the strokes come off newest first, as before.
        XCTAssertTrue(board.undo())
        XCTAssertEqual(board.strokes.map { $0.points.first?.y }, [1000, 2000])
    }

    func testAnEraserThatTouchedNothingLeavesNothingToUndo() {
        let board = started()
        XCTAssertTrue(board.run(.toolEraser))
        line(board, 5000, 0, 5000, 3000)

        XCTAssertFalse(board.undo())
    }

    func testALaserPenLineFadesAfterThePenLiftsAndIsNeverUndone() {
        let board = started()
        XCTAssertTrue(board.run(.toolLaserPen))
        line(board, 1000, 1000, 9000, 1000)

        XCTAssertTrue(board.strokes.isEmpty)
        XCTAssertEqual(board.fading.count, 1)
        XCTAssertEqual(board.fading[0].releasedMs, 0)
        XCTAssertFalse(board.undo())
        XCTAssertTrue(board.laserVisible(at: 999))

        board.prune(at: 999)
        XCTAssertEqual(board.fading.count, 1)
        board.prune(at: 1000)
        XCTAssertTrue(board.fading.isEmpty)
        XCTAssertFalse(board.laserVisible(at: 1000))
    }

    func testTheLaserPenHolds600MsThenFadesOver400Ms() {
        let cases: [(Int64, Float)] = [(0, 1), (600, 1), (800, 0.5), (1000, 0), (1500, 0)]
        for (since, alpha) in cases {
            XCTAssertEqual(LaserGeometry.penAlpha(nowMs: 5000 + since, releasedMs: 5000), alpha, accuracy: 0.001)
        }
        XCTAssertEqual(LaserGeometry.penAlpha(nowMs: 99_999, releasedMs: nil), 1)
    }

    func testTheGlowStopsMatchTheOtherPlatforms() {
        let offsets: [Float] = [0, 0.09, 0.13, 0.24, 0.34, 0.50, 0.66, 0.80, 1]
        let colours: [UInt32] = [
            0xFFFF_FFFF, 0xFFFF_FFFF, 0xFFFF_E3E3, 0xFFFF_4A4A, 0xC7FF_2828, 0x5CFF_1E1E, 0x1FFF_1414, 0x00FF_0000,
            0x00FF_0000,
        ]
        XCTAssertEqual(LaserGeometry.glowStops.map { $0.offset }, offsets)
        XCTAssertEqual(LaserGeometry.glowStops.map { $0.argb }, colours)
        XCTAssertEqual(LaserGeometry.glowRadiusFactor, 2.5)
    }

    func testTheNewLaserSizesAreAccepted() {
        let board = started()
        for width in [6, 10, 15, 20, 26] {
            XCTAssertTrue(board.setWidth(width))
        }
    }
}

final class MediaPickPinTests: XCTestCase {
    private func player(_ id: String, playing: Bool = false) -> MediaPlayer {
        MediaPlayer(id: id, playing: playing, inFront: false)
    }

    func testASwitchHoldsThroughThePinnedPlayerPausing() {
        let pick = MediaPick()
        pick.choose([player("vlc", playing: true), player("spotify")], now: 1)
        XCTAssertEqual(pick.chosen, "vlc")

        XCTAssertTrue(pick.switchPlayer(1, now: 2))
        XCTAssertEqual(pick.choose([player("vlc", playing: true), player("spotify")], now: 3), "spotify")
        XCTAssertEqual(pick.index, 1)
        XCTAssertEqual(pick.count, 2)
    }

    func testAnotherPlayerStartingClearsThePin() {
        let pick = MediaPick()
        pick.choose([player("vlc"), player("spotify")], now: 1)
        pick.pin("vlc", now: 2)

        XCTAssertEqual(pick.choose([player("vlc"), player("spotify", playing: true)], now: 3), "spotify")
    }

    func testThePinnedPlayerClosingClearsThePin() {
        let pick = MediaPick()
        pick.choose([player("vlc", playing: true), player("spotify"), player("music")], now: 1)
        pick.pin("spotify", now: 2)

        XCTAssertEqual(pick.choose([player("vlc", playing: true), player("music")], now: 3), "vlc")
    }

    func testTheSwitchWrapsInFirstSeenOrder() {
        let pick = MediaPick()
        pick.choose([player("a"), player("b"), player("c", playing: true)], now: 1)
        XCTAssertEqual(pick.index, 2)

        XCTAssertTrue(pick.switchPlayer(1, now: 2))
        XCTAssertEqual(pick.chosen, "a")
        XCTAssertTrue(pick.switchPlayer(-1, now: 3))
        XCTAssertEqual(pick.chosen, "c")
    }

    func testOnePlayerCannotSwitch() {
        let pick = MediaPick()
        pick.choose([player("vlc", playing: true)], now: 1)

        XCTAssertFalse(pick.switchPlayer(1, now: 2))
        XCTAssertEqual(pick.chosen, "vlc")
    }
}

final class ScreenPeekTests: XCTestCase {
    func testThePictureIsScaledDownToTheLongSideAndNeverUp() {
        XCTAssertEqual(ScreenPeek.fit(width: 2560, height: 1600).width, 1280)
        XCTAssertEqual(ScreenPeek.fit(width: 2560, height: 1600).height, 800)
        XCTAssertEqual(ScreenPeek.fit(width: 1080, height: 2400).height, 1280)
        XCTAssertEqual(ScreenPeek.fit(width: 1080, height: 2400).width, 576)
        XCTAssertEqual(ScreenPeek.fit(width: 800, height: 600).width, 800)
    }

    func testAnAskWhileOneIsInFlightIsDropped() {
        var captures: [([UInt8]?) -> Void] = []
        var sends: [() -> Void] = []
        let peek = ScreenPeek(capture: { captures.append($0) }, send: { _, sent in sends.append(sent) })

        XCTAssertTrue(peek.ask())
        XCTAssertFalse(peek.ask())
        captures[0]([1, 2, 3])
        XCTAssertFalse(peek.ask())
        sends[0]()

        XCTAssertTrue(peek.ask())
        XCTAssertEqual(captures.count, 2)
    }

    func testAFailedPictureFreesTheNextAsk() {
        var captures: [([UInt8]?) -> Void] = []
        let peek = ScreenPeek(capture: { captures.append($0) }, send: { _, _ in XCTFail("nothing to send") })

        XCTAssertTrue(peek.ask())
        captures[0](nil)

        XCTAssertTrue(peek.ask())
    }
}
