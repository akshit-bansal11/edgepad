import Foundation

/// The TEXT payloads of macro folders and scenes, the twin of the laptop core's `MacroWire`. They carry kinds,
/// folder numbers and folder names, never a target, a key combination or typed text.
public enum MacroWire {
    /// TEXT MACRO_INFO for the first `count` macros, the ones TEXT MACROS names: per macro its kind letter and folder
    /// number (0 for none, else 1 to 12), joined by "/", such as "a0/k2/t12".
    public static func info(_ macros: [Macro], folders: [MacroFolder], count: Int) -> String {
        macros.prefix(max(count, 0)).map { macro in
            let number = macro.folder.flatMap { name in folders.firstIndex { $0.name == name } }.map { $0 + 1 } ?? 0
            return macro.kind.wireLetter + String(number)
        }.joined(separator: "/")
    }

    /// TEXT MACRO_FOLDERS: one line per folder, "f" and its name, or "s" and its name for a scene. Empty for none.
    public static func folders(_ folders: [MacroFolder]) -> String {
        folders.map { ($0.scene ? "s" : "f") + $0.name }.joined(separator: "\n")
    }

    /// TEXT SCENE_RUN: a folder number, 1 to 12, in plain ASCII digits with no sign or leading zero; nil for
    /// anything else.
    public static func parseScene(_ text: String) -> Int? {
        let bytes = Array(text.utf8)
        guard (1...2).contains(bytes.count), bytes[0] != UInt8(ascii: "0"),
            bytes.allSatisfy({ (UInt8(ascii: "0")...UInt8(ascii: "9")).contains($0) }),
            let number = Int(text), (1...MacroStore.maxFolders).contains(number)
        else { return nil }
        return number
    }

    /// How many names TEXT MACROS carries: the payload `MacroStore.names()` gave. A name never holds "/".
    public static func count(ofNames names: String) -> Int {
        names.isEmpty ? 0 : names.split(separator: "/", omittingEmptySubsequences: false).count
    }
}
