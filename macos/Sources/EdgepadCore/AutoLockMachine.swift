import Foundation

/// How an admitted phone's session ended, as the session saw it.
public enum SessionEnd: Equatable {
    /// The phone sent GOODBYE first: the user disconnected or the app is exiting.
    case goodbye
    /// The link dropped with no GOODBYE: out of range, cable pulled, phone killed.
    case lost
    /// Trust or the PIN was refused.
    case refused
    /// A second phone took the link over.
    case replaced
    /// The handshake never completed.
    case noHandshake
    /// The phone only went quiet and this Mac ended the session: maybe lost, maybe lying idle with its screen off, so
    /// the countdown waits `AutoLockMachine.silentWaitMs` before it starts.
    case silent

    /// The cause as the app can tell it: a session that never went live never completed the handshake (a refusal
    /// included), a live one that is no longer the phone in use was replaced, and the phone in use either said GOODBYE
    /// or was lost.
    public static func of(live: Bool, current: Bool, goodbye: Bool, silent: Bool = false) -> SessionEnd {
        guard live else { return .noHandshake }
        guard current else { return .replaced }
        if goodbye { return .goodbye }
        return silent ? .silent : .lost
    }
}

public enum AutoLockState: Equatable {
    case idle
    case counting
    case locked
    /// A silent phone, given time to be heard again before the countdown.
    case waiting
}

public enum AutoLockVerdict: Equatable {
    case none
    case lock
}

/// Whether to lock the Mac after its phone's link is lost. App-level, never per session: a session ends before the
/// countdown does. Pure: every call is handed the time, in milliseconds on one monotonic clock, so a test drives it by
/// hand. Main thread only, like `Session`. The Swift twin of the shared core's `AutoLockMachine`.
public final class AutoLockMachine {
    public static let countdownMs: Int64 = 30_000

    /// With the 30 s of silence before it and `countdownMs` after it, 2 minutes from the last word to the lock.
    public static let silentWaitMs: Int64 = 60_000

    /// A suspend this recent means the lock screen is already coming, so a lost link starts nothing.
    public static let suspendWindowMs: Int64 = 60_000

    private enum Trigger {
        case silent
        case lost
        case cancel
        case admitted
        case tick
    }

    public private(set) var state = AutoLockState.idle

    /// The phone's CONTROL AUTO_LOCK. Cleared on every admitted session, so a phone that never sends it never inherits
    /// another's.
    public var enabled = false

    private var deadline: Int64 = 0
    private var suspendedAt: Int64?

    /// Runs `work` after `seconds`; the closure returned cancels it.
    public typealias After = (_ seconds: TimeInterval, _ work: @escaping () -> Void) -> () -> Void

    private let clock: () -> Int64
    /// The one timer of a wait: armed on entering `waiting` and again after a sleep, cancelled on leaving it. It only
    /// starts the countdown, so it can neither lock nor swallow the lock: that verdict is `poll`'s alone, which the
    /// countdown's own tick calls.
    private let after: After
    private var cancelWait: (() -> Void)?

    /// A wait over a silent phone ran out and the countdown has started: show it.
    public var waitOver: (() -> Void)?

    /// Milliseconds this Mac has spent asleep, from any starting point, never by the wall clock, which is set and synced.
    /// Nil when the clocks cannot be read, which counts as no sleep, so the lock still happens.
    private let asleep: () -> Int64?
    private var asleepAtWait: Int64?

    /// CLOCK_MONOTONIC_RAW, which advances during sleep, less CLOCK_UPTIME_RAW, which does not (clock_gettime(3)).
    public static func systemAsleepMs() -> Int64? {
        let all = clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW)
        let awake = clock_gettime_nsec_np(CLOCK_UPTIME_RAW)
        guard all != 0, awake != 0 else { return nil }
        return (Int64(clamping: all) - Int64(clamping: awake)) / 1_000_000
    }

    public init(
        asleep: @escaping () -> Int64?,
        clock: @escaping () -> Int64 = { Int64(ProcessInfo.processInfo.systemUptime * 1000) },
        after: @escaping After = { seconds, work in
            let item = DispatchWorkItem(block: work)
            DispatchQueue.main.asyncAfter(deadline: .now() + seconds, execute: item)
            return { item.cancel() }
        }
    ) {
        self.asleep = asleep
        self.clock = clock
        self.after = after
    }

    private func arm(_ waitMs: Int64) {
        cancelWait?()
        cancelWait = after(TimeInterval(waitMs) / 1000) { [weak self] in self?.elapsed() }
    }

    private func disarm() {
        cancelWait?()
        cancelWait = nil
    }

    /// `waiting` to `counting`, or a fresh wait after a sleep.
    private func elapsed() {
        guard state == .waiting else { return }
        // The Mac slept during the wait, so the time left over is stale: a full wait starts again from the wake. Giving
        // up instead would let the Mac wake unlocked, with the phone gone, and stay that way.
        if let before = asleepAtWait, let slept = asleep(), slept - before >= 5_000 {
            asleepAtWait = slept
            deadline = clock() + Self.silentWaitMs
            arm(Self.silentWaitMs)
            return
        }
        // A timer can run a little ahead of the clock; giving up here would leave the Mac unlocked for good.
        let now = clock()
        guard now >= deadline else {
            arm(deadline - now)
            return
        }
        disarm()
        deadline = now + Self.countdownMs
        state = .counting
        waitOver?()
    }

    /// Only `.lost` and `.silent`, with `enabled` on and no suspend in the last minute, start anything: the countdown
    /// for a lost link, the wait before it for a silent one.
    public func onSessionEnded(_ cause: SessionEnd, nowMs: Int64) {
        let suspended = suspendedAt.map { nowMs - $0 < Self.suspendWindowMs } ?? false
        if cause == .lost || cause == .silent, enabled, !suspended {
            _ = step(cause == .lost ? .lost : .silent, nowMs: nowMs)
        }
    }

    /// A phone's session was admitted: the caller checks it is the same phone. Cancels a countdown, and ends Locked.
    public func onLinkBack() {
        enabled = false
        _ = step(.admitted, nowMs: 0)
    }

    /// The owner moved the mouse, pressed a key or pressed Cancel on this Mac: cancels only a countdown, which is on
    /// screen. A wait shows nothing, so input leaves it.
    public func onLocalInput() {
        if state == .counting {
            _ = step(.cancel, nowMs: 0)
        }
    }

    /// Ends a wait or a countdown: the lost phone is back, or this Mac is already locked.
    public func cancel() {
        _ = step(.cancel, nowMs: 0)
    }

    public func onSuspend(nowMs: Int64) {
        // A silent phone's wait goes on: its timer sees the sleep and starts it again.
        suspendedAt = nowMs
    }

    /// `.lock` exactly once, when the countdown reaches zero.
    public func poll(nowMs: Int64) -> AutoLockVerdict {
        step(.tick, nowMs: nowMs)
    }

    /// Whole seconds left, rounded up; zero unless counting.
    public func secondsLeft(nowMs: Int64) -> Int {
        state == .counting ? Int(max(0, (deadline - nowMs + 999) / 1000)) : 0
    }

    /// Every transition. A trigger not listed for the current state is rejected and changes nothing.
    private func step(_ trigger: Trigger, nowMs: Int64) -> AutoLockVerdict {
        switch (state, trigger) {
        case (.idle, .silent):
            deadline = nowMs + Self.silentWaitMs
            state = .waiting
            asleepAtWait = asleep()
            arm(Self.silentWaitMs)
        case (.idle, .lost), (.waiting, .lost):
            disarm()
            deadline = nowMs + Self.countdownMs
            state = .counting
        case (.counting, .cancel), (.counting, .admitted), (.locked, .admitted), (.waiting, .cancel),
            (.waiting, .admitted):
            disarm()
            state = .idle
        case (.counting, .tick) where nowMs >= deadline:
            state = .locked
            return .lock
        default:
            break
        }
        return .none
    }
}

/// The app's side of the machine: which phone was lost, so only that phone coming back cancels the countdown, and the
/// cause each session's end is given.
public final class AutoLockWatch {
    public let machine = AutoLockMachine(asleep: AutoLockMachine.systemAsleepMs)
    private var lostAddress: String?
    /// The address the phone in use has on a network link, by its TEXT LINK_ID, and that of the lost one.
    private var networkAddress: String?
    private var lostNetworkAddress: String?

    public init() {}

    /// A session ended. True when the countdown is running after it, for the app to show it.
    public func ended(
        address: String, live: Bool, current: Bool, goodbye: Bool, silent: Bool = false, nowMs: Int64
    ) -> Bool {
        let was = machine.state
        machine.onSessionEnded(
            SessionEnd.of(live: live, current: current, goodbye: goodbye, silent: silent), nowMs: nowMs)
        if was == .idle, machine.state == .counting || machine.state == .waiting {
            lostAddress = address
            lostNetworkAddress = networkAddress
        }
        return machine.state == .counting
    }

    /// A phone was admitted. The lost phone coming back cancels the countdown; another phone leaves it running. Either
    /// way the switch goes off until the new phone sends its own CONTROL AUTO_LOCK.
    public func admitted(address: String) {
        networkAddress = nil
        if machine.state == .counting || machine.state == .waiting, !isLost(address) {
            machine.enabled = false
        } else {
            machine.onLinkBack()
            lostAddress = nil
            lostNetworkAddress = nil
        }
    }

    /// The phone in use, on Bluetooth, says what its address is on a network link. The lost phone back over another
    /// kind of link cancels its countdown; the switch stays as this phone set it.
    public func named(_ address: String) {
        networkAddress = address
        if machine.state == .counting || machine.state == .waiting, isLost(address) {
            machine.cancel()
        }
    }

    private func isLost(_ address: String) -> Bool {
        [lostAddress, lostNetworkAddress].contains { $0?.caseInsensitiveCompare(address) == .orderedSame }
    }
}
