import XCTest

@testable import EdgepadCore

final class IntegrationSettingsTests: XCTestCase {
    private static let flags = [
        IntegrationSettings.stats, IntegrationSettings.claude, IntegrationSettings.codex,
        IntegrationSettings.codexTrusted, IntegrationSettings.developer,
    ]
    // A text key no switch reads, standing for any stored text.
    private static let textKey = "futureKey"

    private var dir = ""

    override func setUpWithError() throws {
        dir = (NSTemporaryDirectory() as NSString).appendingPathComponent("edgepad-integrations-\(UUID().uuidString)")
        try FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(atPath: dir)
    }

    private var filePath: String { (dir as NSString).appendingPathComponent(IntegrationSettings.fileName) }

    private func assertAllOff(_ settings: IntegrationSettings, _ note: String = "") {
        for key in Self.flags {
            XCTAssertFalse(settings.flag(key), "\(key) \(note)")
        }
        XCTAssertEqual(settings.text(Self.textKey), "", note)
    }

    func testANewInstallHasEverythingOff() {
        assertAllOff(IntegrationSettings(path: filePath))
    }

    func testGarbageIsAllOff() throws {
        let contents = [
            "\0\0\0zzz", "just some words\nand more words", "stats\ngithub\n", "=1\n==\n=stats=1",
            "stats=yes\nweather=true\nclaude=2\ncodex= 0\ngithubPrivate=maybe\n", "bad key=1\nstats!=1\n", "",
        ]
        for content in contents {
            try content.write(toFile: filePath, atomically: true, encoding: .utf8)
            assertAllOff(IntegrationSettings(path: filePath), content)
        }
    }

    func testAFileThatIsTooLargeIsAllOff() throws {
        try ("stats=1\n" + String(repeating: "#", count: 70 * 1024)).write(
            toFile: filePath, atomically: true, encoding: .utf8)
        assertAllOff(IntegrationSettings(path: filePath))
    }

    func testAnUnreadableFileIsAllOff() throws {
        try FileManager.default.createDirectory(atPath: filePath, withIntermediateDirectories: true)
        assertAllOff(IntegrationSettings(path: filePath))
    }

    func testOnlyTheValueOneIsOn() throws {
        try "stats=1\nweather=0\nclaude=11\ncodex=1 \n".write(toFile: filePath, atomically: true, encoding: .utf8)

        let settings = IntegrationSettings(path: filePath)

        XCTAssertTrue(settings.flag(IntegrationSettings.stats))
        XCTAssertFalse(settings.flag("weather"))
        XCTAssertFalse(settings.flag(IntegrationSettings.claude))
        XCTAssertTrue(settings.flag(IntegrationSettings.codex))
    }

    func testEverythingRoundTrips() {
        let settings = IntegrationSettings(path: filePath)
        XCTAssertTrue(settings.setFlag(IntegrationSettings.stats, true))
        XCTAssertTrue(settings.setFlag(IntegrationSettings.developer, true))
        XCTAssertTrue(settings.setFlag(IntegrationSettings.codexTrusted, true))
        XCTAssertTrue(settings.setFlag(IntegrationSettings.claude, false))
        let texts = [
            (Self.textKey, "Lisbon, Portugal"),
            (IntegrationSettings.pluginVersionKey("claude"), "5.0.0"),
            (IntegrationSettings.pluginNodeKey("codex"), "/opt/homebrew/bin/node"),
        ]
        for (key, value) in texts {
            XCTAssertTrue(settings.set(key, value))
        }

        let again = IntegrationSettings(path: filePath)

        XCTAssertTrue(again.flag(IntegrationSettings.stats))
        XCTAssertTrue(again.flag(IntegrationSettings.developer))
        XCTAssertTrue(again.flag(IntegrationSettings.codexTrusted))
        XCTAssertFalse(again.flag(IntegrationSettings.claude))
        XCTAssertFalse(again.flag(IntegrationSettings.codex))
        for (key, value) in texts {
            XCTAssertEqual(again.text(key), value, key)
        }
    }

    func testAnEqualsSignAndUnicodeSurviveInAValue() {
        for value in ["A=B=C", "São Paulo", "東京", "Zürich 🌧"] {
            IntegrationSettings(path: filePath).set(Self.textKey, value)
            XCTAssertEqual(IntegrationSettings(path: filePath).text(Self.textKey), value)
        }
    }

    func testAValueIsOneLineWithoutControlCharacters() throws {
        let settings = IntegrationSettings(path: filePath)

        settings.set(Self.textKey, "  Paris\nstats=1\r\n\tFrance\0  ")

        XCTAssertEqual(settings.text(Self.textKey), "Paris stats=1   France")
        XCTAssertFalse(IntegrationSettings(path: filePath).flag(IntegrationSettings.stats))
        let text = try String(contentsOfFile: filePath, encoding: .utf8)
        XCTAssertEqual(text.unicodeScalars.filter { $0 == "\n" }.count, 1)
    }

    func testAValueIsCutAtThreeHundredCodePoints() {
        let settings = IntegrationSettings(path: filePath)

        settings.set(Self.textKey, String(repeating: "a", count: 299) + "😀😀")

        XCTAssertEqual(settings.text(Self.textKey), String(repeating: "a", count: 299) + "😀")
        XCTAssertEqual(settings.text(Self.textKey).unicodeScalars.count, 300)
    }

    func testAnEmptyValueRemovesTheKey() throws {
        let settings = IntegrationSettings(path: filePath)
        settings.set(Self.textKey, "Rome")

        settings.set(Self.textKey, "   ")

        XCTAssertEqual(IntegrationSettings(path: filePath).text(Self.textKey), "")
        XCTAssertFalse(try String(contentsOfFile: filePath, encoding: .utf8).contains(Self.textKey))
    }

    func testKeysFromANewerBuildAreKept() throws {
        try "future.thing=hello wörld\nstats=1\n".write(toFile: filePath, atomically: true, encoding: .utf8)
        let settings = IntegrationSettings(path: filePath)

        settings.setFlag(IntegrationSettings.claude, true)

        let text = try String(contentsOfFile: filePath, encoding: .utf8)
        XCTAssertTrue(text.contains("future.thing=hello wörld\n"))
        XCTAssertTrue(text.contains("stats=1\n"))
        XCTAssertEqual(IntegrationSettings(path: filePath).text("future.thing"), "hello wörld")
    }

    func testABadKeyIsRefusedAndNothingIsWritten() {
        let settings = IntegrationSettings(path: filePath)
        for key in ["", "a b", "a=b", "a\nb"] {
            XCTAssertFalse(settings.set(key, "1"))
        }
        XCTAssertFalse(FileManager.default.fileExists(atPath: filePath))
    }

    func testAFailedWriteReturnsFalseButTheChangeTakesEffect() throws {
        let blocker = (dir as NSString).appendingPathComponent("blocker")
        try "a file where a folder should be".write(toFile: blocker, atomically: true, encoding: .utf8)
        let inside = (blocker as NSString).appendingPathComponent(IntegrationSettings.fileName)
        let settings = IntegrationSettings(path: inside)

        XCTAssertFalse(settings.setFlag(IntegrationSettings.stats, true))
        XCTAssertTrue(settings.flag(IntegrationSettings.stats))
    }

    func testFourThreadsNeverCorruptTheFile() {
        let settings = IntegrationSettings(path: filePath)
        DispatchQueue.concurrentPerform(iterations: 4) { t in
            for i in 0..<50 {
                settings.setFlag(Self.flags[t], i % 2 == 0)
            }
        }
        let again = IntegrationSettings(path: filePath)
        for t in 0..<4 {
            XCTAssertEqual(again.flag(Self.flags[t]), settings.flag(Self.flags[t]))
        }
    }

    func testAgentsNeedDeveloperModeToBeActive() {
        let settings = IntegrationSettings(path: filePath)
        settings.setFlag(IntegrationSettings.claude, true)
        settings.setFlag(IntegrationSettings.codex, true)
        settings.setFlag(IntegrationSettings.stats, true)
        XCTAssertFalse(settings.active(IntegrationSettings.claude))
        XCTAssertFalse(settings.active(IntegrationSettings.codex))
        XCTAssertTrue(settings.active(IntegrationSettings.stats))

        settings.setFlag(IntegrationSettings.developer, true)
        XCTAssertTrue(settings.active(IntegrationSettings.claude))
        XCTAssertTrue(settings.active(IntegrationSettings.codex))

        settings.setFlag(IntegrationSettings.developer, false)
        XCTAssertTrue(settings.flag(IntegrationSettings.claude))
        XCTAssertFalse(settings.active(IntegrationSettings.claude))
    }
}
