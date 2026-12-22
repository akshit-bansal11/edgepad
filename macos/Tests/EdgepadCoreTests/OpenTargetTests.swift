import Foundation
import XCTest

@testable import EdgepadCore

final class OpenTargetTests: XCTestCase {
    func testASentFolderIsOpenedAndASentFilePickedOut() {
        let folder = NSTemporaryDirectory()
        XCTAssertEqual(OpenTarget.sent(folder), OpenTarget(path: folder, select: false))
        XCTAssertEqual(OpenTarget.sent(folder + "none.pdf"), OpenTarget(path: folder + "none.pdf", select: true))
    }

    func testAFileIsPickedOutAndAFolderIsOpened() {
        XCTAssertEqual(
            OpenTarget.received(destination: "/d/Edgepad", saved: "/d/Edgepad/a.pdf"),
            OpenTarget(path: "/d/Edgepad/a.pdf", select: true))
        XCTAssertEqual(
            OpenTarget.received(destination: "/d/Edgepad", saved: "/d/Edgepad/Trip/day/a.jpg"),
            OpenTarget(path: "/d/Edgepad/Trip", select: false))
    }

    func testNothingOutsideTheSaveFolderIsOffered() {
        XCTAssertNil(OpenTarget.received(destination: "/d/Edgepad", saved: "/d/other/a.pdf"))
        XCTAssertNil(OpenTarget.received(destination: "/d/Edgepad", saved: "/d/Edgepad/../a.pdf"))
    }
}
