import AppKit
import ApplicationServices
import EdgepadCore
import Foundation

/// This Mac's power. Sleep is `pmset sleepnow`, which needs no privilege. Restart and shut down ask System Events after
/// a countdown the owner can cancel at the keyboard; they need the Automation permission that
/// `NSAppleEventsUsageDescription` explains. One object for the whole app, so a countdown outlives the phone that
/// started it. HW: verify on device (no hibernate: macOS has no supported way to ask for it).
final class MacPower: PowerPlatform {
    private let gate = NSLock()
    private var counting: (kind: PowerKind, deadline: Date)?
    /// Main thread only: the alert's window while it is up.
    private var alertWindow: NSWindow?
    /// Main thread only: the two clocks at the countdown's last tick, to tell a sleep from a slow tick.
    private var lastWall = Date()
    private var lastUptime: TimeInterval = 0
    /// Under `gate`: a cancel was asked for. From then on the countdown can never restart or shut down, even when the
    /// alert is still under a trust prompt and cannot close yet; the phone is told "cancelled" at once.
    private var cancelled = false

    /// Under `gate`: the denial was already written to the log.
    private var loggedDenied = false
    /// Called on the main queue when the owner refuses the Automation prompt, so the phone can be told.
    var onDenied: (() -> Void)?

    /// Read afresh each time, never cached. Restart and shut down are offered unless the owner has refused the
    /// Automation permission: before the first ask the status is "would require consent", and the prompt can only
    /// appear once the phone asks. HW: verify on device.
    var caps: PowerCaps {
        Self.automationDenied() ? [.sleep] : [.sleep, .restart, .shutDown]
    }

    /// TEXT 24 entries for the power features the owner refused, so the phone says why instead of nothing.
    var unavailable: [String] {
        guard Self.automationDenied() else { return [] }
        return [Feature.restart, Feature.shutDown].map { $0.rawValue + ":" + UnavailableReason.noPermission.rawValue }
    }

    /// The Automation status of System Events. `ask` lets macOS show its prompt, which blocks until it is answered, so
    /// only a background queue may ask.
    private static func automationStatus(ask: Bool) -> OSStatus {
        let target = NSAppleEventDescriptor(bundleIdentifier: "com.apple.systemevents")
        guard let desc = target.aeDesc else { return OSStatus(procNotFound) }
        return AEDeterminePermissionToAutomateTarget(desc, typeWildCard, typeWildCard, ask)
    }

    /// Only an explicit refusal counts: System Events not running (procNotFound) is started by the script itself.
    private static func automationDenied() -> Bool {
        automationStatus(ask: false) == OSStatus(errAEEventNotPermitted)
    }

    var pending: (kind: PowerKind, secondsLeft: Int)? {
        gate.withLock {
            guard let counting else { return nil }
            return (counting.kind, Self.secondsLeft(counting.deadline))
        }
    }

    private static func secondsLeft(_ deadline: Date) -> Int {
        max(0, Int(deadline.timeIntervalSinceNow.rounded(.up)))
    }

    func sleep() -> Bool {
        let process = Process()
        process.executableURL = URL(fileURLWithPath: "/usr/bin/pmset")
        process.arguments = ["sleepnow"]
        do {
            try process.run()
        } catch {
            Log.write("pmset sleepnow did not start: \(error)")
            return false
        }
        return true
    }

    func hibernate() -> Bool {
        false
    }

    func startCountdown(_ kind: PowerKind, seconds: Int, ended: @escaping (Bool) -> Void) -> Bool {
        let started = gate.withLock {
            guard counting == nil else { return false }
            counting = (kind, Date().addingTimeInterval(TimeInterval(seconds)))
            cancelled = false
            return true
        }
        guard started else { return false }
        // The first ask shows macOS's Automation prompt and waits for the answer, so it is not made on the caller's
        // thread. Any answer but a refusal goes on to the countdown.
        DispatchQueue.global(qos: .userInitiated).async { [self] in
            let status = Self.automationStatus(ask: true)
            DispatchQueue.main.async { [self] in
                if status == OSStatus(errAEEventNotPermitted) {
                    refused(status, ended: ended)
                } else {
                    show(kind, seconds: seconds, ended: ended)
                }
            }
        }
        return true
    }

    /// The owner refused the Automation prompt: no countdown, one log line, and the phone is told why.
    private func refused(_ status: OSStatus, ended: (Bool) -> Void) {
        let first = gate.withLock {
            counting = nil
            let first = !loggedDenied
            loggedDenied = true
            return first
        }
        if first {
            Log.write("Automation for System Events was refused (\(status)): restart and shut down are off")
        }
        ended(false)
        onDenied?()
    }

    func cancelCountdown() {
        let counted = gate.withLock {
            guard counting != nil else { return false }
            cancelled = true
            return true
        }
        guard counted else { return }
        DispatchQueue.main.async { [self] in
            endIfOnTop(NSApp.abortModal)
        }
    }

    /// Ends the alert's loop only while it is the modal on top: a trust prompt over it keeps its own, and the next tick
    /// tries again.
    private func endIfOnTop(_ end: () -> Void) {
        if let alertWindow, NSApp.modalWindow === alertWindow {
            end()
        }
    }

    func execute(_ kind: PowerKind) -> Bool {
        guard !gate.withLock({ cancelled }) else { return false }
        let verb = kind == .restart ? "restart" : "shut down"
        DispatchQueue.global(qos: .utility).async {
            _ = NowPlayingHub.osascript(["tell application \"System Events\" to \(verb)"])
        }
        return true
    }

    /// Modal, so it cannot be missed. A one second timer in the common modes (which include the modal one) ticks the
    /// text down and stops the loop at zero. The answer is the loop's own: `.stop` is the expiry, anything else
    /// (Cancel, a cancel from the phone, the window closed) is a cancel. The deadline is the one in `counting`, which a
    /// sleep moves back to the full time, because the wall clock kept counting while the Mac slept.
    private func show(_ kind: PowerKind, seconds: Int, ended: (Bool) -> Void) {
        // Cancelled from the phone while the Automation prompt was up: the phone already knows, so nothing is shown.
        let alreadyCancelled = gate.withLock {
            if cancelled { counting = nil }
            return cancelled
        }
        if alreadyCancelled {
            ended(false)
            return
        }
        // The Automation prompt may have waited for the owner: the full time starts now, not when it was asked for.
        gate.withLock { counting?.deadline = Date().addingTimeInterval(TimeInterval(seconds)) }
        PowerControl.countdownRestarted()
        let alert = NSAlert()
        alert.messageText = Self.message(kind, seconds)
        alert.informativeText =
            kind == .restart
            ? tr("Power_RestartBody", "You asked your phone to restart this Mac. Press Cancel to stop it.")
            : tr("Power_ShutDownBody", "You asked your phone to shut down this Mac. Press Cancel to stop it.")
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        alertWindow = alert.window
        lastWall = Date()
        lastUptime = ProcessInfo.processInfo.systemUptime
        let timer = Timer(timeInterval: 1, repeats: true) { [self] _ in
            // Checked here, before the seconds are read: a wake notification can land after this tick, which would
            // already see zero. Uptime stops while the Mac sleeps and the wall clock does not.
            let wall = Date()
            let uptime = ProcessInfo.processInfo.systemUptime
            if wall.timeIntervalSince(lastWall) - (uptime - lastUptime) >= 5 {
                gate.withLock { counting?.deadline = wall.addingTimeInterval(TimeInterval(seconds)) }
                PowerControl.countdownRestarted()
            }
            lastWall = wall
            lastUptime = uptime
            let left = pending?.secondsLeft ?? 0
            alert.messageText = Self.message(kind, left)
            if gate.withLock({ cancelled }) {
                endIfOnTop(NSApp.abortModal)
            } else if left == 0 {
                endIfOnTop(NSApp.stopModal)
            }
        }
        RunLoop.main.add(timer, forMode: .common)
        NSApp.activate(ignoringOtherApps: true)
        let answer = alert.runModal()
        timer.invalidate()
        alert.window.orderOut(nil)
        alertWindow = nil
        // Expiry with a cancel already asked for ends as a cancel, so the phone's "" was true.
        let fired = gate.withLock {
            counting = nil
            return answer == .stop && !cancelled
        }
        ended(fired)
    }

    private static func message(_ kind: PowerKind, _ seconds: Int) -> String {
        kind == .restart
            ? tr("Power_RestartTitle", "This Mac will restart in %1$@ s.", String(seconds))
            : tr("Power_ShutDownTitle", "This Mac will shut down in %1$@ s.", String(seconds))
    }
}
