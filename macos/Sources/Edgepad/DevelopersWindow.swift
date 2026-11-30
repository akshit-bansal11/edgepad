import AppKit
import EdgepadCore

/// What the For developers window needs from the rest of the app, filled by `MacDashboard`.
struct DevelopersHooks {
    let settings: IntegrationSettings
    /// An AI tool's state from the saved switch.
    let status: (String) -> PluginState
    /// UTC minutes of the last hook message from the tool, -1 for never.
    let lastHeard: (String) -> Int64
    let connect: (String) async -> PluginResult
    let disconnect: (String) async -> PluginResult
    /// The installers' `ensureCurrent`, which also says when Codex must trust Edgepad again.
    let ensureCurrent: () async -> [(agent: String, state: PluginState)]
    /// Developer mode on or off.
    let setDeveloper: (Bool) -> Void
    /// An AI tool was switched on or off (an `IntegrationSettings` key).
    let switched: (String, Bool) -> Void
}

/// The For developers window: the Developer mode switch, then the AI tools, one row each, built from `DevProviders`
/// (no screen keeps a tool list of its own). A row is a logo, a name, one status line and one button; "How to connect"
/// opens that row's steps under it. The twin of the Windows window. Non-modal. Main thread only.
final class DevelopersWindow: NSObject, NSWindowDelegate {
    private static let width: CGFloat = 480
    private static let pad: CGFloat = 24

    private let hooks: DevelopersHooks
    private var window: NSWindow?
    private var rows: [DevRowControl] = []
    private let heading = NSTextField(labelWithString: tr("Integrations_ForDevelopers", "For developers"))
    private let subtitle = NSTextField(
        wrappingLabelWithString: tr("Dev_Subtitle", "Connect your AI tools to see them on your phone."))
    private let hint = NSTextField(
        wrappingLabelWithString: tr("Dev_NeedDeveloper", "Turn on Developer mode to use these."))
    private let developerSwitch = NSButton(
        checkboxWithTitle: tr("Menu_DeveloperMode", "Developer mode"), target: nil, action: nil)
    private let aiHeading = NSTextField(labelWithString: "")
    private let closeButton = NSButton(title: tr("Common_Close", "Close"), target: nil, action: nil)
    private var stack = NSStackView()

    // Per AI tool: what the last Connect, Disconnect or re-stamp said, and what the row shows beyond its status line.
    private var problem: [String: PluginState] = [:]
    private var manual: [String: [String]] = [:]
    private var restart: Set<String> = []
    private var busy: Set<String> = []
    private var expanded: Set<String> = []

    init(hooks: DevelopersHooks) {
        self.hooks = hooks
        super.init()
    }

    /// Shows the window, or brings it to the front when it is open already.
    func show() {
        let first = window == nil
        if first {
            window = makeWindow()
        }
        NSApp.activate(ignoringOtherApps: true)
        refresh()
        if first {
            reveal()
        }
        window?.makeKeyAndOrderFront(nil)
        let ensureCurrent = hooks.ensureCurrent
        Task { @MainActor [weak self] in
            for notice in await ensureCurrent() {
                if notice.state == .restartSessions {
                    self?.restart.insert(notice.agent)
                } else if notice.state != .awaitingTrust {
                    self?.problem[notice.agent] = notice.state
                }
            }
            self?.refresh()
        }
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
        rows = DevProviders.of(.ai).map { DevRowControl(provider: $0, owner: self) }
        heading.font = .boldSystemFont(ofSize: 18)
        developerSwitch.target = self
        developerSwitch.action = #selector(developerChanged)
        developerSwitch.setAccessibilityLabel(tr("Menu_DeveloperMode", "Developer mode"))
        subtitle.textColor = .secondaryLabelColor
        hint.font = .boldSystemFont(ofSize: NSFont.systemFontSize)
        for label in [subtitle, hint] {
            label.preferredMaxLayoutWidth = Self.width - Self.pad * 2
        }
        aiHeading.font = .boldSystemFont(ofSize: NSFont.smallSystemFontSize)
        aiHeading.textColor = .secondaryLabelColor
        aiHeading.stringValue = tr("Dev_SectionAi", "AI tools").uppercased()
        closeButton.target = self
        closeButton.action = #selector(closePressed)
        // Escape closes the window.
        closeButton.keyEquivalent = "\u{1b}"

        let top = NSStackView(views: [heading, developerSwitch])
        top.orientation = .horizontal
        top.distribution = .fill
        heading.setContentHuggingPriority(.defaultLow, for: .horizontal)
        var views: [NSView] = [top, subtitle, hint, aiHeading]
        for row in rows {
            views.append(row.view)
        }
        views.append(closeButton)
        stack = NSStackView()
        stack.setViews(views, in: .top)
        stack.orientation = .vertical
        stack.alignment = .leading
        stack.spacing = 10
        stack.edgeInsets = NSEdgeInsets(top: Self.pad, left: Self.pad, bottom: Self.pad, right: Self.pad)
        stack.setCustomSpacing(18, after: hint)
        stack.setCustomSpacing(18, after: closeButton)
        stack.translatesAutoresizingMaskIntoConstraints = false
        top.translatesAutoresizingMaskIntoConstraints = false
        top.widthAnchor.constraint(equalToConstant: Self.width - Self.pad * 2).isActive = true

        let scroll = NSScrollView()
        scroll.hasVerticalScroller = true
        scroll.drawsBackground = false
        scroll.documentView = stack
        let clip = scroll.contentView
        NSLayoutConstraint.activate([
            stack.topAnchor.constraint(equalTo: clip.topAnchor),
            stack.leadingAnchor.constraint(equalTo: clip.leadingAnchor),
            stack.widthAnchor.constraint(equalToConstant: Self.width),
        ])

        let window = NSWindow(
            contentRect: NSRect(x: 0, y: 0, width: Self.width, height: 600), styleMask: [.titled, .closable],
            backing: .buffered, defer: false)
        window.title = tr("Integrations_ForDevelopers", "For developers")
        window.isReleasedWhenClosed = false
        window.delegate = self
        window.contentView = scroll
        window.center()
        return window
    }

    // The window fades in over the reveal time; with Reduce Motion it appears at once.
    private func reveal() {
        guard let window, !Motion.reduce else { return }
        window.alphaValue = 0
        NSAnimationContext.runAnimationGroup { context in
            context.duration = Motion.reveal
            window.animator().alphaValue = 1
        }
    }

    // ---- showing

    /// Reads every row again: the settings and the tools' states. Called after any change, and by the dashboard when a
    /// hook was heard or developer mode moved.
    func refresh() {
        guard window != nil else { return }
        let settings = hooks.settings
        let developerOn = settings.flag(IntegrationSettings.developer)
        developerSwitch.state = developerOn ? .on : .off
        hint.isHidden = developerOn
        for row in rows {
            show(row, developerOn: developerOn)
        }
        fit()
    }

    private func show(_ row: DevRowControl, developerOn: Bool) {
        let provider = row.provider
        let id = provider.id
        var input = DevRowInput()
        input.developerOn = developerOn
        input.connected = hooks.settings.flag(id)
        input.busy = busy.contains(id)
        input.agent = problem[id] ?? hooks.status(id)
        let model = DevRowModel.view(provider, input)
        row.steps.stringValue = model.canHowTo && expanded.contains(id) ? Self.steps(id) : ""
        row.extra.stringValue = notes(id, busy: input.busy).joined(separator: "\n")
        row.show(
            model, text: lineText(model.line, provider), button: model.button.map(Self.title) ?? "",
            howTo: tr("Dev_HowTo", "How to connect"), open: expanded.contains(id), developerOn: developerOn)
        let commands = input.busy ? [] : manual[id] ?? []
        row.setCommands(commands, enabled: developerOn)
    }

    // Sizes the window to its rows, up to the screen's height; past that it scrolls.
    private func fit() {
        guard let window else { return }
        stack.layoutSubtreeIfNeeded()
        let room = (window.screen ?? NSScreen.main)?.visibleFrame.height ?? 800
        let height = min(stack.fittingSize.height, room - 80)
        window.setContentSize(NSSize(width: Self.width, height: max(height, 200)))
    }

    private func lineText(_ line: DevLine, _ provider: DevProvider) -> String {
        switch line {
        case .working: return tr("Integrations_Working", "Working…")
        case .agent(let state): return agentText(state, provider)
        }
    }

    private func agentText(_ state: PluginState, _ provider: DevProvider) -> String {
        switch state {
        case .cliNotFound: return tr("Integrations_NotFound", "%1$@ was not found on this computer", provider.name)
        case .updateCodex: return tr("Integrations_UpdateCodex", "Update Codex to version 0.159 or newer.")
        case .manualSteps:
            return tr(
                "Integrations_RunYourself", "Edgepad could not run this for you. Run these commands in a terminal:")
        case .awaitingTrust: return tr("Integrations_WaitingTrust", "Waiting for Codex to trust the plugin…")
        case .connected, .restartSessions:
            return tr(
                "Integrations_Connected", "Connected · last heard %1$@", heard(hooks.lastHeard(provider.id)))
        default: return tr("Integrations_NotConnected", "Not connected")
        }
    }

    // What an AI row says under its status line: the Codex trust step, or a restart.
    private func notes(_ id: String, busy: Bool) -> [String] {
        guard !busy else { return [] }
        var notes: [String] = []
        if (problem[id] ?? hooks.status(id)) == .awaitingTrust {
            notes.append(tr("Integrations_TrustCodex", "In Codex, open /hooks and trust Edgepad."))
        }
        if restart.contains(id) && hooks.settings.flag(id) {
            notes.append(
                tr("Integrations_Restart", "Restart open sessions, or run /reload-plugins in Claude Code."))
        }
        if (problem[id] ?? hooks.status(id)) == .manualSteps, let commands = manual[id], !commands.isEmpty {
            notes.append(commands.joined(separator: "\n"))
        }
        return notes
    }

    static func title(_ action: DevAction) -> String {
        switch action {
        case .connect: return tr("Integrations_Connect", "Connect")
        case .disconnect: return tr("Integrations_Disconnect", "Disconnect")
        }
    }

    /// The setup steps a provider's "How to connect" opens.
    static func steps(_ id: String) -> String {
        switch id {
        case "claude":
            return tr(
                "Integrations_ClaudeSteps",
                "1. Install Claude Code on this computer if you have not: claude.com/claude-code\n"
                    + "2. Click Connect. Edgepad adds its plugin to Claude Code.\n"
                    + "3. Restart open Claude Code sessions, or type /reload-plugins in them.\n"
                    + "4. On your phone, open Controls > AI.")
        case "codex":
            return tr(
                "Integrations_CodexSteps",
                "1. Install Codex on this computer if you have not: developers.openai.com/codex\n"
                    + "2. Click Connect. Edgepad adds its plugin to Codex.\n"
                    + "3. In Codex, type /hooks and trust Edgepad. In the Codex app: Settings > Hooks > Review hooks.\n"
                    + "4. On your phone, open Controls > AI. It appears once Codex sends its first event.")
        case "gemini":
            return tr(
                "Dev_GeminiSteps",
                "1. Install Gemini CLI on this computer if you have not.\n"
                    + "2. Click Connect. Edgepad adds its hooks to your Gemini CLI settings.\n"
                    + "3. Restart open Gemini CLI sessions.")
        case "opencode":
            return tr(
                "Dev_OpenCodeSteps",
                "1. Install OpenCode on this computer if you have not.\n"
                    + "2. Click Connect. Edgepad adds its plugin to the OpenCode plugins folder.\n"
                    + "3. Restart open OpenCode sessions.")
        default: return ""
        }
    }

    /// "14:05" today, "8 Nov" before, "never" when nothing was heard.
    private func heard(_ minutes: Int64) -> String {
        guard minutes >= 0 else { return tr("Integrations_Never", "never") }
        let date = Date(timeIntervalSince1970: TimeInterval(minutes) * 60)
        let formatter = DateFormatter()
        if Calendar.current.isDateInToday(date) {
            formatter.timeStyle = .short
            formatter.dateStyle = .none
        } else {
            formatter.setLocalizedDateFormatFromTemplate("d MMM")
        }
        return formatter.string(from: date)
    }

    // ---- actions, called by the rows

    @objc private func developerChanged() {
        hooks.setDeveloper(developerSwitch.state == .on)
        refresh()
    }

    @objc private func closePressed() {
        window?.performClose(nil)
    }

    func toggleSteps(_ id: String) {
        if expanded.contains(id) {
            expanded.remove(id)
        } else {
            expanded.insert(id)
        }
        refresh()
    }

    func pressed(_ provider: DevProvider) {
        run(provider.id)
    }

    func copy(_ text: String) {
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(text, forType: .string)
    }

    // ---- AI tools

    /// Connect or Disconnect, whichever the row offers; the row says "Working..." until it is done.
    private func run(_ id: String) {
        guard !busy.contains(id) else { return }
        let connecting = !hooks.settings.flag(id)
        busy.insert(id)
        refresh()
        let hooks = hooks
        Task { @MainActor [weak self] in
            let result: PluginResult
            if connecting {
                result = await hooks.connect(id)
            } else {
                result = await hooks.disconnect(id)
            }
            guard let self else { return }
            self.busy.remove(id)
            self.manual[id] = result.state == .manualSteps ? result.commands : []
            if connecting && result.state == .connected && id != AgentToken.codex.rawValue {
                self.restart.insert(id)
            } else {
                self.restart.remove(id)
            }
            switch result.state {
            case .connected, .awaitingTrust, .notConnected: self.problem[id] = nil
            default: self.problem[id] = result.state
            }
            hooks.switched(id, hooks.settings.flag(id))
            self.refresh()
        }
    }
}

/// One provider's controls: logo, name, status line with its dot, the How to connect link, one button, then (under it,
/// indented) the steps, notes and Copy.
final class DevRowControl: NSObject {
    let provider: DevProvider
    let view = NSStackView()
    let steps = NSTextField(wrappingLabelWithString: "")
    let extra = NSTextField(wrappingLabelWithString: "")

    private weak var owner: DevelopersWindow?
    private let dot = DotView()
    private let name = NSTextField(labelWithString: "")
    private let status = NSTextField(wrappingLabelWithString: "")
    private let howTo = NSButton(title: "", target: nil, action: nil)
    private let button = NSButton(title: "", target: nil, action: nil)
    private let copyCommands = NSButton(title: tr("Integrations_Copy", "Copy"), target: nil, action: nil)
    private var commands: [String] = []
    private let detail = NSStackView()

    init(provider: DevProvider, owner: DevelopersWindow) {
        self.provider = provider
        self.owner = owner
        super.init()
        build()
    }

    private func build() {
        let wide: CGFloat = 480 - 48
        let logo = LogoTile(provider: provider)
        name.stringValue = provider.name
        name.font = .boldSystemFont(ofSize: 14)
        status.font = .systemFont(ofSize: 12)
        status.textColor = .secondaryLabelColor
        status.preferredMaxLayoutWidth = 230
        howTo.isBordered = false
        howTo.font = .systemFont(ofSize: 12)
        howTo.contentTintColor = .linkColor
        howTo.target = self
        howTo.action = #selector(howToPressed)
        button.bezelStyle = .rounded
        button.target = self
        button.action = #selector(buttonPressed)
        button.setAccessibilityHelp(provider.name)
        howTo.setAccessibilityHelp(provider.name)
        dot.setAccessibilityElement(false)

        let line = NSStackView(views: [dot, status, howTo])
        line.orientation = .horizontal
        line.spacing = 6
        line.alignment = .centerY
        let info = NSStackView(views: [name, line])
        info.orientation = .vertical
        info.alignment = .leading
        info.spacing = 2
        info.setContentHuggingPriority(.defaultLow, for: .horizontal)
        button.setContentHuggingPriority(.required, for: .horizontal)
        let head = NSStackView(views: [logo, info, button])
        head.orientation = .horizontal
        head.alignment = .centerY
        head.spacing = 12
        head.translatesAutoresizingMaskIntoConstraints = false
        head.widthAnchor.constraint(equalToConstant: wide).isActive = true

        let detailWidth = wide - 44
        steps.textColor = .secondaryLabelColor
        for label in [steps, extra] {
            label.preferredMaxLayoutWidth = detailWidth
        }
        steps.stringValue = ""
        copyCommands.target = self
        copyCommands.action = #selector(copyPressed)
        detail.setViews([steps, extra, copyCommands], in: .top)
        detail.orientation = .vertical
        detail.alignment = .leading
        detail.spacing = 8
        detail.edgeInsets = NSEdgeInsets(top: 0, left: 44, bottom: 0, right: 0)

        view.setViews([head, detail], in: .top)
        view.orientation = .vertical
        view.alignment = .leading
        view.spacing = 8
        view.setAccessibilityLabel(provider.name)
        view.setAccessibilityRole(.group)
        steps.isHidden = true
        extra.isHidden = true
        copyCommands.isHidden = true
    }

    // ---- updating

    func show(
        _ row: DevRowView, text: String, button title: String, howTo howToTitle: String, open: Bool,
        developerOn: Bool
    ) {
        status.stringValue = text
        status.textColor = row.calm ? .secondaryLabelColor : .labelColor
        dot.isHidden = !row.dot
        button.isHidden = row.button == nil
        button.title = title
        button.isEnabled = row.buttonEnabled
        howTo.isHidden = !row.canHowTo
        let rtl = NSApp.userInterfaceLayoutDirection == .rightToLeft
        // The arrow: down when the steps are open, else pointing along the reading direction.
        howTo.title = howToTitle + " " + (open ? "\u{2304}" : rtl ? "\u{2039}" : "\u{203A}")
        howTo.setAccessibilityLabel(howToTitle)
        howTo.setAccessibilityExpanded(open)
        howTo.isEnabled = developerOn
        steps.isHidden = steps.stringValue.isEmpty
        extra.isHidden = extra.stringValue.isEmpty
        view.setAccessibilityValue(text)
    }

    func setCommands(_ commands: [String], enabled: Bool) {
        self.commands = commands
        copyCommands.isHidden = commands.isEmpty
        copyCommands.isEnabled = enabled
    }

    // ---- events

    @objc private func buttonPressed() { owner?.pressed(provider) }
    @objc private func howToPressed() { owner?.toggleSteps(provider.id) }
    @objc private func copyPressed() { owner?.copy(commands.joined(separator: "\n")) }
}

/// The green dot before a connected status line.
private final class DotView: NSView {
    override var intrinsicContentSize: NSSize { NSSize(width: 8, height: 8) }

    override func draw(_ dirtyRect: NSRect) {
        NSColor.systemGreen.setFill()
        NSBezierPath(ovalIn: bounds).fill()
    }
}

/// A provider's logo in a 32 pt rounded tile: a tile in the provider's brand colour with its first letter.
private final class LogoTile: NSView {
    private let provider: DevProvider

    init(provider: DevProvider) {
        self.provider = provider
        super.init(frame: NSRect(x: 0, y: 0, width: 32, height: 32))
        setAccessibilityLabel(provider.name)
        setAccessibilityRole(.image)
    }

    required init?(coder: NSCoder) {
        nil
    }

    override var intrinsicContentSize: NSSize { NSSize(width: 32, height: 32) }

    override func draw(_ dirtyRect: NSRect) {
        let tile = NSBezierPath(roundedRect: bounds, xRadius: 8, yRadius: 8)
        Self.brand(provider.logoId).setFill()
        tile.fill()
        let letter = NSAttributedString(
            string: String(provider.name.prefix(1)).uppercased(),
            attributes: [.font: NSFont.boldSystemFont(ofSize: 16), .foregroundColor: NSColor.white])
        let size = letter.size()
        letter.draw(at: NSPoint(x: (bounds.width - size.width) / 2, y: (bounds.height - size.height) / 2))
    }

    private static func brand(_ logoId: String) -> NSColor {
        func rgb(_ r: Int, _ g: Int, _ b: Int) -> NSColor {
            NSColor(srgbRed: CGFloat(r) / 255, green: CGFloat(g) / 255, blue: CGFloat(b) / 255, alpha: 1)
        }
        switch logoId {
        case "claude": return rgb(0xD9, 0x77, 0x57)
        case "openai": return rgb(0x10, 0xA3, 0x7F)
        case "gemini": return rgb(0x42, 0x85, 0xF4)
        case "opencode": return rgb(0x4B, 0x4B, 0x4B)
        default: return .controlAccentColor
        }
    }
}
