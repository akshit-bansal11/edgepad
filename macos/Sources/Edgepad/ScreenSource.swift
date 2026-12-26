import AppKit
import CoreMedia
import CoreVideo
import EdgepadCore
import ScreenCaptureKit
import VideoToolbox

/// This Mac's screen for one connection's viewer: the permission, the lock, the main display, the timer, the panel and
/// the capture. It costs nothing until a view calls it. Main thread only.
final class MacScreenShare: ScreenShare {
    var permitted: Bool { CGPreflightScreenCaptureAccess() }

    func askPermission() {
        _ = CGRequestScreenCaptureAccess()
    }

    /// Needs confirming on a device (`SessionWatch` also ends every session on a lock).
    var locked: Bool {
        ViewGate.locked(
            CGSessionCopyCurrentDictionary() as? [String: Any],
            displayAsleep: CGDisplayIsAsleep(CGMainDisplayID()) != 0)
    }

    func display() -> ScreenDisplay? {
        let id = CGMainDisplayID()
        guard CGDisplayIsActive(id) != 0, let mode = CGDisplayCopyDisplayMode(id) else { return nil }
        let bounds = CGDisplayBounds(id)
        // Some built-in panels report 0 for their mode's rate; AppKit's first screen is the main display.
        let hz =
            mode.refreshRate > 0
            ? Int(mode.refreshRate.rounded()) : NSScreen.screens.first?.maximumFramesPerSecond ?? 60
        return ScreenDisplay(
            id: id, x: bounds.minX, y: bounds.minY, width: bounds.width, height: bounds.height,
            pixelWidth: mode.pixelWidth, pixelHeight: mode.pixelHeight, fps: hz)
    }

    func now() -> Int {
        Int(ProcessInfo.processInfo.systemUptime * 1000)
    }

    func every(milliseconds: Int, _ body: @escaping () -> Void) -> () -> Void {
        let timer = Timer(timeInterval: Double(milliseconds) / 1000, repeats: true) { _ in body() }
        // .common, so a view goes on being checked while a menu is tracked or a modal is up.
        RunLoop.main.add(timer, forMode: .common)
        return { timer.invalidate() }
    }

    func showPanel(phone: String, onStop: @escaping () -> Void) -> ViewerPanel {
        ViewingPanel(phone: phone, onStop: onStop)
    }

    func capture(
        _ display: ScreenDisplay, width: Int, height: Int, fps: Int, bitrate: Int,
        events: @escaping (CaptureEvent) -> Void
    ) -> ScreenCapturing {
        ScreenSource(
            display: display.id, width: width, height: height, fps: fps, bitrate: bitrate, events: events)
    }
}

/// ScreenCaptureKit into a hardware H.264 encoder. The stream's queue leaves the newest picture here; the view takes
/// it when the window has room, so nothing queues. `events` are delivered on the main thread.
private final class ScreenSource: NSObject, ScreenCapturing, SCStreamOutput, SCStreamDelegate, @unchecked Sendable {
    private let events: (CaptureEvent) -> Void
    private let queue = DispatchQueue(label: "edgepad.screen", qos: .userInteractive)
    /// Waits for the encoder, so neither the main thread nor the stream does.
    private let finishing = DispatchQueue(label: "edgepad.screen.encode", qos: .userInteractive)
    /// Guards `latest`, `fresh`, `arrivedAt` and `stopped`.
    private let lock = NSLock()
    private var latest: CVPixelBuffer?
    private var fresh = false
    private var arrivedAt = 0
    private var stopped = false
    /// Main thread only.
    private var stream: SCStream?
    private var encoder: VTCompressionSession?
    private let configuration = SCStreamConfiguration()

    init(
        display: UInt32, width: Int, height: Int, fps: Int, bitrate: Int,
        events: @escaping (CaptureEvent) -> Void
    ) {
        self.events = events
        super.init()
        guard let encoder = Self.makeEncoder(width: width, height: height) else {
            report(.noEncoder)
            return
        }
        self.encoder = encoder
        setBitrate(bitrate)
        setFps(fps)
        SCShareableContent.getExcludingDesktopWindows(false, onScreenWindowsOnly: true) { [weak self] content, error in
            DispatchQueue.main.async {
                self?.start(content, error, display: display, width: width, height: height)
            }
        }
    }

    private static func makeEncoder(width: Int, height: Int) -> VTCompressionSession? {
        let hardware = [kVTVideoEncoderSpecification_RequireHardwareAcceleratedVideoEncoder: true] as CFDictionary
        var made: VTCompressionSession?
        let status = VTCompressionSessionCreate(
            allocator: nil, width: Int32(width), height: Int32(height), codecType: kCMVideoCodecType_H264,
            encoderSpecification: hardware, imageBufferAttributes: nil, compressedDataAllocator: nil,
            outputCallback: nil, refcon: nil, compressionSessionOut: &made)
        guard status == noErr, let session = made else {
            Log.write("No hardware H.264 encoder: status \(status)")
            return nil
        }
        let settings: [(CFString, CFTypeRef)] = [
            (kVTCompressionPropertyKey_RealTime, kCFBooleanTrue),
            (kVTCompressionPropertyKey_AllowFrameReordering, kCFBooleanFalse),
            (kVTCompressionPropertyKey_ProfileLevel, kVTProfileLevel_H264_Baseline_AutoLevel),
            (kVTCompressionPropertyKey_MaxKeyFrameIntervalDuration, NSNumber(value: 10)),
        ]
        for (key, value) in settings {
            let set = VTSessionSetProperty(session, key: key, value: value)
            // Without this one the pictures could come out of order, which the phone does not allow for.
            if set != noErr && key == kVTCompressionPropertyKey_AllowFrameReordering {
                Log.write("The H.264 encoder would not turn reordering off: status \(set)")
                VTCompressionSessionInvalidate(session)
                return nil
            }
        }
        return session
    }

    private func start(_ content: SCShareableContent?, _ error: Error?, display: UInt32, width: Int, height: Int) {
        guard !isStopped else { return }
        guard let shown = content?.displays.first(where: { $0.displayID == display }) else {
            Log.write("The screen could not be listed: \(error?.localizedDescription ?? "no such display")")
            report(Self.failure(error))
            return
        }
        configuration.width = width
        configuration.height = height
        configuration.scalesToFit = true
        configuration.pixelFormat = kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange
        configuration.colorMatrix =
            height >= 720 ? kCVImageBufferYCbCrMatrix_ITU_R_709_2 : kCVImageBufferYCbCrMatrix_ITU_R_601_4
        configuration.queueDepth = 5
        configuration.showsCursor = true
        configuration.colorSpaceName = CGColorSpace.sRGB
        // The whole display, the panel saying who watches included.
        let made = SCStream(
            filter: SCContentFilter(display: shown, excludingWindows: []), configuration: configuration,
            delegate: self)
        do {
            try made.addStreamOutput(self, type: .screen, sampleHandlerQueue: queue)
        } catch {
            Log.write("The screen capture would not start: \(error.localizedDescription)")
            report(.failed)
            return
        }
        stream = made
        made.startCapture { [weak self] error in
            if let error {
                Log.write("The screen capture would not start: \(error.localizedDescription)")
                self?.report(Self.failure(error))
            } else if let self, !self.isStopped {
                self.report(.started)
            } else {
                // Stopped while starting: the first stop may have come too soon to take.
                made.stopCapture { _ in }
            }
        }
    }

    /// A refused or closed permission question is its own answer.
    private static func failure(_ error: Error?) -> CaptureEvent {
        (error as? SCStreamError)?.code == .userDeclined || !CGPreflightScreenCaptureAccess() ? .noPermission : .failed
    }

    private var isStopped: Bool {
        lock.lock()
        defer { lock.unlock() }
        return stopped
    }

    private func report(_ event: CaptureEvent) {
        DispatchQueue.main.async { [weak self] in
            guard let self, !self.isStopped else { return }
            self.events(event)
        }
    }

    var changed: Bool {
        lock.lock()
        defer { lock.unlock() }
        return fresh && latest != nil
    }

    var hasPicture: Bool {
        lock.lock()
        defer { lock.unlock() }
        return latest != nil
    }

    func encode(keyframe: Bool) -> Bool {
        lock.lock()
        guard let encoder, let picture = latest, fresh || keyframe else {
            lock.unlock()
            return false
        }
        let now = Int(ProcessInfo.processInfo.systemUptime * 1000)
        // A picture sent again is as old as this sending of it, not as the change that made it.
        let capturedAt = fresh ? arrivedAt : now
        fresh = false
        lock.unlock()

        let properties = keyframe ? [kVTEncodeFrameOptionKey_ForceKeyFrame: true] as CFDictionary : nil
        let status = VTCompressionSessionEncodeFrame(
            encoder, imageBuffer: picture, presentationTimeStamp: CMTime(value: CMTimeValue(now), timescale: 1000),
            duration: .invalid, frameProperties: properties, infoFlagsOut: nil
        ) { [weak self] status, flags, sample in
            guard let self else { return }
            if status == noErr && flags.contains(.frameDropped) {
                self.report(.dropped)
            } else if status == noErr, let sample, let unit = Self.annexB(sample) {
                self.report(.unit(unit, capturedAt: capturedAt))
            } else {
                Log.write("The video encoder failed: status \(status)")
                self.report(.failed)
            }
        }
        if status != noErr {
            Log.write("The video encoder would not take a picture: status \(status)")
            report(.failed)
        }
        // An encoder may keep the newest picture until the next one comes, which a still screen never sends. The view
        // feeds one picture at a time, so finishing each costs a moving screen nothing.
        finishing.async {
            VTCompressionSessionCompleteFrames(encoder, untilPresentationTimeStamp: .invalid)
        }
        return true
    }

    /// The sample's AVCC bytes as Annex B, with SPS and PPS before a keyframe.
    private static func annexB(_ sample: CMSampleBuffer) -> [UInt8]? {
        guard let format = CMSampleBufferGetFormatDescription(sample),
            let block = CMSampleBufferGetDataBuffer(sample)
        else { return nil }
        var count = 0
        var lengthSize: Int32 = 0
        guard
            CMVideoFormatDescriptionGetH264ParameterSetAtIndex(
                format, parameterSetIndex: 0, parameterSetPointerOut: nil, parameterSetSizeOut: nil,
                parameterSetCountOut: &count, nalUnitHeaderLengthOut: &lengthSize) == noErr
        else { return nil }
        var sets: [[UInt8]] = []
        for index in 0..<count {
            var pointer: UnsafePointer<UInt8>?
            var size = 0
            guard
                CMVideoFormatDescriptionGetH264ParameterSetAtIndex(
                    format, parameterSetIndex: index, parameterSetPointerOut: &pointer, parameterSetSizeOut: &size,
                    parameterSetCountOut: nil, nalUnitHeaderLengthOut: nil) == noErr, let pointer
            else { return nil }
            sets.append(Array(UnsafeBufferPointer(start: pointer, count: size)))
        }
        let length = CMBlockBufferGetDataLength(block)
        guard length > 0 else { return nil }
        var data = [UInt8](repeating: 0, count: length)
        let copied = data.withUnsafeMutableBytes { bytes -> OSStatus in
            guard let base = bytes.baseAddress else { return -1 }
            return CMBlockBufferCopyDataBytes(block, atOffset: 0, dataLength: length, destination: base)
        }
        guard copied == noErr else { return nil }
        return AnnexB.convert(data, lengthSize: Int(lengthSize), parameterSets: sets)
    }

    /// Before the stream starts, only the configuration it will start with changes.
    func setFps(_ fps: Int) {
        configuration.minimumFrameInterval = CMTime(value: 1, timescale: CMTimeScale(fps))
        stream?.updateConfiguration(configuration) { error in
            if let error {
                Log.write("The screen capture kept its rate: \(error.localizedDescription)")
            }
        }
        guard let encoder else { return }
        let status = VTSessionSetProperty(
            encoder, key: kVTCompressionPropertyKey_ExpectedFrameRate, value: fps as CFNumber)
        if status != noErr {
            Log.write("The video encoder kept its expected rate: status \(status)")
        }
    }

    func setBitrate(_ bitsPerSecond: Int) {
        guard let encoder else { return }
        let status = VTSessionSetProperty(
            encoder, key: kVTCompressionPropertyKey_AverageBitRate, value: bitsPerSecond as CFNumber)
        if status != noErr {
            Log.write("The video encoder kept its bit rate: status \(status)")
        }
    }

    func stop() {
        lock.lock()
        stopped = true
        latest = nil
        lock.unlock()
        // A stream still starting is told to stop too: the request is queued behind the start.
        stream?.stopCapture { error in
            if let error {
                Log.write("The screen capture did not stop cleanly: \(error.localizedDescription)")
            }
        }
        stream = nil
        if let encoder {
            VTCompressionSessionInvalidate(encoder)
        }
        encoder = nil
    }

    func stream(_ stream: SCStream, didOutputSampleBuffer sample: CMSampleBuffer, of type: SCStreamOutputType) {
        // Any picture but a blank or suspended one: the first of a still screen may not be called complete.
        guard type == .screen, let picture = CMSampleBufferGetImageBuffer(sample) else { return }
        let attachments =
            CMSampleBufferGetSampleAttachmentsArray(sample, createIfNecessary: false) as? [[SCStreamFrameInfo: Any]]
        let status = (attachments?.first?[.status] as? Int).flatMap(SCFrameStatus.init(rawValue:))
        guard status != .blank, status != .suspended else { return }
        lock.lock()
        defer { lock.unlock() }
        guard !stopped else { return }
        latest = picture
        fresh = true
        arrivedAt = Int(ProcessInfo.processInfo.systemUptime * 1000)
    }

    func stream(_ stream: SCStream, didStopWithError error: Error) {
        if (error as? SCStreamError)?.code == .userStopped {
            report(.stoppedByOwner)
        } else {
            Log.write("The screen capture stopped: \(error.localizedDescription)")
            report(Self.failure(error))
        }
    }
}
