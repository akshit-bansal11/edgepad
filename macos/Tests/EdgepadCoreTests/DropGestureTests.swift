import XCTest

@testable import EdgepadCore

final class DropGestureTests: XCTestCase {
    private var gesture = DropGesture()
    private var reads = 0

    private func counted(_ answer: Int) -> Int {
        reads += 1
        return answer
    }

    func testAFileDragShowsOnceAndHidesOnRelease() {
        XCTAssertEqual(gesture.pressed(changeCount: 4), .none)
        XCTAssertEqual(gesture.dragged(changeCount: { 4 }, hasFiles: { true }), .none)
        XCTAssertEqual(gesture.dragged(changeCount: { 5 }, hasFiles: { true }), .show)
        XCTAssertTrue(gesture.shown)
        XCTAssertEqual(gesture.dragged(changeCount: { 5 }, hasFiles: { true }), .none)
        XCTAssertEqual(gesture.ended(), .hide)
        XCTAssertFalse(gesture.shown)
    }

    func testStaleFilesFromAnEarlierDragShowNothing() {
        _ = gesture.pressed(changeCount: 9)
        XCTAssertEqual(gesture.dragged(changeCount: { 9 }, hasFiles: { self.counted(1) == 1 }), .none)
        XCTAssertEqual(reads, 0)
        XCTAssertEqual(gesture.ended(), .none)
    }

    func testADragWithoutFilesIsDecidedOnce() {
        _ = gesture.pressed(changeCount: 1)
        XCTAssertEqual(gesture.dragged(changeCount: { 2 }, hasFiles: { self.counted(0) == 1 }), .none)
        XCTAssertEqual(gesture.dragged(changeCount: { 3 }, hasFiles: { self.counted(1) == 1 }), .none)
        XCTAssertEqual(reads, 1)
        XCTAssertFalse(gesture.shown)
    }

    func testDraggingOutsideAGestureIsIgnored() {
        XCTAssertEqual(gesture.dragged(changeCount: { self.counted(1) }, hasFiles: { true }), .none)
        XCTAssertEqual(reads, 0)
        _ = gesture.pressed(changeCount: 1)
        _ = gesture.ended()
        XCTAssertEqual(gesture.dragged(changeCount: { 2 }, hasFiles: { true }), .none)
        XCTAssertFalse(gesture.shown)
    }

    func testAMissedReleaseHidesAtTheNextPress() {
        _ = gesture.pressed(changeCount: 1)
        _ = gesture.dragged(changeCount: { 2 }, hasFiles: { true })
        XCTAssertEqual(gesture.pressed(changeCount: 2), .hide)
        XCTAssertEqual(gesture.ended(), .none)
    }
}
