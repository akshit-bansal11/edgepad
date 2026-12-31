import XCTest

@testable import EdgepadCore

final class KeyboardLayoutTests: XCTestCase {
    private func layout(_ changes: [UInt16: Character]) -> KeyboardLayout {
        KeyboardLayout(KeyboardLayout.usCharacters.merging(changes) { _, new in new })
    }

    /// German swaps Y and Z.
    private var german: KeyboardLayout { layout([0x10: "z", 0x06: "y"]) }

    /// French AZERTY swaps A with Q and Z with W, and needs Shift for the digits.
    private var french: KeyboardLayout { layout([0x0C: "a", 0x00: "q", 0x0D: "z", 0x06: "w", 0x12: "&"]) }

    func testGermanZAndYAreSwapped() {
        XCTAssertEqual(german.physical(MacKey(0x06)), MacKey(0x10))
        XCTAssertEqual(german.physical(MacKey(0x10)), MacKey(0x06))
        XCTAssertEqual(german.usPlace(of: 0x10), 0x06)
    }

    func testFrenchShortcutsGoByTheLetter() {
        XCTAssertEqual(french.physical(.q), MacKey(0x00))
        XCTAssertEqual(french.physical(MacKey(0x00)), .q)
        XCTAssertEqual(french.physical(MacKey(0x0D)), MacKey(0x06))
    }

    func testACharacterTheLayoutDoesNotTypeStaysInPlace() {
        XCTAssertEqual(french.physical(MacKey(0x12)), MacKey(0x12))
        XCTAssertEqual(french.physical(.command), .command)
        XCTAssertEqual(KeyboardLayout([:]).physical(.q), .q)
    }
}
