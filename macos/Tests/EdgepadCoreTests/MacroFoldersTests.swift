import XCTest

@testable import EdgepadCore

/// 5.4.0's macros: kinds, folders and scenes, the twin of the laptop core's tests. Literals that cross languages
/// (file lines, wire payloads, combinations) match the C# and Kotlin ones.
final class MacroFoldersTests: XCTestCase {
    private let directory = URL(fileURLWithPath: NSTemporaryDirectory())
        .appendingPathComponent("edgepad-tests-" + UUID().uuidString)

    private var macrosPath: String {
        directory.appendingPathComponent("macros.txt").path
    }

    /// Delays the scene asked for, in order; each runs only when the test fires it.
    private var delays: [(seconds: TimeInterval, work: () -> Void)] = []

    override func tearDown() {
        try? FileManager.default.removeItem(at: directory)
        super.tearDown()
    }

    private func makeStore(launcher: FakeLauncher = FakeLauncher(), windows: FakeWindows? = nil) -> MacroStore {
        MacroStore(
            path: macrosPath, launcher: launcher, windows: windows, schedule: { $0() },
            delay: { [weak self] seconds, work in self?.delays.append((seconds, work)) })
    }

    private func write(_ text: String) throws {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try text.write(toFile: macrosPath, atomically: true, encoding: .utf8)
    }

    private func fileText() throws -> String {
        try String(contentsOfFile: macrosPath, encoding: .utf8)
    }

    func testAnOldFileLoadsAndSavesByteForByteTheSame() throws {
        let old = "Mail\t/Applications/Mail.app\t\nCode\t/Applications/Code.app\t-n\t/icons/code.png\n"
        try write(old)
        let store = makeStore()

        XCTAssertNil(store.save(store.macros))

        XCTAssertEqual(try fileText(), old)
        XCTAssertEqual(store.macros.map(\.kind), [.open, .open])
        XCTAssertEqual(store.folders, [])
    }

    func testKindsAndFoldersRoundTrip() throws {
        let folders = [MacroFolder(name: "Work"), MacroFolder(name: "Chill", scene: true, closeOthers: true)]
        let macros = [
            Macro(name: "Save", target: "ctrl+shift+s", kind: .shortcut, folder: "work"),
            Macro(name: "Sign", target: "  Best, A", kind: .text),
            Macro(name: "Music", target: "/Applications/Music.app", folder: "Chill"),
        ]
        XCTAssertNil(makeStore().save(macros, folders: folders))

        XCTAssertEqual(
            try fileText(),
            "Work\t\t\t\tfolder\nChill\t\t\t\tscene\tclose\n"
                + "Save\tCtrl+Shift+S\t\t\tshortcut\tWork\nSign\t  Best, A\t\t\ttext\t\n"
                + "Music\t/Applications/Music.app\t\t\topen\tChill\n")
        let reloaded = makeStore()
        XCTAssertEqual(reloaded.folders, folders)
        XCTAssertEqual(reloaded.macros[0].target, "Ctrl+Shift+S")
        XCTAssertEqual(reloaded.macros[0].folder, "Work")
        XCTAssertEqual(reloaded.macros[1].target, "  Best, A")
        XCTAssertEqual(reloaded.macros[2].folder, "Chill")
    }

    func testFoldersAreCappedAtTwelveAndDedupedIgnoringCase() {
        let folders = (1...14).map { MacroFolder(name: "F\($0)") } + [MacroFolder(name: "f1")]
        let store = makeStore()
        store.save([], folders: [MacroFolder(name: "A"), MacroFolder(name: "a"), MacroFolder(name: " ")] + folders)

        XCTAssertEqual(store.folders.count, MacroStore.maxFolders)
        XCTAssertEqual(store.folders.first?.name, "A")
        XCTAssertFalse(store.folders.contains { $0.name == "a" })
    }

    func testAMacroInAMissingFolderLoadsWithNone() throws {
        try write("Mail\t/Applications/Mail.app\t\t\topen\tGone\n")

        XCTAssertNil(makeStore().macros.first?.folder)
    }

    func testAMacroStaysInAFolderWhoseNameHadASlash() {
        let store = makeStore()
        let macros = [Macro(name: "Mail", target: "Mail.app", folder: "Games/Work")]
        store.save(macros, folders: [MacroFolder(name: "Games/Work")])

        XCTAssertEqual(store.folders, [MacroFolder(name: "Games-Work")])
        XCTAssertEqual(store.macros.first?.folder, "Games-Work")
    }

    func testOnlyASceneClosesTheOthers() {
        let store = makeStore()
        store.save([], folders: [MacroFolder(name: "Plain", scene: false, closeOthers: true)])

        XCTAssertEqual(store.folders, [MacroFolder(name: "Plain")])
    }

    func testTheCapCountsMacrosNotFolders() {
        let store = makeStore()
        let full = (1...MacroStore.maxMacros).map {
            Macro(name: "M\($0)", target: "t\($0)", kind: .text, folder: "Work")
        }
        store.save(full, folders: [MacroFolder(name: "Work")])

        XCTAssertEqual(store.tryAdd(Macro(name: "More", target: "/Applications/Notes.app")), .full)
    }

    func testEachKindDropsARowWithNothingToDo() {
        let store = makeStore()
        store.save([
            Macro(name: "Empty", target: "", kind: .text),
            Macro(name: "Bad", target: "Ctrl+Nope", kind: .shortcut),
            Macro(name: "Two keys", target: "A+B", kind: .shortcut),
            Macro(name: "Kept", target: "x", kind: .text),
        ])

        XCTAssertEqual(store.macros.map(\.name), ["Kept"])
        XCTAssertEqual(MacroStore.withoutTarget([Macro(name: "Bad", target: "Ctrl", kind: .shortcut)]), 0)
    }

    func testTextIsCutAtAThousandCharactersAndLosesItsControlCharacters() {
        let store = makeStore()
        store.save([Macro(name: "Long", target: "a\tb" + String(repeating: "é", count: 2000), kind: .text)])

        let text = store.macros[0].target
        XCTAssertEqual(text.count, MacroStore.maxTextCharacters)
        XCTAssertTrue(text.hasPrefix("a b"))
    }

    func testTwoTextsAlikeAreNotDuplicates() {
        let store = makeStore()
        store.save([Macro(name: "Hi", target: "hello", kind: .text)])

        XCTAssertEqual(store.tryAdd(Macro(name: "Hi", target: "hello", kind: .text)), .added)
    }

    func testAShortcutPressesItsKeysInOrderWithControlAndCommandKeptApart() {
        let store = makeStore()
        store.save([Macro(name: "Both", target: "Cmd+Ctrl+Shift+S", kind: .shortcut)])
        let input = FakeInput()

        XCTAssertTrue(store.run(0, input: input))

        // Control 0x3B, Shift 0x38, Command 0x37, S 0x01: Ctrl, Alt, Shift, Cmd, key.
        XCTAssertEqual(input.calls, ["chord 59,56,55,1"])
    }

    func testATextMacroTypesItsText() {
        let store = makeStore()
        store.save([Macro(name: "Sign", target: " Best", kind: .text)])
        let input = FakeInput()

        XCTAssertTrue(store.run(0, input: input))

        XCTAssertEqual(input.calls, ["type  Best"])
    }

    func testKeysAndTextNeedAKeyboard() {
        let launcher = FakeLauncher()
        let store = makeStore(launcher: launcher)
        store.save([Macro(name: "Sign", target: "x", kind: .text)])

        XCTAssertFalse(store.run(0))
        XCTAssertEqual(launcher.launched, [])
    }

    private func sceneStore(_ launcher: FakeLauncher, _ windows: FakeWindows, closeOthers: Bool = false) -> MacroStore {
        let store = makeStore(launcher: launcher, windows: windows)
        store.save(
            [
                Macro(name: "A", target: "a.app", folder: "Chill"),
                Macro(name: "Other", target: "o.app", folder: "Work"),
                Macro(name: "Loose", target: "l.app"),
                Macro(name: "B", target: "b.app", folder: "Chill"),
                Macro(name: "Typed", target: "x", kind: .text, folder: "Chill"),
            ],
            folders: [
                MacroFolder(name: "Work", scene: true),
                MacroFolder(name: "Chill", scene: true, closeOthers: closeOthers),
            ])
        return store
    }

    func testASceneOpensItsAppsInOrderWithAGapBetween() {
        let launcher = FakeLauncher()
        let windows = FakeWindows()
        windows.state = { $0.name == "B" ? .open : .closed }
        let store = sceneStore(launcher, windows)

        XCTAssertTrue(store.launchScene(2))
        XCTAssertEqual(launcher.launched, ["a.app|-"])
        XCTAssertEqual(delays.map { $0.seconds }, [1.5])

        delays.removeFirst().work()

        // B was open behind: raised, never launched again, never minimized.
        XCTAssertEqual(launcher.launched, ["a.app|-"])
        XCTAssertEqual(windows.calls, ["raise B"])
        XCTAssertTrue(delays.isEmpty)
    }

    func testAnAppAlreadyInFrontIsLeftThere() {
        let launcher = FakeLauncher()
        let windows = FakeWindows()
        windows.state = { _ in .front }
        let store = sceneStore(launcher, windows)

        XCTAssertTrue(store.launchScene(2))
        delays.removeFirst().work()

        XCTAssertEqual(launcher.launched, [])
        XCTAssertEqual(windows.calls, [])
    }

    func testASecondSceneIsRefusedWhileOneIsOpening() {
        let store = sceneStore(FakeLauncher(), FakeWindows())

        XCTAssertTrue(store.launchScene(2))
        XCTAssertFalse(store.launchScene(1))

        delays.removeFirst().work()
        XCTAssertTrue(store.launchScene(1))
    }

    func testCloseOthersClosesOnlyTheOtherScenesOpenApps() {
        let launcher = FakeLauncher()
        let windows = FakeWindows()
        windows.state = { $0.name == "A" || $0.name == "B" ? .closed : .open }
        let store = sceneStore(launcher, windows, closeOthers: true)

        XCTAssertTrue(store.launchScene(2))

        XCTAssertEqual(windows.calls, ["close Other"])
    }

    func testNoCloseWithoutTheSwitch() {
        let windows = FakeWindows()
        windows.state = { _ in .open }
        let store = sceneStore(FakeLauncher(), windows)

        XCTAssertTrue(store.launchScene(1))

        XCTAssertFalse(windows.calls.contains { $0.hasPrefix("close") })
    }

    func testOnlyASceneNumberLaunches() {
        let store = makeStore()
        store.save([], folders: [MacroFolder(name: "Plain")])

        XCTAssertFalse(store.launchScene(1))
        XCTAssertFalse(store.launchScene(0))
        XCTAssertFalse(store.launchScene(13))
    }

    func testAnEmptySceneSucceedsAndDoesNothing() {
        let launcher = FakeLauncher()
        let store = makeStore(launcher: launcher)
        store.save([], folders: [MacroFolder(name: "Empty", scene: true)])

        XCTAssertTrue(store.launchScene(1))
        XCTAssertEqual(launcher.launched, [])
        XCTAssertTrue(store.launchScene(1))
    }
}

final class MacroWireTests: XCTestCase {
    private let folders = [MacroFolder(name: "Work"), MacroFolder(name: "Chill", scene: true)]

    func testInfoCarriesKindAndFolderNumberForTheNamedMacros() {
        let macros = [
            Macro(name: "A", target: "a"),
            Macro(name: "K", target: "Ctrl+S", kind: .shortcut, folder: "Chill"),
            Macro(name: "T", target: "x", kind: .text, folder: "Work"),
        ]

        XCTAssertEqual(MacroWire.info(macros, folders: folders, count: 3), "a0/k2/t1")
        XCTAssertEqual(MacroWire.info(macros, folders: folders, count: 1), "a0")
        XCTAssertEqual(MacroWire.info(macros, folders: folders, count: 0), "")
    }

    func testFoldersAreOneLineEachWithTheSceneMark() {
        XCTAssertEqual(MacroWire.folders(folders), "fWork\nsChill")
        XCTAssertEqual(MacroWire.folders([]), "")
    }

    func testOnlyAFolderNumberIsASceneRun() {
        XCTAssertEqual(MacroWire.parseScene("1"), 1)
        XCTAssertEqual(MacroWire.parseScene("12"), 12)
        for bad in ["", "0", "13", "01", "+1", " 1", "1a", "١"] {
            XCTAssertNil(MacroWire.parseScene(bad), bad)
        }
    }

    func testTheNamesCountIsTheSlashSeparatedNames() {
        XCTAssertEqual(MacroWire.count(ofNames: ""), 0)
        XCTAssertEqual(MacroWire.count(ofNames: "Mail"), 1)
        XCTAssertEqual(MacroWire.count(ofNames: "Mail/Code"), 2)
    }
}

final class ShortcutKeysTests: XCTestCase {
    func testCombinationsComeOutCanonical() {
        let cases: [(String, String)] = [
            ("ctrl+shift+s", "Ctrl+Shift+S"),
            ("Shift+Ctrl+S", "Ctrl+Shift+S"),
            ("win+d", "Cmd+D"),
            ("Cmd+Space", "Cmd+Space"),
            ("super + tab", "Cmd+Tab"),
            ("Alt+F4", "Alt+F4"),
            ("F24", "F24"),
            ("Ctrl+Alt+Shift+Win+PageDown", "Ctrl+Alt+Shift+Cmd+PageDown"),
            ("printscreen", "PrintScreen"),
            ("Cmd+Ctrl+5", "Ctrl+Cmd+5"),
        ]
        for (text, canonical) in cases {
            let chord = ShortcutKeys.parse(text)
            XCTAssertNotNil(chord, text)
            XCTAssertEqual(chord.map { ShortcutKeys.format($0, cmdName: "Cmd") }, canonical, text)
        }
    }

    func testWinCmdAndSuperAreOneKeyAndCtrlIsAnother() {
        XCTAssertEqual(ShortcutKeys.parse("Win+A"), [0x5B, 0x41])
        XCTAssertEqual(ShortcutKeys.parse("Cmd+A"), [0x5B, 0x41])
        XCTAssertEqual(ShortcutKeys.parse("Super+A"), [0x5B, 0x41])
        XCTAssertEqual(ShortcutKeys.parse("Ctrl+A"), [0x11, 0x41])
        XCTAssertEqual(ShortcutKeys.format([0x11, 0x5B, 0x41], cmdName: "Win"), "Ctrl+Win+A")
    }

    func testWhatIsNotOneCombinationIsRefused() {
        for bad in ["", "Ctrl", "A+B", "Ctrl+Nope", "Ctrl++A", "F25", "F0", "F01", "Ctrl+"] {
            XCTAssertNil(ShortcutKeys.parse(bad), bad)
        }
    }

    func testEveryNamedKeyRoundTrips() {
        let names = [
            "Enter", "Esc", "Tab", "Space", "Backspace", "Delete", "Insert", "Home", "End", "PageUp", "PageDown", "Up",
            "Down", "Left", "Right", "PrintScreen",
        ]
        for name in names + (1...24).map({ "F\($0)" }) + ["A", "Z", "0", "9"] {
            XCTAssertEqual(ShortcutKeys.parse(name).map { ShortcutKeys.format($0, cmdName: "Cmd") }, name)
        }
    }

    func testTheModifiersAreKnownLeftOrRight() {
        for code: UInt16 in [0x10, 0x11, 0x12, 0x5B, 0x5C, 0xA0, 0xA1, 0xA2, 0xA3, 0xA4, 0xA5] {
            XCTAssertTrue(ShortcutKeys.isModifier(code))
        }
        XCTAssertFalse(ShortcutKeys.isModifier(0x41))
    }

    func testTheRecorderReverseMapKeepsControlAndCommandApart() {
        XCTAssertEqual(KeyMap.windowsCode(forMac: MacKey.control.code), 0x11)
        XCTAssertEqual(KeyMap.windowsCode(forMac: MacKey.command.code), 0x5B)
        XCTAssertEqual(KeyMap.windowsCode(forMac: 0x01), 0x53)
        XCTAssertEqual(KeyMap.windowsCode(forMac: MacKey.returnKey.code), 0x0D)
    }
}
