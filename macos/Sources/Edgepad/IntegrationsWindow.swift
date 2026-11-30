import AppKit
import EdgepadCore

/// What the Integrations window needs from the rest of the app, filled by `MacDashboard`: the settings, and who to tell
/// that a switch moved.
struct IntegrationsHooks {
    let settings: IntegrationSettings
    /// An integration (an `IntegrationSettings` key) was switched on or off, or its settings changed.
    let switched: (String, Bool) -> Void
}

/// The Integrations window: system stats, off until the owner turns it on, the twin of the Windows and Linux windows.
/// The AI tools live in `DevelopersWindow`. The switch writes `IntegrationSettings` at once. No network call is made
/// from here. Non-modal. Main thread only.
final class IntegrationsWindow: NSObject, NSWindowDelegate {
    private static let width: CGFloat = 480

    private let hooks: IntegrationsHooks
    private var window: NSWindow?
    private let stats = NSButton(checkboxWithTitle: "", target: nil, action: nil)

    init(hooks: IntegrationsHooks) {
        self.hooks = hooks
        super.init()
    }

    /// Shows the window, or brings it to the front when it is open already.
    func show() {
        if window == nil {
            window = makeWindow()
        }
        NSApp.activate(ignoringOtherApps: true)
        window?.makeKeyAndOrderFront(nil)
        refresh()
    }

    /// Closes the window if it is open.
    func close() {
        window?.close()
    }

    func windowWillClose(_ notification: Notification) {
        window = nil
    }

    // ---- building

    private func makeWindow() -> NSWindow {
        stats.title = tr("Integrations_Stats", "Show system stats on the phone")
        stats.target = self
        stats.action = #selector(statsChanged)

        let close = NSButton(title: tr("Common_Close", "Close"), target: self, action: #selector(closePressed))
        close.keyEquivalent = "\r"
        let intro = NSTextField(
            wrappingLabelWithString: tr("Integrations_Intro", "Everything here is off until you turn it on."))
        let stack = NSStackView(views: [intro, stats, close])
        stack.orientation = .vertical
        stack.alignment = .leading
        stack.spacing = 10
        stack.edgeInsets = NSEdgeInsets(top: 20, left: 20, bottom: 20, right: 20)
        stack.setCustomSpacing(18, after: stats)

        let window = NSWindow(
            contentRect: NSRect(x: 0, y: 0, width: Self.width + 40, height: 300), styleMask: [.titled, .closable],
            backing: .buffered, defer: false)
        window.title = tr("Integrations_Title", "Integrations")
        window.isReleasedWhenClosed = false
        window.delegate = self
        window.contentView = stack
        window.center()
        return window
    }

    // ---- showing

    func refresh() {
        let settings = hooks.settings
        stats.state = settings.flag(IntegrationSettings.stats) ? .on : .off
        window?.contentView?.layoutSubtreeIfNeeded()
    }

    // ---- switches

    @objc private func statsChanged() {
        let on = stats.state == .on
        hooks.settings.setFlag(IntegrationSettings.stats, on)
        hooks.switched(IntegrationSettings.stats, on)
    }

    @objc private func closePressed() {
        window?.performClose(nil)
    }
}
