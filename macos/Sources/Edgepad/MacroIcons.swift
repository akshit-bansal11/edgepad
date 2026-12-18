import AppKit
import EdgepadCore

/// The picture on a macro button, from the same place Finder gets it. The twin of the Windows `MacroIcons`: the
/// override path if the macro has one, else the target, and for a web link its site's icon once `Favicons` keeps one.
/// Main thread only: it draws with AppKit.
final class WorkspaceMacroIcons: MacroIconSource {
    private struct Key: Hashable {
        let path: String
        let modified: Date?
        let size: Int
    }

    /// One phone asks at one size, so this holds 200 slots (the phone's own page cache) at every tier before it ever
    /// needs emptying; a thousand macros would hold up to a hundred megabytes of pictures.
    private static let maxCached = 200 * MacroIconChunks.tiers.count

    /// Drawing and encoding is the slow part, and the phone asks again each time its grid opens. A nil is kept too: an
    /// icon too heavy at every tier stays too heavy until its file changes.
    private var cache: [Key: [UInt8]?] = [:]

    /// A link macro's site icon, kept on disk; nil where the app does not fetch them (the app catalogue's own use).
    private let favicons: Favicons?

    init(favicons: Favicons? = nil) {
        self.favicons = favicons
    }

    func png(for macro: Macro, size: Int) -> [UInt8]? {
        // A link has no file to ask Finder about, but its site's icon may be kept already; that file is the picture
        // itself, not a document whose icon Finder would draw.
        if let link = Favicons.link(of: macro) {
            guard let path = favicons?.cachedPath(for: link) else { return nil }
            return cached(path, size: size) {
                WorkspaceMacroIcons.render(NSImage(contentsOfFile: path), path, size: $0)
            }
        }
        let source = macro.icon.flatMap { $0.isEmpty ? nil : $0 } ?? macro.target
        guard let path = WorkspaceMacroIcons.filePath(source) else {
            return nil
        }
        return cached(path, size: size) {
            WorkspaceMacroIcons.render(NSWorkspace.shared.icon(forFile: path), path, size: $0)
        }
    }

    func fetch(for macro: Macro, done: @escaping (Bool) -> Void) -> Bool {
        guard let favicons, let link = Favicons.link(of: macro) else { return false }
        return favicons.ensure(link, done: done)
    }

    private func cached(_ path: String, size: Int, render: (Int) -> [UInt8]?) -> [UInt8]? {
        let modified = (try? FileManager.default.attributesOfItem(atPath: path))?[.modificationDate] as? Date
        let key = Key(path: path, modified: modified, size: size)
        if let cached = cache[key] {
            return cached
        }
        let png = render(size)
        if cache.count >= WorkspaceMacroIcons.maxCached {
            cache.removeAll()
        }
        cache.updateValue(png, forKey: key)
        return png
    }

    /// The requested square, then each smaller tier when it encodes past that side's wire cap (a photograph will), so
    /// one oversized source cannot cost the whole grid.
    private static func render(_ picture: NSImage?, _ path: String, size: Int) -> [UInt8]? {
        guard let image = picture else { return nil }
        for side in MacroIconChunks.fallbackChain(size: size) {
            guard let png = encode(image, side: side) else { return nil }
            if png.count <= MacroIconChunks.maxBytes(size: side) {
                return png
            }
        }
        Log.write("Macro icon from \(path) is too large even at 64 px and was not sent")
        return nil
    }

    /// An existing path, or nil for a URL or something that is not there: `icon(forFile:)` would hand back a generic
    /// document picture for a missing file, which says nothing about the macro.
    private static func filePath(_ text: String) -> String? {
        if !text.hasPrefix("/"), !text.hasPrefix("~"), URL(string: text)?.scheme != nil {
            return nil
        }
        let path = (text as NSString).expandingTildeInPath
        return FileManager.default.fileExists(atPath: path) ? path : nil
    }

    /// Exactly `side` pixels square whatever the display's scale, which a plain `lockFocus` image would not be on a
    /// Retina Mac.
    static func encode(_ image: NSImage, side: Int) -> [UInt8]? {
        guard
            let bitmap = NSBitmapImageRep(
                bitmapDataPlanes: nil, pixelsWide: side, pixelsHigh: side, bitsPerSample: 8, samplesPerPixel: 4,
                hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0),
            let context = NSGraphicsContext(bitmapImageRep: bitmap)
        else { return nil }
        NSGraphicsContext.saveGraphicsState()
        NSGraphicsContext.current = context
        context.imageInterpolation = .high
        let frame = NSRect(x: 0, y: 0, width: side, height: side)
        image.draw(in: frame, from: .zero, operation: .copy, fraction: 1)
        NSGraphicsContext.restoreGraphicsState()
        guard let data = bitmap.representation(using: .png, properties: [:]) else { return nil }
        return [UInt8](data)
    }
}
