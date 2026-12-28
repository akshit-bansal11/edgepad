import AppKit
import EdgepadCore
import UniformTypeIdentifiers

/// The owner's way to edit the macro list, the twin of the Windows `MacroWindow`. Only ever opened by the menu, under
/// `RfcommServer.holdOff()`, because a connected phone is a keyboard and could otherwise answer it.
///
/// It edits a working copy and hands it to the one shared `MacroStore` on Save, which is what publishes the new
/// names to a connected phone; Cancel therefore has nothing to undo. The phone never edits this list: it only sends
/// a slot number, so every target here was typed or browsed to by the owner, in front of this Mac.
final class MacroEditorWindow: NSObject, NSSearchFieldDelegate, NSTableViewDataSource, NSTableViewDelegate {
    private static let width: CGFloat = 520
    private static let kinds: [MacroKind] = [.open, .shortcut, .text, .command]

    private let store: MacroStore
    private var working: [Macro]
    private var folders: [MacroFolder]
    /// The list as the window opened: what differs from it is what closing would lose.
    private let opened: (macros: [Macro], folders: [MacroFolder])

    private let table = NSTableView()
    private let search = NSSearchField()
    private let name = NSTextField()
    private let target = NSTextField()
    private let arguments = NSTextField()
    private let icon = NSTextField()
    private let kind = NSPopUpButton()
    private let folder = NSPopUpButton()
    private let recorder = ShortcutRecorder(title: "", target: nil, action: nil)
    private let count = NSTextField(wrappingLabelWithString: "")
    private let nameCaption = NSTextField(labelWithString: tr("Macro_Name", "Name"))
    private let targetCaption = NSTextField(labelWithString: tr("Macro_Opens", "Opens"))
    private let argumentsCaption = NSTextField(labelWithString: tr("Macro_Arguments", "Arguments"))
    private let addButton = NSButton(title: tr("Macro_Add", "Add macro"), target: nil, action: nil)
    private let removeButton = NSButton(title: tr("Macro_Remove", "Delete"), target: nil, action: nil)
    private let upButton = NSButton(title: tr("Macro_MoveUp", "Move up"), target: nil, action: nil)
    private let downButton = NSButton(title: tr("Macro_MoveDown", "Move down"), target: nil, action: nil)
    private let foldersButton = NSButton(title: tr("Macro_Folders", "Folders…"), target: nil, action: nil)
    private let browseButton = NSButton(title: tr("Macro_Browse", "Browse…"), target: nil, action: nil)
    private let iconButton = NSButton(title: tr("Macro_Choose", "Choose…"), target: nil, action: nil)
    private let ownIconButton = NSButton(
        title: tr("Macro_OwnIcon", "Use the program’s own"), target: nil, action: nil)
    private var fields: [NSTextField] { [name, target, arguments, icon] }

    /// Set while the fields are written from the list, so the write is not read back as an edit.
    private var filling = false

    init(store: MacroStore) {
        self.store = store
        working = store.macros
        folders = store.folders
        opened = (store.macros, store.folders)
        super.init()
    }

    func run() {
        let alert = NSAlert()
        alert.messageText = tr("Macro_Title", "Macros")
        alert.informativeText = tr(
            "Macro_Body",
            "Buttons on your phone’s macro screen, up to %1$@. The phone sends a button’s number, never a program, "
                + "so it can only run what you add here.",
            "\(MacroStore.maxMacros)")
        alert.accessoryView = makeBody()
        // Save is first, so Return saves what the owner typed; the edits are all visible, and Escape is Cancel.
        alert.addButton(withTitle: tr("Common_Save", "Save"))
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        NSApp.activate(ignoringOtherApps: true)
        while true {
            let answer = alert.runModal()
            alert.window.orderOut(nil)
            if answer == .alertFirstButtonReturn {
                if save() { return }
            } else if mayDiscard() {
                return
            }
        }
    }

    /// Cancel or Escape: true when there is nothing to lose, or the owner gives the edits up.
    private func mayDiscard() -> Bool {
        guard working != opened.macros || folders != opened.folders else { return true }
        let alert = NSAlert()
        alert.alertStyle = .warning
        alert.messageText = tr("Macro_UnsavedText", "Your changes will be lost if you do not save them.")
        // Cancel is first, so Return keeps editing.
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        alert.addButton(withTitle: tr("Macro_DontSave", "Don’t save"))
        let answer = alert.runModal()
        alert.window.orderOut(nil)
        return answer == .alertSecondButtonReturn
    }

    /// True when the list was handed to the store. The store drops a row with nothing to do without a word, so a
    /// macro the owner filled in would vanish on the way to the phone; point at it and keep the window open instead.
    private func save() -> Bool {
        let missing = MacroStore.withoutTarget(working)
        if missing >= 0 {
            select(missing)
            let label = working[missing].name.isEmpty ? tr("Macro_AMacro", "A macro") : "“\(working[missing].name)”"
            let gap =
                switch working[missing].kind {
                case .open:
                    tr(
                        "Macro_NothingToOpen",
                        "%1$@ has nothing to open. Browse to an app or file, or type a web address.", label)
                case .shortcut:
                    tr("Macro_NoKeys", "%1$@ has no key combination. Press the keys for it, or remove it.", label)
                case .text:
                    tr("Macro_NoText", "%1$@ has no text. Enter what it types, or remove it.", label)
                case .command:
                    tr("Macro_NoCommand", "%1$@ has no command. Enter the command, or remove it.", label)
                }
            warn(gap)
            return false
        }
        if let failure = store.save(working, folders: folders) {
            // The edits stay in the window, so the owner can fix the cause and press Save again, or cancel.
            warn(tr("Macro_SaveFailed", "The macros could not be saved to %1$@: %2$@.", store.filePath, failure))
            return false
        }
        return true
    }

    private func warn(_ text: String) {
        let alert = NSAlert()
        alert.alertStyle = .warning
        alert.messageText = tr("Macro_SaveFailedTitle", "Could not save the macros")
        alert.informativeText = text
        alert.addButton(withTitle: tr("Common_Close", "Close"))
        alert.runModal()
        alert.window.orderOut(nil)
    }

    private func makeBody() -> NSView {
        let column = NSTableColumn(identifier: NSUserInterfaceItemIdentifier("name"))
        column.width = 160
        column.isEditable = false
        table.addTableColumn(column)
        table.headerView = nil
        table.dataSource = self
        table.delegate = self
        table.setAccessibilityLabel(tr("Macro_Title", "Macros"))
        let scroll = NSScrollView()
        scroll.documentView = table
        scroll.hasVerticalScroller = true
        scroll.borderType = .bezelBorder
        scroll.translatesAutoresizingMaskIntoConstraints = false
        scroll.widthAnchor.constraint(equalToConstant: 170).isActive = true
        scroll.heightAnchor.constraint(equalToConstant: 200).isActive = true
        search.placeholderString = tr("Macro_Search", "Search macros")
        search.setAccessibilityLabel(tr("Macro_Search", "Search macros"))
        search.delegate = self
        search.translatesAutoresizingMaskIntoConstraints = false
        search.widthAnchor.constraint(equalToConstant: 170).isActive = true

        let labels = [
            (name, tr("Macro_Name", "Name")), (target, tr("Macro_Opens", "Opens")),
            (arguments, tr("Macro_Arguments", "Arguments")), (icon, tr("Macro_Icon", "Icon")),
        ]
        for (field, label) in labels {
            field.delegate = self
            field.setAccessibilityLabel(label)
            field.translatesAutoresizingMaskIntoConstraints = false
            field.widthAnchor.constraint(equalToConstant: 220).isActive = true
        }
        arguments.placeholderString = tr("Macro_ArgsHint", "None, split on spaces (apps only)")
        icon.placeholderString = tr("Macro_IconHint", "The program’s own")

        kind.addItems(withTitles: [
            tr("Macro_KindOpen", "Open"), tr("Macro_KindShortcut", "Shortcut"), tr("Macro_KindText", "Text"),
            tr("Macro_KindCommand", "Command"),
        ])
        kind.setAccessibilityLabel(tr("Macro_Kind", "Kind"))
        kind.target = self
        kind.action = #selector(kindChanged)
        folder.setAccessibilityLabel(tr("Macro_Folder", "Folder"))
        folder.target = self
        folder.action = #selector(folderChanged)
        recorder.setAccessibilityLabel(tr("Macro_KindShortcut", "Shortcut"))
        recorder.onRecord = { [weak self] combination in self?.recorded(combination) }
        recorder.translatesAutoresizingMaskIntoConstraints = false
        recorder.widthAnchor.constraint(equalToConstant: 220).isActive = true

        wire(addButton, #selector(add))
        wire(removeButton, #selector(remove))
        wire(upButton, #selector(moveUp))
        wire(downButton, #selector(moveDown))
        wire(foldersButton, #selector(editFolders))
        wire(browseButton, #selector(browse))
        wire(iconButton, #selector(chooseIcon))
        wire(ownIconButton, #selector(useOwnIcon))

        let order = NSStackView(views: [upButton, downButton])
        let listColumn = NSStackView(views: [search, scroll, count, addButton, removeButton, order, foldersButton])
        listColumn.orientation = .vertical
        listColumn.alignment = .leading
        listColumn.spacing = 8

        let targetRow = NSStackView(views: [target, browseButton])
        let iconRow = NSStackView(views: [icon, iconButton])
        for label in [nameCaption, targetCaption, argumentsCaption] {
            Self.styleCaption(label)
        }
        count.preferredMaxLayoutWidth = 170
        let first: [NSView] = [
            nameCaption, name, caption(tr("Macro_Kind", "Kind")), kind, targetCaption, targetRow, recorder,
        ]
        let second: [NSView] = [
            argumentsCaption, arguments, caption(tr("Macro_Folder", "Folder")), folder,
            caption(tr("Macro_Icon", "Icon")), iconRow, ownIconButton,
        ]
        let fieldColumn = NSStackView(views: first + second)
        fieldColumn.orientation = .vertical
        fieldColumn.alignment = .leading
        fieldColumn.spacing = 6

        let body = NSStackView(views: [listColumn, fieldColumn])
        body.orientation = .horizontal
        body.alignment = .top
        body.spacing = 16
        refresh()
        body.setFrameSize(NSSize(width: Self.width, height: body.fittingSize.height))
        return body
    }

    private func wire(_ button: NSButton, _ action: Selector) {
        button.target = self
        button.action = action
    }

    private func caption(_ text: String) -> NSTextField {
        let label = NSTextField(labelWithString: text)
        Self.styleCaption(label)
        return label
    }

    private static func styleCaption(_ label: NSTextField) {
        label.font = .systemFont(ofSize: NSFont.smallSystemFontSize)
        label.textColor = .secondaryLabelColor
    }

    private var selected: Int? {
        let row = table.selectedRow
        return working.indices.contains(row) ? row : nil
    }

    private func select(_ row: Int) {
        table.reloadData()
        table.selectRowIndexes(IndexSet(integer: row), byExtendingSelection: false)
        refresh()
    }

    /// Writes the selected macro into the fields, shows the fields its kind uses, and enables only what it makes sense
    /// to press.
    private func refresh() {
        filling = true
        let macro = selected.map { working[$0] }
        let macroKind = macro?.kind ?? .open
        name.stringValue = macro?.name ?? ""
        target.stringValue = macro?.target ?? ""
        arguments.stringValue = macro?.arguments ?? ""
        icon.stringValue = macro?.icon ?? ""
        kind.selectItem(at: Self.kinds.firstIndex(of: macroKind) ?? 0)
        recorder.combination = macroKind == .shortcut ? macro?.target ?? "" : ""
        fillFolders(selecting: macro?.folder)
        filling = false

        switch macroKind {
        case .text:
            targetCaption.stringValue = tr("Macro_KindText", "Text")
            target.placeholderString = tr("Macro_TextHint", "Text to type")
        case .command:
            targetCaption.stringValue = tr("Macro_KindCommand", "Command")
            target.placeholderString = ""
        case .open, .shortcut:
            targetCaption.stringValue = tr("Macro_Opens", "Opens")
            target.placeholderString = tr("Macro_OpensHint", "An app, file, folder or web address")
        }
        target.isHidden = macroKind == .shortcut
        targetCaption.isHidden = macroKind == .shortcut
        browseButton.isHidden = macroKind != .open
        arguments.isHidden = macroKind != .open
        argumentsCaption.isHidden = macroKind != .open
        recorder.isHidden = macroKind != .shortcut

        for field in fields {
            field.isEnabled = macro != nil
        }
        let controls: [NSControl] = [kind, folder, recorder, browseButton, iconButton]
        for control in controls {
            control.isEnabled = macro != nil
        }
        ownIconButton.isEnabled = macro?.icon != nil
        removeButton.isEnabled = macro != nil
        upButton.isEnabled = (selected ?? 0) > 0
        downButton.isEnabled = selected.map { $0 < working.count - 1 } ?? false
        addButton.isEnabled = working.count < MacroStore.maxMacros
        count.stringValue =
            working.isEmpty
            ? tr(
                "Macro_Empty",
                "No macros yet. Add an app, a document, a folder or a web address. Each one becomes a button on the "
                    + "phone.")
            : tr("Macro_Count", "%1$@ of %2$@", "\(working.count)", "\(MacroStore.maxMacros)")
        updateNameCaption()
    }

    /// No folder, then each folder by name, with the macro's own picked.
    private func fillFolders(selecting chosen: String?) {
        folder.removeAllItems()
        folder.addItems(withTitles: [tr("Macro_NoFolder", "No folder")] + folders.map(\.name))
        let index = chosen.flatMap { name in folders.firstIndex { $0.name == name } }.map { $0 + 1 } ?? 0
        folder.selectItem(at: index)
    }

    /// The name's room, said only when it is nearly gone: the limit is in bytes, so a name in another script runs
    /// out after fewer characters.
    private func updateNameCaption() {
        let left = MacroStore.maxNameBytes - name.stringValue.utf8.count
        nameCaption.stringValue =
            selected != nil && left <= 4
            ? tr("Macro_NameLeft", "Name · %1$@ left", "\(left)") : tr("Macro_Name", "Name")
    }

    func numberOfRows(in tableView: NSTableView) -> Int {
        working.count
    }

    func tableView(_ tableView: NSTableView, objectValueFor tableColumn: NSTableColumn?, row: Int) -> Any? {
        let macro = working[row]
        if !macro.name.isEmpty { return macro.name }
        // Typed text is never shown in the list: it can be a password.
        guard macro.kind == .open, !macro.target.isEmpty else { return tr("Macro_New", "New macro") }
        return (macro.target as NSString).lastPathComponent
    }

    func tableViewSelectionDidChange(_ notification: Notification) {
        refresh()
    }

    /// One macro rebuilt with some of its parts changed; the rest kept.
    private func replace(
        _ row: Int, name: String? = nil, target: String? = nil, arguments: String?? = nil, icon: String?? = nil,
        kind: MacroKind? = nil, folder: String?? = nil
    ) {
        let old = working[row]
        working[row] = Macro(
            name: name ?? old.name, target: target ?? old.target, arguments: arguments ?? old.arguments,
            icon: icon ?? old.icon, kind: kind ?? old.kind, folder: folder ?? old.folder)
    }

    func controlTextDidBeginEditing(_ notification: Notification) {
        typeAsTyped(notification)
    }

    /// Keeps the name to what survives the trip to the phone as the owner types, rather than letting the store cut
    /// a name they watched themselves type. Every field is written back to the list as it changes.
    /// Return in the search box searches, as typing does; it is not the alert's Save.
    func control(_ control: NSControl, textView: NSTextView, doCommandBy commandSelector: Selector) -> Bool {
        guard control === search, commandSelector == #selector(NSResponder.insertNewline(_:)) else { return false }
        find()
        return true
    }

    func controlTextDidChange(_ notification: Notification) {
        if notification.object as? NSSearchField === search {
            find()
            return
        }
        guard !filling, let row = selected else { return }
        while name.stringValue.utf8.count > MacroStore.maxNameBytes {
            name.stringValue = String(name.stringValue.dropLast())
        }
        updateNameCaption()
        let extra = arguments.stringValue.isEmpty ? nil : arguments.stringValue
        let own = icon.stringValue.isEmpty ? nil : icon.stringValue
        // A shortcut's keys come from the recorder, never from the hidden box.
        let typed = working[row].kind == .shortcut ? nil : target.stringValue
        replace(row, name: name.stringValue, target: typed, arguments: .some(extra), icon: .some(own))
        table.reloadData(forRowIndexes: IndexSet(integer: row), columnIndexes: IndexSet(integer: 0))
        ownIconButton.isEnabled = own != nil
    }

    /// The search selects the first macro whose name holds what is typed, ignoring case, so the list keeps its order
    /// while the owner jumps through a long one.
    private func find() {
        let query = search.stringValue
        guard !query.isEmpty,
            let found = working.firstIndex(where: { $0.name.range(of: query, options: .caseInsensitive) != nil })
        else { return }
        select(found)
        table.scrollRowToVisible(found)
    }

    /// A new kind starts with nothing to do: a path is not a combination, and neither is typed text.
    @objc private func kindChanged() {
        guard !filling, let row = selected else { return }
        let chosen = Self.kinds[max(0, kind.indexOfSelectedItem)]
        guard chosen != working[row].kind else { return }
        replace(row, target: "", arguments: .some(nil), kind: chosen)
        select(row)
    }

    @objc private func folderChanged() {
        guard !filling, let row = selected else { return }
        let index = folder.indexOfSelectedItem - 1
        replace(row, folder: .some(folders.indices.contains(index) ? folders[index].name : nil))
    }

    private func recorded(_ combination: String) {
        guard let row = selected, working[row].kind == .shortcut else { return }
        replace(row, target: combination)
    }

    @objc private func editFolders() {
        let editor = FolderEditor(folders: folders)
        guard let result = editor.run() else { return }
        // A renamed folder takes its macros with it; a deleted one lets them go.
        var renamed: [String: String] = [:]
        for entry in result where entry.old != nil {
            renamed[entry.old ?? ""] = entry.folder.name
        }
        folders = result.map { $0.folder }
        for row in working.indices {
            guard let old = working[row].folder else { continue }
            replace(row, folder: .some(renamed[old]))
        }
        refresh()
    }

    @objc private func add() {
        guard working.count < MacroStore.maxMacros else { return }
        working.append(Macro(name: "", target: ""))
        select(working.count - 1)
        // A field that has just been enabled cannot take focus in the same turn, so ask on the next one.
        DispatchQueue.main.async { [name] in
            name.window?.makeFirstResponder(name)
        }
    }

    @objc private func remove() {
        guard let row = selected else { return }
        working.remove(at: row)
        table.reloadData()
        if working.isEmpty {
            refresh()
        } else {
            select(min(row, working.count - 1))
        }
    }

    @objc private func moveUp() {
        move(by: -1)
    }

    @objc private func moveDown() {
        move(by: 1)
    }

    private func move(by step: Int) {
        guard let row = selected, working.indices.contains(row + step) else { return }
        working.swapAt(row, row + step)
        select(row + step)
    }

    @objc private func browse() {
        guard let target = selected.map({ working[$0] }), let path = choose(files: true, applications: true, types: [])
        else { return }
        // The macro that was selected when the panel opened, found again by value: a list that changed meanwhile
        // gets nothing written into whatever macro is selected now.
        guard let row = working.firstIndex(of: target) else { return }
        // A name left blank takes the app's name, so a browse alone gives a usable button.
        let fallback = working[row].name.isEmpty ? Self.label(for: path) : working[row].name
        replace(row, name: fallback, target: path)
        select(row)
    }

    @objc private func chooseIcon() {
        guard let target = selected.map({ working[$0] }),
            let path = choose(files: true, applications: false, types: [.image])
        else { return }
        guard let row = working.firstIndex(of: target) else { return }
        replace(row, icon: .some(path))
        select(row)
    }

    @objc private func useOwnIcon() {
        guard let row = selected else { return }
        replace(row, icon: .some(nil))
        select(row)
    }

    /// The default name for a browsed path: the file name without `.app` or any other extension, cut to the limit.
    private static func label(for path: String) -> String {
        var text = ((path as NSString).lastPathComponent as NSString).deletingPathExtension
        while text.utf8.count > MacroStore.maxNameBytes {
            text = String(text.dropLast())
        }
        return text
    }

    private func choose(files: Bool, applications: Bool, types: [UTType]) -> String? {
        let panel = NSOpenPanel()
        panel.canChooseFiles = files
        panel.canChooseDirectories = applications
        panel.allowsMultipleSelection = false
        if !types.isEmpty {
            panel.allowedContentTypes = types
        }
        if applications {
            panel.directoryURL = URL(fileURLWithPath: "/Applications")
        }
        guard panel.runModal() == .OK else { return nil }
        return panel.url?.path
    }
}

/// A box that records one key combination: click it, then press the keys. Control and Command are recorded as the
/// two keys they are, never one for the other. Only a combination `ShortcutKeys` can write is kept.
final class ShortcutRecorder: NSButton {
    var onRecord: ((String) -> Void)?
    var combination = "" {
        didSet { show() }
    }
    private var recording = false {
        didSet { show() }
    }

    override var acceptsFirstResponder: Bool { true }

    override func mouseDown(with event: NSEvent) {
        guard isEnabled else { return }
        window?.makeFirstResponder(self)
    }

    override func becomeFirstResponder() -> Bool {
        recording = true
        return true
    }

    override func resignFirstResponder() -> Bool {
        recording = false
        return true
    }

    /// Return, Escape and Command combinations reach a window as key equivalents first; while recording they are
    /// the owner's keys, not the alert's buttons.
    override func performKeyEquivalent(with event: NSEvent) -> Bool {
        guard recording, event.type == .keyDown else { return super.performKeyEquivalent(with: event) }
        record(event)
        return true
    }

    override func keyDown(with event: NSEvent) {
        guard recording else {
            super.keyDown(with: event)
            return
        }
        record(event)
    }

    private func record(_ event: NSEvent) {
        // By the character the key types here, so a German Z is recorded as Z.
        let place = CurrentLayout.shared.layout.usPlace(of: event.keyCode)
        guard let code = KeyMap.windowsCode(forMac: place), !ShortcutKeys.isModifier(code) else { return }
        let flags = event.modifierFlags
        let held: [(flag: NSEvent.ModifierFlags, code: UInt16)] = [
            (.control, 0x11), (.option, 0x12), (.shift, 0x10), (.command, 0x5B),
        ]
        let chord = held.filter { flags.contains($0.flag) }.map { $0.code } + [code]
        let text = ShortcutKeys.format(chord, cmdName: ShortcutKeys.cmd)
        guard ShortcutKeys.parse(text) != nil else { return }
        combination = text
        onRecord?(text)
        // Recording ends with the chord, so the box shows it; a click records again.
        window?.makeFirstResponder(nil)
    }

    private func show() {
        title = recording || combination.isEmpty ? tr("Macro_ShortcutPrompt", "Press the keys") : combination
    }
}

/// The macro folders, edited in their own small window: add, rename, delete, and whether each is a scene that can
/// close the other scenes' apps. Answers the edited list with each folder's name before, nil for a new one, so the
/// macro editor can carry its macros along a rename.
private final class FolderEditor: NSObject, NSTextFieldDelegate, NSTableViewDataSource, NSTableViewDelegate {
    private var entries: [(old: String?, folder: MacroFolder)]

    private let table = NSTableView()
    private let name = NSTextField()
    private let scene = NSButton(checkboxWithTitle: tr("Macro_FolderScene", "Scene"), target: nil, action: nil)
    private let closeOthers = NSButton(
        checkboxWithTitle: tr("Macro_FolderCloseOthers", "Close the other scenes’ apps"), target: nil, action: nil)
    private let addButton = NSButton(title: tr("Macro_AddFolder", "Add folder"), target: nil, action: nil)
    private let deleteButton = NSButton(title: tr("Macro_DeleteFolder", "Delete folder"), target: nil, action: nil)
    private var filling = false

    init(folders: [MacroFolder]) {
        entries = folders.map { (old: $0.name, folder: $0) }
        super.init()
    }

    func run() -> [(old: String?, folder: MacroFolder)]? {
        let alert = NSAlert()
        alert.messageText = tr("Macro_FoldersTitle", "Folders")
        alert.accessoryView = makeBody()
        alert.addButton(withTitle: tr("Common_Save", "Save"))
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        let answer = alert.runModal()
        alert.window.orderOut(nil)
        return answer == .alertFirstButtonReturn ? entries : nil
    }

    private func makeBody() -> NSView {
        let column = NSTableColumn(identifier: NSUserInterfaceItemIdentifier("folder"))
        column.width = 160
        column.isEditable = false
        table.addTableColumn(column)
        table.headerView = nil
        table.dataSource = self
        table.delegate = self
        let scroll = NSScrollView()
        scroll.documentView = table
        scroll.hasVerticalScroller = true
        scroll.borderType = .bezelBorder
        scroll.translatesAutoresizingMaskIntoConstraints = false
        scroll.widthAnchor.constraint(equalToConstant: 170).isActive = true
        scroll.heightAnchor.constraint(equalToConstant: 160).isActive = true

        name.delegate = self
        name.setAccessibilityLabel(tr("Macro_FolderName", "Folder name"))
        name.translatesAutoresizingMaskIntoConstraints = false
        name.widthAnchor.constraint(equalToConstant: 220).isActive = true
        for (button, action) in [
            (scene, #selector(sceneChanged)), (closeOthers, #selector(sceneChanged)), (addButton, #selector(add)),
            (deleteButton, #selector(deleteFolder)),
        ] {
            button.target = self
            button.action = action
        }

        let caption = NSTextField(labelWithString: tr("Macro_FolderName", "Folder name"))
        caption.font = .systemFont(ofSize: NSFont.smallSystemFontSize)
        caption.textColor = .secondaryLabelColor
        let listColumn = NSStackView(views: [scroll, addButton, deleteButton])
        listColumn.orientation = .vertical
        listColumn.alignment = .leading
        listColumn.spacing = 8
        let fieldColumn = NSStackView(views: [caption, name, scene, closeOthers])
        fieldColumn.orientation = .vertical
        fieldColumn.alignment = .leading
        fieldColumn.spacing = 6
        let body = NSStackView(views: [listColumn, fieldColumn])
        body.orientation = .horizontal
        body.alignment = .top
        body.spacing = 16
        refresh()
        body.setFrameSize(NSSize(width: 420, height: body.fittingSize.height))
        return body
    }

    private var selected: Int? {
        let row = table.selectedRow
        return entries.indices.contains(row) ? row : nil
    }

    private func select(_ row: Int) {
        table.reloadData()
        table.selectRowIndexes(IndexSet(integer: row), byExtendingSelection: false)
        refresh()
    }

    private func refresh() {
        filling = true
        let folder = selected.map { entries[$0].folder }
        name.stringValue = folder?.name ?? ""
        scene.state = folder?.scene == true ? .on : .off
        closeOthers.state = folder?.closeOthers == true ? .on : .off
        filling = false
        name.isEnabled = folder != nil
        scene.isEnabled = folder != nil
        closeOthers.isEnabled = folder?.scene == true
        deleteButton.isEnabled = folder != nil
        addButton.isEnabled = entries.count < MacroStore.maxFolders
    }

    func numberOfRows(in tableView: NSTableView) -> Int {
        entries.count
    }

    func tableView(_ tableView: NSTableView, objectValueFor tableColumn: NSTableColumn?, row: Int) -> Any? {
        let folder = entries[row].folder
        return folder.scene ? folder.name + " ▶" : folder.name
    }

    func tableViewSelectionDidChange(_ notification: Notification) {
        refresh()
    }

    private func update(_ row: Int, name: String? = nil, scene: Bool? = nil, closeOthers: Bool? = nil) {
        let old = entries[row].folder
        let isScene = scene ?? old.scene
        entries[row].folder = MacroFolder(
            name: name ?? old.name, scene: isScene, closeOthers: isScene && (closeOthers ?? old.closeOthers))
    }

    func controlTextDidBeginEditing(_ notification: Notification) {
        typeAsTyped(notification)
    }

    func controlTextDidChange(_ notification: Notification) {
        guard !filling, let row = selected else { return }
        while name.stringValue.utf8.count > MacroStore.maxNameBytes {
            name.stringValue = String(name.stringValue.dropLast())
        }
        update(row, name: name.stringValue)
        table.reloadData(forRowIndexes: IndexSet(integer: row), columnIndexes: IndexSet(integer: 0))
    }

    @objc private func sceneChanged() {
        guard !filling, let row = selected else { return }
        update(row, scene: scene.state == .on, closeOthers: closeOthers.state == .on)
        select(row)
    }

    @objc private func add() {
        guard entries.count < MacroStore.maxFolders else { return }
        let base = tr("Macro_NewFolder", "New folder")
        var candidate = base
        var number = 2
        while entries.contains(where: { $0.folder.name.caseInsensitiveCompare(candidate) == .orderedSame }) {
            candidate = "\(base) \(number)"
            number += 1
        }
        entries.append((old: nil, folder: MacroFolder(name: candidate)))
        select(entries.count - 1)
        DispatchQueue.main.async { [name] in
            name.window?.makeFirstResponder(name)
        }
    }

    @objc private func deleteFolder() {
        guard let row = selected else { return }
        entries.remove(at: row)
        table.reloadData()
        if entries.isEmpty {
            refresh()
        } else {
            select(min(row, entries.count - 1))
        }
    }
}

/// Names, paths, arguments and text to type are taken exactly as typed: macOS's automatic correction, text
/// replacement and smart quotes would rewrite them without saying so, and a curled quote breaks a command.
private func typeAsTyped(_ notification: Notification) {
    guard let editor = notification.userInfo?["NSFieldEditor"] as? NSTextView else { return }
    editor.isAutomaticSpellingCorrectionEnabled = false
    editor.isAutomaticTextReplacementEnabled = false
    editor.isAutomaticQuoteSubstitutionEnabled = false
    editor.isAutomaticDashSubstitutionEnabled = false
}
