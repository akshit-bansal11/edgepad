import Foundation

/// The wire status of an XFER_STATUS frame, in the order protocol 6 numbers them. The last two (0xF0 and 0xF1) are this
/// process's own answers from `TransferSender`, never put on the wire; they sit far above the wire range so a new wire
/// status can never collide with them. The Swift mirror of the shared core's `XferCode`.
public enum XferCode: UInt8 {
    /// Receiver to sender: go ahead, starting at the frame's offset.
    case ready = 0
    /// Receiver to sender: the contiguous bytes held so far.
    case progress = 1
    case saved = 2
    case badHash = 3
    case rejected = 4
    case writeFailed = 5
    case cancelled = 6
    case busy = 7
    /// Either side: this end holds the transfer; the offset is the bytes it has sent or holds.
    case paused = 8
    /// Either side: this end lets go of its hold. The receiver follows it with READY at the bytes it holds.
    case resume = 9
    /// Local only: no answer came in time.
    case timedOut = 0xF0
    /// Local only: the session ended under the transfer.
    case sessionEnded = 0xF1
    /// Local only: the peer said a person stopped the transfer (TEXT XFER_STOP) and then cancelled it.
    case stopped = 0xF2
}

/// The payload of TEXT XFER_STOP: a transfer id, 1 to 255, in ASCII digits and nothing else.
public enum XferStop {
    public static func parse(_ value: String) -> UInt8? {
        guard !value.isEmpty, value.utf8.allSatisfy({ (48...57).contains($0) }), let id = UInt8(value), id > 0
        else { return nil }
        return id
    }
}

/// The numbers both ends of a transfer hold to. D-XFER in the 5.0.0 plan.
public enum TransferLimits {
    /// The most one file may be: 2 GiB.
    public static let maxBytes: UInt64 = 2 * 1024 * 1024 * 1024
    /// Free space that must remain after the file, so a transfer cannot fill the disk.
    public static let freeSpaceMargin: Int64 = 64 * 1024 * 1024
    /// The smallest file a FAT or FAT32 volume cannot hold: 4 GiB.
    public static let fatLimit: UInt64 = 4 * 1024 * 1024 * 1024

    /// The most one file may be. `maxBytes`, unless `bigfiles` is in force on a network link: then no cap but the
    /// receiver's free space, which it checks on BEGIN. Bluetooth keeps `maxBytes`.
    public static func capFor(bigFiles: Bool, bluetooth: Bool) -> UInt64 {
        bigFiles && !bluetooth ? UInt64(Int64.max - freeSpaceMargin) : maxBytes
    }
    /// The receiver answers PROGRESS each time this many more bytes are held.
    public static let progressEveryBytes: UInt64 = 256 * 1024
    /// A partial file older than this is deleted when the receiver is created.
    public static let partialKept: TimeInterval = 7 * 24 * 60 * 60
    /// How long a sender waits for READY, and for the last answer after END.
    public static let answerTimeout: TimeInterval = 30
    /// How much longer than `answerTimeout` the answer to END may take for a file of `size` bytes: the phone says
    /// nothing while it saves it. Slow storage, 10 MB/s, and never more than 30 minutes.
    public static func saveAllowance(_ size: UInt64) -> TimeInterval {
        min(Double(size) / 10_000_000, maxSaveAllowance)
    }
    /// The most `saveAllowance` gives.
    public static let maxSaveAllowance: TimeInterval = 30 * 60
    /// How long a transfer socket may stay quiet while its file is held or being saved: past the longest answer to END,
    /// so the socket never ends a wait the sender still allows. A pause ends the transfer itself at its own, shorter cap.
    public static let heldSocketCap: TimeInterval = maxSaveAllowance + answerTimeout + answerTimeout
    /// A receiver drops a transfer that has had no chunk for this long, keeping the part for a resume.
    public static let idleTimeout: TimeInterval = 30
    /// How often a sender still hashing after its last chunk shows the receiver it is there, well inside `idleTimeout`.
    public static let keepAlive: TimeInterval = 10
    /// A transfer held this long (by either end) ends as CANCELLED, the part kept. While held, the answer timeout and
    /// the idle timeout do not run.
    public static let pauseCap: TimeInterval = 10 * 60
    /// The most of a file name kept, in UTF-8 bytes.
    public static let maxNameBytes = 120
    /// The longest extension kept when a name is cut, in UTF-8 bytes.
    public static let maxExtensionBytes = 20
    public static let partialExtension = ".part"
}
