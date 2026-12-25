import Foundation

/// Answers SCREEN_PEEK: one still picture of the screen, sent as BLOB_KIND screenPeek. One at a time: an ask that
/// arrives while a picture is being taken or is still on its way to the phone is dropped, so a phone that asks every
/// two seconds over a slow link never stacks pictures up. Main thread only, like the session.
public final class ScreenPeek {
    /// The picture's long side never passes this, in pixels.
    public static let maxSide = 1280

    private let capture: (@escaping ([UInt8]?) -> Void) -> Void
    private let send: ([UInt8], @escaping () -> Void) -> Void
    private let locked: () -> Bool
    private var busy = false

    /// `capture` takes one JPEG and answers on the main thread, nil when it could not; `send` sends it and calls back
    /// once it is gone or given up on.
    public init(
        capture: @escaping (@escaping ([UInt8]?) -> Void) -> Void,
        send: @escaping ([UInt8], @escaping () -> Void) -> Void,
        locked: @escaping () -> Bool = { false }
    ) {
        self.capture = capture
        self.send = send
        self.locked = locked
    }

    /// False, and nothing done, while one is in flight. A locked Mac is asked before the picture and again after it, and
    /// is answered with an empty one, on which the phone drops its still and says so.
    public func ask() -> Bool {
        guard !busy else { return false }
        busy = true
        guard !locked() else {
            deliver([])
            return true
        }
        capture { [weak self] jpeg in
            guard let self else { return }
            guard let jpeg else {
                self.busy = false
                return
            }
            self.deliver(self.locked() ? [] : jpeg)
        }
        return true
    }

    private func deliver(_ jpeg: [UInt8]) {
        send(jpeg) { [weak self] in self?.busy = false }
    }

    /// `width` by `height` scaled down, keeping its shape, until the long side is at most `maxSide`; never scaled up.
    public static func fit(width: Int, height: Int, maxSide: Int = ScreenPeek.maxSide) -> (width: Int, height: Int) {
        let long = max(width, height)
        guard long > maxSide else { return (max(width, 0), max(height, 0)) }
        let scale = Double(maxSide) / Double(long)
        return (max(1, Int((Double(width) * scale).rounded())), max(1, Int((Double(height) * scale).rounded())))
    }
}
