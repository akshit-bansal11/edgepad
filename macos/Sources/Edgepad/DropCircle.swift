import AppKit
import EdgepadCore

/// Never key or main: showing the circle mid-drag must not take focus from the app the files come from.
private final class DropPanel: NSPanel {
    override var canBecomeKey: Bool { false }
    override var canBecomeMain: Bool { false }
}

/// The blue circle at the left edge of the screen under the pointer that takes files dragged onto it. Up only while
/// a file drag is in progress; it grows while files are over it. Hidden, it takes no mouse events and no drags.
/// Main thread only.
final class DropCircle: NSView {
    private static let size: CGFloat = 56
    private static let grown: CGFloat = 1.3
    private static let margin: CGFloat = 12
    private static let side = DropCircle.size * DropCircle.grown

    /// The phone files go to, as the owner reads it, for VoiceOver.
    var phone = "" {
        didSet { setAccessibilityLabel(tr("Drop_SendTo", "Send to %1$@", phone)) }
    }
    private let onDrop: ([String]) -> Void
    private let panel = DropPanel(
        contentRect: NSRect(x: 0, y: 0, width: DropCircle.side, height: DropCircle.side),
        styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: true)
    private let disc = CALayer()
    private let icon = CALayer()
    /// Files are over the circle: the drop that follows the release hides it.
    private var over = false

    init(onDrop: @escaping ([String]) -> Void) {
        self.onDrop = onDrop
        super.init(frame: NSRect(x: 0, y: 0, width: Self.side, height: Self.side))
        wantsLayer = true
        let inset = (Self.side - Self.size) / 2
        disc.frame = NSRect(x: inset, y: inset, width: Self.size, height: Self.size)
        disc.cornerRadius = Self.size / 2
        icon.frame = disc.bounds
        icon.contentsGravity = .center
        disc.addSublayer(icon)
        layer?.addSublayer(disc)
        setAccessibilityElement(true)
        setAccessibilityRole(.button)

        panel.isFloatingPanel = true
        panel.level = .floating
        panel.hidesOnDeactivate = false
        panel.isReleasedWhenClosed = false
        panel.backgroundColor = .clear
        panel.isOpaque = false
        panel.hasShadow = false
        panel.ignoresMouseEvents = true
        panel.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .stationary, .ignoresCycle]
        panel.contentView = self
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { nil }

    /// Fades in at the middle of the left edge, taking drops of files only while it is up.
    func show() {
        let pointer = NSEvent.mouseLocation
        let screen = NSScreen.screens.first(where: { NSMouseInRect(pointer, $0.frame, false) }) ?? NSScreen.main
        guard let area = screen?.visibleFrame else { return }
        panel.setFrameOrigin(NSPoint(x: area.minX + Self.margin, y: area.midY - Self.side / 2))
        paint(scale: screen?.backingScaleFactor ?? 2)
        setGrown(false)
        registerForDraggedTypes([.fileURL])
        panel.ignoresMouseEvents = false
        panel.alphaValue = 0
        // Not makeKeyAndOrderFront: the circle must not take focus.
        panel.orderFrontRegardless()
        NSAnimationContext.runAnimationGroup { context in
            context.duration = Motion.reveal
            self.panel.animator().alphaValue = 1
        }
    }

    /// The drag ended. With files over the circle the drop is still on its way, and hides it when it lands.
    func dragEnded() {
        guard over else {
            hide()
            return
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + Motion.reveal) { [weak self] in self?.hide() }
    }

    func hide() {
        over = false
        unregisterDraggedTypes()
        panel.ignoresMouseEvents = true
        panel.orderOut(nil)
    }

    override func draggingEntered(_ sender: NSDraggingInfo) -> NSDragOperation {
        guard !Self.files(sender.draggingPasteboard).isEmpty else { return [] }
        setGrown(true)
        return .copy
    }

    override func draggingExited(_ sender: NSDraggingInfo?) {
        setGrown(false)
    }

    override func performDragOperation(_ sender: NSDraggingInfo) -> Bool {
        let paths = Self.files(sender.draggingPasteboard)
        hide()
        guard !paths.isEmpty else { return false }
        onDrop(paths)
        return true
    }

    private static func files(_ pasteboard: NSPasteboard) -> [String] {
        let urls = pasteboard.readObjects(forClasses: [NSURL.self], options: [.urlReadingFileURLsOnly: true])
        return (urls as? [URL] ?? []).map(\.path)
    }

    /// The accent of the appearance in use, and a white arrow drawn for this screen.
    private func paint(scale: CGFloat) {
        effectiveAppearance.performAsCurrentDrawingAppearance {
            self.disc.backgroundColor = TransferColors.accent.cgColor
        }
        let config = NSImage.SymbolConfiguration(pointSize: 22, weight: .semibold)
            .applying(NSImage.SymbolConfiguration(paletteColors: [.white]))
        let arrow = NSImage(systemSymbolName: "arrow.down", accessibilityDescription: nil)?
            .withSymbolConfiguration(config)
        icon.contentsScale = scale
        icon.contents = arrow?.layerContents(forContentsScale: scale)
    }

    private func setGrown(_ grow: Bool) {
        over = grow
        let scale = grow ? Self.grown : 1
        CATransaction.begin()
        CATransaction.setAnimationDuration(Motion.reduce ? 0 : Motion.press)
        disc.setAffineTransform(CGAffineTransform(scaleX: scale, y: scale))
        CATransaction.commit()
    }
}
