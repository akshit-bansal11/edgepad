import AppKit
import ApplicationServices
import EdgepadCore

/// Auto-lock: when the phone has switched it on and its link is lost without a GOODBYE, a card at the top of the main
/// screen counts down 30 seconds, then this Mac locks. Any mouse or keyboard input on this Mac or from a connected
/// phone, Cancel, or the same phone coming back stops it. The card never takes focus and does not animate. Its timer
/// runs only while it counts.
final class AutoLockOverlay: NSObject {
    private static let tick: TimeInterval = 0.25
    private static let width: CGFloat = 300
    private static let height: CGFloat = 52
    private static let margin: CGFloat = 16

    private let watch = AutoLockWatch()
    private var timer: Timer?
    /// Uptime when the countdown began: input older than this was the phone's or the owner's before the loss.
    private var startedAt: TimeInterval = 0
    private var sleepObserver: NSObjectProtocol?
    private var lockObservers: [NSObjectProtocol] = []
    /// When the phone in use was last used.
    private var phoneUsed: () -> TimeInterval = { 0 }

    private let panel = NSPanel(
        contentRect: NSRect(x: 0, y: 0, width: AutoLockOverlay.width, height: AutoLockOverlay.height),
        styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: false)
    private let label = NSTextField(labelWithString: "")
    /// The card stays, saying this Mac could not be locked, until Cancel or the next countdown.
    private var failed = false

    override init() {
        super.init()
        watch.machine.waitOver = { [weak self] in self?.waitOver() }
        panel.isFloatingPanel = true
        panel.level = .statusBar
        panel.hidesOnDeactivate = false
        panel.isReleasedWhenClosed = false
        panel.backgroundColor = .clear
        panel.isOpaque = false
        panel.hasShadow = true
        panel.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary]
        panel.contentView = buildContent()
        // A Mac going to sleep is about to show its own lock screen: a link lost now starts nothing. A countdown goes
        // back to a wait, so its card leaves the screen.
        sleepObserver = NSWorkspace.shared.notificationCenter.addObserver(
            forName: NSWorkspace.willSleepNotification, object: nil, queue: .main
        ) { [weak self] _ in
            self?.watch.machine.onSuspend(nowMs: Self.nowMs())
            self?.update()
        }
        // The system locking the screen, or the owner unlocking it, ends a wait or a countdown.
        lockObservers = ["com.apple.screenIsLocked", "com.apple.screenIsUnlocked"].map { name in
            DistributedNotificationCenter.default().addObserver(
                forName: Notification.Name(name), object: nil, queue: .main
            ) { [weak self] _ in
                self?.failed = false
                self?.watch.machine.cancel()
                self?.update()
            }
        }
    }

    deinit {
        if let sleepObserver {
            NSWorkspace.shared.notificationCenter.removeObserver(sleepObserver)
        }
        for observer in lockObservers {
            DistributedNotificationCenter.default().removeObserver(observer)
        }
    }

    // MARK: Fed by the host

    /// See `AutoLockMachine.aroundSleep`.
    var aroundSleep: Bool {
        watch.machine.aroundSleep(nowMs: Self.nowMs())
    }

    /// The phone in use's CONTROL AUTO_LOCK.
    func setEnabled(_ on: Bool) {
        watch.machine.setEnabled(on)
    }

    /// A phone was admitted; only the lost one cancels the countdown by coming back. Any other cancels it by being
    /// used, `lastUsed` after the countdown began.
    func admitted(_ address: String, lastUsed: @escaping () -> TimeInterval) {
        phoneUsed = lastUsed
        watch.admitted(address: address)
        update()
    }

    /// The phone in use said its address on a network link; the lost one cancels the countdown.
    func named(_ address: String) {
        watch.named(address)
        update()
    }

    /// A session ended on its own (never by this Mac's quit, hold or Forget). Nothing starts on a Mac already locked.
    func ended(address: String, live: Bool, current: Bool, goodbye: Bool, silent: Bool) {
        guard !Self.screenLocked() else { return }
        _ = watch.ended(
            address: address, live: live, current: current, goodbye: goodbye, silent: silent, nowMs: Self.nowMs())
        update()
    }

    /// The wait over a silent phone ran out and the countdown has started.
    private func waitOver() {
        if Self.screenLocked() {
            watch.machine.cancel()
        }
        update()
    }

    // MARK: Counting

    private static func nowMs() -> Int64 {
        Int64(ProcessInfo.processInfo.systemUptime * 1000)
    }

    /// Real mouse or keyboard input in the last `seconds`. Read from the hardware's state, so nothing is watched
    /// between countdowns and no Accessibility or Input Monitoring permission is needed.
    private static func inputWithin(_ seconds: TimeInterval) -> Bool {
        [CGEventType.mouseMoved, .leftMouseDown, .rightMouseDown, .scrollWheel, .keyDown].contains {
            CGEventSource.secondsSinceLastEventType(.hidSystemState, eventType: $0) < seconds
        }
    }

    private static func screenLocked() -> Bool {
        let session = CGSessionCopyCurrentDictionary() as? [String: Any]
        return session?["CGSSessionScreenIsLocked"] as? Bool ?? false
    }

    /// Starts the timer and shows the card while the machine counts; stops and hides both otherwise.
    private func update() {
        guard watch.machine.state == .counting else {
            timer?.invalidate()
            timer = nil
            if failed {
                label.stringValue = tr("AutoLock_Failed", "Could not lock this Mac")
                place()
                panel.orderFrontRegardless()
            } else {
                panel.orderOut(nil)
            }
            return
        }
        failed = false
        let seconds = watch.machine.secondsLeft(nowMs: Self.nowMs())
        label.stringValue = tr("AutoLock_Countdown", "Locking this Mac in %1$@ s", "\(seconds)")
        guard timer == nil else { return }
        startedAt = ProcessInfo.processInfo.systemUptime
        // .common, so it fires while a menu is open.
        let timer = Timer(timeInterval: Self.tick, repeats: true) { [weak self] _ in self?.step() }
        RunLoop.main.add(timer, forMode: .common)
        self.timer = timer
        place()
        panel.orderFrontRegardless()
    }

    /// One tick: the owner's input or a lock screen already up cancels; zero locks.
    private func step() {
        if Self.inputWithin(ProcessInfo.processInfo.systemUptime - startedAt) || phoneUsed() > startedAt
            || Self.screenLocked()
        {
            watch.machine.onLocalInput()
        }
        if watch.machine.poll(nowMs: Self.nowMs()) == .lock {
            // The lock is a typed shortcut, which macOS silently drops without these two grants.
            if AXIsProcessTrusted() && CGPreflightPostEventAccess() {
                InputInjector().chord(Dispatcher.lockChord)
            } else {
                failed = true
                Log.write("Auto-lock could not lock this Mac: Accessibility or event posting is not allowed")
            }
        }
        update()
    }

    private func place() {
        guard let area = (NSScreen.main ?? NSScreen.screens.first)?.visibleFrame else { return }
        panel.setFrameOrigin(NSPoint(x: area.midX - Self.width / 2, y: area.maxY - Self.height - Self.margin))
    }

    @objc private func cancelTapped() {
        failed = false
        watch.machine.onLocalInput()
        update()
    }

    // MARK: Layout

    private func buildContent() -> NSView {
        let card = NSVisualEffectView(frame: NSRect(x: 0, y: 0, width: Self.width, height: Self.height))
        card.material = .hudWindow
        card.blendingMode = .behindWindow
        card.state = .active
        card.wantsLayer = true
        card.layer?.cornerRadius = 12
        card.layer?.masksToBounds = true

        label.font = .monospacedDigitSystemFont(ofSize: 13, weight: .semibold)
        label.textColor = .labelColor
        label.lineBreakMode = .byTruncatingTail
        label.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)

        let cancel = NSButton(title: tr("Common_Cancel", "Cancel"), target: self, action: #selector(cancelTapped))
        cancel.bezelStyle = .rounded

        for view in [label, cancel] {
            view.translatesAutoresizingMaskIntoConstraints = false
            card.addSubview(view)
        }
        NSLayoutConstraint.activate([
            label.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 16),
            label.centerYAnchor.constraint(equalTo: card.centerYAnchor),
            cancel.leadingAnchor.constraint(greaterThanOrEqualTo: label.trailingAnchor, constant: 12),
            cancel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -12),
            cancel.centerYAnchor.constraint(equalTo: card.centerYAnchor),
        ])
        return card
    }
}
