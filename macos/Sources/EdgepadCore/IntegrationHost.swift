import Foundation

/// How many phones are linked now, for the permission broker and the agent readers. Thread-safe.
public final class LinkedPhones {
    private let gate = NSLock()
    private var count = 0

    public init() {}

    public var any: Bool {
        gate.lock()
        defer { gate.unlock() }
        return count > 0
    }

    public func add() {
        gate.lock()
        defer { gate.unlock() }
        count += 1
    }

    public func remove() {
        gate.lock()
        defer { gate.unlock() }
        count = max(0, count - 1)
    }
}

/// The process-wide dashboard pieces the app holds while the matching integration is on; each is nil while it is off.
/// One set is shared by every `IntegrationHost`: it takes the boards' and the broker's callbacks and hands them to each
/// host made on it, so a host never sets a callback of its own.
public final class DashboardParts {
    /// Claude Code or Codex on.
    public let sessions: SessionBoard?
    public let limits: LimitsBoard?
    public let spend: SpendBoard?
    public let broker: PermissionBroker?
    /// Codex on.
    public let codex: CodexWatcher?
    /// Claude Code on.
    public let claude: ClaudeSpend?
    /// Whether the agent's hook was heard since it was connected (`UsageStore.lastHeard` at least 0). Nil counts every
    /// agent as heard.
    public let agentHeard: ((String) -> Bool)?

    private let gate = NSLock()
    private var hosts: [WeakHost] = []

    public init(
        sessions: SessionBoard? = nil,
        limits: LimitsBoard? = nil,
        spend: SpendBoard? = nil,
        broker: PermissionBroker? = nil,
        codex: CodexWatcher? = nil,
        claude: ClaudeSpend? = nil,
        agentHeard: ((String) -> Bool)? = nil
    ) {
        self.sessions = sessions
        self.limits = limits
        self.spend = spend
        self.broker = broker
        self.codex = codex
        self.claude = claude
        self.agentHeard = agentHeard
        sessions?.changed = { [weak self] in self?.each { $0.sessionsChanged() } }
        limits?.changed = { [weak self] in self?.each { $0.limitsChanged() } }
        spend?.changed = { [weak self] in self?.each { $0.spendChanged() } }
        broker?.asked = { [weak self] prompt in self?.each { $0.ask(prompt) } }
        broker?.gone = { [weak self] id in self?.each { $0.gone(id) } }
    }

    func attach(_ host: IntegrationHost) {
        gate.lock()
        defer { gate.unlock() }
        hosts = hosts.filter { $0.host != nil } + [WeakHost(host: host)]
    }

    func detach(_ host: IntegrationHost) {
        gate.lock()
        defer { gate.unlock() }
        hosts = hosts.filter { $0.host != nil && $0.host !== host }
    }

    /// Every phone's DASH_WATCH together, so one phone leaving a page does not stop the files another still draws.
    func watchMask() -> Int {
        gate.lock()
        let live = hosts.compactMap(\.host)
        gate.unlock()
        return live.reduce(0) { $0 | $1.watchMaskNow }
    }

    private func each(_ body: (IntegrationHost) -> Void) {
        gate.lock()
        let live = hosts.compactMap(\.host)
        gate.unlock()
        for host in live {
            body(host)
        }
    }

    private struct WeakHost {
        weak var host: IntegrationHost?
    }
}

/// One phone link's side of the dashboard, made on one `DashboardParts`; `DashboardLink` makes it again whenever a
/// switch moves. Nothing runs until the phone asks: `onWatch` (DASH_WATCH) starts the stats reporter for bits 0, 1 and
/// 5, and sends limit and spend snapshots for bit 3 and then their changes; bits 2 and 4 are reserved (they were the
/// weather and the GitHub page) and do nothing. Sessions are sent on every change whatever the mask. Approvals go out
/// as BLOB PERM_ASK, their end as TEXT PERM_GONE. Every frame and blob is handed to the session on the main queue, which
/// is the only one a `Session` may be called on. The twin of the laptop core's IntegrationHost.
public final class IntegrationHost {
    public static let widgetsBit = StatsReporter.widgetsBit
    public static let screenBit = StatsReporter.screenBit
    public static let netBit = StatsReporter.netBit
    public static let aiBit = CodexWatcher.aiBit

    private let send: (Frame) -> Void
    private let blobs: BlobSender?
    private let settings: IntegrationSettings
    private let parts: DashboardParts
    private let stats: StatsSource?
    private let net: NetInfoSource?
    private let speed: SpeedTest
    private let onMain: (@escaping () -> Void) -> Void
    private let reporterTimer: ((@escaping () -> Void) -> Stoppable)?
    private let gate = NSLock()
    private var reporter: StatsReporter?
    private var watch = 0
    private var disposed = false
    // The last `maxEnded` ask ids that ended, newest last, so a PERM_ASK blob still queued for one is never sent.
    private static let maxEnded = 64
    private var ended: Set<String> = []
    private var endedOrder: [String] = []

    /// - Parameters:
    ///   - send: Writes one frame to this phone; only ever called on `onMain`.
    ///   - blobs: This session's blob sender; only ever called on `onMain`. Nil sends no approval blob.
    ///   - stats: The Mac's numbers, when this build has a source.
    ///   - onMain: Runs work on the session's queue, the main one. Tests run it inline.
    ///   - startTimer: Runs the action now and then every interval until stopped. Tests pass their own for the stats
    ///     reporter; without one the reporter uses its own.
    ///   - net: The Mac's connection facts, when this build has them; with it the phone gets NET_INFO and may run a
    ///     speed test.
    ///   - speedTest: The speed test runner; tests pass one with a fake transport.
    public init(
        send: @escaping (Frame) -> Void,
        blobs: BlobSender?,
        settings: IntegrationSettings,
        parts: DashboardParts,
        stats: StatsSource? = nil,
        onMain: @escaping (@escaping () -> Void) -> Void = { DispatchQueue.main.async(execute: $0) },
        startTimer: ((@escaping () -> Void, TimeInterval) -> Stoppable)? = nil,
        net: NetInfoSource? = nil,
        speedTest: SpeedTest? = nil
    ) {
        self.net = net
        speed = speedTest ?? SpeedTest()
        self.send = send
        self.blobs = blobs
        self.settings = settings
        self.parts = parts
        self.stats = stats
        self.onMain = onMain
        if let startTimer {
            reporterTimer = { startTimer($0, 1) }
        } else {
            reporterTimer = nil
        }
        parts.attach(self)
    }

    private func heard(_ agent: AgentToken) -> Bool {
        parts.agentHeard?(agent.rawValue) ?? true
    }

    private static let agentKeys = [
        AgentToken.claude.rawValue, AgentToken.codex.rawValue, AgentToken.gemini.rawValue,
        AgentToken.opencode.rawValue,
    ]

    private var agentsOn: Bool {
        Self.agentKeys.contains(where: settings.active)
    }

    /// Call once the session has sent FEATURES: sends the current sessions and lets the agent readers see the phone.
    public func start() {
        parts.codex?.evaluate()
        parts.claude?.evaluate()
        if settings.active(IntegrationSettings.claude), let board = parts.sessions, let claude = parts.claude {
            // Off the session thread: the board's own change notice sends the result when it differs.
            DispatchQueue.global(qos: .utility).async { board.seed(claude.listSessions()) }
        }
        if agentsOn && parts.sessions != nil {
            sessionsChanged()
        }
    }

    /// The FEATURES tokens of the switches that are on and usable now.
    public func features() -> [String] {
        var features: [String] = []
        if settings.flag(IntegrationSettings.stats) && stats != nil {
            features.append(Feature.stats.rawValue)
            if net != nil {
                features.append(Feature.netinfo.rawValue)
            }
        }
        // An agent counts once it actually works with Edgepad (heard from, Codex trusted), not as soon as its switch is on.
        if settings.active(IntegrationSettings.claude) && parts.sessions != nil && heard(AgentToken.claude) {
            features.append(Feature.claude.rawValue)
        }
        if settings.active(IntegrationSettings.codex) && parts.sessions != nil && heard(AgentToken.codex)
            && settings.flag(IntegrationSettings.codexTrusted)
        {
            features.append(Feature.codex.rawValue)
        }
        if settings.active(AgentToken.gemini.rawValue) && parts.sessions != nil && heard(AgentToken.gemini) {
            features.append(Feature.gemini.rawValue)
        }
        if settings.active(AgentToken.opencode.rawValue) && parts.sessions != nil && heard(AgentToken.opencode) {
            features.append(Feature.opencode.rawValue)
        }
        if settings.flag(IntegrationSettings.developer) {
            features.append(Feature.developer.rawValue)
        }
        return features
    }

    /// The TEXT UNAVAILABLE entries (`feature:reason`): stats switched off here, or on but without a source.
    public func unavailable() -> [String] {
        var reasons: [String] = []
        if !settings.flag(IntegrationSettings.stats) {
            reasons.append(Feature.stats.rawValue + ":" + UnavailableReason.off.rawValue)
        } else if stats == nil {
            reasons.append(Feature.stats.rawValue + ":" + UnavailableReason.unsupported.rawValue)
        }
        // The AI tools the phone has a tile for: off here is said, so it does not read as missing.
        let tools = [
            (IntegrationSettings.claude, Feature.claude),
            (IntegrationSettings.codex, Feature.codex),
        ]
        for (key, feature) in tools where !settings.active(key) {
            reasons.append(feature.rawValue + ":" + UnavailableReason.off.rawValue)
        }
        return reasons
    }

    /// The phone's PERM_ANSWER. False (counted as dropped) when no ask waits for it.
    public func answer(_ wire: String) -> Bool {
        parts.broker?.answer(wire) ?? false
    }

    /// The phone's SPEED_TEST: true starts one speed test (ignored while one runs, and when this Mac does not name
    /// `Feature.netinfo`), false cancels the running one. The result is pushed as TEXT SPEED_RESULT. Never blocks the
    /// caller.
    public func onSpeedTest(_ start: Bool) {
        gate.lock()
        let live = !disposed
        gate.unlock()
        guard live else { return }
        if !start {
            speed.cancel()
        } else if net != nil, stats != nil, settings.flag(IntegrationSettings.stats) {
            speed.start { [weak self] result in
                self?.push(.text(kind: TextKind.speedResult.rawValue, value: SpeedWire.encode(result)))
            }
        }
    }

    var watchMaskNow: Int {
        gate.lock()
        defer { gate.unlock() }
        return watch
    }

    /// The phone's DASH_WATCH, 0..63 (the Dispatcher drops anything larger). Bits 2 and 4 are reserved and ignored.
    public func onWatch(_ mask: Int) {
        gate.lock()
        guard !disposed else {
            gate.unlock()
            return
        }
        let before = watch
        watch = mask
        let aiGained = before & Self.aiBit == 0 && mask & Self.aiBit != 0
        let netGained = before & Self.netBit == 0 && mask & Self.netBit != 0
        if mask & (Self.widgetsBit | Self.screenBit | Self.netBit) != 0, reporter == nil, let stats,
            settings.flag(IntegrationSettings.stats)
        {
            reporter = StatsReporter(
                source: stats, send: { [weak self] frame in self?.push(frame) }, startTimer: reporterTimer, net: net)
        }
        let statsReporter = reporter
        gate.unlock()

        statsReporter?.setWatch(mask)
        let combined = parts.watchMask()
        parts.codex?.setWatch(combined)
        parts.claude?.setWatch(combined)
        if aiGained && agentsOn {
            sendLimits()
            sendSpend()
        }
        if netGained, let last = speed.last {
            push(.text(kind: TextKind.speedResult.rawValue, value: SpeedWire.encode(last)))
        }
    }

    /// Stops every timer and lets go of the parts. The caller stops counting this phone first, so a waiting approval
    /// goes back to the agent's own prompt when no phone is left.
    public func dispose() {
        gate.lock()
        guard !disposed else {
            gate.unlock()
            return
        }
        disposed = true
        let statsReporter = reporter
        reporter = nil
        speed.dispose()
        gate.unlock()

        statsReporter?.dispose()
        parts.detach(self)
        let combined = parts.watchMask()
        parts.codex?.setWatch(combined)
        parts.claude?.setWatch(combined)
        parts.broker?.phonesChanged()
        parts.codex?.evaluate()
        parts.claude?.evaluate()
    }

    // ---- told by the parts

    func sessionsChanged() {
        guard let sessions = parts.sessions, !isDisposed else { return }
        push(.text(kind: TextKind.sessions.rawValue, value: DashWire.encodeSessions(sessions.snapshot())))
    }

    func limitsChanged() {
        if watching(Self.aiBit) {
            sendLimits()
        }
    }

    func spendChanged() {
        if watching(Self.aiBit) {
            sendSpend()
        }
    }

    // The broker announces an ask outside its lock, so its end can be queued first; the check right before the send
    // keeps a sheet that already ended off the phone. Urgent: a person waits on it.
    func ask(_ prompt: PermPrompt) {
        let label = DashWire.permLabel(prompt.id, complete: prompt.complete)
        let body = Array(prompt.body.utf8)
        let id = prompt.id
        onMain { [weak self] in
            guard let self, !self.isDisposed, !self.hasEnded(id) else { return }
            let over: () -> Bool = { [weak self] in self?.hasEnded(id) ?? true }
            self.blobs?.send(.permAsk, label: label, data: body, abandoned: over, urgent: true)
        }
    }

    func gone(_ id: String) {
        gate.lock()
        if !ended.contains(id) {
            ended.insert(id)
            endedOrder.append(id)
            if endedOrder.count > Self.maxEnded {
                ended.remove(endedOrder.removeFirst())
            }
        }
        gate.unlock()
        push(.text(kind: TextKind.permGone.rawValue, value: id))
    }

    private func hasEnded(_ id: String) -> Bool {
        gate.lock()
        defer { gate.unlock() }
        return ended.contains(id)
    }

    // ---- sending

    private var isDisposed: Bool {
        gate.lock()
        defer { gate.unlock() }
        return disposed
    }

    private func watching(_ bit: Int) -> Bool {
        gate.lock()
        defer { gate.unlock() }
        return !disposed && watch & bit != 0
    }

    private func sendLimits() {
        if let limits = parts.limits {
            let windows = limits.snapshot().filter { $0.window != LimitWindow.context }
            push(.text(kind: TextKind.limits.rawValue, value: DashWire.encodeLimits(windows)))
        }
    }

    private func sendSpend() {
        if let spend = parts.spend {
            push(.text(kind: TextKind.spend.rawValue, value: DashWire.encodeSpend(spend.snapshot())))
        }
    }

    // Only queued here; the dead-link check and the write happen on the session's queue.
    private func push(_ frame: Frame) {
        onMain { [weak self] in
            guard let self, !self.isDisposed else { return }
            self.send(frame)
        }
    }
}

/// One phone session's side of the dashboard, from the moment the session goes live to its end: the phone is counted
/// for as long as it lives, and its `IntegrationHost` is made again on the newest parts whenever a switch moves
/// (`rebuild`). Main queue only.
public final class DashboardLink {
    private let phones: LinkedPhones
    private let makeHost: () -> IntegrationHost
    private let unsupported: () -> [String]
    private var host: IntegrationHost
    private var watch = 0
    private var disposed = false

    /// - Parameters:
    ///   - makeHost: A host on the app's current parts, writing to this session.
    ///   - unsupported: TEXT UNAVAILABLE entries the app adds (an agent on whose hook socket could not open).
    public init(
        phones: LinkedPhones, makeHost: @escaping () -> IntegrationHost,
        unsupported: @escaping () -> [String] = { [] }
    ) {
        self.phones = phones
        self.makeHost = makeHost
        self.unsupported = unsupported
        phones.add()
        host = makeHost()
    }

    public func features() -> [String] {
        host.features()
    }

    public func unavailable() -> [String] {
        host.unavailable() + unsupported()
    }

    /// Once FEATURES has gone out.
    public func start() {
        host.start()
    }

    /// The phone's DASH_WATCH.
    public func onWatch(_ mask: Int) {
        watch = mask
        host.onWatch(mask)
    }

    /// The phone's SPEED_TEST.
    public func onSpeedTest(_ start: Bool) {
        host.onSpeedTest(start)
    }

    /// The phone's PERM_ANSWER.
    public func answer(_ wire: String) -> Bool {
        host.answer(wire)
    }

    /// A switch moved: the host is made again on the newest parts and given the phone's watch.
    public func rebuild() {
        guard !disposed else { return }
        let old = host
        host = makeHost()
        old.dispose()
        host.start()
        host.onWatch(watch)
    }

    /// The session ended. The phone stops being counted first, so the host's dispose sees it gone. Runs once, here or
    /// when the link is let go of without it, so a lost link never leaves a phone counted.
    public func dispose() {
        guard !disposed else { return }
        disposed = true
        phones.remove()
        host.dispose()
    }

    deinit {
        dispose()
    }
}
