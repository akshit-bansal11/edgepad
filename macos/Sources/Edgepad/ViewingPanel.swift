import AppKit
import EdgepadCore

/// Says who is watching this Mac's screen, with Stop: at the top of the screen being shown, above other windows, on
/// every Space, and never taking the keyboard. It has no close button, and it goes only when the view is over.
/// Main thread only.
final class ViewingPanel: NSObject, ViewerPanel {
    private static let margin: CGFloat = 12

    private let panel: NSPanel
    private let onStop: () -> Void
    private var display: UInt32?

    init(phone: String, onStop: @escaping () -> Void) {
        self.onStop = onStop
        panel = NSPanel(
            contentRect: NSRect(x: 0, y: 0, width: 1, height: 1),
            styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: false)
        super.init()
        panel.isFloatingPanel = true
        panel.level = .statusBar
        panel.hidesOnDeactivate = false
        panel.canHide = false
        panel.isMovable = false
        panel.isReleasedWhenClosed = false
        panel.backgroundColor = .clear
        panel.isOpaque = false
        panel.hasShadow = true
        panel.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .stationary]

        let words = tr("Viewing_Now", "%1$@ is viewing this screen", phone)
        let mark = NSImageView(image: MenuBarMark.image())
        mark.contentTintColor = .labelColor
        mark.setAccessibilityElement(false)
        let label = NSTextField(labelWithString: words)
        label.font = .systemFont(ofSize: 13, weight: .semibold)
        label.textColor = .labelColor
        let stop = NSButton(title: tr("Xfer_Stop", "Stop"), target: self, action: #selector(stopTapped))
        stop.bezelStyle = .rounded
        stop.bezelColor = TransferColors.accent

        let row = NSStackView(views: [mark, label, stop])
        row.spacing = 12
        row.edgeInsets = NSEdgeInsets(top: 12, left: 16, bottom: 12, right: 12)
        row.translatesAutoresizingMaskIntoConstraints = false
        let card = TransferCard(frame: .zero)
        card.addSubview(row)
        NSLayoutConstraint.activate([
            mark.widthAnchor.constraint(equalToConstant: 18),
            mark.heightAnchor.constraint(equalToConstant: 18),
            row.leadingAnchor.constraint(equalTo: card.leadingAnchor),
            row.trailingAnchor.constraint(equalTo: card.trailingAnchor),
            row.topAnchor.constraint(equalTo: card.topAnchor),
            row.bottomAnchor.constraint(equalTo: card.bottomAnchor),
        ])
        panel.contentView = card
        panel.setContentSize(row.fittingSize)
        panel.setAccessibilityLabel(words)
        Announce.say(words)
    }

    var state: PanelState {
        let screen = panel.screen?.deviceDescription[NSDeviceDescriptionKey("NSScreenNumber")] as? NSNumber
        return PanelState(
            visible: panel.isVisible,
            miniaturized: panel.isMiniaturized,
            onActiveSpace: panel.isOnActiveSpace,
            unoccluded: panel.occlusionState.contains(.visible),
            onShownScreen: display != nil && screen?.uint32Value == display)
    }

    func place(on shown: ScreenDisplay?) {
        display = shown?.id
        let screen = NSScreen.screens.first {
            ($0.deviceDescription[NSDeviceDescriptionKey("NSScreenNumber")] as? NSNumber)?.uint32Value == shown?.id
        }
        guard let area = screen?.visibleFrame else {
            panel.orderOut(nil)
            return
        }
        panel.setFrameOrigin(
            NSPoint(x: area.midX - panel.frame.width / 2, y: area.maxY - panel.frame.height - Self.margin))
        panel.orderFrontRegardless()
    }

    func raise() {
        if display != nil {
            panel.orderFrontRegardless()
        }
    }

    func dismiss() {
        panel.orderOut(nil)
    }

    @objc private func stopTapped() {
        onStop()
    }
}
