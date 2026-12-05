import Foundation

/// A Shortcut macro's key combination in one written form, "Ctrl+Alt+Shift+Cmd+Key", the twin of the laptop core's
/// `ShortcutKeys`. A chord is Windows virtual-key codes, because that is what the KEY frame and `KeyMap` speak on
/// every OS. Win, Cmd and Super all name 0x5B, which `KeyMap` presses as Command; Ctrl is 0x11, Control. On a Mac the
/// two are different keys, so each is kept as recorded and never turned into the other.
public enum ShortcutKeys {
    /// How this Mac writes 0x5B.
    public static let cmd = "Cmd"

    private static let ctrl: UInt16 = 0x11
    private static let alt: UInt16 = 0x12
    private static let shift: UInt16 = 0x10
    private static let win: UInt16 = 0x5B

    /// The modifiers in canonical order.
    private static let modifierOrder: [UInt16] = [ctrl, alt, shift, win]

    /// The named keys, as written.
    private static let named: [(name: String, code: UInt16)] = [
        ("Enter", 0x0D), ("Esc", 0x1B), ("Tab", 0x09), ("Space", 0x20), ("Backspace", 0x08), ("Delete", 0x2E),
        ("Insert", 0x2D), ("Home", 0x24), ("End", 0x23), ("PageUp", 0x21), ("PageDown", 0x22), ("Up", 0x26),
        ("Down", 0x28), ("Left", 0x25), ("Right", 0x27), ("PrintScreen", 0x2C),
    ]

    /// Ctrl, Alt, Shift and Win, left or right.
    public static func isModifier(_ code: UInt16) -> Bool {
        modifier(code) != nil
    }

    /// The canonical modifier a code is, folding the left and right keys onto one.
    private static func modifier(_ code: UInt16) -> UInt16? {
        switch code {
        case 0x11, 0xA2, 0xA3: return ctrl
        case 0x12, 0xA4, 0xA5: return alt
        case 0x10, 0xA0, 0xA1: return shift
        case 0x5B, 0x5C: return win
        default: return nil
        }
    }

    /// The chord a written combination names, modifiers in canonical order and the key last, or nil: an unknown word,
    /// an empty part, no key, two keys, or a modifier twice (Win, Cmd and Super are one). Case and spaces around the
    /// parts do not matter.
    public static func parse(_ text: String) -> [UInt16]? {
        var modifiers = Set<UInt16>()
        var key: UInt16?
        for part in text.split(separator: "+", omittingEmptySubsequences: false) {
            let word = part.trimmingCharacters(in: .whitespaces)
            guard let code = code(of: word) else { return nil }
            if let held = modifier(code) {
                guard modifiers.insert(held).inserted else { return nil }
            } else {
                guard key == nil else { return nil }
                key = code
            }
        }
        guard let key else { return nil }
        return modifierOrder.filter(modifiers.contains) + [key]
    }

    /// A chord written out, modifiers in canonical order then the keys, 0x5B as `cmdName` ("Win", "Cmd" or "Super").
    /// A code with no name is left out, so the result may not parse back; a recorder shows only what it can name.
    public static func format(_ chord: [UInt16], cmdName: String) -> String {
        let held = Set(chord.compactMap(modifier))
        let keys = chord.filter { !isModifier($0) }.compactMap { name(of: $0) }
        let words = modifierOrder.filter(held.contains).map { $0 == win ? cmdName : name(of: $0) ?? "" } + keys
        return words.joined(separator: "+")
    }

    private static func code(of word: String) -> UInt16? {
        let upper = word.uppercased()
        switch upper {
        case "CTRL": return ctrl
        case "ALT": return alt
        case "SHIFT": return shift
        case "WIN", "CMD", "SUPER": return win
        default: break
        }
        if let named = named.first(where: { $0.name.uppercased() == upper }) {
            return named.code
        }
        let scalars = Array(upper.unicodeScalars)
        if scalars.count == 1, let scalar = scalars.first {
            if ("A"..."Z").contains(scalar) || ("0"..."9").contains(scalar) {
                return UInt16(scalar.value)
            }
            return nil
        }
        if upper.first == "F", let number = Int(upper.dropFirst()), (1...24).contains(number),
            String(number) == upper.dropFirst()
        {
            return 0x70 + UInt16(number - 1)
        }
        return nil
    }

    private static func name(of code: UInt16) -> String? {
        switch code {
        case ctrl: return "Ctrl"
        case alt: return "Alt"
        case shift: return "Shift"
        case win: return cmd
        case 0x41...0x5A, 0x30...0x39: return String(UnicodeScalar(UInt8(code)))
        case 0x70...0x87: return "F\(code - 0x70 + 1)"
        default: return named.first { $0.code == code }?.name
        }
    }
}
