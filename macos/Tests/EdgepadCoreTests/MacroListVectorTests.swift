import XCTest

@testable import EdgepadCore

/// protocol/macro-list-vectors.txt (the paged list, TEXT 53 to 56), which the C# and Kotlin suites read too. The file's
/// header says what each CODEC line means; this class is the Swift half of that definition.
final class MacroListVectorTests: XCTestCase {
    func testEveryVector() throws {
        let lines = try Fixtures.lines("macro-list-vectors.txt")
        XCTAssertFalse(lines.isEmpty)
        for line in lines {
            let split = try XCTUnwrap(line.range(of: " => "), line)
            let head = String(line[..<split.lowerBound])
            let space = head.firstIndex(of: " ") ?? head.endIndex
            let codec = String(head[..<space])
            let arguments = String(head[space...]).trimmingCharacters(in: .whitespaces)
            let expected = String(line[split.upperBound...])
            let wanted: String? = expected == "<none>" ? nil : MacroVectorTests.unescape(expected)
            XCTAssertEqual(Self.run(codec, arguments), wanted, line)
        }
    }

    private static func run(_ codec: String, _ arguments: String) -> String? {
        switch codec {
        case "MACROPAGE":
            return page(arguments)
        case "MACROASK":
            return MacroWire.parseAsk(MacroVectorTests.unescape(arguments)).map {
                "\($0.start)|\($0.folder == MacroWire.homeFolder ? "h" : String($0.folder))|\($0.query)"
            }
        case "MACRORUN":
            return MacroWire.parseRun(MacroVectorTests.unescape(arguments)).map {
                "\($0.close ? "close" : "run") \($0.index)"
            }
        case "MACROICONS":
            return MacroWire.parseIconsAsk(MacroVectorTests.unescape(arguments)).map {
                "\($0.side)|\($0.indexes.map(String.init).joined(separator: ","))"
            }
        case "MACROPREVIEW":
            return preview(arguments)
        default:
            XCTFail("Unknown codec \(codec)")
            return nil
        }
    }

    private static func page(_ arguments: String) -> String {
        let fields = arguments.components(separatedBy: " :: ")
        var scenes = Set<Int>()
        let list = MacroVectorTests.unescape(fields[3])
        let parsed = (list.isEmpty ? [] : list.components(separatedBy: " ;; ")).map {
            entry -> (kind: MacroKind, number: Int, name: String) in
            let parts = entry.split(separator: " ", maxSplits: 2).map(String.init)
            let token = parts[1]
            let isScene = token.hasSuffix("s")
            let number = Int(isScene ? String(token.dropLast()) : token) ?? 0
            if isScene && number >= 1 { scenes.insert(number) }
            return (MacroKind(rawValue: parts[0]) ?? .open, number, parts[2])
        }
        let folders = (1...MacroStore.maxFolders).map { MacroFolder(name: "F\($0)", scene: scenes.contains($0)) }
        let macros = parsed.map {
            Macro(
                name: $0.name, target: "x", kind: $0.kind,
                folder: $0.number == 0 ? nil : folders[$0.number - 1].name)
        }
        let folder = fields[1] == "h" ? MacroWire.homeFolder : (Int(fields[1]) ?? 0)
        return MacroWire.page(
            macros, folders: folders, start: Int(fields[0]) ?? 0, folder: folder,
            query: MacroVectorTests.unescape(fields[2]))
    }

    private static func preview(_ arguments: String) -> String {
        let fields = arguments.components(separatedBy: " :: ")
        let count = Int(fields[0]) ?? 0
        let folders = (0..<count).map { MacroFolder(name: "F\($0 + 1)") }
        let list = MacroVectorTests.unescape(fields[1])
        let macros = (list.isEmpty ? [] : list.components(separatedBy: ",")).map { text -> Macro in
            let number = Int(text) ?? 0
            return Macro(name: "M", target: "x", folder: number == 0 ? nil : folders[number - 1].name)
        }
        return MacroWire.preview(macros, folders: folders)
    }
}
