import AppKit
import EdgepadCore
import ScreenCaptureKit

/// One still picture of the primary display for the phone's Annotate pad, overlay included: hiding the overlay would
/// hide the ink from screen shares and recordings too. Long side at most `ScreenPeek.maxSide`, JPEG at about 70%.
@available(macOS 14.0, *)
enum ScreenPeekCapture {
    private static let quality = 0.7

    /// `done` is told the JPEG, empty while the Mac is locked, or nil, on whatever queue the system answered on. The
    /// lock is asked here, before and after, so that no caller can leave it out.
    static func capture(_ done: @escaping ([UInt8]?) -> Void) {
        guard !MacScreenShare().locked else {
            done([])
            return
        }
        SCShareableContent.getExcludingDesktopWindows(false, onScreenWindowsOnly: true) { content, error in
            let displays = content?.displays ?? []
            let main = displays.first(where: { $0.displayID == CGMainDisplayID() }) ?? displays.first
            guard let display = main else {
                Log.write("A screen picture could not be taken: \(error?.localizedDescription ?? "no display")")
                done(nil)
                return
            }
            // The whole display, the overlay's ink included: the phone draws its own ink over the picture.
            let filter = SCContentFilter(display: display, excludingWindows: [])
            let scale = Double(filter.pointPixelScale)
            let size = ScreenPeek.fit(
                width: Int(Double(display.width) * scale), height: Int(Double(display.height) * scale))
            let configuration = SCStreamConfiguration()
            configuration.width = size.width
            configuration.height = size.height
            SCScreenshotManager.captureImage(contentFilter: filter, configuration: configuration) { image, error in
                guard let image else {
                    Log.write("A screen picture could not be taken: \(error?.localizedDescription ?? "no image")")
                    done(nil)
                    return
                }
                let jpeg = NSBitmapImageRep(cgImage: image).representation(
                    using: .jpeg, properties: [.compressionFactor: Self.quality])
                done(MacScreenShare().locked ? [] : jpeg.map { [UInt8]($0) })
            }
        }
    }
}
