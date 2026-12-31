/// Where the current keyboard layout puts each character. The key table names keys by their place on a US keyboard,
/// and macOS reads a posted key code through the layout, so on a German or French Mac a shortcut posted by place is a
/// different shortcut. This moves it to the key that types the same character.
///
// ponytail: reads the unshifted layer only, so a "QWERTY when Command is held" layout is treated as its plain layer.
public struct KeyboardLayout: Equatable {
    /// The unshifted character of each US key that types one, by key code. Keypad keys are left out.
    public static let usCharacters: [UInt16: Character] = [
        0x00: "a", 0x01: "s", 0x02: "d", 0x03: "f", 0x04: "h", 0x05: "g", 0x06: "z", 0x07: "x", 0x08: "c",
        0x09: "v", 0x0B: "b", 0x0C: "q", 0x0D: "w", 0x0E: "e", 0x0F: "r", 0x10: "y", 0x11: "t", 0x12: "1",
        0x13: "2", 0x14: "3", 0x15: "4", 0x16: "6", 0x17: "5", 0x18: "=", 0x19: "9", 0x1A: "7", 0x1B: "-",
        0x1C: "8", 0x1D: "0", 0x1E: "]", 0x1F: "o", 0x20: "u", 0x21: "[", 0x22: "i", 0x23: "p", 0x25: "l",
        0x26: "j", 0x27: "'", 0x28: "k", 0x29: ";", 0x2A: "\\", 0x2B: ",", 0x2C: "/", 0x2D: "n", 0x2E: "m",
        0x2F: ".", 0x32: "`",
    ]

    private let characters: [UInt16: Character]

    /// - Parameter characters: What each key code types with nothing held, in the current layout. Empty, when the
    ///   layout cannot be read, leaves every key where the US table has it.
    public init(_ characters: [UInt16: Character]) {
        self.characters = characters
    }

    /// The key to post for `key`, which names a place on a US keyboard: the one that types its character here, or
    /// `key` itself when none does (a non-Latin layout, or a digit that needs Shift).
    public func physical(_ key: MacKey) -> MacKey {
        guard let wanted = Self.usCharacters[key.code], characters[key.code] != wanted,
            let code = characters.filter({ $0.value == wanted && Self.usCharacters[$0.key] != nil }).keys.min()
        else { return key }
        return MacKey(code)
    }

    /// The reverse, for the recorder: the US place of the character the pressed key types.
    public func usPlace(of code: UInt16) -> UInt16 {
        guard let typed = characters[code],
            let place = Self.usCharacters.first(where: { $0.value == typed })?.key
        else { return code }
        return place
    }
}
