import XCTest

@testable import EdgepadCore

/// protocol/macro-vectors.txt, which the C# and Kotlin suites read too.
final class MacroVectorTests: XCTestCase {
    func testEveryVector() throws {
        let lines = try Fixtures.lines("macro-vectors.txt")
        XCTAssertFalse(lines.isEmpty)
        for line in lines {
            let split = try XCTUnwrap(line.range(of: " => "), line)
            let head = String(line[..<split.lowerBound])
            let space = head.firstIndex(of: " ") ?? head.endIndex
            let codec = String(head[..<space])
            let arguments = Self.unescape(String(head[space...]).trimmingCharacters(in: .whitespaces))
            let expected = String(line[split.upperBound...])
            let wanted: String? = expected == "<none>" ? nil : Self.unescape(expected)
            XCTAssertEqual(Self.run(codec, arguments), wanted, line)
        }
    }

    private static func run(_ codec: String, _ arguments: String) -> String? {
        let entries = arguments.isEmpty ? [] : arguments.components(separatedBy: " ;; ")
        switch codec {
        case "MACROINFO":
            let folders = (0..<MacroStore.maxFolders).map { MacroFolder(name: "F\($0 + 1)") }
            let macros = entries.map { entry -> Macro in
                let parts = entry.split(separator: " ").map(String.init)
                let number = Int(parts[1]) ?? 0
                return Macro(
                    name: "M", target: "x", kind: MacroKind(rawValue: parts[0]) ?? .open,
                    folder: number == 0 ? nil : folders[number - 1].name)
            }
            return MacroWire.info(macros, folders: folders, count: macros.count)
        case "MACROFOLDERS":
            let folders = entries.map { entry -> MacroFolder in
                let parts = entry.components(separatedBy: " @ ")
                return MacroFolder(name: parts[0], scene: parts[1] == "1")
            }
            return MacroWire.folders(folders)
        case "SCENERUN":
            return MacroWire.parseScene(arguments).map { String($0) }
        case "SHORTCUT":
            return ShortcutKeys.parse(arguments).map { ShortcutKeys.format($0, cmdName: "Win") }
        case "SHORTCUTCMD":
            return ShortcutKeys.parse(arguments).map { ShortcutKeys.format($0, cmdName: ShortcutKeys.cmd) }
        case "SHORTCUTSUPER":
            return ShortcutKeys.parse(arguments).map { ShortcutKeys.format($0, cmdName: "Super") }
        default:
            XCTFail("Unknown codec \(codec)")
            return nil
        }
    }

    /// "<empty>" is the empty string; \n, \t, \\ and \u{HEX} are the escapes the files name (also read by
    /// `MacroListVectorTests`).
    static func unescape(_ text: String) -> String {
        if text == "<empty>" { return "" }
        var out = ""
        var rest = Substring(text)
        while let first = rest.first {
            rest = rest.dropFirst()
            guard first == "\\", let next = rest.first else {
                out.append(first)
                continue
            }
            rest = rest.dropFirst()
            switch next {
            case "n":
                out.append("\n")
            case "t":
                out.append("\t")
            case "u":
                guard rest.first == "{", let close = rest.firstIndex(of: "}"),
                    let value = UInt32(rest[rest.index(after: rest.startIndex)..<close], radix: 16),
                    let scalar = Unicode.Scalar(value)
                else {
                    out.append("\\u")
                    continue
                }
                out.unicodeScalars.append(scalar)
                rest = rest[rest.index(after: close)...]
            default:
                out.append(next)
            }
        }
        return out
    }
}
