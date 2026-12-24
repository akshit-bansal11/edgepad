import XCTest

@testable import EdgepadCore

final class FeatureListTests: XCTestCase {
    func testAListThatFitsIsLeftAsItIs() {
        XCTAssertEqual(FeatureList.fit(["qrpair", "capture"]), "qrpair/capture")
    }

    func testEveryFeatureAtOnceIsCutAtWholeTokensLeastNeededFirst() {
        let all = Feature.allCases.map(\.rawValue)
        XCTAssertGreaterThan(all.joined(separator: "/").utf8.count, FrameCodec.maxTextBytes)
        let kept = FeatureList.fit(all).split(separator: "/").map(String.init)
        XCTAssertLessThanOrEqual(kept.joined(separator: "/").utf8.count, FrameCodec.maxTextBytes)
        XCTAssertEqual(Set(all).subtracting(kept), ["qrpair", "hibernate", "screenpeek"])
    }
}
