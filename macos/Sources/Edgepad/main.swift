import AppKit
import EdgepadCore

// A Claude Code or Codex hook runs this executable as `--hook <agent> <kind>`: answered and gone before anything of the
// app starts (no single-instance check, no menu bar item, no window), and always with exit code 0.
let launchArguments = Array(CommandLine.arguments.dropFirst())
if HookClient.isHook(launchArguments) {
    exit(HookClient.runConsole(launchArguments))
}

let delegate = AppDelegate()
let application = NSApplication.shared
application.delegate = delegate
application.setActivationPolicy(.accessory)

// UX-15: a menu bar app has no main menu unless it makes one, and Cmd+X, C, V, A and Z reach a text field only as a
// menu's key equivalents (Apple, Cocoa Event Handling Guide, "Key equivalents"). An accessory app's main menu is never
// on screen, so its titles are not translated.
let editMenu = NSMenu(title: "Edit")
editMenu.addItem(withTitle: "Undo", action: Selector(("undo:")), keyEquivalent: "z")
editMenu.addItem(withTitle: "Redo", action: Selector(("redo:")), keyEquivalent: "Z")
editMenu.addItem(withTitle: "Cut", action: #selector(NSText.cut(_:)), keyEquivalent: "x")
editMenu.addItem(withTitle: "Copy", action: #selector(NSText.copy(_:)), keyEquivalent: "c")
editMenu.addItem(withTitle: "Paste", action: #selector(NSText.paste(_:)), keyEquivalent: "v")
editMenu.addItem(withTitle: "Select All", action: #selector(NSText.selectAll(_:)), keyEquivalent: "a")
let editItem = NSMenuItem()
editItem.submenu = editMenu
let mainMenu = NSMenu()
mainMenu.addItem(editItem)
application.mainMenu = mainMenu
application.run()
