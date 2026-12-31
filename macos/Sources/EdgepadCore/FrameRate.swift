/// The frame rate, the bit rate and the frames allowed on the way, from what the viewer chose and what the link and
/// the encoder manage. Judged once a second; nothing is judged while no picture was due.
public struct FrameRate {
    public static let steps = [24, 30, 45, 60, 90, 120]
    public static let startBitrate = 6_000_000
    public static let minBitrate = 1_500_000
    public static let minInFlight = 3
    public static let maxInFlight = 12
    private static let lowest = 24
    private static let highest = 120
    /// The rate until a viewer says otherwise, and where a flexible one starts.
    private static let usual = 60
    private static let period = 1000
    private static let slackMs = 40
    // Fewer sent and none missed: the gaps between them slow the round trips, which then say nothing of the link.
    private static let sparsePictures = 10
    private static let memoryMs = 10_000
    private static let calmMs = 5000
    private static let maxWaitMs = 60_000
    private static let raiseMs = 4000

    public private(set) var fps = usual
    public private(set) var bitrate = startBitrate
    public private(set) var fixed = false
    /// The last judged second's mean round trip, milliseconds.
    public private(set) var roundTrip = 0
    private var maxFps = usual
    private var screen = highest

    private var periodStart: Int?
    private var sentCount = 0
    private var missedCount = 0
    private var tripSum = 0
    private var trips = 0
    private var workSum = 0
    private var works = 0
    /// Each judged second's lowest round trip, for the last `memoryMs`.
    private var lows: [(at: Int, ms: Int)] = []
    private var low: Int?
    private var shrink = 0
    private var lowSeconds = 0
    private var stepCalm = 0
    private var rateCalm = 0
    private var wait = calmMs
    private var raisedAt: Int?

    public init() {}

    public static func ceiling(_ fps: Int) -> Int {
        fps <= 30 ? 12_000_000 : fps <= 60 ? 20_000_000 : 30_000_000
    }

    /// Never above what this screen shows.
    public var cap: Int { max(Self.lowest, min(maxFps, screen, Self.highest)) }

    /// Frames on the way at most: the rate times the round trip and one, shrunk while the round trip is late.
    public var inFlight: Int {
        guard let low else { return Self.minInFlight }
        // A round trip far over the lowest is a queue, and a queue earns no room.
        let trip = shrink > 0 || roundTrip == 0 ? low : min(roundTrip, low + Self.slackMs)
        let fits = (fps * trip + 999) / 1000 + 1
        return max(Self.minInFlight, min(Self.maxInFlight, fits) - shrink)
    }

    public mutating func choose(maxFps: Int, fixed: Bool) {
        self.maxFps = maxFps
        self.fixed = fixed
        fps = fixed ? cap : min(fps, cap)
        bitrate = min(bitrate, Self.ceiling(fps))
    }

    public mutating func limit(screen hz: Int) {
        guard hz != screen else { return }
        let before = cap
        screen = hz
        if fixed || fps > cap {
            fps = cap
        } else if before < Self.usual && fps == before {
            // The rate was held by the old screen, not by the connection.
            fps = min(Self.usual, cap)
        }
        bitrate = min(bitrate, Self.ceiling(fps))
    }

    public mutating func sent() { sentCount += 1 }

    /// A picture that was due while the window was full.
    public mutating func missed() { missedCount += 1 }

    public mutating func acked(roundTrip ms: Int) {
        tripSum += ms
        trips += 1
        low = min(low ?? ms, ms)
        if let last = lows.indices.last, lows[last].at == periodStart {
            lows[last].ms = min(lows[last].ms, ms)
        } else if let periodStart {
            lows.append((periodStart, ms))
        }
    }

    /// The time one picture took here.
    public mutating func worked(_ ms: Int) {
        workSum += ms
        works += 1
    }

    public mutating func judge(_ now: Int) {
        guard let start = periodStart else {
            periodStart = now
            return
        }
        let elapsed = now - start
        guard elapsed >= Self.period else { return }
        let sparse = missedCount == 0 && sentCount < Self.sparsePictures
        lows.removeAll { now - $0.at > Self.memoryMs || (sparse && $0.at == start) }
        low = lows.map(\.ms).min()
        let pictures = sentCount + missedCount
        if pictures > 0 || trips > 0 {
            let trip = trips > 0 ? tripSum / trips : nil
            roundTrip = trip ?? roundTrip
            let slow = !sparse && (trip.map { $0 > (low ?? $0) + Self.slackMs } ?? false)
            // Above 85 % of the picture's time.
            let heavy = works > 0 && workSum * fps * 100 > works * 85 * 1000
            let full = missedCount * 10 > pictures
            if full || slow || heavy {
                trouble(now, full: full, late: slow, heavy: heavy)
            } else if !sparse {
                calm(now, elapsed)
            }
        }
        periodStart = now
        sentCount = 0
        missedCount = 0
        tripSum = 0
        trips = 0
        workSum = 0
        works = 0
    }

    private mutating func trouble(_ now: Int, full: Bool, late: Bool, heavy: Bool) {
        stepCalm = 0
        rateCalm = 0
        if late {
            shrink = min(shrink + 1, Self.maxInFlight - Self.minInFlight)
        }
        if heavy {
            stepDown(now)
        }
        guard full || late else { return }
        // Counted on the bit rate this second ran at, before it is lowered for the next.
        lowSeconds = bitrate <= Self.ceiling(fps) / 4 ? lowSeconds + 1 : 0
        bitrate = max(Self.minBitrate, bitrate / 4 * 3)
        if lowSeconds >= 2 {
            stepDown(now)
        }
    }

    private mutating func calm(_ now: Int, _ elapsed: Int) {
        lowSeconds = 0
        shrink = 0
        rateCalm += elapsed
        if rateCalm >= Self.raiseMs {
            rateCalm = 0
            bitrate = min(Self.ceiling(fps), bitrate / 10 * 11)
        }
        guard !fixed else { return }
        if let raised = raisedAt, now - raised >= Self.calmMs {
            raisedAt = nil
            wait = Self.calmMs
        }
        stepCalm += elapsed
        guard stepCalm >= wait, fps < cap else { return }
        fps = Self.steps.first { $0 > fps && $0 < cap } ?? cap
        raisedAt = now
        stepCalm = 0
    }

    private mutating func stepDown(_ now: Int) {
        lowSeconds = 0
        guard !fixed, let lower = Self.steps.last(where: { $0 < fps }) else { return }
        // A step up that did not hold makes the next one wait longer, so that the rate does not swing.
        if let raised = raisedAt, now - raised < Self.calmMs {
            wait = min(Self.maxWaitMs, wait * 2)
        }
        raisedAt = nil
        fps = lower
        bitrate = min(bitrate, Self.ceiling(lower))
    }
}
