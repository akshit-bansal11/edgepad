import AppKit
import EdgepadCore

/// Shows the drop circle while a drag that carries files is in progress, and hides it when the drag ends. The global
/// monitor exists only while armed (a phone connected and the switch on), so nothing watches otherwise; armed, it
/// wakes on left-button events alone, never on a timer, and needs no permission. Main thread only.
final class DragWatch {
    /// "Drop circle" in Settings, on until the owner turns it off.
    private static let settingKey = "dropCircle"

    static var enabled: Bool {
        get { UserDefaults.standard.object(forKey: Self.settingKey) as? Bool ?? true }
        set { UserDefaults.standard.set(newValue, forKey: Self.settingKey) }
    }

    private let circle: DropCircle
    private let pasteboard = NSPasteboard(name: .drag)
    private var gesture = DropGesture()
    private var monitor: Any?

    init(onDrop: @escaping ([String]) -> Void) {
        circle = DropCircle(onDrop: onDrop)
    }

    /// Watches while `phone` names the phone in use and the switch is on; stops otherwise.
    func arm(phone: String?) {
        guard let phone, Self.enabled else {
            disarm()
            return
        }
        circle.phone = phone
        guard monitor == nil else { return }
        monitor = NSEvent.addGlobalMonitorForEvents(matching: [.leftMouseDown, .leftMouseDragged, .leftMouseUp]) {
            [weak self] event in self?.handle(event)
        }
    }

    func disarm() {
        if let monitor {
            NSEvent.removeMonitor(monitor)
        }
        monitor = nil
        if gesture.ended() == .hide {
            circle.hide()
        }
    }

    private func handle(_ event: NSEvent) {
        let action: DropGesture.Action
        switch event.type {
        case .leftMouseDown:
            action = gesture.pressed(changeCount: pasteboard.changeCount)
        case .leftMouseDragged:
            action = gesture.dragged(
                changeCount: { pasteboard.changeCount },
                hasFiles: {
                    pasteboard.canReadObject(forClasses: [NSURL.self], options: [.urlReadingFileURLsOnly: true])
                })
        default:
            action = gesture.ended()
        }
        switch action {
        case .show: circle.show()
        case .hide: circle.dragEnded()
        case .none: break
        }
    }
}
