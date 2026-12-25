/// What the capture tells its view, on the main thread.
public enum CaptureEvent {
    /// One access unit, Annex B, of the picture taken at `capturedAt` (the share's clock, milliseconds).
    case unit([UInt8], capturedAt: Int)
    /// The encoder gave nothing for a picture it was fed.
    case dropped
    case noEncoder
    case failed
    /// The stream is running; until then macOS may be asking the owner something.
    case started
    /// macOS's question was refused or closed.
    case noPermission
    /// The owner ended the capture from the system's own screen recording control.
    case stoppedByOwner
}

/// One capture and its encoder. Dropping it (`stop`) keeps no picture.
public protocol ScreenCapturing: AnyObject {
    /// Whether any picture has arrived.
    var hasPicture: Bool { get }
    /// Feeds the encoder the newest picture: one not yet sent, or with `keyframe` the one held. False when there is
    /// nothing to encode. An accepted picture is answered by exactly one event.
    func encode(keyframe: Bool) -> Bool
    func setBitrate(_ bitsPerSecond: Int)
    func stop()
}

/// The panel saying who is watching, with Stop.
public protocol ViewerPanel: AnyObject {
    var state: PanelState { get }
    /// Puts the panel on `display`, above other windows; asked again each second, as AppKit's screens can lag.
    func place(on display: ScreenDisplay?)
    func dismiss()
}

/// The half of screen viewing that touches macOS. Main thread only.
public protocol ScreenShare: AnyObject {
    /// Whether Screen Recording is allowed now.
    var permitted: Bool { get }
    /// Has macOS ask the owner. Only when a person opened a view.
    func askPermission()
    /// True when the session is locked, switched out or asleep, and when macOS will not say.
    var locked: Bool { get }
    /// The display to show, or nil with none.
    func display() -> ScreenDisplay?
    /// Milliseconds on a clock that never steps back.
    func now() -> Int
    /// Runs `body` every `milliseconds` until the closure returned is called.
    func every(milliseconds: Int, _ body: @escaping () -> Void) -> () -> Void
    func showPanel(phone: String, onStop: @escaping () -> Void) -> ViewerPanel
    func capture(
        _ display: ScreenDisplay, width: Int, height: Int, bitrate: Int,
        events: @escaping (CaptureEvent) -> Void
    ) -> ScreenCapturing
}

/// One phone watching this Mac's screen over its media socket, the twin of the Windows `ScreenStreamer`. Nothing is
/// captured until the panel saying who is watching is on screen, nor while the Mac is locked. Main thread only.
public final class ScreenView {
    private static let fps = 30
    private static let tickMs = 10
    private static let aliveMs = 1000
    private static let requestWaitMs = 10_000
    private static let panelWaitMs = 2000
    private static let stallMs = 3000
    private static let frameHeader = 7
    private static let unknownDelay = Int(UInt16.max)
    private static let asked = 160...4096

    private let share: ScreenShare
    private let transport: Transport
    private let input: InputSink
    private let phone: String
    /// Whether the owner has pressed Stop in this session, and the press itself.
    private let stopped: () -> Bool
    private let stop: () -> Void
    /// Told whether Screen Recording turned out to be refused.
    private let permission: (Bool) -> Void

    /// Called once, when the view is over.
    public var onEnded: (() -> Void)?
    public private(set) var isOver = false

    private var buffer: [UInt8] = []
    private var cancelTimer: (() -> Void)?
    private var window = SendWindow()
    private var pacer = FramePacer(period: 1000.0 / Double(ScreenView.fps))
    private var panel: ViewerPanel?
    private var capture: ScreenCapturing?
    /// Moved on with each capture, so a dropped one's late events are ignored.
    private var generation = 0
    private var shown: ScreenDisplay?
    private var maxSize: (width: Int, height: Int)?
    private var size = (width: 0, height: 0)
    private let openedAt: Int
    private var requestedAt = 0
    /// When the stream started; nil until it has.
    private var captureStarted: Int?
    private var encodingSince: Int?
    private var bitrate = SendWindow.startBitrate
    private var delay = ScreenView.unknownDelay
    private var nextAlive: Int
    private var wantKey = false
    private var blocked = false
    private var everPassed = false
    private var live = false

    public init(
        share: ScreenShare, transport: Transport, input: InputSink, phone: String, stopped: @escaping () -> Bool,
        stop: @escaping () -> Void, permission: @escaping (Bool) -> Void
    ) {
        self.share = share
        self.transport = transport
        self.input = input
        self.phone = phone
        self.stopped = stopped
        self.stop = stop
        self.permission = permission
        openedAt = share.now()
        nextAlive = openedAt
        cancelTimer = share.every(milliseconds: Self.tickMs) { [weak self] in self?.tick() }
    }

    /// Plain bytes from the phone, in arrival order.
    public func receive(_ bytes: [UInt8]) {
        guard !isOver else { return }
        buffer += bytes
        do {
            while !isOver, let record = try MediaWire.next(&buffer, fromSink: true) {
                try handle(record)
            }
        } catch {
            Log.write("The screen view ended: the phone sent a record that is not allowed")
            end()
        }
    }

    private func handle(_ record: MediaRecord) throws {
        guard maxSize != nil else {
            guard record.type == .request else { throw MediaWire.Refused() }
            try request(record.payload)
            return
        }
        switch record.type {
        case .ack:
            let seq = UInt32(truncatingIfNeeded: MediaWire.number(record.payload[...]))
            if let taken = window.ack(seq, share.now()) {
                delay = min(taken, Self.unknownDelay - 1)
            }
        case .keyframe:
            wantKey = true
        default:
            throw MediaWire.Refused()
        }
    }

    private func request(_ payload: [UInt8]) throws {
        let width = MediaWire.number(payload[0..<2])
        let height = MediaWire.number(payload[2..<4])
        guard Self.asked.contains(width), Self.asked.contains(height) else { throw MediaWire.Refused() }
        maxSize = (width, height)
        requestedAt = share.now()
        // A view opened after Stop is told so and closed, with nothing started.
        guard !stopped() else {
            finish(.stopped)
            return
        }
        guard share.permitted else {
            share.askPermission()
            permission(false)
            finish(.failed)
            return
        }
        permission(true)
        panel = share.showPanel(phone: phone) { [weak self] in self?.stopPressed() }
    }

    /// Whether the panel is up, so the menu can offer its Stop too.
    public var isShowing: Bool { panel != nil && !isOver }

    /// Stop, in the click itself: the session remembers it whatever becomes of this socket.
    public func stopPressed() {
        stop()
        finish(.stopped)
    }

    /// Says why, then ends.
    private func finish(_ code: MediaCode) {
        guard !isOver else { return }
        drop()
        send(.state, [code.rawValue])
        end()
    }

    /// Ends the view: nothing is captured, the panel goes and the socket closes. Idempotent.
    public func end() {
        guard !isOver else { return }
        isOver = true
        cancelTimer?()
        cancelTimer = nil
        drop()
        panel?.dismiss()
        panel = nil
        buffer = []
        transport.close()
        onEnded?()
        onEnded = nil
    }

    /// The capture, the encoder and every picture go together, and touch with them.
    private func drop() {
        generation += 1
        capture?.stop()
        capture = nil
        encodingSince = nil
        if live {
            live = false
            input.releaseButtons()
        }
    }

    /// The view is open and the Mac is locked, so the phone presses nothing.
    var inputHeld: Bool { !isOver && share.locked }

    /// A touch on the viewed screen; false unless a picture of it is live.
    public func point(_ x: UInt16, _ y: UInt16) -> Bool {
        guard live, !isOver, let display = shown, mayLeave() else { return false }
        let at = display.point(x, y)
        input.moveTo(x: at.x, y: at.y)
        return true
    }

    private func mayLeave() -> Bool {
        ViewGate.mayLeave(stopped: stopped(), locked: share.locked, display: shown, panel: panel?.state)
    }

    public func tick() {
        guard !isOver else { return }
        let now = share.now()
        guard let maxSize else {
            if now - openedAt >= Self.requestWaitMs {
                end()
            }
            return
        }
        guard !stopped() else {
            finish(.stopped)
            return
        }
        if now >= nextAlive {
            nextAlive = now + Self.aliveMs
            panel?.place(on: shown)
            send(.alive, [])
            guard !isOver else { return }
        }

        let display = share.display()
        if display != shown {
            drop()
            shown = display
            panel?.place(on: display)
        }

        guard mayLeave(), let display else {
            // A panel just ordered front is not yet reported on screen.
            if !everPassed && now - requestedAt < Self.panelWaitMs {
                return
            }
            if !blocked {
                blocked = true
                Log.write("The screen view is blocked: locked \(share.locked), display \(shown != nil)")
                send(.state, [MediaCode.blocked.rawValue])
                drop()
            }
            return
        }
        blocked = false
        everPassed = true

        guard let capture else {
            start(display, maxSize, now)
            return
        }

        let stalledSince = capture.hasPicture ? encodingSince : captureStarted
        if let stalledSince, now - stalledSince >= Self.stallMs {
            Log.write("The screen view ended: the capture or the encoder gave nothing for 3 s")
            finish(.failed)
            return
        }

        let next = window.nextBitrate(now)
        if next != bitrate {
            bitrate = next
            capture.setBitrate(next)
        }

        let at = Double(now)
        guard encodingSince == nil, window.canSend, pacer.due(at) else { return }
        // Set first: the event may come back before `encode` returns.
        let key = wantKey
        encodingSince = now
        wantKey = false
        if capture.encode(keyframe: key) {
            pacer.took(at)
        } else {
            encodingSince = nil
            wantKey = key
        }
    }

    private func start(_ display: ScreenDisplay, _ maxSize: (width: Int, height: Int), _ now: Int) {
        size = FrameFit.fit(display.pixelWidth, display.pixelHeight, maxSize.width, maxSize.height)
        generation += 1
        let mine = generation
        wantKey = true
        captureStarted = nil
        capture = share.capture(display, width: size.width, height: size.height, bitrate: bitrate) {
            [weak self] event in
            guard let self, !self.isOver, self.generation == mine else { return }
            self.take(event)
        }
    }

    private func take(_ event: CaptureEvent) {
        switch event {
        case .unit(let unit, let capturedAt):
            encodingSince = nil
            deliver(unit, capturedAt)
        case .dropped:
            encodingSince = nil
            wantKey = true
        case .started:
            captureStarted = share.now()
        case .noPermission:
            permission(false)
            finish(.failed)
        case .noEncoder:
            finish(.noEncoder)
        case .failed:
            // A display that changed or went takes its stream with it: the next tick starts on what is there now.
            if share.display() == shown {
                finish(.failed)
            } else {
                drop()
            }
        case .stoppedByOwner:
            stopPressed()
        }
    }

    private func deliver(_ unit: [UInt8], _ capturedAt: Int) {
        guard unit.count <= MediaWire.maxLength - Self.frameHeader, mayLeave() else {
            // The viewer misses this one, so the next it gets must stand alone.
            wantKey = true
            return
        }
        let key = AnnexB.holds(5, unit)
        if !live {
            // A new capture's first unit is its first keyframe; anything else cannot be decoded.
            guard key else {
                wantKey = true
                return
            }
            send(
                .config,
                MediaWire.littleEndian(UInt16(size.width)) + MediaWire.littleEndian(UInt16(size.height))
                    + [UInt8(Self.fps)])
            send(.state, [MediaCode.live.rawValue])
            guard !isOver else { return }
            live = true
        }
        let seq = window.sent(capturedAt)
        var payload = MediaWire.littleEndian(seq)
        payload.append(key ? 1 : 0)
        payload += MediaWire.littleEndian(UInt16(delay))
        payload += unit
        send(.frame, payload)
    }

    /// A send that finds the link dead ends the view.
    private func send(_ type: MediaType, _ payload: [UInt8]) {
        guard !isOver else { return }
        if !transport.send(MediaWire.encode(type, payload)) {
            Log.write("The screen view ended: the link stopped taking data")
            end()
        }
    }
}
