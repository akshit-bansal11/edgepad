/// The picture size sent for a screen: inside what the viewer asked for and 1080p, never larger than the screen.
public enum FrameFit {
    private static let maxWidth = 1920
    private static let maxHeight = 1080
    /// The smallest side a CONFIG record may carry.
    private static let minSide = 160

    public static func fit(_ width: Int, _ height: Int, _ maxW: Int, _ maxH: Int) -> (width: Int, height: Int) {
        let across = Double(min(maxW, maxWidth)) / Double(width)
        let down = Double(min(maxH, maxHeight)) / Double(height)
        let scale = min(1, across, down)
        // NV12 has one chroma sample per two pixels each way.
        func even(_ side: Int) -> Int { max(minSide, Int((Double(side) * scale).rounded()) & ~1) }
        return (even(width), even(height))
    }
}

/// At most `size` frames on the way to the viewer, and the bit rate that follows from how often that limit is hit.
public struct SendWindow {
    public static let size = 3
    public static let startBitrate = 6_000_000
    public static let minBitrate = 1_500_000
    public static let maxBitrate = 12_000_000
    private static let period = 2000
    private static let fullLimit = period / 4
    private static let calmBeforeRaise = 4000

    private var unacked: [UInt32: Int] = [:]
    private var sequence: UInt32 = 0
    private var bitrate = startBitrate
    private var periodStart: Int?
    private var calmSince = 0
    private var fullSince: Int?
    private var fullFor = 0

    public init() {}

    public var canSend: Bool { unacked.count < Self.size }

    /// Takes a place in the window for a frame captured at `now` (milliseconds); its sequence number.
    public mutating func sent(_ now: Int) -> UInt32 {
        sequence &+= 1
        unacked[sequence] = now
        if unacked.count == Self.size {
            fullSince = now
        }
        return sequence
    }

    /// Frees the frame's place and says how long it took; nil for a number that is not waiting.
    public mutating func ack(_ seq: UInt32, _ now: Int) -> Int? {
        guard let captured = unacked.removeValue(forKey: seq) else { return nil }
        if let since = fullSince {
            fullFor += max(0, now - since)
            fullSince = nil
        }
        return max(0, now - captured)
    }

    public mutating func nextBitrate(_ now: Int) -> Int {
        guard let start = periodStart else {
            periodStart = now
            calmSince = now
            return bitrate
        }
        if now - start < Self.period {
            return bitrate
        }
        var full = fullFor
        if let since = fullSince {
            full += max(0, now - since)
            fullSince = now
        }
        if full > 0 {
            calmSince = now
        }
        if full > Self.fullLimit {
            bitrate = max(Self.minBitrate, bitrate / 4 * 3)
        } else if now - calmSince >= Self.calmBeforeRaise {
            bitrate = min(Self.maxBitrate, bitrate / 10 * 11)
            calmSince = now
        }
        periodStart = now
        fullFor = 0
        return bitrate
    }
}

/// Whether the panel saying who is watching is really in front of the owner. Anything macOS will not answer is false.
public struct PanelState: Equatable {
    public var visible: Bool
    public var miniaturized: Bool
    public var onActiveSpace: Bool
    /// Not wholly covered or hidden, by macOS's own reckoning (`occlusionState`).
    public var unoccluded: Bool
    public var onShownScreen: Bool

    public init(visible: Bool, miniaturized: Bool, onActiveSpace: Bool, unoccluded: Bool, onShownScreen: Bool) {
        self.visible = visible
        self.miniaturized = miniaturized
        self.onActiveSpace = onActiveSpace
        self.unoccluded = unoccluded
        self.onShownScreen = onShownScreen
    }

    public var shown: Bool { visible && !miniaturized && onActiveSpace && unoccluded && onShownScreen }
}

/// The display being captured, in global points (top-left origin, as CGEvent takes them) and in pixels. Another id,
/// place, size or scale is another picture.
public struct ScreenDisplay: Equatable {
    public let id: UInt32
    public let x: Double
    public let y: Double
    public let width: Double
    public let height: Double
    public let pixelWidth: Int
    public let pixelHeight: Int

    public init(id: UInt32, x: Double, y: Double, width: Double, height: Double, pixelWidth: Int, pixelHeight: Int) {
        self.id = id
        self.x = x
        self.y = y
        self.width = width
        self.height = height
        self.pixelWidth = pixelWidth
        self.pixelHeight = pixelHeight
    }

    /// Where a touch at `px`, `py` (0...65535 across the picture) lands, in points: a Retina display takes points,
    /// not the pixels it is captured in.
    public func point(_ px: UInt16, _ py: UInt16) -> (x: Double, y: Double) {
        (x + Double(px) * max(0, width - 1) / 65535, y + Double(py) * max(0, height - 1) / 65535)
    }
}

public enum ViewGate {
    /// The window server's word on this session. No dictionary, or no word that it is on the console, is locked, and so
    /// is a display that is asleep. `CGSSessionScreenIsLocked` is not documented by Apple.
    public static func locked(_ session: [String: Any]?, displayAsleep: Bool) -> Bool {
        guard let session, session["kCGSSessionOnConsoleKey"] as? Bool == true else { return true }
        return session["CGSSessionScreenIsLocked"] as? Bool == true || displayAsleep
    }

    /// Whether a picture of the screen may leave this Mac now. Asked before every frame.
    public static func mayLeave(stopped: Bool, locked: Bool, display: ScreenDisplay?, panel: PanelState?) -> Bool {
        !stopped && !locked && display != nil && panel?.shown == true
    }
}

/// An accumulating deadline: a loop woken on coarse timer ticks still averages one picture a period, and a pause does
/// not earn a burst.
public struct FramePacer {
    private let period: Double
    private var next = 0.0

    public init(period: Double) {
        self.period = period
    }

    public func due(_ now: Double) -> Bool { now >= next }

    public mutating func took(_ now: Double) {
        next = now - next > period ? now + period : next + period
    }
}

/// The encoder's AVCC output as the wire's Annex B.
public enum AnnexB {
    private static let start: [UInt8] = [0, 0, 0, 1]

    /// `data` is NAL units each led by a big-endian length of `lengthSize` bytes; `parameterSets` (SPS, PPS) go in
    /// front when the unit is a keyframe. Nil when a length runs past the data or nothing is in it.
    public static func convert(_ data: [UInt8], lengthSize: Int, parameterSets: [[UInt8]]) -> [UInt8]? {
        guard (1...4).contains(lengthSize) else { return nil }
        var units: [UInt8] = []
        var keyframe = false
        var at = 0
        while at < data.count {
            guard at + lengthSize <= data.count else { return nil }
            let length = data[at..<(at + lengthSize)].reduce(0) { $0 << 8 | Int($1) }
            at += lengthSize
            guard length > 0, length <= data.count - at else { return nil }
            keyframe = keyframe || data[at] & 0x1F == 5
            units += start
            units += data[at..<(at + length)]
            at += length
        }
        guard !units.isEmpty else { return nil }
        guard keyframe else { return units }
        guard !parameterSets.isEmpty else { return nil }
        return parameterSets.flatMap { start + $0 } + units
    }

    /// Whether the Annex B bytes hold a NAL unit of `type`.
    public static func holds(_ type: UInt8, _ unit: [UInt8]) -> Bool {
        guard unit.count > 3 else { return false }
        return (0..<(unit.count - 3)).contains {
            unit[$0] == 0 && unit[$0 + 1] == 0 && unit[$0 + 2] == 1 && unit[$0 + 3] & 0x1F == type
        }
    }
}
