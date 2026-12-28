import AppKit
import CoreImage
import EdgepadCore

/// The menu's "Pair a phone": a QR code a phone scans to pair, the time it still lives, and Cancel, the twin of the
/// Windows and Linux windows and drawn like `PairingPanel`. One panel at a time; asking again puts a new code in the
/// one that is up. It closes on Cancel, the close box, the countdown reaching zero, or a phone using the code, and
/// every close kills the code. The text holds the secret, so it is never logged. Main thread only.
final class QrPanel {
    private var shown: QrWindow?

    /// Shows a new code, or puts the panel that is up in front with its code unchanged: a new code while a phone is
    /// reading or using the old one would kill it.
    func open(_ network: NetworkServer) {
        if let shown, shown.isOpen, network.qr.showing {
            shown.front()
            return
        }
        guard let text = network.newQrText() else {
            Log.write("Pair a phone: no code, since the network is not listening or has no address")
            let alert = NSAlert()
            alert.messageText = tr("Pair_Window", "Pair a phone")
            alert.informativeText = tr(
                "Pair_NoAddress", "This laptop has no network address. Connect it to Wi-Fi and try again.")
            NSApp.activate(ignoringOtherApps: true)
            alert.runModal()
            return
        }
        guard let picture = QrWindow.picture(text) else {
            // A live code nobody can see: withdrawn, and a panel that was up for the old one is closed.
            network.qr.withdraw()
            shown?.close()
            Log.write("Pair a phone: the code could not be drawn")
            return
        }
        if let shown, shown.isOpen {
            shown.replace(picture)
            return
        }
        shown = QrWindow(qr: network.qr, picture: picture) { [weak self] closed in
            // Only the panel that closed: a new one may already be up.
            if self?.shown === closed {
                self?.shown = nil
            }
        }
    }

    /// Closes the panel if one is up, killing its code: Pair with a QR code was turned off.
    func close() {
        shown?.close()
    }
}

private final class QrWindow: NSObject, NSWindowDelegate {
    private static let tickSeconds: TimeInterval = 0.25
    /// The picture's side in points; each module is a whole number of them.
    private static let side: CGFloat = 270
    /// The white margin round the code, in modules, as the QR standard asks.
    private static let quietZone = 4

    private let panel = NSPanel(
        contentRect: NSRect(x: 0, y: 0, width: QrWindow.side + 40, height: QrWindow.side + 120),
        styleMask: [.titled, .closable, .nonactivatingPanel], backing: .buffered,
        defer: false)
    private let qr: QrPairing
    private let image = NSImageView()
    private let countdown = NSTextField(labelWithString: "")
    private let cancel = NSButton(title: tr("Common_Cancel", "Cancel"), target: nil, action: nil)
    private let onClosed: (QrWindow) -> Void
    private var deadline: TimeInterval = 0
    private var tick: Timer?
    private var closed = false
    /// The phone's input is held while the code is on screen.
    private var hold: PromptGate.Hold?

    init(qr: QrPairing, picture: NSImage, onClosed: @escaping (QrWindow) -> Void) {
        self.qr = qr
        self.onClosed = onClosed
        super.init()

        let title = NSTextField(labelWithString: tr("Pair_Window", "Pair a phone"))
        title.font = .boldSystemFont(ofSize: 15)
        countdown.textColor = .secondaryLabelColor
        countdown.font = .monospacedDigitSystemFont(ofSize: NSFont.systemFontSize, weight: .regular)
        let header = NSStackView(views: [title, NSView(), countdown])
        header.orientation = .horizontal
        header.widthAnchor.constraint(equalToConstant: Self.side).isActive = true
        image.imageScaling = .scaleNone
        image.widthAnchor.constraint(equalToConstant: Self.side).isActive = true
        image.heightAnchor.constraint(equalToConstant: Self.side).isActive = true
        image.setAccessibilityLabel(tr("Pair_Window", "Pair a phone"))
        cancel.target = self
        cancel.action = #selector(cancelPressed)
        cancel.keyEquivalent = "\u{1b}"
        let stack = NSStackView(views: [header, image, cancel])
        stack.orientation = .vertical
        stack.alignment = .leading
        stack.spacing = 10
        stack.edgeInsets = NSEdgeInsets(top: 20, left: 20, bottom: 20, right: 20)

        panel.title = tr("Pair_Window", "Pair a phone")
        panel.contentView = stack
        panel.isReleasedWhenClosed = false
        panel.hidesOnDeactivate = false
        panel.level = .floating
        panel.delegate = self
        panel.center()
        qr.onSpent = { [weak self] _ in self?.close() }
        replace(picture)
        tick = Timer(timeInterval: Self.tickSeconds, repeats: true) { [weak self] _ in self?.count() }
        if let tick {
            // .common, so the countdown runs while a menu is tracked.
            RunLoop.main.add(tick, forMode: .common)
        }
        reveal()
        hold = PromptGate.shared.hold()
    }

    /// The code drawn black on white: CoreImage's QR at correction level M, one module to a whole number of points,
    /// never smoothed, inside its quiet zone. Nil when CoreImage cannot make it.
    static func picture(_ text: String) -> NSImage? {
        guard let filter = CIFilter(name: "CIQRCodeGenerator") else { return nil }
        filter.setValue(Data(text.utf8), forKey: "inputMessage")
        filter.setValue("M", forKey: "inputCorrectionLevel")
        guard let output = filter.outputImage,
            let modules = CIContext().createCGImage(output, from: output.extent)
        else { return nil }
        let count = modules.width + 2 * quietZone
        let step = max(1, (side / CGFloat(count)).rounded(.down))
        let size = step * CGFloat(count)
        let inset = step * CGFloat(quietZone)
        return NSImage(size: NSSize(width: size, height: size), flipped: false) { rect in
            guard let context = NSGraphicsContext.current?.cgContext else { return false }
            context.setFillColor(NSColor.white.cgColor)
            context.fill(rect)
            context.interpolationQuality = .none
            context.setShouldAntialias(false)
            context.draw(modules, in: rect.insetBy(dx: inset, dy: inset))
            return true
        }
    }

    /// A new code on the panel, with a fresh two minutes.
    func replace(_ picture: NSImage) {
        image.image = picture
        deadline = ProcessInfo.processInfo.systemUptime + QrPairing.lifetimeSeconds
        count()
        if panel.isVisible {
            panel.orderFrontRegardless()
        }
    }

    /// Fades in: the panel takes input from its first frame; the animation never waits on it.
    private func reveal() {
        panel.alphaValue = 0
        panel.makeKeyAndOrderFront(nil)
        NSAnimationContext.runAnimationGroup { context in
            context.duration = Motion.reduce ? Motion.press : Motion.reveal
            context.timingFunction = CAMediaTimingFunction(name: .easeOut)
            panel.animator().alphaValue = 1
        }
    }

    /// The time left as m:ss, rounded up; at zero the panel goes, and the code with it.
    private func count() {
        let left = max(0, Int((deadline - ProcessInfo.processInfo.systemUptime).rounded(.up)))
        countdown.stringValue = String(format: "%ld:%02ld", left / 60, left % 60)
        if left == 0 {
            close()
        }
    }

    @objc private func cancelPressed() {
        close()
    }

    func close() {
        if panel.isVisible {
            panel.close()
        } else {
            windowWillClose(Notification(name: NSWindow.willCloseNotification))
        }
    }

    /// Cancel, the close box, Escape, the countdown and a spent code all end here, once: the code dies with the panel.
    func windowWillClose(_ notification: Notification) {
        guard !closed else { return }
        closed = true
        hold?.close()
        tick?.invalidate()
        tick = nil
        qr.onSpent = nil
        qr.withdraw()
        // On the next turn: the panel may still be inside its own close.
        DispatchQueue.main.async { self.onClosed(self) }
    }

    var isOpen: Bool { !closed }

    func front() {
        panel.makeKeyAndOrderFront(nil)
    }
}
