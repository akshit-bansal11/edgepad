import AppKit
import EdgepadCore

/// Draws strokes, and turns finished ones into the PNG a signature is pasted from: transparent, at screen
/// resolution, cropped to the ink so it drops into a document at a sensible size.
enum SignatureExport {
    /// Breathing room around the ink, in pixels, so the stroke's anti-aliased edge is never clipped.
    static let margin = 8

    /// The part of a `width` by `height` screen that the ink and its margin cover; nil when there is no ink.
    static func cropRect(_ strokes: [Stroke], width: Int, height: Int) -> CGRect? {
        guard width > 0, height > 0 else { return nil }

        let boxes = strokes.compactMap { $0.ink(width: width, height: height) }
        guard let first = boxes.first else { return nil }
        let low = boxes.reduce(first.min) { pointwiseMin($0, $1.min) }
        let high = boxes.reduce(first.max) { pointwiseMax($0, $1.max) }

        let left = Int(low.x.rounded(.down)) - margin
        let top = Int(low.y.rounded(.down)) - margin
        let right = Int(high.x.rounded(.up)) + margin
        let bottom = Int(high.y.rounded(.up)) + margin
        let wanted = CGRect(x: left, y: top, width: right - left, height: bottom - top)
        let crop = wanted.intersection(CGRect(x: 0, y: 0, width: width, height: height))
        return crop.isEmpty ? nil : crop
    }

    /// The PNG, or nil when there is nothing to export.
    static func render(_ strokes: [Stroke], width: Int, height: Int) -> Data? {
        guard let crop = cropRect(strokes, width: width, height: height) else { return nil }

        // Only the crop is allocated: a 5K screen is 59 MB of pixels and almost all of them would be empty.
        guard let g = makeContext(width: Int(crop.width), height: Int(crop.height)) else { return nil }

        // The strokes are y-down screen pixels and a bitmap context is y-up: flip it, then slide the crop to 0,0.
        g.translateBy(x: 0, y: crop.height)
        g.scaleBy(x: 1, y: -1)
        g.translateBy(x: -crop.minX, y: -crop.minY)
        for stroke in strokes {
            StrokePainter.draw(stroke, in: g, width: width, height: height)
        }
        guard let image = g.makeImage() else { return nil }
        return NSBitmapImageRep(cgImage: image).representation(using: .png, properties: [:])
    }

    /// A transparent RGBA bitmap; a new one is cleared, which is what makes the PNG transparent.
    private static func makeContext(width w: Int, height h: Int) -> CGContext? {
        guard let s = CGColorSpace(name: CGColorSpace.sRGB) else { return nil }
        let i = CGImageAlphaInfo.premultipliedLast.rawValue
        let g = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0, space: s, bitmapInfo: i)
        g?.clear(CGRect(x: 0, y: 0, width: w, height: h))
        return g
    }
}

/// One stroke as it looks on a `width` by `height` screen, y down. The overlay draws with it too, so what the
/// owner sees and what a signature saves cannot drift apart.
enum StrokePainter {
    /// `nowMs` is the board's clock now: only a laser reads it, for its trail's age and its fade.
    static func draw(_ stroke: Stroke, in g: CGContext, width: Int, height: Int, nowMs: Int64 = 0) {
        let points = stroke.path(width: width, height: height).map { CGPoint(x: CGFloat($0.x), y: CGFloat($0.y)) }
        guard let first = points.first, stroke.tool != .eraser else { return }
        if stroke.isLaser {
            drawLaser(stroke, points: points, in: g, width: width, height: height, nowMs: nowMs)
            return
        }
        if stroke.tool == .laserPen {
            drawLaserPen(stroke, points: points, in: g, height: height, nowMs: nowMs)
            return
        }

        // The stroke's own colour, width and opacity, so the signature saved is the one the phone's sliders showed.
        let alpha = CGFloat(stroke.alpha)
        let rgb = stroke.rgb
        let red = CGFloat((rgb >> 16) & 0xFF) / 255
        let green = CGFloat((rgb >> 8) & 0xFF) / 255
        let blue = CGFloat(rgb & 0xFF) / 255
        let colour = CGColor(srgbRed: red, green: green, blue: blue, alpha: alpha)
        let size = CGFloat(stroke.widthPx(height: height))

        // A tap is a dot, not nothing: a line of no length draws no pixels. Down and up on one spot is two
        // identical points, so it is the points being all alike that marks a tap.
        if points.allSatisfy({ $0 == first }) {
            g.setFillColor(colour)
            g.fillEllipse(in: CGRect(x: first.x - size / 2, y: first.y - size / 2, width: size, height: size))
            return
        }

        // One path, one stroke: overlapping stretches of a translucent highlighter must not darken twice.
        let path = CGMutablePath()
        if stroke.tool == .rectangle || stroke.tool == .ellipse {
            let corner = points[1]
            let left = min(first.x, corner.x)
            let top = min(first.y, corner.y)
            let box = CGRect(x: left, y: top, width: abs(corner.x - first.x), height: abs(corner.y - first.y))
            if stroke.tool == .rectangle {
                path.addRect(box)
            } else {
                path.addEllipse(in: box)
            }
        } else {
            path.addLines(between: points)
            let wings = stroke.arrowWings(width: width, height: height)
            if wings.count == 2 {
                path.move(to: CGPoint(x: CGFloat(wings[0].x), y: CGFloat(wings[0].y)))
                path.addLine(to: points[1])
                path.addLine(to: CGPoint(x: CGFloat(wings[1].x), y: CGFloat(wings[1].y)))
            }
        }

        g.setStrokeColor(colour)
        g.setLineWidth(size)
        g.setLineCap(.round)
        g.setLineJoin(.round)
        g.addPath(path)
        g.strokePath()
    }

    /// A laser: a red core with a white-hot centre inside a soft red glow, and for the trailing one a tail filled
    /// once as the trail's outline polygon, alpha fading by age. Always red, whatever colour the pen has; the size
    /// is the pen width's. The whole picture fades with the watchdog.
    private static func drawLaser(
        _ stroke: Stroke, points: [CGPoint], in g: CGContext, width: Int, height: Int, nowMs: Int64
    ) {
        guard let dot = points.last, let space = CGColorSpace(name: CGColorSpace.sRGB) else { return }
        let visibility = LaserGeometry.visibility(nowMs: nowMs, lastEventMs: stroke.lastEventMs)
        guard visibility > 0 else { return }

        let radius = CGFloat(stroke.laserRadiusPx(height: height))

        g.saveGState()
        g.setAlpha(CGFloat(visibility))

        if stroke.tool == .laserTrail {
            // The soft halo first, then the bright streak over it.
            let halo = radius * CGFloat(LaserGeometry.trailHaloWidthFactor) / 2
            drawTail(
                stroke, dot: dot, halfWidth: halo, alpha: CGFloat(LaserGeometry.trailHaloAlpha), space: space,
                in: g, width: width, height: height, nowMs: nowMs)
            let core = radius * CGFloat(LaserGeometry.trailWidthFactor) / 2
            drawTail(
                stroke, dot: dot, halfWidth: core, alpha: 1, space: space, in: g, width: width, height: height,
                nowMs: nowMs)
        }

        // One radial gradient: white-hot centre, bright red, soft red haze, no hard edge.
        let stops = LaserGeometry.glowStops
        let colours = stops.flatMap { StrokePainter.components(argb: $0.argb) }
        if let gradient = CGGradient(
            colorSpace: space, colorComponents: colours, locations: stops.map { CGFloat($0.offset) },
            count: stops.count)
        {
            let glow = radius * CGFloat(LaserGeometry.glowRadiusFactor)
            g.drawRadialGradient(
                gradient, startCenter: dot, startRadius: 0, endCenter: dot, endRadius: glow, options: [])
        }
        g.restoreGState()
    }

    /// The trail as one filled outline, `halfWidth` either side at the head and tapering to nothing at the tail,
    /// with a single gradient from transparent at the tail to `trailArgb` times `alpha` at the dot: no stroked
    /// segments, so no joints or dots show.
    private static func drawTail(
        _ stroke: Stroke, dot: CGPoint, halfWidth: CGFloat, alpha: CGFloat, space: CGColorSpace, in g: CGContext,
        width: Int, height: Int, nowMs: Int64
    ) {
        let (points, ages) = stroke.trail(width: width, height: height, nowMs: nowMs)
        let outline = LaserGeometry.outline(points: points, ages: ages, radius: Float(halfWidth))
        guard outline.count >= 3, let first = points.first else { return }

        let tail = CGPoint(x: CGFloat(first.x), y: CGFloat(first.y))
        guard hypot(dot.x - tail.x, dot.y - tail.y) >= 1 else { return }

        let ribbon = CGMutablePath()
        ribbon.move(to: CGPoint(x: CGFloat(outline[0].x), y: CGFloat(outline[0].y)))
        for v in outline.dropFirst() {
            ribbon.addLine(to: CGPoint(x: CGFloat(v.x), y: CGFloat(v.y)))
        }
        ribbon.closeSubpath()

        let head = components(argb: LaserGeometry.trailArgb)
        let colours: [CGFloat] = [head[0], head[1], head[2], 0, head[0], head[1], head[2], head[3] * alpha]
        guard let gradient = CGGradient(colorSpace: space, colorComponents: colours, locations: [0, 1], count: 2)
        else { return }
        g.saveGState()
        g.addPath(ribbon)
        g.clip()
        g.drawLinearGradient(
            gradient, start: tail, end: dot, options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
        g.restoreGState()
    }

    /// The laser pen's line: a blurred halo, a red core and a white centre, round caps and joins, at the alpha
    /// `LaserGeometry.penAlpha` gives it (full while the finger is down and 600 ms after, then a 400 ms fade).
    private static func drawLaserPen(_ stroke: Stroke, points: [CGPoint], in g: CGContext, height: Int, nowMs: Int64) {
        let alpha = LaserGeometry.penAlpha(nowMs: nowMs, releasedMs: stroke.releasedMs)
        guard alpha > 0, let first = points.first else { return }
        let radius = CGFloat(stroke.laserRadiusPx(height: height))
        let path = CGMutablePath()
        // A tap is a dot: a line of no length would draw nothing, so it gets a hair of length.
        path.addLines(between: points.count > 1 ? points : [first, CGPoint(x: first.x + 0.01, y: first.y)])

        g.saveGState()
        g.setAlpha(CGFloat(alpha))
        g.setLineCap(.round)
        g.setLineJoin(.round)
        let layers: [(factor: Float, argb: UInt32, blur: Bool)] = [
            (LaserGeometry.penHaloWidthFactor, LaserGeometry.penHaloArgb, true),
            (LaserGeometry.penCoreWidthFactor, LaserGeometry.penCoreArgb, false),
            (LaserGeometry.penCentreWidthFactor, LaserGeometry.penCentreArgb, false),
        ]
        for layer in layers {
            let c = components(argb: layer.argb)
            let colour = CGColor(srgbRed: c[0], green: c[1], blue: c[2], alpha: c[3])
            g.saveGState()
            if layer.blur {
                g.setShadow(offset: .zero, blur: radius * 1.5, color: colour)
            }
            g.setStrokeColor(colour)
            g.setLineWidth(radius * CGFloat(layer.factor))
            g.addPath(path)
            g.strokePath()
            g.restoreGState()
        }
        g.restoreGState()
    }

    /// 0xAARRGGBB as red, green, blue and alpha, 0...1 each.
    private static func components(argb: UInt32) -> [CGFloat] {
        [16, 8, 0, 24].map { CGFloat((argb >> UInt32($0)) & 0xFF) / 255 }
    }
}
