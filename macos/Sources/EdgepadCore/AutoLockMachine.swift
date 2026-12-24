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

    /// A link lost this soon after a sleep or wake is given the wait first: the owner may be waking the Mac.
    public static let suspendWindowMs: Int64 = 60_000

    private enum Trigger {
        case silent
        case lost
        case cancel
        case admitted
        case tick
    }

    public private(set) var state = AutoLockState.idle

    /// Whether the connected phone has auto-lock on.
    public var enabled = false

    /// The connected phone and the address it has on a network link, by its TEXT LINK_ID; the phones that switched
    /// auto-lock on, so one reconnecting keeps it until its CONTROL says otherwise; the two addresses one phone goes
    /// by; and the lost phones a wait or a countdown is running for, all of which must come back to end it. All
    /// lowercased.
    private var on: Set<String> = []
    private var alias: [String: String] = [:]
    private var lost: [(address: String, named: String?)] = []
    private var current: String?
    private var networkAddress: String?
    /// The connected phone has sent its CONTROL AUTO_LOCK since it was admitted.
    private var said = false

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

    /// The connected phone's CONTROL AUTO_LOCK.
    public func setEnabled(_ value: Bool) {
        enabled = value
        said = true
        for address in [current, networkAddress, current.flatMap { alias[$0] }].compactMap({ $0 }) {
            if value {
                on.insert(address)
            } else {
                on.remove(address)
            }
        }
    }

    /// Whether this Mac's own input can be seen during a countdown, to cancel it. Without that, a link lost just after a
    /// sleep or wake starts nothing.
    public var seesInput = true

    /// Only `.lost` and `.silent`, with `enabled` on, start anything: the countdown for a lost link, the wait before it
    /// for a silent one or for either just after a sleep or wake. True when `address` is now one of the lost phones a
    /// wait or a countdown is running for.
    @discardableResult
    public func onSessionEnded(_ cause: SessionEnd, nowMs: Int64, address: String = "") -> Bool {
        let suspended = aroundSleep(nowMs: nowMs)
        guard cause == .lost || cause == .silent, enabled, seesInput || !suspended else { return false }
        _ = step(cause == .lost && !suspended ? .lost : .silent, nowMs: nowMs)
        guard state == .waiting || state == .counting else { return false }
        // Lost before its TEXT LINK_ID: the network address it gave last time.
        let key = address.lowercased()
        lost.append((address: key, named: networkAddress ?? alias[key]))
        return true
    }

    /// A phone's session was admitted. A lost phone coming back ends its wait or countdown; another leaves it running.
    /// Either ends Locked. Auto-lock is on for it only if it had switched it on itself.
    public func admitted(_ address: String) {
        let key = address.lowercased()
        current = key
        networkAddress = nil
        said = false
        enabled = on.contains(key)
        if state == .locked {
            _ = step(.admitted, nowMs: 0)
        } else {
            back(key)
        }
    }

    /// The connected phone, on Bluetooth, says what its address is on a network link. A lost phone back over another
    /// kind of link ends its wait or countdown.
    public func named(_ address: String) {
        let key = address.lowercased()
        networkAddress = key
        if let current {
            alias[current] = key
            alias[key] = current
            if !said, on.contains(key) {
                enabled = true
            }
            if enabled {
                on.insert(current)
            }
        }
        if enabled {
            on.insert(key)
        }
        back(key)
    }

    /// The phone at this address is here again. The wait or the countdown ends once no lost phone is left.
    private func back(_ key: String) {
        let before = lost.count
        lost.removeAll { $0.address == key || $0.named == key }
        if lost.count < before, lost.isEmpty {
            _ = step(.cancel, nowMs: 0)
        }
    }

    /// The owner moved the mouse, pressed a key or pressed Cancel on this Mac: cancels only a countdown, which is on
    /// screen. A wait shows nothing, so input leaves it.
    public func onLocalInput() {
        if state == .counting {
            _ = step(.cancel, nowMs: 0)
        }
    }

    /// Ends a wait or a countdown: this Mac is already locked.
    public func cancel() {
        _ = step(.cancel, nowMs: 0)
    }

    public func onSuspend(nowMs: Int64) {
        // A wait goes on: its timer sees the sleep and starts it again. A countdown goes back to a full wait, so the
        // Mac never wakes unlocked with nothing left to lock it.
        suspendedAt = nowMs
        if state == .counting {
            wait(nowMs)
        }
    }

    /// Whether a sleep is at most `suspendWindowMs` old: a network that goes down then is the sleep's doing, not the
    /// owner's. The clock stops while the Mac sleeps, so this covers the wake too.
    public func aroundSleep(nowMs: Int64) -> Bool {
        suspendedAt.map { nowMs - $0 < Self.suspendWindowMs } ?? false
    }

    /// `.lock` exactly once, when the countdown reaches zero.
    public func poll(nowMs: Int64) -> AutoLockVerdict {
        step(.tick, nowMs: nowMs)
    }

    /// Whole seconds left, rounded up; zero unless counting.
    public func secondsLeft(nowMs: Int64) -> Int {
        state == .counting ? Int(max(0, (deadline - nowMs + 999) / 1000)) : 0
    }

    private func wait(_ nowMs: Int64) {
        deadline = nowMs + Self.silentWaitMs
        state = .waiting
        asleepAtWait = asleep()
        arm(Self.silentWaitMs)
    }

    /// Every transition. A trigger not listed for the current state is rejected and changes nothing.
    private func step(_ trigger: Trigger, nowMs: Int64) -> AutoLockVerdict {
        switch (state, trigger) {
        // From `locked` too: the owner may have unlocked without the lost phone while another stayed connected.
        case (.idle, .silent), (.locked, .silent):
            wait(nowMs)
        case (.idle, .lost), (.waiting, .lost), (.locked, .lost):
            disarm()
            deadline = nowMs + Self.countdownMs
            state = .counting
        case (.counting, .cancel), (.counting, .admitted), (.locked, .admitted), (.waiting, .cancel),
            (.waiting, .admitted):
            disarm()
            lost.removeAll()
            state = .idle
        case (.counting, .tick) where nowMs >= deadline:
            lost = []
            state = .locked
            return .lock
        default:
            break
        }
        return .none
    }
}

/// The app's side of the machine: the cause each session's end is given.
public final class AutoLockWatch {
    public let machine = AutoLockMachine(asleep: AutoLockMachine.systemAsleepMs)

    public init() {}

    /// A session ended. True when the countdown is running after it, for the app to show it.
    public func ended(
        address: String, live: Bool, current: Bool, goodbye: Bool, silent: Bool = false, nowMs: Int64
    ) -> Bool {
        machine.onSessionEnded(
            SessionEnd.of(live: live, current: current, goodbye: goodbye, silent: silent), nowMs: nowMs,
            address: address)
        return machine.state == .counting
    }

    public func admitted(address: String) {
        machine.admitted(address)
    }

    public func named(_ address: String) {
        machine.named(address)
    }
}
