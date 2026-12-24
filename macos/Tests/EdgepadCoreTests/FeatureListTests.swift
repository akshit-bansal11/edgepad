import XCTest

@testable import EdgepadCore

final class FeatureListTests: XCTestCase {
    func testAListThatFitsIsLeftAsItIs() {
        XCTAssertEqual(FeatureList.fit(["qrpair", "capture"]), "qrpair/capture")
    }

    func testEveryFeatureAtOnceIsCutAtWholeTokensLeastNeededFirst() {
        // Every token the Mac may name: xferstop is the phone's alone.
        let all = Feature.allCases.filter { $0 != .xferStop }.map(\.rawValue)
        XCTAssertGreaterThan(all.joined(separator: "/").utf8.count, FrameCodec.maxTextBytes)
        let kept = FeatureList.fit(all).split(separator: "/").map(String.init)
        XCTAssertLessThanOrEqual(kept.joined(separator: "/").utf8.count, FrameCodec.maxTextBytes)
        XCTAssertEqual(Set(all).subtracting(kept), ["qrpair", "hibernate", "screenpeek", "running", "mediaswitch"])
    }
}
