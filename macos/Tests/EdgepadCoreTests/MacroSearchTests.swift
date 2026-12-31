import XCTest

@testable import EdgepadCore

final class MacroSearchTests: XCTestCase {
    private let names = ["Spotify", "Code", "Calculator"]

    func testAnExactPartWins() {
        XCTAssertEqual(MacroSearch.first("cul", in: names), 2)
    }

    func testOneWrongMissingOrExtraLetterStillFinds() {
        XCTAssertEqual(MacroSearch.first("spotufy", in: names), 0)
        XCTAssertEqual(MacroSearch.first("calclator", in: names), 2)
        XCTAssertEqual(MacroSearch.first("coode", in: names), 1)
    }

    func testTwoWrongLettersOrAShortQueryFindNothing() {
        XCTAssertNil(MacroSearch.first("spxtxfy", in: names))
        XCTAssertNil(MacroSearch.first("xo", in: names))
        XCTAssertNil(MacroSearch.first("", in: names))
    }
}
