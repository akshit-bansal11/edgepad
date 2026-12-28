import Foundation

/// Whether strokes are being taken at all, and from where they may come.
public enum BoardMode: Equatable {
    case off
    /// The overlay is up and every tool draws on it.
    case annotate
    /// Nothing is shown on this Mac and only the pen tool is accepted: a signature is a pen line.
    case sign
}

/// What a stroke draws, the twin of the laptop core's StrokeTool: pen and highlighter keep every point, the shapes two.
public enum StrokeTool: Int, CaseIterable {
    case pen
    case highlighter
    case line
    case arrow
    case rectangle
    case ellipse
    /// A dot that follows the finger: one point, never stored in the board's strokes, gone at pen up.
    case laser
    /// The laser plus a short fading trail: the points of the last `Stroke.trailWindowMs` ms, never stored, gone at pen up.
    case laserTrail
    /// Removes every stroke its path touches; never stored itself. Undo brings the strokes back.
    case eraser
    /// A freehand line that glows while the finger is down and fades after it lifts; never stored for undo.
    case laserPen
}

/// A point as the phone sent it: 0 is the left/top edge of the Mac's screen, 65535 the right/bottom.
public struct NormPoint: Equatable {
    public let x: UInt16
    public let y: UInt16

    public init(_ x: UInt16, _ y: UInt16) {
        self.x = x
        self.y = y
    }
}

/// The colours `ControlId.penColor` indexes, by position, as 0xRRGGBB. A test holds them to the PALETTE rows of
/// `protocol/actions.txt`. A colour of the phone's own choosing arrives as `TextKind.penRgb` and only through
/// `PenStyle.parseRgb`.
public enum Palette {
    public static let count = 8

    private static let rgb: [UInt32] = [
        0x00_0000,  // BLACK
        0xFF_FFFF,  // WHITE
        0xFF_3B30,  // RED
        0xFF_9500,  // ORANGE
        0xFF_CC00,  // YELLOW
        0x34_C759,  // GREEN
        0x00_68D6,  // BLUE
        0xAF_52DE,  // PURPLE
    ]

    /// The 0xRRGGBB colour at `index`, or nil when the index is not in the palette.
    public static func colour(_ index: Int) -> UInt32? {
        rgb.indices.contains(index) ? rgb[index] : nil
    }
}

/// What the next stroke will look like, fixed when its finger goes down so a later change never repaints ink already
/// on the screen. Width and opacity are the phone's own numbers (SET PEN_WIDTH and PEN_OPACITY), kept as sent and
/// turned into pixels and alpha only where a stroke is drawn.
public struct PenStyle: Equatable {
    /// 20 steps are 0.4% of the screen's height, the pen's width before the phone could choose, and a round number
    /// to send as the phone's default.
    public static let defaultWidth = 20
    /// Below this the width is the 0.1% floor: 1...4 are accepted and all mean 5, so a slider may start at 5.
    public static let minWidth = 5
    public static let maxWidth = 100
    public static let defaultOpacity = 100
    public static let minOpacity = 10
    public static let maxOpacity = 100

    /// The highlighter is this many times as wide as the pen is set to be, which is today's 2% against 0.4%.
    public static let highlighterWidths: Float = 5

    /// One width step is 0.02% of the screen's height, written as a divisor so 20 steps are exactly 0.004.
    private static let widthStep: Float = 5000

    /// Black, the first palette colour, at the default width and fully opaque.
    public static let `default` = PenStyle(rgb: 0x00_0000, width: defaultWidth, opacity: defaultOpacity)

    /// 0xRRGGBB, from the palette or from `parseRgb`; nothing else can reach it.
    public var rgb: UInt32
    /// 1...100, in steps of 0.02% of the screen's height.
    public var width: Int
    /// 10...100 percent.
    public var opacity: Int

    public init(rgb: UInt32, width: Int, opacity: Int) {
        self.rgb = rgb
        self.width = width
        self.opacity = opacity
    }

    public static func isWidth(_ value: Int) -> Bool {
        (1...maxWidth).contains(value)
    }

    public static func isOpacity(_ value: Int) -> Bool {
        (minOpacity...maxOpacity).contains(value)
    }

    /// The pen's width as a share of the screen's height, 0.001 to 0.02.
    public var penShare: Float {
        Float(max(PenStyle.minWidth, width)) / PenStyle.widthStep
    }

    /// Exactly six hex digits, either case, and nothing around them: no "#", no sign, no space, no "0x". Read byte by
    /// byte because a string's own count is in characters, where "\r\n" is one, and this one string is the phone's to
    /// choose.
    public static func parseRgb(_ text: String) -> UInt32? {
        let bytes = Array(text.utf8)
        guard bytes.count == 6 else { return nil }

        var value: UInt32 = 0
        for byte in bytes {
            let digit: UInt32
            switch byte {
            case UInt8(ascii: "0")...UInt8(ascii: "9"):
                digit = UInt32(byte - UInt8(ascii: "0"))
            case UInt8(ascii: "A")...UInt8(ascii: "F"):
                digit = UInt32(byte - UInt8(ascii: "A")) + 10
            case UInt8(ascii: "a")...UInt8(ascii: "f"):
                digit = UInt32(byte - UInt8(ascii: "a")) + 10
            default:
                return nil
            }
            value = value << 4 | digit
        }
        return value
    }
}

/// One finger-down to finger-up. Freehand tools keep every point; the shape tools keep the down point and the
/// latest one, because a shape is only ever its two corners.
public final class Stroke {
    /// The highlighter is translucent so the text under it stays readable: 35% of its colour, times the opacity the
    /// phone set. It is stroked once per path, so an overlapping stretch of one stroke is not darker than the rest.
    public static let highlighterAlpha: Float = 0.35

    /// Either laser is always this red; its size comes from the pen width.
    static let laserRgb: UInt32 = 0xFF_1A1A

    /// How long a point stays in the trailing laser's trail, in milliseconds.
    public static let trailWindowMs: Int64 = 250

    /// The arrow head's wings are this many pen widths long.
    private static let headWidths: Float = 4

    /// Radians between the shaft and a wing, a little under 30 degrees.
    private static let headAngle: Float = 0.5

    public let tool: StrokeTool

    public let style: PenStyle

    public internal(set) var points: [NormPoint]

    /// When each of `points` arrived (laser strokes only), same order and length.
    public internal(set) var pointMs: [Int64]

    /// When the last PEN event of this stroke arrived; the laser's watchdog runs from it.
    public internal(set) var lastEventMs: Int64

    /// When the laser pen's finger lifted, on the board's clock; nil while it is down and for every other tool.
    public internal(set) var releasedMs: Int64?

    public init(
        tool: StrokeTool, style: PenStyle, points: [NormPoint] = [], pointMs: [Int64] = [], lastEventMs: Int64 = 0
    ) {
        self.tool = tool
        self.style = style
        self.points = points
        self.pointMs = pointMs
        self.lastEventMs = lastEventMs
    }

    /// The colour as 0xRRGGBB, without the alpha `alpha` gives it.
    public var rgb: UInt32 {
        isLaser ? Stroke.laserRgb : style.rgb
    }

    /// The ink's alpha, 0...1: the opacity the phone set, and for the highlighter that of its 35%.
    public var alpha: Float {
        if isLaser { return 1 }
        return (tool == .highlighter ? Stroke.highlighterAlpha : 1) * Float(style.opacity) / 100
    }

    /// Either laser: sized from the pen width, never stored.
    public var isLaser: Bool { tool == .laser || tool == .laserTrail }

    /// The laser dot's radius in pixels: 0.05% of the screen's height per width step (10, 15, 20 are 0.5, 0.75, 1.0%), at least 2.
    public func laserRadiusPx(height: Int) -> Float { max(2, Float(style.width) * 0.0005 * Float(height)) }

    private var isShape: Bool {
        tool == .line || tool == .arrow || tool == .rectangle || tool == .ellipse
    }

    /// The width as a share of the screen's height, so a stroke looks alike on any display; at least one pixel.
    public func widthPx(height: Int) -> Float {
        if isLaser { return 2 * laserRadiusPx(height: height) }
        return max(1, style.penShare * (tool == .highlighter ? PenStyle.highlighterWidths : 1) * Float(height))
    }

    /// The points in pixels of a `width` by `height` screen, y down.
    public func path(width: Int, height: Int) -> [SIMD2<Float>] {
        points.map { SIMD2(Float($0.x) / 65535 * Float(width - 1), Float($0.y) / 65535 * Float(height - 1)) }
    }

    /// The outer ends of an arrow head, which meet the tip at the shaft's end. Empty for anything but an arrow,
    /// and for an arrow with no length yet, which has no direction to point in.
    public func arrowWings(width: Int, height: Int) -> [SIMD2<Float>] {
        let line = path(width: width, height: height)
        guard tool == .arrow, line.count >= 2, line[1] != line[0] else { return [] }

        let along = line[0] - line[1]
        let length = (along * along).sum().squareRoot()
        let back = along / length * (Stroke.headWidths * widthPx(height: height))
        return [line[1] + Stroke.rotate(back, Stroke.headAngle), line[1] + Stroke.rotate(back, -Stroke.headAngle)]
    }

    /// The box the ink fills, half the stroke's width beyond every point; nil before any point.
    public func ink(width: Int, height: Int) -> (min: SIMD2<Float>, max: SIMD2<Float>)? {
        let all = path(width: width, height: height) + arrowWings(width: width, height: height)
        guard let first = all.first else { return nil }

        let half = SIMD2<Float>(repeating: widthPx(height: height) / 2)
        let low = all.reduce(first) { pointwiseMin($0, $1) }
        let high = all.reduce(first) { pointwiseMax($0, $1) }
        return (low - half, high + half)
    }

    /// A shape keeps two points: the down point, then wherever the finger is now.
    func extend(_ point: NormPoint, nowMs: Int64 = 0) {
        if isLaser { lastEventMs = nowMs }
        if tool == .laser {
            points = [point]
            pointMs = [nowMs]
        } else if tool == .laserTrail {
            points.append(point)
            pointMs.append(nowMs)
            trimTrail(nowMs: nowMs)
        } else if isShape && points.count > 1 {
            points[1] = point
        } else {
            points.append(point)
        }
    }

    /// Drops the trail's points older than `trailWindowMs`, always keeping the newest (the dot).
    func trimTrail(nowMs: Int64) {
        guard tool == .laserTrail, pointMs.count == points.count else { return }
        var drop = 0
        while drop < points.count - 1 && nowMs - pointMs[drop] > Stroke.trailWindowMs { drop += 1 }
        points.removeFirst(drop)
        pointMs.removeFirst(drop)
    }

    /// The trail as pixels with each point's age in ms, oldest first, trimmed to the window. Empty when the finger
    /// has rested for the whole window: only the dot is left then.
    public func trail(width: Int, height: Int, nowMs: Int64) -> (points: [SIMD2<Float>], ages: [Float]) {
        trimTrail(nowMs: nowMs)
        guard tool == .laserTrail, points.count >= 2 else { return ([], []) }
        return (path(width: width, height: height), pointMs.map { Float(nowMs - $0) })
    }

    private static func rotate(_ v: SIMD2<Float>, _ radians: Float) -> SIMD2<Float> {
        let sine = Float(sin(Double(radians)))
        let cosine = Float(cos(Double(radians)))
        return SIMD2(v.x * cosine - v.y * sine, v.x * sine + v.y * cosine)
    }

    /// The line this stroke's ink follows, for the eraser's hit test: the points, closed into the box's outline for a
    /// rectangle or ellipse (an ellipse is hit on its box, close enough for an eraser's reach).
    private var hitLine: [SIMD2<Float>] {
        let line = points.map { SIMD2(Float($0.x), Float($0.y)) }
        guard tool == .rectangle || tool == .ellipse, line.count >= 2 else { return line }
        let (a, b) = (line[0], line[1])
        return [a, SIMD2(b.x, a.y), b, SIMD2(a.x, b.y), a]
    }

    /// True when the eraser's segment `from` to `to` comes within `reach` (0...65535 units) of this stroke's line.
    public func touches(_ from: NormPoint, _ to: NormPoint, reach: Float) -> Bool {
        let line = hitLine
        let p = SIMD2(Float(from.x), Float(from.y))
        let q = SIMD2(Float(to.x), Float(to.y))
        guard let first = line.first else { return false }
        if line.count == 1 {
            return Stroke.segmentDistance(p, q, first, first) <= reach
        }
        for i in 0..<(line.count - 1) where Stroke.segmentDistance(p, q, line[i], line[i + 1]) <= reach {
            return true
        }
        return false
    }

    private static func segmentDistance(
        _ p: SIMD2<Float>, _ q: SIMD2<Float>, _ r: SIMD2<Float>, _ s: SIMD2<Float>
    ) -> Float {
        if crosses(p, q, r, s) { return 0 }
        return min(
            min(pointToSegment(p, r, s), pointToSegment(q, r, s)),
            min(pointToSegment(r, p, q), pointToSegment(s, p, q)))
    }

    private static func pointToSegment(_ p: SIMD2<Float>, _ a: SIMD2<Float>, _ b: SIMD2<Float>) -> Float {
        let ab = b - a
        let length = (ab * ab).sum()
        let t = length < 1e-9 ? 0 : min(max(((p - a) * ab).sum() / length, 0), 1)
        let d = p - (a + ab * t)
        return (d * d).sum().squareRoot()
    }

    private static func crosses(_ p: SIMD2<Float>, _ q: SIMD2<Float>, _ r: SIMD2<Float>, _ s: SIMD2<Float>) -> Bool {
        let d1 = cross(q - p, r - p)
        let d2 = cross(q - p, s - p)
        let d3 = cross(s - r, p - r)
        let d4 = cross(s - r, q - r)
        return d1 * d2 < 0 && d3 * d4 < 0
    }

    private static func cross(_ a: SIMD2<Float>, _ b: SIMD2<Float>) -> Float {
        a.x * b.y - a.y * b.x
    }
}

/// The strokes of one annotate or sign session, and the rules for which PEN frame may change them. Pure: no
/// window and no drawing, so the overlay and the signature export both read it and a test can drive it.
public final class StrokeBoard {
    /// A held finger sends a point every few milliseconds and nothing else bounds a stroke, so one is capped
    /// rather than left to grow until the process does.
    static let maxPointsPerStroke = 20_000

    /// The whole board's ceiling. The per-stroke cap alone bounds nothing: every PEN down starts a new stroke,
    /// so a stream of them would grow the board, and every redraw, without end. Past it new ink is dropped
    /// until undo or clear makes room, rather than old ink being thrown away unasked.
    static let maxPointsPerBoard = 200_000

    /// The eraser reaches this far (0...65535 units, about 1% of the screen) either side of its path.
    public static let eraseReach: Float = 650

    /// The points held in `strokes`, so the board ceiling is checked without walking every stroke per frame.
    private var committedPoints = 0

    /// One step undo takes back: a stroke that was added, or the strokes one eraser pass removed, with where each stood.
    private enum Edit {
        case added(Stroke)
        case erased([(index: Int, stroke: Stroke)])
    }

    /// Newest last.
    private var history: [Edit] = []

    /// What the eraser under the finger has taken so far; one undo puts all of it back.
    private var erasing: [(index: Int, stroke: Stroke)] = []

    /// The laser pen lines whose finger has lifted and that are still fading, oldest first; see `prune`.
    public private(set) var fading: [Stroke] = []

    public private(set) var mode = BoardMode.off
    public private(set) var tool = StrokeTool.pen
    /// The colour, width and opacity the next stroke takes. They outlive `begin`, as the colour always did, and end
    /// with the board.
    public private(set) var style = PenStyle.default

    /// The strokes whose finger has lifted, oldest first.
    public private(set) var strokes: [Stroke] = []

    /// The stroke under the finger now: drawn by the overlay, but not yet undoable or exportable.
    public private(set) var active: Stroke?

    private let clock: () -> Int64

    /// `clock`: milliseconds, monotonic; tests pass a fake.
    public init(clock: @escaping () -> Int64 = StrokeBoard.uptimeMs) {
        self.clock = clock
    }

    public static func uptimeMs() -> Int64 { Int64(DispatchTime.now().uptimeNanoseconds / 1_000_000) }

    /// Now on the board's clock, for the overlay's redraws.
    public var nowMs: Int64 { clock() }

    /// True while a laser still shows anything: the overlay's redraw timer runs exactly this long.
    public func laserVisible(at now: Int64) -> Bool {
        if !fading.isEmpty || active?.tool == .laserPen { return true }
        guard let laser = active, laser.isLaser else { return false }
        return !LaserGeometry.isFinished(nowMs: now, lastEventMs: laser.lastEventMs)
    }

    /// Drops the laser pen lines that have faded out by `now`. The overlay calls it on each redraw.
    public func prune(at now: Int64) {
        fading.removeAll { stroke in
            guard let released = stroke.releasedMs else { return false }
            return now - released >= LaserGeometry.penHoldMs + LaserGeometry.penFadeMs
        }
    }

    /// Starts a session from nothing, so the last session's strokes never leak into this one.
    public func begin(_ newMode: BoardMode) {
        strokes.removeAll()
        fading.removeAll()
        history.removeAll()
        erasing.removeAll()
        committedPoints = 0
        active = nil
        mode = newMode
        tool = .pen
    }

    /// Ends the session and throws its strokes away.
    public func end() {
        begin(.off)
    }

    /// False when the tool is not allowed in this mode, so the caller counts the frame as dropped.
    public func setTool(_ newTool: StrokeTool) -> Bool {
        if mode == .off || (mode == .sign && newTool != .pen) {
            return false
        }
        tool = newTool
        return true
    }

    /// False when `index` is not in the palette.
    public func setColour(_ index: Int) -> Bool {
        guard let rgb = Palette.colour(index) else { return false }
        style.rgb = rgb
        return true
    }

    /// Any 0xRRGGBB: the caller has already checked it came from `PenStyle.parseRgb`.
    public func setRgb(_ rgb: UInt32) -> Bool {
        guard rgb <= 0xFF_FFFF else { return false }
        style.rgb = rgb
        return true
    }

    /// False, and nothing changes, unless `width` is 1...100.
    public func setWidth(_ width: Int) -> Bool {
        guard PenStyle.isWidth(width) else { return false }
        style.width = width
        return true
    }

    /// False, and nothing changes, unless `opacity` is 10...100.
    public func setOpacity(_ opacity: Int) -> Bool {
        guard PenStyle.isOpacity(opacity) else { return false }
        style.opacity = opacity
        return true
    }

    /// Takes back the last finished stroke, or puts back what the last eraser pass removed. False when there is
    /// nothing or no session.
    public func undo() -> Bool {
        guard mode != .off, let last = history.popLast() else { return false }
        switch last {
        case .erased(let removed):
            // Last removed first, so each insert lands where the stroke stood when it went.
            for (index, stroke) in removed.reversed() {
                strokes.insert(stroke, at: min(index, strokes.count))
                committedPoints += stroke.points.count
            }
        case .added(let stroke):
            if let at = strokes.lastIndex(where: { $0 === stroke }) {
                strokes.remove(at: at)
                committedPoints -= stroke.points.count
            }
        }
        return true
    }

    /// Empties the board, a stroke in progress included. False outside a session.
    public func clear() -> Bool {
        guard mode != .off else { return false }
        history.removeAll()
        erasing.removeAll()
        fading.removeAll()
        strokes.removeAll()
        committedPoints = 0
        active = nil
        return true
    }

    /// One PEN frame. False means dropped: no session, a state that is not up/down/move (a newer phone may add
    /// states), or a move or up with no finger down. An up commits the stroke, and a down while one is still
    /// open commits that one first, because the up that would have ended it was lost.
    public func pen(x: UInt16, y: UInt16, state: UInt8) -> Bool {
        guard mode != .off else { return false }

        let point = NormPoint(x, y)
        switch state {
        case 1:
            commit()
            // An eraser adds no ink, so a full board can still be erased.
            guard tool == .eraser || committedPoints < StrokeBoard.maxPointsPerBoard else { return false }
            let now = clock()
            active = Stroke(
                tool: tool, style: style, points: [point],
                pointMs: tool == .laser || tool == .laserTrail ? [now] : [],
                lastEventMs: now)
            if tool == .eraser { erase(point, point) }
            return true
        case 2:
            guard let open = active, open.points.count < StrokeBoard.maxPointsPerStroke else { return false }
            guard open.tool == .eraser || committedPoints + open.points.count < StrokeBoard.maxPointsPerBoard else {
                return false
            }
            let previous = open.points.last ?? point
            open.extend(point, nowMs: clock())
            if open.tool == .eraser { erase(previous, point) }
            return true
        case 0:
            guard let open = active else { return false }
            let previous = open.points.last ?? point
            open.extend(point, nowMs: clock())
            if open.tool == .eraser { erase(previous, point) }
            commit()
            return true
        default:
            return false
        }
    }

    /// One of the annotate and sign actions, 40..51 except `signSave`, which needs the export and is the app's.
    /// False means dropped.
    public func run(_ action: ActionId) -> Bool {
        switch action {
        case .annotateBegin:
            begin(.annotate)
            return true
        case .signBegin:
            begin(.sign)
            return true
        case .annotateEnd:
            // Ends a signature too: the phone has one way out of either surface.
            end()
            return true
        case .annotateUndo:
            return undo()
        case .annotateClear:
            return clear()
        case .toolPen:
            return setTool(.pen)
        case .toolHighlighter:
            return setTool(.highlighter)
        case .toolLine:
            return setTool(.line)
        case .toolArrow:
            return setTool(.arrow)
        case .toolRectangle:
            return setTool(.rectangle)
        case .toolEllipse:
            return setTool(.ellipse)
        case .toolLaser:
            return setTool(.laser)
        case .toolLaserTrail:
            return setTool(.laserTrail)
        case .toolEraser:
            return setTool(.eraser)
        case .toolLaserPen:
            return setTool(.laserPen)
        default:
            return false
        }
    }

    /// Removes every finished stroke the eraser's segment touches, remembering each for undo.
    private func erase(_ from: NormPoint, _ to: NormPoint) {
        for i in strokes.indices.reversed() where strokes[i].touches(from, to, reach: StrokeBoard.eraseReach) {
            erasing.append((index: i, stroke: strokes[i]))
            committedPoints -= strokes[i].points.count
            strokes.remove(at: i)
        }
    }

    /// Erased strokes live on only for undo, so the oldest steps go once they hold more points than a board may.
    private func forgetOldErasures() {
        var held = 0
        for i in history.indices.reversed() {
            guard case .erased(let removed) = history[i] else { continue }
            held += removed.reduce(0) { $0 + $1.stroke.points.count }
            if held > StrokeBoard.maxPointsPerBoard {
                history.removeFirst(i + 1)
                return
            }
        }
    }

    private func commit() {
        guard let open = active else { return }
        active = nil
        switch open.tool {
        case .eraser:
            if !erasing.isEmpty { history.append(.erased(erasing)) }
            erasing.removeAll()
            forgetOldErasures()
        case .laserPen:
            // Kept only to fade; never undoable and never exported.
            open.releasedMs = clock()
            fading.append(open)
        case .laser, .laserTrail:
            break
        default:
            strokes.append(open)
            history.append(.added(open))
            committedPoints += open.points.count
        }
    }
}

/// The laser's pure maths: how visible it is, and the one closed outline its trail is filled with. No window and
/// no clock of its own, so a test drives it and the overlay shares it.
public enum LaserGeometry {
    /// No pen event for this long and the laser starts to fade: a lost pen-up cannot leave a dot behind.
    static let watchdogMs: Int64 = 400

    /// The fade from fully shown to gone.
    static let fadeMs: Int64 = 150

    /// Samples per trail segment after smoothing.
    static let subdivisions = 4

    /// The laser pen's line stays fully shown this long after the finger lifts, then fades to nothing over
    /// `penFadeMs` and is removed.
    public static let penHoldMs: Int64 = 600
    public static let penFadeMs: Int64 = 400

    /// The glow's radius as a multiple of the dot's radius r.
    public static let glowRadiusFactor: Float = 2.5

    /// The trail's head is this many dot radii wide (its tail is 0), colour `trailArgb`, over a soft halo.
    public static let trailWidthFactor: Float = 1.2
    public static let trailHaloWidthFactor: Float = 2.5
    public static let trailHaloAlpha: Float = 0.35
    public static let trailArgb: UInt32 = 0xFFFF_3A3A

    /// The laser pen line's three strokes, in dot radii and ARGB: halo, core, centre. Round caps and joins.
    public static let penHaloWidthFactor: Float = 2.6
    public static let penHaloArgb: UInt32 = 0x73FF_2020
    public static let penCoreWidthFactor: Float = 0.8
    public static let penCoreArgb: UInt32 = 0xFFFF_3A3A
    public static let penCentreWidthFactor: Float = 0.3
    public static let penCentreArgb: UInt32 = 0xE6FF_FFFF

    /// The glow, one radial gradient: where (0 centre, 1 the edge of the radius) and which ARGB colour. The same
    /// numbers as the C# and Kotlin twins, so every screen matches.
    public static let glowStops: [(offset: Float, argb: UInt32)] = [
        (0.00, 0xFFFF_FFFF),
        (0.09, 0xFFFF_FFFF),
        (0.13, 0xFFFF_E3E3),
        (0.24, 0xFFFF_4A4A),
        (0.34, 0xC7FF_2828),
        (0.50, 0x5CFF_1E1E),
        (0.66, 0x1FFF_1414),
        (0.80, 0x00FF_0000),
        (1.00, 0x00FF_0000),
    ]

    /// The laser pen line's alpha 0...1: 1 while the finger is down (`releasedMs` nil) and for `penHoldMs` after it
    /// lifts, then linear to 0 over `penFadeMs`.
    public static func penAlpha(nowMs: Int64, releasedMs: Int64?) -> Float {
        guard let releasedMs else { return 1 }
        let since = nowMs - releasedMs
        if since <= penHoldMs { return 1 }
        if since >= penHoldMs + penFadeMs { return 0 }
        return 1 - Float(since - penHoldMs) / Float(penFadeMs)
    }

    /// 1 until `watchdogMs` after the last event, then linearly to 0 over `fadeMs`.
    public static func visibility(nowMs: Int64, lastEventMs: Int64) -> Float {
        let silent = nowMs - lastEventMs
        if silent <= watchdogMs { return 1 }
        if silent >= watchdogMs + fadeMs { return 0 }
        return 1 - Float(silent - watchdogMs) / Float(fadeMs)
    }

    /// True once nothing shows any more: the stroke may be dropped and the redraw timer stopped.
    public static func isFinished(nowMs: Int64, lastEventMs: Int64) -> Bool {
        visibility(nowMs: nowMs, lastEventMs: lastEventMs) <= 0
    }

    private static func catmullRom(
        _ p0: SIMD2<Float>, _ p1: SIMD2<Float>, _ p2: SIMD2<Float>, _ p3: SIMD2<Float>, _ t: Float
    ) -> SIMD2<Float> {
        let t2 = t * t
        let t3 = t2 * t
        let a = 2 * p1 + (p2 - p0) * t
        let b = (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2
        let c = (3 * p1 - p0 - 3 * p2 + p3) * t3
        return 0.5 * (a + b + c)
    }

    /// The trail as one closed polygon: the left edge from the tail to the head, then the right edge back. The
    /// half-width is `radius` at age 0 (the head) and 0 at `Stroke.trailWindowMs` (the tail), and the centre line
    /// is smoothed through the points with a Catmull-Rom spline. Fewer than two points have no direction, so no
    /// outline. `points` and `ages` are oldest first.
    public static func outline(points: [SIMD2<Float>], ages: [Float], radius: Float) -> [SIMD2<Float>] {
        guard points.count >= 2, ages.count == points.count else { return [] }

        var centre: [SIMD2<Float>] = []
        var age: [Float] = []
        for i in 0..<(points.count - 1) {
            let p0 = points[max(i - 1, 0)]
            let p3 = points[min(i + 2, points.count - 1)]
            for s in 0..<subdivisions {
                let t = Float(s) / Float(subdivisions)
                centre.append(catmullRom(p0, points[i], points[i + 1], p3, t))
                age.append(ages[i] + (ages[i + 1] - ages[i]) * t)
            }
        }
        centre.append(points[points.count - 1])
        age.append(ages[ages.count - 1])

        var left: [SIMD2<Float>] = []
        var right: [SIMD2<Float>] = []
        var normal = SIMD2<Float>(0, 1)
        for i in 0..<centre.count {
            let tangent = centre[min(i + 1, centre.count - 1)] - centre[max(i - 1, 0)]
            let lengthSquared = (tangent * tangent).sum()
            if lengthSquared > 1e-8 {
                let unit = tangent / lengthSquared.squareRoot()
                normal = SIMD2(-unit.y, unit.x)
            }
            let half = radius * min(max(1 - age[i] / Float(Stroke.trailWindowMs), 0), 1)
            left.append(centre[i] + normal * half)
            right.append(centre[i] - normal * half)
        }
        return left + right.reversed()
    }
}
