import AppKit
import EdgepadCore
import Foundation

/// The owner's switch for the shared clipboard: off until they answer the first-run question or tick it in the menu
/// (an install from before the question keeps what it had: `adoptEarlierDefault`). Read every time, so turning it
/// off stops every read, send and write at once, whatever the phone thinks.
enum ClipboardSetting {
    private static let key = "clipboardSync"

    static var enabled: Bool {
        get { UserDefaults.standard.object(forKey: key) as? Bool ?? false }
        set { UserDefaults.standard.set(newValue, forKey: key) }
    }

    /// True once the owner has answered, by the question or by an earlier version's switch.
    static var answered: Bool { UserDefaults.standard.object(forKey: key) != nil }

    /// An install that never stored a value ran with the clipboard on, and keeps it.
    static func adoptEarlierDefault() {
        if !answered { enabled = true }
    }
}

/// This Mac's general pasteboard. macOS has no change notification, so the host asks `changed()` on its 0.5 s timer.
/// A read that finds nothing shareable, or is denied, is nil. Main thread only.
final class PasteboardSurface: ClipboardSurface {
    private let board = NSPasteboard.general
    private var seen: Int

    init() {
        seen = board.changeCount
    }

    /// True once per change, other than one this class made itself.
    func changed() -> Bool {
        let now = board.changeCount
        defer { seen = now }
        return now != seen
    }

    func read() -> ClipboardContent? {
        switch PasteboardTypes.pick((board.types ?? []).map(\.rawValue)) {
        case .sensitive, .nothing:
            return nil
        case .text:
            guard let text = board.string(forType: .string), !text.isEmpty else { return nil }
            return ClipboardContent(kind: .clipText, data: Array(text.utf8))
        case .png:
            return board.data(forType: .png).map { ClipboardContent(kind: .clipImage, data: [UInt8]($0)) }
        case .tiff:
            // Only the bytes here; the PNG re-encode is `encode`'s, off the main thread.
            return board.data(forType: .tiff).map {
                ClipboardContent(kind: .clipImage, data: [UInt8]($0), unencoded: true)
            }
        }
    }

    /// TIFF to PNG. Touches no pasteboard, so it may run off the main thread.
    func encode(_ content: ClipboardContent) -> ClipboardContent? {
        guard content.unencoded else { return content }
        guard let image = NSBitmapImageRep(data: Data(content.data)),
            UInt64(max(image.pixelsWide, 0)) * UInt64(max(image.pixelsHigh, 0)) <= ClipboardSync.maxImagePixels,
            let png = image.representation(using: .png, properties: [:])
        else { return nil }
        return ClipboardContent(kind: .clipImage, data: [UInt8](png))
    }

    func write(_ content: ClipboardContent) -> Bool {
        board.clearContents()
        let done: Bool
        switch content.kind {
        case .clipText:
            done = String(bytes: content.data, encoding: .utf8).map { board.setString($0, forType: .string) } ?? false
        case .clipImage:
            done = board.setData(Data(content.data), forType: .png)
        case .appList, .appIcon, .mediaIcon, .notification, .permAsk, .screenPeek, .phoneNotification:
            done = false
        }
        seen = board.changeCount
        return done
    }
}
