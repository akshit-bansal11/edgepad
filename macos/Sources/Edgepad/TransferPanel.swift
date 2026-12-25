import AppKit
import EdgepadCore

/// The Mac's card for a file moving to or from the phone: bottom-right of the main screen, never takes focus, with
/// the app mark, "Sending to Pixel", the file, its place in the batch and the speed, a 4 pt bar, and Pause or Resume,
/// Stop and Close. Close only hides it, the transfer goes on, and the menu's Transfers row brings it back. It
/// replaces the menu's status line for transfers; the result of a file stays on it for a few seconds, then it goes,
/// except a failed one, which stays until Close or the next transfer.
/// Reduce Motion keeps the fade (nothing here ever slides) and shortens it.
final class TransferPanel: NSObject {
    private static let width: CGFloat = 380
    /// The panel's size before there is anything to say; `resize` fits it to the text.
    private static let height: CGFloat = 72
    /// From the text's leading edge (14 + the 18 pt mark + 10) to the trailing padding.
    private static let textWidth: CGFloat = width - 42 - 8
    /// Three 28 pt buttons, their gaps and the space before them.
    private static let buttonsWidth: CGFloat = 96
    private static let margin: CGFloat = 16
    /// A file that ended is waited on this long before the card says so, so the next file of a batch replaces it
    /// without a flash.
    private static let settleSeconds: TimeInterval = 0.3
    private static let lingerSeconds: TimeInterval = 3
    private static let renderEvery: TimeInterval = 0.25

    /// Pause, resume and stop, told whether this Mac is the sender. Set by the app once it has a host.
    var onPause: (Bool) -> Bool = { _ in false }
    var onResume: (Bool) -> Bool = { _ in false }
    var onStop: (Bool) -> Void = { _ in }

    /// Whether a file is in flight, for the menu's Transfers row.
    var running: Bool { model.running }

    private var model = TransferPanelModel()
    private var phone = ""
    private var result: String?
    private var resultFailed = false
    private var resultName = ""
    private var failure = BatchFailure()
    private let words = NSStackView()
    private let line2 = NSStackView()
    /// What "Open folder" shows for the last receive.
    var received: OpenTarget?
    private let openButton = NSButton()
    private static let lingerWithOpenSeconds: TimeInterval = 8

    /// A sent file has no folder to show: it would be the one it came from.
    private var target: OpenTarget? { model.sending ? nil : received }
    /// The owner pressed Close; the card stays away until the batch is over or the menu asks for it.
    private var dismissed = false
    /// The owner asked for the card from the menu, so it shows with the switch off too.
    private var revealed = false
    private var stopPress = StopPress()
    /// Moves on with every tick and every result, so a timer armed for an earlier state cannot act on a later one.
    private var token = 0
    private var lastRender: TimeInterval = 0

    private let panel: NSPanel
    private let title = NSTextField(labelWithString: "")
    private let detail = NSTextField(labelWithString: "")
    private let bar = TransferBar()
    private let pauseButton = NSButton()
    private let stopButton = NSButton()
    private let closeButton = NSButton()

    override init() {
        panel = NSPanel(
            contentRect: NSRect(x: 0, y: 0, width: Self.width, height: Self.height),
            styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: false)
        super.init()
        panel.isFloatingPanel = true
        panel.level = .floating
        panel.hidesOnDeactivate = false
        panel.isReleasedWhenClosed = false
        panel.backgroundColor = .clear
        panel.isOpaque = false
        panel.hasShadow = true
        panel.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary]
        panel.contentView = buildContent()
    }

    // MARK: Fed by the session

    /// `count` more files are on their way to the phone.
    /// Files asked of the sender and not answered yet; at none, the send's batch is over.
    private var unanswered = 0

    /// `count` files were handed to the sender.
    func queued(_ count: Int) {
        unanswered += count
    }

    /// The sender answered for one of them, however it ended.
    func answered() {
        unanswered -= 1
        if unanswered <= 0 {
            unanswered = 0
            model.batchOver()
        }
    }

    func expect(files count: Int, bytes: UInt64 = 0, folder: String = "") {
        model.expect(files: count, bytes: bytes, folder: folder)
    }

    /// The phone promised a folder.
    func announced(files count: Int, bytes: UInt64, folder: String) {
        model.announced(files: count, bytes: bytes, folder: folder)
    }

    /// The phone's link ended: what was promised or queued on it is not coming.
    func linkEnded() {
        unanswered = 0
        model.batchOver()
    }

    private var stallWatched = false

    /// One tick from the sender or receiver; `active` false is the file ending.
    func progress(sending: Bool, phone: String, name: String, done: UInt64, size: UInt64, active: Bool) {
        let now = ProcessInfo.processInfo.systemUptime
        let fresh = !model.running || model.name != name || model.sending != sending
        if fresh && active {
            stopPress.fileStarted(sending: sending)
        }
        model.update(sending: sending, name: name, done: done, size: size, active: active, now: now)
        self.phone = phone
        token += 1
        guard active else {
            settle()
            return
        }
        failure.fileStarted()
        result = nil
        render(force: fresh)
        watchStall()
    }

    /// Looks once a second while a file moves: with a dead link no tick arrives to redraw the card.
    private func watchStall() {
        guard !stallWatched else { return }
        stallWatched = true
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) { [weak self] in
            guard let self else { return }
            self.stallWatched = false
            guard self.model.running else { return }
            if self.model.stalled(now: ProcessInfo.processInfo.systemUptime) {
                self.render(force: true)
            }
            self.watchStall()
        }
    }

    /// Either end started or stopped holding the file.
    func held(_ value: Bool) {
        guard model.running else { return }
        model.setHeld(value, now: ProcessInfo.processInfo.systemUptime)
        render(force: true)
    }

    /// How a file ended, in words, for the few seconds the card stays.
    func finished(
        _ line: String, name: String, failed: Bool, sending: Bool, cancelled: Bool, stopped: Bool = false,
        leftOut: Bool = false
    ) {
        // Ended by a person's Stop, here or on the phone: no line, and an open card goes with the batch. A failure
        // already on it stays.
        let stoppedHere = stopped || (cancelled && stopPress.matches(sending: sending))
        if stoppedHere && !resultFailed { result = nil }
        if leftOut && !failed { revealed = true }
        if failed && TransferNotifySetting.shows(failed: true, stoppedHere: stoppedHere, on: false) {
            failure.note(line, name: name)
        }
        if !failed || TransferNotifySetting.shows(failed: true, stoppedHere: stoppedHere, on: false) {
            result = line
            resultName = name
            resultFailed = failed
            // A closed card still tells the owner what went wrong.
            if failed { dismissed = false }
        }
        if !model.running {
            token += 1
            settle()
        }
    }

    /// The menu's Transfers row.
    func showAgain() {
        dismissed = false
        revealed = true
        render(force: true)
    }

    // MARK: Ending

    private func settle() {
        let mine = token
        DispatchQueue.main.asyncAfter(deadline: .now() + Self.settleSeconds) { [weak self] in
            guard let self, self.token == mine, !self.model.running else { return }
            if let line = self.failure.line {
                self.result = line
                self.resultName = self.failure.name
                self.resultFailed = true
                if self.unanswered == 0 {
                    self.failure.shown()
                }
            }
            guard self.result != nil else {
                self.finishBatch()
                return
            }
            self.render(force: true)
            guard !self.resultFailed else { return }
            let linger = self.target == nil ? Self.lingerSeconds : Self.lingerWithOpenSeconds
            DispatchQueue.main.asyncAfter(deadline: .now() + linger) { [weak self] in
                guard let self, self.token == mine, !self.model.running else { return }
                self.finishBatch()
            }
        }
    }

    private func finishBatch() {
        result = nil
        resultFailed = false
        failure = BatchFailure()
        dismissed = false
        revealed = false
        stopPress = StopPress()
        hide()
    }

    // MARK: Drawing

    private func render(force: Bool) {
        let now = ProcessInfo.processInfo.systemUptime
        guard !dismissed, force || now - lastRender >= Self.renderEvery else { return }
        lastRender = now
        let failed = result != nil && resultFailed
        let on = TransferNotifySetting.isOn()
        guard revealed || TransferNotifySetting.shows(failed: failed, stoppedHere: false, on: on) else {
            hide()
            return
        }
        openButton.isHidden = result == nil || resultFailed || target == nil
        if let result {
            // A failure names its own file, not the batch.
            title.stringValue = resultFailed ? resultName : batchName() ?? resultName
            detail.stringValue = result
            bar.isHidden = true
            pauseButton.isHidden = true
            stopButton.isHidden = true
        } else {
            title.stringValue = StatusText.middleTruncated(model.name)
            detail.stringValue = runningLine(speed: true)
            if detail.attributedStringValue.size().width + 4 > Self.textWidth {
                detail.stringValue = runningLine(speed: false)
            }
            bar.isHidden = false
            bar.fraction = model.fraction
            bar.failed = false
            // The phone's hold is the phone's to lift.
            pauseButton.isHidden = model.held && !model.heldHere
            stopButton.isHidden = false
            let label = model.held ? tr("Xfer_Resume", "Resume") : tr("Xfer_Pause", "Pause")
            pauseButton.image = Self.symbol(model.held ? "play.fill" : "pause.fill")
            pauseButton.toolTip = label
            pauseButton.setAccessibilityLabel(label)
        }
        // The reader hears the whole sentence, the file and what became of it.
        let spoken =
            result != nil
            ? "\(title.stringValue) \(detail.stringValue)"
            : model.sending
                ? tr("Xfer_ReadSending", "Sending %1$@ to %2$@", title.stringValue, phone)
                : tr("Xfer_ReadReceiving", "Receiving %1$@ from %2$@", title.stringValue, phone)
        title.setAccessibilityLabel(spoken)
        resize()
        show()
    }

    /// The folder or "N files" of a batch of several; nil for a single file, which goes by its own name.
    private func batchName() -> String? {
        if !model.folder.isEmpty { return StatusText.middleTruncated(model.folder) }
        return model.several ? tr("Xfer_Files", "%1$@ files", Self.count(model.total)) : nil
    }

    /// "Receiving 2 of 5 · 12 MB of 50 MB · 3.1 MB/s": "2 of 5" only for several, the word alone until there are
    /// figures, "Paused" in its place while held.
    private func runningLine(speed: Bool) -> String {
        let done = Self.bytes(Int64(model.done))
        let size = Self.bytes(Int64(model.size))
        let known = model.done > 0 && model.size > 0
        if model.held && known {
            return tr("Xfer_BytesPaused", "Paused · %1$@ of %2$@", done, size)
        }
        let word: String
        if model.total > 1 {
            let at = Self.count(model.number)
            let of = Self.count(model.total)
            word =
                model.sending
                ? tr("Xfer_SendingAt", "Sending %1$@ of %2$@", at, of)
                : tr("Xfer_ReceivingAt", "Receiving %1$@ of %2$@", at, of)
        } else {
            word = model.sending ? tr("Xfer_Sending", "Sending") : tr("Xfer_Receiving", "Receiving")
        }
        guard known else { return word }
        let figures =
            speed && model.bytesPerSecond > 0
            ? tr("Xfer_BytesSpeed", "%1$@ of %2$@ · %3$@/s", done, size, Self.bytes(Int64(model.bytesPerSecond)))
            : tr("Xfer_Bytes", "%1$@ of %2$@", done, size)
        return "\(word) · \(figures)"
    }

    /// As tall as what it says: a hidden line takes no height, and words that do not fit beside the status go under
    /// it. It stays anchored at its bottom corner.
    private func resize() {
        let links = [openButton].filter { !$0.isHidden }
        let status = detail.attributedStringValue.size().width
        let wide = links.reduce(status) { $0 + $1.fittingSize.width + line2.spacing }
        let under = wide + 4 > Self.textWidth
        line2.orientation = under ? .vertical : .horizontal
        line2.alignment = under ? .leading : .firstBaseline
        words.layoutSubtreeIfNeeded()
        let height = words.fittingSize.height + 32
        guard panel.frame.height != height else { return }
        panel.setContentSize(NSSize(width: Self.width, height: height))
        place()
    }

    private static func count(_ value: Int) -> String {
        NumberFormatter.localizedString(from: NSNumber(value: value), number: .decimal)
    }

    private static func bytes(_ count: Int64) -> String {
        ByteCountFormatter.string(fromByteCount: count, countStyle: .file)
    }

    private func show() {
        if !panel.isVisible {
            place()
            panel.alphaValue = 0
        }
        panel.orderFrontRegardless()
        fade(to: 1, completion: nil)
    }

    private func hide() {
        guard panel.isVisible else { return }
        fade(to: 0) { [weak self] in
            guard let self, self.panel.alphaValue == 0 else { return }
            self.panel.orderOut(nil)
        }
    }

    private func fade(to alpha: CGFloat, completion: (() -> Void)?) {
        guard panel.alphaValue != alpha else {
            completion?()
            return
        }
        NSAnimationContext.runAnimationGroup(
            { context in
                context.duration = Motion.reduce ? Motion.press / 2 : (alpha == 0 ? Motion.press : Motion.reveal)
                panel.animator().alphaValue = alpha
            }, completionHandler: completion)
    }

    private func place() {
        guard let area = (NSScreen.main ?? NSScreen.screens.first)?.visibleFrame else { return }
        panel.setFrameOrigin(NSPoint(x: area.maxX - Self.width - Self.margin, y: area.minY + Self.margin))
    }

    // MARK: Buttons

    @objc private func pauseTapped() {
        let sending = model.sending
        if model.held {
            model.setHeldHere(false)
            _ = onResume(sending)
        } else {
            // Said first: the hold redraws the card from inside the call.
            model.setHeldHere(true)
            if !onPause(sending) {
                model.setHeldHere(false)
            }
        }
        render(force: true)
    }

    @objc private func stopTapped() {
        stopPress.pressed(sending: model.sending)
        onStop(model.sending)
    }

    @objc private func openTapped() {
        guard let target else { return }
        // Neither call launches anything: a folder the phone named like an app is only shown.
        if target.select {
            NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath: target.path)])
        } else {
            NSWorkspace.shared.selectFile(nil, inFileViewerRootedAtPath: target.path)
        }
    }

    @objc private func closeTapped() {
        if result != nil, resultFailed, !model.running {
            finishBatch()
            return
        }
        dismissed = true
        revealed = false
        hide()
    }

    // MARK: Layout

    private static func symbol(_ name: String) -> NSImage {
        let image = NSImage(systemSymbolName: name, accessibilityDescription: nil) ?? NSImage()
        return image.withSymbolConfiguration(NSImage.SymbolConfiguration(pointSize: 13, weight: .semibold)) ?? image
    }

    private func style(_ button: NSButton, symbol: String, label: String, tint: NSColor, action: Selector) {
        button.image = Self.symbol(symbol)
        button.imagePosition = .imageOnly
        button.isBordered = false
        button.contentTintColor = tint
        button.target = self
        button.action = action
        button.toolTip = label
        button.setAccessibilityLabel(label)
        button.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            button.widthAnchor.constraint(equalToConstant: 28), button.heightAnchor.constraint(equalToConstant: 28),
        ])
    }

    private func buildContent() -> NSView {
        let card = TransferCard(frame: NSRect(x: 0, y: 0, width: Self.width, height: Self.height))

        let mark = NSImageView(image: MenuBarMark.image())
        mark.contentTintColor = .labelColor
        mark.setAccessibilityElement(false)

        title.font = .systemFont(ofSize: 13, weight: .semibold)
        title.textColor = .labelColor
        title.lineBreakMode = .byTruncatingTail
        detail.font = .systemFont(ofSize: 11)
        detail.textColor = .secondaryLabelColor
        detail.lineBreakMode = .byTruncatingMiddle

        style(
            pauseButton, symbol: "pause.fill", label: tr("Xfer_Pause", "Pause"), tint: .labelColor,
            action: #selector(pauseTapped))
        style(
            stopButton, symbol: "stop.fill", label: tr("Xfer_Stop", "Stop"), tint: .systemRed,
            action: #selector(stopTapped))
        style(
            closeButton, symbol: "xmark", label: tr("Common_Close", "Close"), tint: .secondaryLabelColor,
            action: #selector(closeTapped))

        word(openButton, tr("Xfer_OpenFolder", "Open folder"), TransferColors.accent, #selector(openTapped))
        openButton.isHidden = true

        title.maximumNumberOfLines = 2
        title.lineBreakMode = .byWordWrapping
        title.cell?.truncatesLastVisibleLine = true
        title.preferredMaxLayoutWidth = Self.textWidth - Self.buttonsWidth
        detail.maximumNumberOfLines = 0
        detail.lineBreakMode = .byWordWrapping
        detail.preferredMaxLayoutWidth = Self.textWidth

        for view in [detail, openButton] {
            line2.addArrangedSubview(view)
        }
        line2.spacing = 12
        words.orientation = .vertical
        words.alignment = .leading
        words.spacing = 2
        for view in [title, bar, line2] {
            words.addArrangedSubview(view)
        }
        let buttons = NSStackView(views: [pauseButton, stopButton, closeButton])
        buttons.spacing = 2
        for view in [mark, words, buttons] {
            view.translatesAutoresizingMaskIntoConstraints = false
            card.addSubview(view)
        }
        NSLayoutConstraint.activate([
            mark.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 14),
            mark.centerYAnchor.constraint(equalTo: title.topAnchor, constant: 15),
            mark.widthAnchor.constraint(equalToConstant: 18),
            mark.heightAnchor.constraint(equalToConstant: 18),
            words.leadingAnchor.constraint(equalTo: mark.trailingAnchor, constant: 10),
            words.topAnchor.constraint(equalTo: card.topAnchor, constant: 16),
            words.widthAnchor.constraint(equalToConstant: Self.textWidth),
            title.widthAnchor.constraint(lessThanOrEqualToConstant: Self.textWidth - Self.buttonsWidth),
            buttons.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -8),
            buttons.centerYAnchor.constraint(equalTo: title.firstBaselineAnchor, constant: -4),
            bar.widthAnchor.constraint(equalTo: words.widthAnchor),
            bar.heightAnchor.constraint(equalToConstant: 4),
        ])
        return card
    }

    /// A link in the status line.
    private func word(_ button: NSButton, _ label: String, _ tint: NSColor, _ action: Selector) {
        button.title = label
        button.isBordered = false
        button.contentTintColor = tint
        button.font = .systemFont(ofSize: 11, weight: .semibold)
        button.target = self
        button.action = action
    }
}

/// The three palettes of the card: the laptop's dark (card `#1B1C20`, line `#2B2D33`, accent `#4DA3FF`) and, in a
/// light appearance, the system's own colours with the accent `#0068D6`. The drop circle fills with the accent too.
enum TransferColors {
    static func rgb(_ value: UInt32) -> NSColor {
        NSColor(
            srgbRed: CGFloat((value >> 16) & 0xFF) / 255, green: CGFloat((value >> 8) & 0xFF) / 255,
            blue: CGFloat(value & 0xFF) / 255, alpha: 1)
    }

    static func pick(dark: NSColor, light: NSColor) -> NSColor {
        NSColor(name: nil) { appearance in
            appearance.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua ? dark : light
        }
    }

    static let card = pick(dark: rgb(0x1B1C20), light: .windowBackgroundColor)
    static let line = pick(dark: rgb(0x2B2D33), light: .separatorColor)
    static let track = pick(dark: rgb(0x2B2D33), light: NSColor.black.withAlphaComponent(0.1))
    static let accent = pick(dark: rgb(0x4DA3FF), light: rgb(0x0068D6))
}

/// The card's face: fill, one-point line and a 12 pt radius.
private final class TransferCard: NSView {
    override var wantsUpdateLayer: Bool { true }

    override init(frame: NSRect) {
        super.init(frame: frame)
        wantsLayer = true
        layer?.cornerRadius = 12
        layer?.borderWidth = 1
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("not built from a nib")
    }

    override func updateLayer() {
        effectiveAppearance.performAsCurrentDrawingAppearance {
            layer?.backgroundColor = TransferColors.card.cgColor
            layer?.borderColor = TransferColors.line.cgColor
        }
    }
}

/// A 4 pt bar, full width, filled to `fraction`; red when `failed`.
private final class TransferBar: NSView {
    var fraction: Double = 0 {
        didSet { if fraction != oldValue { needsDisplay = true } }
    }
    var failed = false {
        didSet { if failed != oldValue { needsDisplay = true } }
    }

    override func draw(_ dirtyRect: NSRect) {
        let radius = bounds.height / 2
        TransferColors.track.setFill()
        NSBezierPath(roundedRect: bounds, xRadius: radius, yRadius: radius).fill()
        var filled = bounds
        filled.size.width = bounds.width * CGFloat(min(1, max(0, fraction)))
        guard filled.width > 0 else { return }
        (failed ? NSColor.systemRed : TransferColors.accent).setFill()
        NSBezierPath(roundedRect: filled, xRadius: radius, yRadius: radius).fill()
    }
}
