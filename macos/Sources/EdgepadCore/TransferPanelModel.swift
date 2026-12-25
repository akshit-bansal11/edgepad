import Foundation

/// What the Mac's transfer panel shows about the file in flight and the batch it belongs to: pure state, so the panel
/// only draws it. Fed by `TransferSender.changed` / `TransferReceiver.changed` and their `pausedChanged`.
public struct TransferPanelModel: Equatable {
    public private(set) var sending = true
    public private(set) var name = ""
    public private(set) var done: UInt64 = 0
    public private(set) var size: UInt64 = 0
    /// Either end holds the file.
    public private(set) var held = false
    /// This Mac's own hold is among what holds the file: only then does a Resume here do anything.
    public private(set) var heldHere = false
    /// A file is in flight now.
    public private(set) var running = false
    /// Which file of the batch this is (1-based) and how many the batch has. A received batch's size is unknown, so
    /// its total is only what has arrived.
    public private(set) var number = 0
    public private(set) var total = 0
    /// Smoothed; 0 until the meter has one, and while held.
    public private(set) var bytesPerSecond: Double = 0

    private var sampleAt: TimeInterval?
    private var sampleDone: UInt64 = 0

    /// The bytes of every file of the batch (0 = not known) and of those already behind it.
    private var batchBytes: UInt64 = 0
    private var batchDone: UInt64 = 0
    /// The folder every file of the batch comes from; empty for loose files or more than one folder.
    public private(set) var folder = ""
    /// The count was given ahead by `expect`, not just counted from what arrived.
    private var expected = false
    /// The highest share shown since the batch's total last changed, so the bar does not go back.
    private var floor: Double = 0
    /// Every file of the send has been answered, so the next one starts a new batch.
    private var over = false
    /// A folder the phone announced, none of whose files has started.
    private var promised = false

    /// A speed needs at least this long a window.
    private static let sampleWindow: TimeInterval = 0.5
    /// With no byte moved for this long the speed is no longer true.
    private static let stallAfter: TimeInterval = 3
    private var movedAt: TimeInterval = 0

    public init() {}

    /// Whether this is shown as one batch of several files, under one title and one bar.
    public var several: Bool { !folder.isEmpty || (expected && total > 1) }

    /// Share moved, 0...1: of the whole batch when its bytes or its file count are known, else of the current file.
    public var fraction: Double {
        guard several else {
            return Self.share(batchBytes: 0, batchDone: 0, done: done, size: size, number: 1, count: 0)
        }
        return max(
            floor,
            Self.share(
                batchBytes: batchBytes, batchDone: batchDone, done: done, size: size, number: number,
                count: expected ? total : 0))
    }

    /// Bytes done over `batchBytes`; with that unknown, files done over `count`; with neither, the current file alone.
    /// The totals may be a peer's promise, so the answer is clamped to 0...1.
    public static func share(
        batchBytes: UInt64, batchDone: UInt64, done: UInt64, size: UInt64, number: Int, count: Int
    ) -> Double {
        let file = size == 0 ? 0 : Double(min(done, size)) / Double(size)
        var share = file
        if batchBytes > 0 {
            share = (Double(batchDone) + Double(min(done, size))) / Double(batchBytes)
        } else if count > 1 {
            share = (Double(max(number, 1) - 1) + file) / Double(count)
        }
        return min(1, max(0, share))
    }

    /// `count` more files of `bytes` are on their way, from the folder `name` when all are of one. A batch that is over
    /// starts a new one.
    public mutating func expect(files count: Int, bytes: UInt64 = 0, folder name: String = "") {
        if over || (!running && number >= total) {
            restart()
        }
        let first = number == 0 && total == 0
        total += max(0, count)
        batchBytes = Self.add(batchBytes, bytes)
        folder = first || folder == name ? name : ""
        expected = true
        floor = 0
    }

    /// The phone promised a folder, whose files follow. It replaces a promise whose files never started.
    public mutating func announced(files count: Int, bytes: UInt64, folder name: String) {
        if promised {
            restart()
        }
        expect(files: count, bytes: bytes, folder: name)
        promised = !running && number == 0
    }

    /// Every file of the send has been answered, or the link dropped. Files never ticked (stopped, or refused before they began) leave
    /// `number` short of `total`, so the count alone cannot tell.
    public mutating func batchOver() {
        over = true
    }

    private mutating func restart() {
        over = false
        promised = false
        number = 0
        total = 0
        done = 0
        size = 0
        batchBytes = 0
        batchDone = 0
        folder = ""
        expected = false
        floor = 0
    }

    private static func add(_ a: UInt64, _ b: UInt64) -> UInt64 {
        let (sum, over) = a.addingReportingOverflow(b)
        return over ? .max : sum
    }

    /// One tick from the sender or receiver. `active` false is the file ending, however it ended.
    public mutating func update(
        sending isSending: Bool, name fileName: String, done moved: UInt64, size fileSize: UInt64, active: Bool,
        now: TimeInterval
    ) {
        guard active else {
            // Its bytes are behind the batch now, however it ended.
            if running {
                if several {
                    floor = fraction
                }
                batchDone = Self.add(batchDone, size)
                // Counted into batchDone already, so the file's own share must not count it again.
                if several {
                    done = 0
                    size = 0
                }
            }
            running = false
            held = false
            heldHere = false
            bytesPerSecond = 0
            sampleAt = nil
            return
        }
        if !running || fileName != name || isSending != sending {
            if over || (!running && number >= total) {
                restart()
            }
            number += 1
            promised = false
            total = max(total, number)
            bytesPerSecond = 0
            sampleAt = now
            sampleDone = moved
            movedAt = now
            held = false
            heldHere = false
        } else if moved != done {
            // After a stall the meter starts over: the silence is no part of the speed.
            if now - movedAt >= Self.stallAfter {
                bytesPerSecond = 0
                sampleAt = now
                sampleDone = moved
            }
            movedAt = now
        }
        running = true
        sending = isSending
        name = fileName
        done = moved
        size = fileSize
        floor = several ? fraction : 0
        measure(now)
    }

    public mutating func setHeldHere(_ value: Bool) {
        heldHere = value
    }

    /// Either end started or stopped holding the file.
    public mutating func setHeld(_ value: Bool, now: TimeInterval) {
        held = value
        bytesPerSecond = 0
        sampleAt = now
        sampleDone = done
    }

    /// Takes the speed off a file whose bytes stopped moving; true when there was one to take.
    public mutating func stalled(now: TimeInterval) -> Bool {
        guard running, bytesPerSecond > 0, now - movedAt >= Self.stallAfter else { return false }
        bytesPerSecond = 0
        return true
    }

    private mutating func measure(_ now: TimeInterval) {
        guard !held, let at = sampleAt else { return }
        let elapsed = now - at
        guard elapsed >= Self.sampleWindow else { return }
        if done >= sampleDone {
            let instant = Double(done - sampleDone) / elapsed
            bytesPerSecond = bytesPerSecond == 0 ? instant : 0.7 * bytesPerSecond + 0.3 * instant
        }
        sampleAt = now
        sampleDone = done
    }
}

/// The "Show file transfer notifications" switch, on until the owner turns it off, and what the card shows under it.
public enum TransferNotifySetting {
    static let key = "showTransferNotifications"

    public static func isOn(_ defaults: UserDefaults = .standard) -> Bool {
        defaults.object(forKey: Self.key) as? Bool ?? true
    }

    public static func set(_ on: Bool, _ defaults: UserDefaults = .standard) {
        defaults.set(on, forKey: Self.key)
    }

    /// Off hides progress and success, never a failure. A transfer `stoppedHere`, by a person on this Mac or on a phone
    /// that says so, is not a failure. From an older phone only the wire's CANCELLED comes, which also ends a timeout or
    /// a read error, and stays one.
    public static func shows(failed: Bool, stoppedHere: Bool, on: Bool) -> Bool {
        failed ? !stoppedHere : on
    }
}

/// Why a file from the phone was not kept, in the owner's terms.
public enum TransferFailure: Equatable {
    case damaged
    case writeFailed
    case rejected
    case cancelled
    /// The phone's user stopped it.
    case stopped
    case timedOut
    case linkLost

    /// The reason for a receive that ended with `code`; nil for `.saved` and for codes that end nothing.
    public static func receive(_ code: XferCode) -> TransferFailure? {
        switch code {
        case .badHash: return .damaged
        case .writeFailed: return .writeFailed
        case .rejected: return .rejected
        case .cancelled: return .cancelled
        case .stopped: return .stopped
        case .timedOut: return .timedOut
        case .sessionEnded: return .linkLost
        case .saved, .ready, .progress, .busy, .paused, .resume: return nil
        }
    }
}

/// The first real failure of a batch, kept until the card has said it: a later file's progress or success does not hide
/// it.
public struct BatchFailure: Equatable {
    public private(set) var line: String?
    public private(set) var name = ""
    private var said = false

    public init() {}

    public mutating func note(_ text: String, name file: String) {
        fileStarted()
        guard line == nil else { return }
        line = text
        name = file
    }

    /// The card shows it and the batch is over: what comes next is another batch.
    public mutating func shown() {
        said = true
    }

    public mutating func fileStarted() {
        if said {
            self = BatchFailure()
        }
    }
}

/// The direction the owner pressed Stop in, until that direction starts a new file or the batch is over.
public struct StopPress: Equatable {
    private var direction: Bool?

    public init() {}

    public mutating func pressed(sending: Bool) {
        direction = sending
    }

    /// A batch that ends on a failure card stays on it, so the next file is what forgets the press.
    public mutating func fileStarted(sending: Bool) {
        if direction == sending {
            direction = nil
        }
    }

    public func matches(sending: Bool) -> Bool {
        direction == sending
    }
}
