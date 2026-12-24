import XCTest

@testable import EdgepadCore

final class FeatureListTests: XCTestCase {
    func testAListThatFitsOneFrameLeavesTheSecondEmpty() {
        XCTAssertEqual(
            FeatureList.frames(["qrpair", "capture"]),
            [
                .text(kind: TextKind.featuresMore.rawValue, value: ""),
                .text(kind: TextKind.features.rawValue, value: "qrpair/capture"),
            ])
    }

    // Fails when the tokens outgrow two frames: then the wire needs a third, never a dropped token.
    func testEveryFeatureAtOnceArrivesWholeInTheTwoFrames() {
        // Every token there is, the phone's own xferstop left out.
        let all = Feature.allCases.filter { $0 != .xferStop }.map(\.rawValue)

        var arrived: [String] = []
        for frame in FeatureList.frames(all) {
            guard case .text(_, let value) = frame else { return XCTFail("not a TEXT frame") }
            XCTAssertLessThanOrEqual(value.utf8.count, FrameCodec.maxTextBytes)
            XCTAssertFalse(value.isEmpty)
            arrived += value.split(separator: "/").map(String.init)
        }

        XCTAssertEqual(arrived.sorted(), all.sorted())
    }
}
