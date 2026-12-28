import Foundation

/// What a macro button does: open something (an app, a file, a folder or a link), press a key combination, or type
/// saved text, or run a command line. The raw value is the kind field of `macros.txt`.
public enum MacroKind: String, CaseIterable {
    case open
    case shortcut
    case text
    case command

    /// The letter TEXT MACRO_INFO carries for this kind.
    public var wireLetter: String {
        switch self {
        case .open: return "a"
        case .shortcut: return "k"
        case .text: return "t"
        case .command: return "c"
        }
    }
}

/// One launcher button. `target` is anything the system can open for `open`, the canonical combination such as
/// "Ctrl+Shift+S" for `shortcut`, the text itself for `text`, and the command line for `command`. `arguments` is nil when there are none, so a macro
/// with none is not a macro with an empty command line. `icon` overrides the picture the phone shows; nil means take
/// it from the target. `folder` is the name of the folder the macro sits in, nil for none.
public struct Macro: Equatable {
    public let name: String
    public let target: String
    public let arguments: String?
    public let icon: String?
    public let kind: MacroKind
    public let folder: String?

    public init(
        name: String, target: String, arguments: String? = nil, icon: String? = nil, kind: MacroKind = .open,
        folder: String? = nil
    ) {
        self.name = name
        self.target = target
        self.arguments = arguments
        self.icon = icon
        self.kind = kind
        self.folder = folder
    }
}

/// A folder of macros on the phone, one level only. A scene can launch all its macros at once and, with
/// `closeOthers`, first close the apps of the other scenes.
public struct MacroFolder: Equatable {
    public let name: String
    public let scene: Bool
    public let closeOthers: Bool

    public init(name: String, scene: Bool = false, closeOthers: Bool = false) {
        self.name = name
        self.scene = scene
        self.closeOthers = closeOthers
    }
}

/// The launcher's action table, and the only thing that knows what a macro button means; the twin of the Windows
/// `MacroStore`.
///
/// The founding rule of this project is that gestures are recognised on the phone and the computer only executes:
/// the phone sends semantic frames, never an arbitrary key or command line, and the computer owns the action table.
/// A launcher is where that rule is easiest to break and worst to break. So a press carries an index and nothing
/// else: `run` takes an `Int`, and there is deliberately no overload taking a path, a URL or a command line. No
/// string that arrives over the link ever reaches the launcher.
///
/// A target gets into this list in two ways, and the phone supplies it in neither. The owner types or browses to it
/// in the editor, on this Mac, in front of the machine it will run on. Or the phone picks a row of a list this Mac
/// generated for this session: `AppPicker.add` takes a token and nothing else, looks the row up in what its own
/// `AppCatalog` scanned, and hands that row to `tryAdd`. That is the only way a macro appears without the owner
/// typing it, and the only path from any text the phone sends to this store.
///
/// What that buys, stated honestly: a macro button cannot be repointed from the phone. A slot runs what this Mac put
/// in it or nothing, a pick can only append what this Mac offered, and the protocol stays semantic. Do not
/// "simplify" it by letting the phone name what it wants to launch. What it does NOT buy is containment of a
/// compromised phone: a paired phone already types anything through KEY and TEXT, so it is a trusted input device,
/// and the trust boundary is the pairing, not this list.
///
/// The same applies to `close`: a slot, never a name. The phone cannot choose which app a press hides, raises or
/// closes; this Mac decides that from the macro in the slot.
///
/// The file is plain tab-separated text: one macro per line, name, target, arguments, and an icon path only when
/// there is one. Not JSON: a format a human can fix in a text editor is worth more here than one a parser likes.
/// A macro that is not a plain open, or sits in a folder, adds two fields, the kind and the folder's name, after an
/// icon field that may be empty. A folder is a line with no target: name, three empty fields, "folder" or "scene", and
/// "close" for a scene that closes the other scenes' apps. A list of plain opens with no folders is written byte for
/// byte as before, so an upgrade never rewrites an old file.
///
/// Reads fail closed: a file that cannot be read gives an empty list, never a guess.
public final class MacroStore {
    /// The most macros kept. A phone that pages (FEATURE macrolist) reaches every one by its index through TEXT 53 to
    /// 56; an older phone sees the first `legacySlots`. Three digits, so an icon chunk's header stays inside
    /// `MacroIconChunks.chunkBytes`' margin.
    public static let maxMacros = 1000

    /// The old 5x3 grid: the macros TEXT MACROS names and the ACTION macro blocks reach. Fifteen is exactly what one
    /// TEXT frame can name: 15 x `maxNameBytes` plus 14 separators is 254 of the 255 a payload holds, so a full grid
    /// always reaches the phone labelled. It must not be raised without cutting the name budget to match.
    public static let legacySlots = 15

    /// A name's budget in UTF-8 bytes rather than characters. Bytes are what the frame's single length byte
    /// counts, and sixteen accented or emoji characters weigh far more than sixteen letters, so a cap in
    /// characters would let a legal-looking name overflow the list and silently lose a label.
    public static let maxNameBytes = 16

    /// A TEXT payload's length is a single byte, so 255 UTF-8 bytes is the hard ceiling.
    public static let maxNamesBytes = 255

    /// Folders are one level and at most this many; the phone numbers them 1 to 12.
    public static let maxFolders = 12

    /// A Text macro types at most this many characters.
    public static let maxTextCharacters = 1000

    /// A scene opens its apps one by one, this far apart, so they do not fight over the front.
    public static let sceneGapSeconds: TimeInterval = 1.5

    private let path: String
    private let launcher: MacroLauncher?
    private let icons: MacroIconSource?
    private let windows: MacroWindows?
    private let schedule: (@escaping () -> Void) -> Void
    private let delay: (TimeInterval, @escaping () -> Void) -> Void
    private let gate = NSLock()
    /// One write at a time: the phone's add reads the list and then writes it, and the editor's save must not
    /// land in between.
    private let writing = NSLock()
    private var watchers: [Int: (String) -> Void] = [:]
    private var nextWatcher = 0
    private var list: [Macro] = []
    private var folderList: [MacroFolder] = []
    private var changes = 0
    /// Why the last read of the file failed, nil when it worked or there is no file. While set, nothing is written.
    private var unreadable: String?
    /// The last read found an empty file, which Edgepad never writes, so it counts as damaged.
    private var blank = false
    /// One scene at a time: a second launch while one is opening its apps is refused.
    private var sceneRunning = false

    /// `launcher` and `icons` are nil in the core's own tests; the app supplies both. Without a launcher `run`
    /// starts nothing and says so. `schedule` runs a launch off the session's read thread; the main queue by default,
    /// which is where AppKit wants it. Tests pass `{ $0() }` so an assertion can follow `run` directly. Without
    /// `windows`, a press launches and nothing more. `delay` paces the watch on a new app, so a test need not sleep.
    public init(
        path: String, launcher: MacroLauncher? = nil, icons: MacroIconSource? = nil, windows: MacroWindows? = nil,
        schedule: @escaping (@escaping () -> Void) -> Void = { DispatchQueue.main.async(execute: $0) },
        delay: @escaping (TimeInterval, @escaping () -> Void) -> Void = { seconds, work in
            DispatchQueue.main.asyncAfter(deadline: .now() + seconds, execute: work)
        }
    ) {
        self.path = path
        self.launcher = launcher
        self.icons = icons
        self.windows = windows
        self.schedule = schedule
        self.delay = delay
        let found = MacroStore.read(path)
        (list, folderList) = (found.macros, found.folders)
        (unreadable, blank) = (found.unreadable, found.blank)
    }

    public static func forCurrentUser(
        launcher: MacroLauncher?, icons: MacroIconSource?, windows: MacroWindows?
    ) -> MacroStore {
        let support = AppSupport.path
        return MacroStore(path: support + "/Edgepad/macros.txt", launcher: launcher, icons: icons, windows: windows)
    }

    /// Where the macros are kept, for a message that has to send the owner there.
    public var filePath: String { path }

    /// The macros in order. The index is what the phone names. Never longer than `maxMacros`.
    public var macros: [Macro] { locked { list } }

    /// The folders in order; folder n on the phone is `folders[n - 1]`. Never longer than `maxFolders`.
    public var folders: [MacroFolder] { locked { folderList } }

    /// Moves on with every list swap. A sender that spans several frames compares it before each one, so no frame
    /// of the old list can follow the new one to the phone, where it would land on whatever moved into its slot.
    public var revision: Int { locked { changes } }

    /// Whether this Mac can tell which macro apps are running. The phone is told only when it can.
    public var seesApps: Bool { windows?.available ?? false }

    /// Re-reads from disk, and tells anyone watching what came back.
    public func reload() {
        let found = MacroStore.read(path)
        locked { (unreadable, blank) = (found.unreadable, found.blank) }
        publish(replacing: found.macros, folders: found.folders)
    }

    /// Nil once the list is written and published, otherwise why the write failed. On a failure the list in use is
    /// left as it was, so what the phone shows is what is on disk and the owner, told by the caller, can retry. The
    /// Windows store keeps the new list for the session instead; here the owner is told, so nothing is silently lost.
    /// The folders stay as they are.
    @discardableResult
    public func save(_ macros: [Macro]) -> String? {
        save(macros, folders: folders)
    }

    /// `save`, with the folders replaced too.
    @discardableResult
    public func save(_ macros: [Macro], folders: [MacroFolder]) -> String? {
        writing.lock()
        defer { writing.unlock() }
        // The list the editor started from is not the file's, so this save is refused even when the file reads now.
        if let failure = locked({ unreadable }) {
            reload()
            Log.write("Macros were not saved over \(path), which could not be read")
            return failure
        }
        let cleanFolders = MacroStore.clean(folders)
        return commit(MacroStore.clean(macros, folders: cleanFolders), cleanFolders)
    }

    /// Appends one macro from the phone's pick, as an `AppAddStatus`. Only `added` changed anything; every other answer
    /// leaves the file and the list alone. The target is never the phone's: see the type's comment. `cap` is how many
    /// macros the phone that picked it can show.
    public func tryAdd(_ macro: Macro, cap: Int = MacroStore.maxMacros) -> AppAddStatus {
        writing.lock()
        defer { writing.unlock() }
        // Appending to a list that was never read would write over the file: read again, and refuse until that works.
        if locked({ unreadable != nil || blank }) {
            reload()
            if locked({ unreadable != nil || blank }) {
                return .failed
            }
        }
        let current = macros
        let currentFolders = folders
        guard current.count < cap else { return .full }
        guard let clean = MacroStore.clean([macro], folders: currentFolders).first else { return .failed }
        // After `clean`, so the comparison is between what would be stored and what is. Only an open can be the same
        // twice: two shortcuts or texts alike are the owner's to have.
        guard clean.kind != .open || !current.contains(where: { MacroStore.sameTarget($0, clean) }) else {
            return .duplicate
        }
        return commit(current + [clean], currentFolders) == nil ? .added : .failed
    }

    private static func sameTarget(_ one: Macro, _ other: Macro) -> Bool {
        one.kind == other.kind
            && one.target.caseInsensitiveCompare(other.target) == .orderedSame
            && (one.arguments ?? "").caseInsensitiveCompare(other.arguments ?? "") == .orderedSame
    }

    /// Writes a clean list and, only once it is on disk, takes it as the current one and tells the watchers. Nil on
    /// success, otherwise why not, with the list in use and the one the phone was told left as they were.
    private func commit(_ clean: [Macro], _ folders: [MacroFolder]) -> String? {
        let text = MacroStore.text(clean, folders)
        // An empty list is written as one empty line, so that an empty file only ever means a damaged one.
        if let failure = writePrivately(text.isEmpty ? "\n" : text, to: path) {
            Log.write("Macros could not be saved to \(path): \(failure)")
            return failure
        }
        locked { (unreadable, blank) = (nil, false) }
        publish(replacing: clean, folders: folders)
        return nil
    }

    /// The whole file: the folders first, then the macros, one line each.
    static func text(_ macros: [Macro], _ folders: [MacroFolder]) -> String {
        (folders.map(folderLine) + macros.map(line)).map { $0 + "\n" }.joined()
    }

    /// Reports the label list now and whenever it changes, until the returned token is cancelled. A session
    /// subscribes instead of asking once at the handshake: the owner adds a macro and expects the button on the
    /// phone, not a reason to restart the app.
    public func watch(_ onChange: @escaping (String) -> Void) -> MacroWatch {
        let id = locked { () -> Int in
            nextWatcher += 1
            watchers[nextWatcher] = onChange
            return nextWatcher
        }
        onChange(names())
        return MacroWatch { [weak self] in
            self?.locked { _ = self?.watchers.removeValue(forKey: id) }
        }
    }

    /// Starts `macros[index]` and returns at once. False when the index is out of range or there is no launcher. The
    /// launch runs on `schedule`, not on the caller's thread, which is the one reading the phone's frames. An index
    /// and nothing else: see the type's comment.
    ///
    /// Where this Mac can see apps the press is a toggle: an app in front is hidden, one that is open behind others
    /// or hidden comes to the front, and anything else launches. Whatever could not be done also launches, because a
    /// button that did nothing is the worse failure.
    ///
    /// A Shortcut presses its keys and a Text types its text, on `input`, the session's own keyboard; without one they
    /// do nothing and say so. Neither the keys nor the text is ever logged, only the slot: saved text can be a password.
    public func run(_ index: Int, input: InputSink? = nil) -> Bool {
        let current = macros
        // A phone with a longer list than this Mac has, an editor open on the Mac say, is not an error, just a
        // button that does nothing. The dispatcher counts it and carries on.
        guard current.indices.contains(index) else { return false }
        let macro = current[index]
        switch macro.kind {
        case .open:
            guard let launcher else { return false }
            schedule { [self] in press(index, macro, launcher) }
        case .shortcut:
            guard let input, let keys = MacroStore.keys(macro.target) else { return false }
            schedule { input.chord(keys) }
            Log.write("Macro \(index) pressed its keys")
        case .text:
            guard let input else { return false }
            schedule { input.type(macro.target) }
            Log.write("Macro \(index) typed its text")
        case .command:
            guard let launcher else { return false }
            schedule { [self] in runCommand(index, macro.target, launcher) }
        }
        return true
    }

    /// The Mac keys of a stored combination, in its canonical order; nil when one has no key on a Mac.
    static func keys(_ combination: String) -> [MacKey]? {
        guard let chord = ShortcutKeys.parse(combination) else { return nil }
        var keys: [MacKey] = []
        for code in chord {
            switch KeyMap.target(forWindows: code) {
            case .key(let key):
                keys.append(key)
            case .chord(let chord):
                keys += chord
            case .media, nil:
                return nil
            }
        }
        return keys
    }

    /// Opens every macro of scene `number` (1-based) one by one, `sceneGapSeconds` apart, in list order: an app that
    /// is closed launches, one open behind others comes to the front, one in front stays. Never a minimize: a scene
    /// is not a toggle. With `closeOthers`, the apps of the other scenes that are open are closed first. Only an open
    /// macro is part of a scene; keys and text are not run. False for a number that is not a scene, with no
    /// launcher, or while another scene is still opening.
    public func launchScene(_ number: Int) -> Bool {
        let (current, folders) = locked { (list, folderList) }
        guard folders.indices.contains(number - 1), folders[number - 1].scene, let launcher else { return false }
        let scene = folders[number - 1]
        let started = locked { () -> Bool in
            guard !sceneRunning else { return false }
            sceneRunning = true
            return true
        }
        guard started else { return false }
        let members = current.filter { $0.kind == .open && $0.folder == scene.name }
        let sceneNames = Set(folders.filter(\.scene).map(\.name))
        // An app this scene opens too stays open: closing it would only race the scene's own raise.
        let wanted = Set(members.map(\.target))
        let others =
            scene.closeOthers
            ? current.filter {
                $0.kind == .open && $0.folder != scene.name && sceneNames.contains($0.folder ?? "")
                    && !wanted.contains($0.target)
            }
            : []
        Log.write("Scene \(number): \(members.count) macros, closing others: \(scene.closeOthers)")
        schedule { [self] in
            for macro in others where [.open, .front].contains(stateOf(macro)) {
                act(-1, macro, "close") { $0.close(macro) }
            }
            sceneStep(members, at: 0, launcher)
        }
        return true
    }

    /// One scene member, then the next after the gap; the scene ends after the last.
    private func sceneStep(_ members: [Macro], at index: Int, _ launcher: MacroLauncher) {
        guard index < members.count else {
            locked { sceneRunning = false }
            return
        }
        let macro = members[index]
        switch stateOf(macro) {
        case .front:
            break
        case .open:
            if !act(index, macro, "raise", { $0.raise(macro) }) {
                _ = launcher.launch(target: macro.target, arguments: macro.arguments)
            }
        case .closed, .untracked:
            if !launcher.launch(target: macro.target, arguments: macro.arguments) {
                Log.write("Scene macro \(macro.name) could not start \(MacroStore.loggable(macro.target))")
            }
        }
        if index + 1 < members.count {
            delay(MacroStore.sceneGapSeconds) { [self] in sceneStep(members, at: index + 1, launcher) }
        } else {
            locked { sceneRunning = false }
        }
    }

    /// Asks the app in `macros[index]` to quit, on the same terms as `run`: at once, on `schedule`, and from the slot
    /// alone. False when the index is out of range, the macro opens nothing, or this Mac cannot see apps.
    public func close(_ index: Int) -> Bool {
        let current = macros
        guard current.indices.contains(index), current[index].kind == .open, seesApps else { return false }
        let macro = current[index]
        schedule { [self] in act(index, macro, "close") { $0.close(macro) } }
        return true
    }

    /// One character per macro, in order, as the phone reads them. Empty where this Mac cannot see apps.
    public func openStates() -> String {
        String((windows?.survey(macros) ?? []).map(\.rawValue))
    }

    /// A command's line, through the launcher. The log names the slot and never the line: an argument can be a secret.
    private func runCommand(_ index: Int, _ line: String, _ launcher: MacroLauncher) {
        let ran = launcher.run(command: line)
        Log.write(ran ? "Macro \(index) ran its command" : "Macro \(index) could not run its command")
    }

    private func press(_ index: Int, _ macro: Macro, _ launcher: MacroLauncher) {
        let state = stateOf(macro)
        let toggled: Bool
        switch state {
        case .front:
            toggled = act(index, macro, "minimize") { $0.minimize(macro) }
        case .open:
            toggled = act(index, macro, "raise") { $0.raise(macro) }
        case .untracked, .closed:
            toggled = false
        }
        if toggled {
            return
        }

        let began = DispatchTime.now().uptimeNanoseconds
        let launched = launcher.launch(target: macro.target, arguments: macro.arguments)
        let milliseconds = (DispatchTime.now().uptimeNanoseconds - began) / 1_000_000
        if !launched {
            // A target that has been moved, deleted or renamed since it was added is the ordinary case.
            Log.write("Macro \(index) (\(macro.name)) could not start \(MacroStore.loggable(macro.target))")
        }
        guard launched, state == .closed else {
            Log.write("Macro \(index) launch call returned in \(milliseconds) ms")
            return
        }
        MacroLaunchFollow.run(
            survey: { [self] in stateOf(macro) },
            raise: { [self] in act(index, macro, "raise") { $0.raise(macro) } },
            delay: delay,
            log: { Log.write("Macro \(index) (\(macro.name)): launch call \(milliseconds) ms, \($0)") })
    }

    /// The app's state, or untracked when there is nothing to ask: a press with no answer still launches.
    private func stateOf(_ macro: Macro) -> OpenState {
        guard let windows, windows.available else { return .untracked }
        return windows.survey([macro]).first ?? .untracked
    }

    /// One window action, logged. Whether it acted.
    @discardableResult
    private func act(_ index: Int, _ macro: Macro, _ what: String, _ action: (MacroWindows) -> Bool) -> Bool {
        let acted = windows.map(action) ?? false
        Log.write("Macro \(index) (\(macro.name)) \(what): \(acted ? "done" : "did not act")")
        return acted
    }

    /// The picture for `macros[index]` at about `size` pixels, as PNG bytes, if the app can supply one small enough to
    /// send.
    public func icon(at index: Int, size: Int = MacroIconChunks.defaultSize) -> [UInt8]? {
        let current = macros
        // Keys and text have no picture of their own, only one the owner chose; their target is never a path.
        guard current.indices.contains(index), current[index].kind == .open || current[index].icon != nil,
            let png = icons?.png(for: current[index], size: size)
        else {
            return nil
        }
        return png.count <= MacroIconChunks.maxBytes(size: size) ? png : nil
    }

    /// Starts fetching the site icon of the link macro at `index`, if it has none yet; see `MacroIconSource.fetch`.
    /// Only a macro of the owner's list, never anything the phone names.
    public func fetchIcon(at index: Int, done: @escaping (Bool) -> Void) -> Bool {
        let current = macros
        guard current.indices.contains(index), let icons else { return false }
        return icons.fetch(for: current[index], done: done)
    }

    /// The names, in order, for sending to the phone.
    public func names() -> String {
        var text = ""
        var bytes = 0
        for macro in macros.prefix(MacroStore.legacySlots) {
            // Whole names only, counted in UTF-8 bytes: the length byte counts encoded bytes, and a frame that
            // stopped mid-character would be a protocol error, not a short list. The old grid only: a phone that
            // pages asks for the rest by TEXT 53.
            let size = macro.name.utf8.count + (text.isEmpty ? 0 : 1)
            if bytes + size > MacroStore.maxNamesBytes {
                break
            }
            if !text.isEmpty {
                text += "/"
            }
            text += macro.name
            bytes += size
        }
        return text
    }

    /// The index of the first macro with nothing to open, or -1 when every one has a target. `save` drops such a
    /// row, so an editor asks with this first and points the owner at it, rather than letting a macro they filled
    /// in disappear on the way to the phone.
    public static func withoutTarget(_ macros: [Macro]) -> Int {
        macros.firstIndex { target(of: $0) == nil } ?? -1
    }

    /// The target as it will be stored, or nil when the macro has nothing to do: an open needs something to open, a
    /// shortcut a combination `ShortcutKeys` reads, a text some text, and a command a line.
    static func target(of macro: Macro) -> String? {
        switch macro.kind {
        case .open, .command:
            let target = plain(macro.target)
            return target.isEmpty ? nil : target
        case .shortcut:
            return ShortcutKeys.parse(macro.target).map { ShortcutKeys.format($0, cmdName: ShortcutKeys.cmd) }
        case .text:
            let text = typed(macro.target)
            return text.isEmpty ? nil : text
        }
    }

    /// Text to type as the owner wrote it, spaces at either end kept: control characters and the line and paragraph
    /// separators (U+2028, U+2029, which `parse` also splits on) become spaces, so the line survives the file, and it is
    /// cut at `maxTextCharacters` whole characters.
    private static func typed(_ text: String) -> String {
        String(flat(text).prefix(maxTextCharacters))
    }

    /// Every scalar that would cut or corrupt a tab-separated line, the control characters and the line and paragraph
    /// separators `parse` also splits on, as a space.
    private static func flat(_ value: String) -> String {
        var flat = String.UnicodeScalarView()
        for scalar in value.unicodeScalars {
            let category = scalar.properties.generalCategory
            let breaks = category == .control || category == .lineSeparator || category == .paragraphSeparator
            flat.append(breaks ? " " : scalar)
        }
        return String(flat)
    }

    /// One macro as a line of the file. The icon field is left off entirely when there is none, rather than
    /// written as a trailing tab, so a list with no icons has the same bytes the Windows build writes. A plain open
    /// outside any folder stops there; anything else adds its kind and folder after a possibly empty icon field.
    private static func line(_ macro: Macro) -> String {
        let base = "\(macro.name)\t\(macro.target)\t\(macro.arguments ?? "")"
        guard macro.kind != .open || macro.folder != nil else {
            return macro.icon.map { base + "\t" + $0 } ?? base
        }
        return base + "\t\(macro.icon ?? "")\t\(macro.kind.rawValue)\t\(macro.folder ?? "")"
    }

    /// One folder as a line: no target, so an older build that reads the file drops it.
    private static func folderLine(_ folder: MacroFolder) -> String {
        let base = "\(folder.name)\t\t\t\t\(folder.scene ? "scene" : "folder")"
        return folder.scene && folder.closeOthers ? base + "\tclose" : base
    }

    /// The folders as they will be stored: names held to the macro name rules, empty ones dropped, the same name
    /// twice (ignoring case) kept once, at most `maxFolders`. Only a scene can close the others.
    static func clean(_ folders: [MacroFolder]) -> [MacroFolder] {
        var clean: [MacroFolder] = []
        for folder in folders {
            let name = folderName(folder.name)
            guard !name.isEmpty, !clean.contains(where: { $0.name.caseInsensitiveCompare(name) == .orderedSame })
            else { continue }
            clean.append(MacroFolder(name: name, scene: folder.scene, closeOthers: folder.scene && folder.closeOthers))
            if clean.count == maxFolders {
                break
            }
        }
        return clean
    }

    /// What will be written and what the phone will be told, from what an editor collected. Everything that
    /// reaches the list goes through here, whether it came from an editor or from a file edited by hand. A folder
    /// that is not in `folders` (already clean) becomes none.
    static func clean(_ macros: [Macro], folders: [MacroFolder]) -> [Macro] {
        var clean: [Macro] = []
        for macro in macros {
            guard let target = MacroStore.target(of: macro) else {
                // A row with nothing to launch would still take an index, and every macro after it would answer
                // to a different button than the one the owner put it on.
                continue
            }
            let arguments = macro.kind == .open ? plain(macro.arguments ?? "") : ""
            let icon = plain(macro.icon ?? "")
            let folder = macro.folder.flatMap { wanted in
                folders.first { $0.name.caseInsensitiveCompare(folderName(wanted)) == .orderedSame }?.name
            }
            let cleaned = Macro(
                name: name(macro.name),
                target: target,
                arguments: arguments.isEmpty ? nil : arguments,
                icon: icon.isEmpty ? nil : icon,
                kind: macro.kind,
                folder: folder)
            clean.append(cleaned)
            if clean.count == maxMacros {
                break
            }
        }
        return clean
    }

    /// A folder's name, on the same rules as a macro's but with no stand-in: a folder with no name is dropped.
    private static func folderName(_ name: String) -> String {
        let flat = plain(name.replacingOccurrences(of: "/", with: "-"))
        return cutToBytes(flat, maxNameBytes).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    /// A name the joined list can survive. "/" separates the names in the TEXT frame and a tab separates the
    /// fields on disk, so neither can appear inside one; the phone would read one name as two.
    private static func name(_ name: String) -> String {
        let flat = plain(name.replacingOccurrences(of: "/", with: "-"))
        let cut = cutToBytes(flat, maxNameBytes).trimmingCharacters(in: .whitespacesAndNewlines)
        // A file edited by hand may carry no name, and a button with no label is worse than a dull one.
        return cut.isEmpty ? "Macro" : cut
    }

    /// The longest prefix of whole Unicode scalars whose UTF-8 fits `limit`; never between the halves of a
    /// character, which would go out as a replacement character.
    private static func cutToBytes(_ value: String, _ limit: Int) -> String {
        var kept = String.UnicodeScalarView()
        var bytes = 0
        for scalar in value.unicodeScalars {
            let width = String(scalar).utf8.count
            if bytes + width > limit {
                break
            }
            bytes += width
            kept.append(scalar)
        }
        return String(kept)
    }

    /// Whatever would corrupt a tab-separated line, tabs, newlines, the line separators and the rest of the control
    /// characters, becomes a space. A space rather than nothing, because dropping the tab out of "foo<tab>bar" would run
    /// the two sides together into a word that was never in either of them; trailing ones come off in the trim.
    static func plain(_ value: String) -> String {
        flat(value).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    /// Takes the new list and hands it to every watcher, outside the lock: a watcher writes to the link.
    private func publish(replacing new: [Macro], folders: [MacroFolder]) {
        let targets = locked { () -> [(String) -> Void] in
            list = new
            folderList = folders
            changes += 1
            return Array(watchers.values)
        }
        let names = names()
        for target in targets {
            target(names)
        }
    }

    private func locked<T>(_ body: () -> T) -> T {
        gate.lock()
        defer { gate.unlock() }
        return body()
    }

    private static func read(_ path: String) -> (
        macros: [Macro], folders: [MacroFolder], unreadable: String?, blank: Bool
    ) {
        let text: String
        do {
            text = try String(contentsOfFile: path, encoding: .utf8)
        } catch {
            if isAbsent(error, at: path) {
                return ([], [], nil, false)
            }
            Log.write("Macros could not be read from \(path): \(error.localizedDescription)")
            return ([], [], error.localizedDescription, false)
        }
        let (macros, folders) = parse(text)
        return (macros, folders, nil, text.isEmpty)
    }

    /// A target as the log may have it: a link's host alone, because the rest of an address can carry a token.
    static func loggable(_ target: String) -> String {
        guard !target.hasPrefix("/"), !target.hasPrefix("~"), let url = URL(string: target),
            let scheme = url.scheme, !scheme.isEmpty
        else { return target }
        return url.host ?? "\(scheme):"
    }

    /// The macros and folders of a file's text. Through `clean` rather than straight out, so a hand-edited file is
    /// held to the same rules as an editor's output, including the caps: a file with a thousand lines cannot become a
    /// thousand macros.
    static func parse(_ text: String) -> ([Macro], [MacroFolder]) {
        var read: [Macro] = []
        var folders: [MacroFolder] = []
        for line in text.split(omittingEmptySubsequences: false, whereSeparator: { $0.isNewline }) {
            let fields = line.split(separator: "\t", omittingEmptySubsequences: false).map(String.init)
            guard fields.count >= 2 else { continue }
            if fields.count >= 5, fields[1].isEmpty, fields[4] == "folder" || fields[4] == "scene" {
                let scene = fields[4] == "scene"
                folders.append(
                    MacroFolder(name: fields[0], scene: scene, closeOthers: fields.count > 5 && fields[5] == "close"))
                continue
            }
            // A kind this build does not know is left out rather than guessed at: its target could be anything.
            let kind = fields.count > 4 ? MacroKind(rawValue: fields[4]) : .open
            guard let kind else { continue }
            let arguments = fields.count > 2 ? fields[2] : nil
            let icon = fields.count > 3 ? fields[3] : nil
            let folder = fields.count > 5 && !fields[5].isEmpty ? fields[5] : nil
            read.append(
                Macro(name: fields[0], target: fields[1], arguments: arguments, icon: icon, kind: kind, folder: folder))
        }
        let cleanFolders = clean(folders)
        return (clean(read, folders: cleanFolders), cleanFolders)
    }
}

/// What happens after a launch call returns, which that call cannot say: when the app was running, and whether it
/// came up in front. The log line is the measurement, for the owner to read. An app that arrives behind others is
/// raised once, because one started in the background is not always allowed to take the front for itself.
enum MacroLaunchFollow {
    /// A count rather than a deadline, so a test with an instant delay ends instead of spinning out the clock.
    private static let polls = 40
    private static let every: TimeInterval = 0.25

    /// Polls `survey` until the app is running or the polls run out. The time it logs counts from this call, which
    /// is the launch call's return.
    static func run(
        survey: @escaping () -> OpenState,
        raise: @escaping () -> Bool,
        delay: @escaping (TimeInterval, @escaping () -> Void) -> Void,
        log: @escaping (String) -> Void
    ) {
        let began = DispatchTime.now().uptimeNanoseconds
        func elapsed() -> UInt64 {
            (DispatchTime.now().uptimeNanoseconds - began) / 1_000_000
        }
        func poll(_ left: Int) {
            let state = survey()
            switch state {
            case .open, .front:
                let seen = elapsed()
                let front = state == .front
                let raised = !front && raise()
                log("the app was running after \(seen) ms, in front: \(front), raised: \(raised)")
            case .closed, .untracked:
                if left > 1 {
                    delay(every) { poll(left - 1) }
                } else {
                    log("the app was not running after \(elapsed()) ms")
                }
            }
        }
        poll(polls)
    }
}

/// Which application a macro follows, the twin of the Windows `MacroTarget.Program`. Here rather than beside
/// `NSWorkspace` so the rule is a test.
public enum MacroTarget {
    /// The canonical path of the application bundle the macro opens, or nil when there is none to follow. A URL never
    /// gets through: nothing exists at a path spelled like one.
    public static func bundlePath(of macro: Macro) -> String? {
        bundlePath(of: macro) { path in
            var isFolder: ObjCBool = false
            return FileManager.default.fileExists(atPath: path, isDirectory: &isFolder) && isFolder.boolValue
        }
    }

    /// A macro with arguments is nil however it is spelled: it asks the app for something, an app opened on a folder
    /// say, so a press must run it rather than hide the app, and its cross must not quit the whole app.
    static func bundlePath(of macro: Macro, isFolder: (String) -> Bool) -> String? {
        guard macro.arguments == nil else { return nil }
        let path = (macro.target as NSString).expandingTildeInPath
        guard isFolder(path) else { return nil }
        let url = URL(fileURLWithPath: path)
        return url.pathExtension.lowercased() == "app" ? canonical(url) : nil
    }

    /// Paths rather than URLs, so a trailing slash cannot make one bundle two.
    public static func canonical(_ url: URL) -> String {
        url.standardizedFileURL.resolvingSymlinksInPath().path
    }
}

/// A subscription to the label list. Cancelling is idempotent, and a session cancels in `end()`.
public final class MacroWatch {
    private var onCancel: (() -> Void)?

    fileprivate init(_ onCancel: @escaping () -> Void) {
        self.onCancel = onCancel
    }

    public func cancel() {
        onCancel?()
        onCancel = nil
    }
}

/// Splits one icon into TEXT 6 payloads, "slot/chunk/chunks/base64", the twin of the laptop core's `MacroIconChunks.Chunks`.
public enum MacroIconChunks {
    /// The sides the phone may ask for. A request is rounded up to one of these.
    public static let tiers = [64, 128, 256, 384, 512]
    /// What an empty or unreadable WANT_ICONS means: an old phone, which gets exactly what it always did.
    public static let defaultSize = 128
    /// The largest side the Mac renders; the system icon's multi-resolution picture covers it.
    public static let largestSize = 512

    /// The side to render for a WANT_ICONS payload: decimal text, anything else is the default, clamped to `max`
    /// and rounded up to a tier.
    public static func snap(_ payload: String, max: Int) -> Int {
        snap(Int(payload) ?? 0, max: max)
    }

    /// `snap` for a side already read; 0 or less means `defaultSize`.
    public static func snap(_ side: Int, max: Int) -> Int {
        let capped = min(side > 0 ? side : defaultSize, max)
        return tiers.first { $0 >= capped } ?? tiers[tiers.count - 1]
    }

    /// The slots an icon run sends, of a list of `count`: those a TEXT 56 `asked` for, or for a WANT_ICONS (nil) the
    /// old grid's first `MacroStore.legacySlots`, the only ones an older phone draws. A slot past the list is left out.
    public static func slots(count: Int, asked: [Int]?) -> [Int] {
        (asked ?? Array(0..<MacroStore.legacySlots)).filter { $0 < count }
    }

    /// The most an icon of this side may weigh on the wire: 24 KiB up to 128 px, growing with the side above that
    /// so a bigger picture is allowed more, and 96 KiB at 512. Past it a picture costs the link more than a label
    /// is worth. The floor keeps every fallback an old phone gets today.
    public static func maxBytes(size: Int) -> Int {
        24 * 1024 * max(size, defaultSize) / defaultSize
    }

    /// The sides to try for a request, largest first: the tiers at or below `size`, down to 64.
    public static func fallbackChain(size: Int) -> [Int] {
        tiers.filter { $0 <= size }.reversed()
    }

    /// How much base64 rides in one frame. A payload is 255 bytes and the rest is the "slot/chunk/chunks/" header:
    /// three digits of slot and three of chunk count at most is twelve characters, so 240 leaves three to spare. If
    /// the slot, the count or this number moves, check them together; a header that outgrew the margin costs a
    /// truncated icon.
    public static let chunkBytes = 240

    /// Empty for no bytes, rather than one empty frame, which would reach the phone as a finished icon of nothing.
    public static func chunks(slot: Int, png: [UInt8]) -> [String] {
        let encoded = Array(Data(png).base64EncodedString())
        let count = (encoded.count + chunkBytes - 1) / chunkBytes
        return (0..<count).map { chunk in
            let start = chunk * chunkBytes
            let end = min(start + chunkBytes, encoded.count)
            return "\(slot)/\(chunk)/\(count)/\(String(encoded[start..<end]))"
        }
    }
}
