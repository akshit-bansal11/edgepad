import Foundation

/// The TEXT payloads of macro folders and scenes, and the paged list (TEXT MACRO_LIST_ASK to MACRO_ICONS_ASK), the twin
/// of the laptop core's `MacroWire`, held to `protocol/macro-vectors.txt` and `protocol/macro-list-vectors.txt`. They
/// carry names, kinds, folder numbers and folder names, never a target, a key combination or typed text; a macro is
/// named by its index and a scene by its number.
public enum MacroWire {
    /// The most characters (code points) a TEXT MACRO_LIST_ASK query holds.
    public static let maxQuery = 40

    /// The most indexes one TEXT MACRO_ICONS_ASK asks icons for; the rest of a longer ask is ignored.
    public static let maxIconsAsked = 40

    /// Folder value meaning every macro not in a plain folder (no folder, or a scene folder); "h" on the wire.
    public static let homeFolder = -1

    /// The most macro indexes one folder carries in TEXT MACRO_PREVIEW.
    public static let previewPerFolder = 4

    /// The most states one TEXT MACRO_OPEN_MORE carries, after its "start/".
    private static let openMore = 250

    /// TEXT MACRO_INFO for the first `count` macros, the ones TEXT MACROS names: per macro its kind letter and folder
    /// number (0 for none, else 1 to 12), joined by "/", such as "a0/k2/t12".
    public static func info(_ macros: [Macro], folders: [MacroFolder], count: Int) -> String {
        macros.prefix(max(count, 0)).map { kindAndFolder($0, folders) }.joined(separator: "/")
    }

    /// TEXT MACRO_PAGE: the macros in folder `folder` (its number as TEXT MACRO_FOLDERS lists it; 0 for all;
    /// `homeFolder` for every macro not in a plain folder) whose name holds `query` (ignoring case; empty matches all),
    /// from the `start`-th match on, as "start/total/" then entries "<k><f>/<i>TAB<name>" joined by line feeds, whole
    /// entries only, as many as fit one TEXT payload. total is the count of matches, i the macro's index in the whole
    /// list. A name never holds a tab, a line feed or "/" (`MacroStore` turns them away), so an entry reads back
    /// unambiguously.
    public static func page(
        _ macros: [Macro], folders: [MacroFolder], start: Int, folder: Int, query: String
    ) -> String {
        let matches = macros.indices.filter {
            let num = number(macros[$0], folders)
            let inFolder =
                folder == 0
                || (folder == homeFolder ? num == 0 || folders[num - 1].scene : num == folder)
            return inFolder
                && (query.isEmpty || macros[$0].name.range(of: query, options: .caseInsensitive) != nil)
        }
        var page = "\(start)/\(matches.count)/"
        var bytes = page.utf8.count
        for at in start..<max(start, matches.count) {
            let index = matches[at]
            let entry = "\(kindAndFolder(macros[index], folders))/\(index)\t\(printable(macros[index].name))"
            let size = entry.utf8.count + (at == start ? 0 : 1)
            if bytes + size > FrameCodec.maxTextBytes { break }
            page += at == start ? entry : "\n" + entry
            bytes += size
        }
        return page
    }

    /// TEXT MACRO_LIST_ASK: "start/folder/query", start a plain decimal under `MacroStore.maxMacros`, folder empty or a
    /// plain decimal 0 to `MacroStore.maxFolders` (empty and 0 mean all) or "h" (`homeFolder`, every macro not in a
    /// plain folder), query everything after the second "/", at most `maxQuery` code points. Nil for anything else.
    public static func parseAsk(_ text: String) -> (start: Int, folder: Int, query: String)? {
        let parts = text.split(separator: "/", maxSplits: 2, omittingEmptySubsequences: false)
        guard parts.count == 3, let start = index(parts[0]), parts[2].unicodeScalars.count <= maxQuery else {
            return nil
        }
        var folder = 0
        if parts[1] == "h" {
            folder = homeFolder
        } else if !parts[1].isEmpty {
            guard parts[1].count <= 2, let found = plain(parts[1]), found <= MacroStore.maxFolders else { return nil }
            folder = found
        }
        return (start, folder, String(parts[2]))
    }

    /// TEXT MACRO_RUN: "i" runs macro i, "xi" closes it; i as `parseAsk`'s start. Nil for anything else.
    public static func parseRun(_ text: String) -> (close: Bool, index: Int)? {
        let close = text.hasPrefix("x")
        guard let found = index(close ? text.dropFirst() : Substring(text)) else { return nil }
        return (close, found)
    }

    /// TEXT MACRO_ICONS_ASK: "side/i,i,...", side a plain decimal of at most four digits, each i as `parseAsk`'s
    /// start. Only the first `maxIconsAsked` indexes are kept; one bad index refuses the frame.
    public static func parseIconsAsk(_ text: String) -> (side: Int, indexes: [Int])? {
        guard let slash = text.firstIndex(of: "/"), text[..<slash].count <= 4, let side = plain(text[..<slash]) else {
            return nil
        }
        var asked: [Int] = []
        for part in text[text.index(after: slash)...].split(separator: ",", omittingEmptySubsequences: false) {
            guard let found = index(part) else { return nil }
            if asked.count < maxIconsAsked { asked.append(found) }
        }
        return (side, asked)
    }

    /// The TEXT payloads that tell the phone which macro apps are open: `states` is one character per macro, the first
    /// 255 in TEXT MACRO_OPEN and the rest in TEXT MACRO_OPEN_MORE, each only where it differs from `previous`, what
    /// the phone was last told (nil for nothing yet).
    public static func openTexts(_ states: String, previous: String?) -> [(kind: TextKind, value: String)] {
        let now = Array(states.utf8)
        let before = previous.map { Array($0.utf8) }
        func cut(_ from: [UInt8], _ start: Int, _ length: Int) -> ArraySlice<UInt8> {
            from.dropFirst(start).prefix(length)
        }
        var texts: [(kind: TextKind, value: String)] = []
        let first = cut(now, 0, FrameCodec.maxTextBytes)
        if before.map({ cut($0, 0, FrameCodec.maxTextBytes) != first }) ?? true {
            texts.append((.macroOpen, String(decoding: first, as: UTF8.self)))
        }
        for start in stride(from: FrameCodec.maxTextBytes, to: now.count, by: openMore) {
            let part = cut(now, start, openMore)
            if before.map({ cut($0, start, openMore) != part }) ?? true {
                texts.append((.macroOpenMore, "\(start)/" + String(decoding: part, as: UTF8.self)))
            }
        }
        return texts
    }

    /// A name as the wire carries it: every control character (a line feed, a tab) a space, so a name never adds an
    /// entry or a field.
    private static func printable(_ name: String) -> String {
        let scalars = name.unicodeScalars.map { $0.properties.generalCategory == .control ? " " : $0 }
        return String(String.UnicodeScalarView(scalars))
    }

    /// A macro's index on the wire: a plain decimal under `MacroStore.maxMacros`.
    private static func index(_ text: Substring) -> Int? {
        guard text.count <= 3, let found = plain(text), found < MacroStore.maxMacros else { return nil }
        return found
    }

    /// ASCII digits with no sign, space or leading zero ("0" itself is plain).
    private static func plain(_ text: Substring) -> Int? {
        guard !text.isEmpty, text.utf8.allSatisfy({ (UInt8(ascii: "0")...UInt8(ascii: "9")).contains($0) }),
            text.first != "0" || text.count == 1
        else { return nil }
        return Int(text)
    }

    /// The kind letter and the folder number (0 for none, else 1 to 12).
    private static func kindAndFolder(_ macro: Macro, _ folders: [MacroFolder]) -> String {
        macro.kind.wireLetter + String(number(macro, folders))
    }

    /// The 1-based number of the macro's folder, or 0 for none.
    private static func number(_ macro: Macro, _ folders: [MacroFolder]) -> Int {
        macro.folder.flatMap { name in folders.firstIndex { $0.name == name } }.map { $0 + 1 } ?? 0
    }

    /// TEXT MACRO_FOLDERS: one line per folder, "f" and its name, or "s" and its name for a scene. Empty for none.
    public static func folders(_ folders: [MacroFolder]) -> String {
        folders.map { ($0.scene ? "s" : "f") + printable($0.name) }.joined(separator: "\n")
    }

    /// TEXT MACRO_PREVIEW: for each folder in `folders(_:)` order, the first `previewPerFolder` whole-list macro
    /// indexes in that folder joined by ",", folders joined by "/". An empty folder is an empty field; no folders
    /// gives an empty string.
    public static func preview(_ macros: [Macro], folders: [MacroFolder]) -> String {
        guard !folders.isEmpty else { return "" }
        var lists = Array(repeating: [String](), count: folders.count)
        for index in macros.indices {
            let num = number(macros[index], folders)
            if num >= 1 && lists[num - 1].count < previewPerFolder {
                lists[num - 1].append(String(index))
            }
        }
        return lists.map { $0.joined(separator: ",") }.joined(separator: "/")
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
