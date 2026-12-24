import CryptoKit
import Foundation

/// Takes one file at a time from the phone: XFER_BEGIN, XFER_CHUNKs and XFER_END in, XFER_STATUS out. Chunks must
/// arrive contiguously; one that does not is answered with the bytes held, and the sender restarts there. The file
/// grows as `name.size.part` in `partialFolder`, hashed as it arrives, and is only renamed into `destination` (never
/// over a file, never opened) when the phone's SHA-256 matches. A session that ends keeps the part, and a begin for
/// the same name and size resumes it; parts older than `TransferLimits.partialKept` go when this is created. The
/// Swift mirror of the shared core's `TransferReceiver`, on the main thread like everything in the session.
///
/// Marking the file (the quarantine attribute) is the app's, in `arrived`.
public final class TransferReceiver {
    /// Where XFER_STATUS goes. Set by the session once it has a link to write to.
    public var reply: (Frame) -> Void = { _ in }

    /// Whether the phone understands TEXT XFER_STOP.
    public var tellsStop: () -> Bool = { false }
    /// Told when the file arriving starts or stops being held by either end.
    public var pausedChanged: ((Bool) -> Void)?
    /// Told the name, bytes held and size of the file arriving when it starts and as each chunk lands, and with
    /// `active` false when it ends.
    public var changed: ((_ name: String, _ done: UInt64, _ size: UInt64, _ active: Bool) -> Void)?

    /// Told how the file ended, after `changed` said it did: `.saved`, or why it was not (`.badHash`, `.writeFailed`,
    /// `.rejected`, `.cancelled` by either end, `.timedOut` for a silent or over-held sender, `.sessionEnded`).
    public var ended: ((_ name: String, _ code: XferCode) -> Void)?

    /// Told the sender's promise about a folder whose files follow (TEXT XFER_FOLDER), unless it is over a cap.
    public var folderAnnounced: ((FolderAnnouncement) -> Void)?

    private final class Active {
        let id: UInt8
        let size: UInt64
        let name: String
        /// What names the part and tells a begin of the same file from another: the file name, or a hash of a folder
        /// file's whole path.
        let key: String
        /// For a file of a folder, where it is saved under `destination` (made on saving); nil for a single file.
        let folder: String?
        /// For a file of a folder, the folder's name on the wire (its first segment), to count the file once saved.
        var top: String?
        let partPath: String
        let file: FileHandle
        var hash: SHA256
        var held: UInt64
        var reported: UInt64
        var lastActive: TimeInterval
        var closed = false
        /// This end holds the file, the sender does, and when a hold began (nil when no end holds it).
        var paused = false
        var peerPaused = false
        var heldSince: TimeInterval?
        /// With `bigfiles` in force, the per-block digest that replaces `hash`; nil otherwise.
        var blocks: BlockHasher?
        /// Where the finished blocks' digests are kept for a resume; nil in the plain scheme or when it could not be
        /// written.
        var sidecar: PartSidecar?
        /// The part is still being read for a resume, `unread` bytes to go: no chunk is taken and READY is owed.
        var preparing = false
        var unread: UInt64 = 0
        /// The file is whole and on its way to its place off the main thread: nothing else touches it.
        var saving = false
        /// The phone said a person stopped it; its CANCELLED follows.
        var stoppedByPeer = false
        /// The sender cancelled while it was being saved.
        var cancelled = false
        /// The saved file this one is answered as holding; nil for a file taken as usual.
        var copy: UnconfirmedSaves.Save?

        init(
            id: UInt8, size: UInt64, name: String, key: String, folder: String?, partPath: String, file: FileHandle,
            hash: SHA256, held: UInt64, lastActive: TimeInterval
        ) {
            self.key = key
            self.folder = folder
            self.lastActive = lastActive
            self.id = id
            self.size = size
            self.name = name
            self.partPath = partPath
            self.file = file
            self.hash = hash
            self.held = held
            reported = held
        }

        func close() {
            guard !closed else { return }
            closed = true
            try? file.close()
        }
    }

    private let destination: String
    private let partialFolder: String
    private let arrived: ((String) -> Void)?
    private let mark: ((String) -> Void)?
    private let freeSpace: (String) -> Int64
    private let clock: () -> TimeInterval
    private let schedule: (TimeInterval, @escaping () -> Void) -> Void
    private let bigFiles: () -> Bool
    private let bluetooth: Bool
    private let blockBytes: Int
    private let inlineHashBytes: UInt64
    private let rename: (String, String) throws -> Bool
    private let copy: (String, String) throws -> Void
    /// Ends the name of a copy still being made in the destination; nothing else is named so.
    static let temporaryExtension = ".edgepad-saving"
    /// Runs a big file's save off the main thread, and `foreground` brings its result back.
    private let background: (@escaping () -> Void) -> Void
    private let foreground: (@escaping () -> Void) -> Void
    /// What one turn of the main loop reads of a big part, so the link is still answered between turns.
    private static let hashSliceBytes = 4 * 1024 * 1024
    private let volumeFormat: (String) -> String?
    private let folders: () -> Bool
    private var active: Active?
    private let peer: String
    private let unconfirmed: UnconfirmedSaves?
    /// Names this link in the unconfirmed saves.
    private let token = UUID()
    /// The session is over.
    private var gone = false
    /// The last answer that ended a file, for a sender that asks again. Cleared by the next BEGIN.
    private var answered: (id: UInt8, code: XferCode, offset: UInt64)?
    /// The BEGIN that came while a file whose sender cancelled was still being saved.
    private var heldBegin: (id: UInt8, size: UInt64, name: String)?

    /// Paths shared by every receiver of the app: the destinations whose left-over copies were cleared, and the copies
    /// being written now.
    private final class Paths: @unchecked Sendable {
        private let lock = NSLock()
        private var paths: Set<String> = []
        @discardableResult
        func add(_ path: String) -> Bool { lock.withLock { paths.insert(path).inserted } }
        func remove(_ path: String) { lock.withLock { _ = paths.remove(path) } }
        func has(_ path: String) -> Bool { lock.withLock { paths.contains(path) } }
    }

    private static let purged = Paths()
    private static let writing = Paths()
    /// The folders taken, by their name on the wire (the first segment): the name each was given here and the files
    /// taken. Every one is kept, not only the last: Try again can send a file of an earlier folder after a later one
    /// was announced. A folder announced over a cap is kept as full, so its files are refused. Files are counted when
    /// saved, so one tried again is not counted twice. For this session only,
    /// and that is enough: the phone's Try again runs only on the link that sent the batch, and a reconnect is a new
    /// link there (`Transfers.retryLast`).
    private var folderTops: [String: (local: String, files: Int)] = [:]

    /// - Parameters:
    ///   - destination: Where a saved file lands.
    ///   - partialFolder: Where a file still arriving, or cut short, is kept.
    ///   - arrived: Told the final path of each file saved.
    ///   - mark: Told the path of the part of a file that checked out, before it is moved into `destination`, so the
    ///     quarantine attribute is never missing from a file the owner can see.
    ///   - freeSpace: Free bytes on the volume holding a folder; nil reads the real one.
    ///   - clock: Seconds, for the idle timeout.
    ///   - schedule: Runs work after a delay, for the idle timeout.
    ///   - now: For tests, the time parts are aged against.
    ///   - bigFiles: Whether FEATURE bigfiles is in force, read at each BEGIN: the digest is per block and the cap
    ///     lifts on a network link.
    ///   - bluetooth: The link is Bluetooth, which keeps the 2 GiB cap.
    ///   - blockBytes: The block size of the per-block digest; tests make it small.
    ///   - volumeFormat: The file system of the volume holding a folder; nil reads the real one.
    ///   - folders: Whether FEATURE folders is in force: a `/` in a name is then a file of a folder.
    public init(
        destination: String,
        partialFolder: String,
        arrived: ((String) -> Void)? = nil,
        mark: ((String) -> Void)? = nil,
        freeSpace: ((String) -> Int64)? = nil,
        clock: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime },
        schedule: @escaping (TimeInterval, @escaping () -> Void) -> Void = { delay, work in
            DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: work)
        },
        now: Date = Date(),
        bigFiles: @escaping () -> Bool = { false },
        bluetooth: Bool = false,
        blockBytes: Int = BlockDigest.blockBytes,
        volumeFormat: ((String) -> String?)? = nil,
        folders: @escaping () -> Bool = { false },
        inlineHashBytes: UInt64 = 32 * 1024 * 1024,
        background: @escaping (@escaping () -> Void) -> Void = { work in
            DispatchQueue.global(qos: .utility).async(execute: work)
        },
        foreground: @escaping (@escaping () -> Void) -> Void = { work in DispatchQueue.main.async(execute: work) },
        rename: ((String, String) throws -> Bool)? = nil,
        copy: ((String, String) throws -> Void)? = nil,
        peer: String = "",
        unconfirmed: UnconfirmedSaves? = nil
    ) {
        self.peer = peer
        self.unconfirmed = unconfirmed
        self.rename = rename ?? TransferReceiver.renameWithoutCopy
        self.copy = copy ?? TransferReceiver.copyAndFlush
        self.inlineHashBytes = inlineHashBytes
        self.background = background
        self.foreground = foreground
        self.folders = folders
        self.bigFiles = bigFiles
        self.bluetooth = bluetooth
        self.blockBytes = blockBytes
        self.volumeFormat = volumeFormat ?? TransferReceiver.formatOf
        self.destination = destination
        self.partialFolder = partialFolder
        self.arrived = arrived
        self.mark = mark
        self.clock = clock
        self.schedule = schedule
        self.freeSpace = freeSpace ?? TransferReceiver.freeSpaceOf
        purge(now)
        // The whole destination is walked, which can take long: off the main thread, once per app start.
        if FileManager.default.fileExists(atPath: destination), Self.purged.add(destination) {
            background { Self.purgeCopies(destination, now) }
        }
    }

    /// Whether a file is arriving.
    public var busy: Bool { active != nil }

    /// Whether the file arriving is quiet on purpose: held by either end, its part is still being read, or it is being
    /// saved.
    public var holding: Bool { active.map { $0.heldSince != nil || $0.preparing || $0.saving } ?? false }

    /// Something came from the phone on the session's own socket, of any kind: what a saved file's SAVED needed to be
    /// confirmed (`UnconfirmedSaves`).
    public func heard() {
        unconfirmed?.heard(token, at: clock())
    }

    public func take(begin id: UInt8, size: UInt64, name raw: String) -> Bool {
        answered = nil
        unconfirmed?.wentOn(token)
        // A "/" in the name is a file of a folder once FEATURE folders is in force (before that the name is cut to its
        // last segment, as always). The part's key is then a hash of the whole path, so two files of one name never
        // share a part.
        let inFolder = raw.contains("/") && folders()
        let relative = inFolder ? WirePath.clean(raw) : nil
        let name = inFolder ? relative.map { ($0 as NSString).lastPathComponent } : SafeFileName.clean(raw)
        let key = relative.map { "folder-" + Self.digest(of: $0) } ?? name
        // A held file begun again under the same name and size (the sender came back) is replaced: its part is kept
        // and the new begin resumes from it.
        if let a = active, !a.saving, a.heldSince != nil, a.size == size, key == a.key {
            finish(deletePart: false)
        }
        if let a = active, a.saving, a.cancelled {
            // Held until the save has ended: the sender waits out a PAUSED, then RESUME and READY.
            heldBegin = (id, size, raw)
            status(id, .paused, 0)
            return true
        }
        guard active == nil else {
            status(id, .busy, 0)
            return true
        }
        let blocks = !bluetooth && bigFiles()
        let folder = relative.flatMap(place)
        guard let name, let key, size <= TransferLimits.capFor(bigFiles: blocks, bluetooth: bluetooth),
            relative == nil || folder != nil
        else {
            status(id, .rejected, 0)
            return true
        }
        let manager = FileManager.default
        do {
            try manager.createDirectory(atPath: destination, withIntermediateDirectories: true)
            try manager.createDirectory(
                atPath: partialFolder, withIntermediateDirectories: true, attributes: [.posixPermissions: 0o700])
            // The part file grows in partialFolder, which can be another volume than the destination it moves into.
            // A part held for a resume already has its bytes on disk: only the rest needs room.
            // ponytail: a destination on another volume is checked for the rest too, not the whole file; the move then
            // fails as WRITE_FAILED with the part kept. Check it for the full size if that bites.
            let part = try? manager.attributesOfItem(atPath: partPathOf(key, size))
            let partSize = (part?[.size] as? NSNumber)?.uint64Value ?? 0
            let held = partSize <= size ? partSize : 0
            let need = Int64(size - held) + TransferLimits.freeSpaceMargin
            guard freeSpace(destination) >= need, freeSpace(partialFolder) >= need,
                size < TransferLimits.fatLimit || (!isFat(destination) && !isFat(partialFolder))
            else {
                status(id, .rejected, 0)
                return true
            }
            let top = relative?.split(separator: "/").first.map(String.init)
            try open(id: id, size: size, name: name, key: key, folder: folder, blocks: blocks, top: top)
        } catch {
            Log.write("A file from the phone could not be started: \(error.localizedDescription)")
            status(id, .writeFailed, 0)
        }
        return true
    }

    /// TEXT XFER_FOLDER, sent before the first file of a folder: starts a new folder here, so a second folder of the
    /// same name is named around the first. The counts are the sender's promise and only shown (`folderAnnounced`); a
    /// folder announced over the file limit or the byte cap has its files refused. False when folders are off or the
    /// text is malformed. An earlier folder of the same wire name loses its entry here, on purpose: the phone's batch
    /// starts with no failures to retry, so Try again never sends a file of an earlier folder, and a second folder of
    /// that name sent while the first is still going out gets another wire name.
    public func takeFolder(_ value: String) -> Bool {
        guard folders(), let announced = FolderAnnouncement.parse(value) else { return false }
        let cap = TransferLimits.capFor(bigFiles: bigFiles(), bluetooth: bluetooth)
        if announced.files > WirePath.maxFiles || announced.bytes > cap {
            folderTops[announced.name] = (announced.name, WirePath.maxFiles)
        } else {
            folderTops[announced.name] = nil
            folderAnnounced?(announced)
        }
        return true
    }

    /// Places a file of a folder: the folder under `destination` that holds `relative`, the top folder as it is named
    /// here, or nil when its folder was announced too big or already holds `WirePath.maxFiles` files saved (a file
    /// tried again is not counted twice). The first file of a folder gives it a name no file or folder holds.
    private func place(_ relative: String) -> String? {
        var parts = relative.split(separator: "/").map(String.init)
        guard let wire = parts.first else { return nil }
        let top = folderTops[wire]
        let files = top?.files ?? 0
        guard files < WirePath.maxFiles else { return nil }
        let local =
            top?.local
            ?? SafeFileName.unique(wire) {
                FileManager.default.fileExists(atPath: "\(destination)/\($0)") || reserved($0)
            }
        if top == nil {
            folderTops[wire] = (local, 0)
        }
        parts[0] = local
        return parts.dropLast().joined(separator: "/")
    }

    /// A name a folder was given here and has not made yet (it is made when its first file saves): no other file or
    /// folder takes it.
    private func reserved(_ name: String) -> Bool {
        folderTops.values.contains { $0.local.caseInsensitiveCompare(name) == .orderedSame }
    }

    private static func digest(of path: String) -> String {
        SHA256.hash(data: Data(path.utf8)).prefix(16).map { String(format: "%02x", $0) }.joined()
    }

    public func take(chunk id: UInt8, offset: UInt64, data: [UInt8]) -> Bool {
        guard let a = active, a.id == id else {
            // A sender whose transfer socket broke after END asks with a chunk no part can hold: the last answer is
            // said again, in case it went down with the socket.
            guard active == nil, offset == UInt64.max, let last = answered, last.id == id else { return false }
            status(last.id, last.code, last.offset)
            return true
        }
        a.lastActive = clock()
        guard !a.preparing, !a.saving else { return true }
        guard offset == a.held else {
            status(id, .progress, a.held)
            return true
        }
        // The file is held already, saved: what comes is only counted, and END is checked against it.
        if a.copy != nil, a.held + UInt64(data.count) <= a.size {
            a.held += UInt64(data.count)
            changed?(a.name, a.held, a.size, true)
            return true
        }
        guard a.held + UInt64(data.count) <= a.size else {
            finish(deletePart: true, as: .rejected)
            status(id, .rejected, 0)
            return true
        }
        do {
            try a.file.write(contentsOf: Data(data))
        } catch {
            // A full disk is not a bad file: the part and its sidecar stay, for a resume once there is room. Bytes this
            // write did land are the file's own next ones: a resume hashes the part from disk, as long as it then is.
            finish(deletePart: false, as: .writeFailed)
            status(id, .writeFailed, 0)
            return true
        }
        if let blocks = a.blocks {
            blocks.append(Data(data), finished: a.sidecar.map { sidecar in sidecar.add })
        } else {
            a.hash.update(data: data)
        }
        a.held += UInt64(data.count)
        changed?(a.name, a.held, a.size, true)
        if a.held - a.reported >= TransferLimits.progressEveryBytes {
            a.reported = a.held
            status(id, .progress, a.held)
        }
        return true
    }

    public func take(end id: UInt8, sha256: [UInt8]) -> Bool {
        guard let a = active, a.id == id else { return false }
        guard !a.preparing, !a.saving else { return true }
        // Short of the size is not a bad file, it is not all of it yet: say where it stands and let the sender go on.
        guard a.held == a.size else {
            status(id, .progress, a.held)
            return true
        }
        if let copy = a.copy {
            verify(a, copy, sha256)
            return true
        }
        guard (a.blocks?.digest() ?? Array(a.hash.finalize())) == sha256 else {
            finish(deletePart: true, as: .badHash)
            status(id, .badHash, 0)
            return true
        }
        save(a)
        return true
    }

    /// The sender's CANCELLED, PAUSED or RESUME. Any other status is the sender's to receive, not this side's. PAUSED
    /// holds the transfer here too (no idle drop). RESUME is answered with READY at the bytes held, unless this end
    /// holds it as well, when `resume` answers.
    public func take(status code: UInt8, id: UInt8) -> Bool {
        if let held = heldBegin, held.id == id {
            if code == XferCode.cancelled.rawValue { heldBegin = nil }
            return true
        }
        guard let a = active, a.id == id else { return false }
        // The file is all here and on its way to its place, so it is kept: a cancel now only says the sender gave up
        // waiting, and its next BEGIN is held until the save has ended.
        guard !a.saving else {
            if code == XferCode.cancelled.rawValue { a.cancelled = true }
            return true
        }
        switch code {
        case XferCode.cancelled.rawValue:
            finish(deletePart: true, as: a.stoppedByPeer ? .stopped : .cancelled)
            return true
        case XferCode.paused.rawValue:
            setHold(a, peer: true)
            return true
        case XferCode.resume.rawValue:
            setHold(a, peer: false)
            a.lastActive = clock()
            if !a.paused && !a.preparing {
                status(a.id, .ready, a.held)
            }
            return true
        default:
            return false
        }
    }

    /// Holds the file arriving: the sender is told with PAUSED and stops after its chunk in flight, which is still
    /// taken; the idle drop stops until `resume`. False when none arrives or it is held already.
    @discardableResult
    public func pause() -> Bool {
        guard let a = active, !a.paused, !a.saving else { return false }
        setHold(a, own: true)
        status(a.id, .paused, a.held)
        return true
    }

    /// Lets go of this end's hold: RESUME, then READY at the bytes held so the sender goes on from there. Where the
    /// sender still holds it, only RESUME goes and the sender's own RESUME is answered with the READY. False when this
    /// end does not hold it.
    @discardableResult
    public func resume() -> Bool {
        guard let a = active, a.paused else { return false }
        setHold(a, own: false)
        a.lastActive = clock()
        // The part is still being read: its end says RESUME and READY.
        guard !a.preparing else { return true }
        status(a.id, .resume, a.held)
        if !a.peerPaused {
            status(a.id, .ready, a.held)
        }
        return true
    }

    /// Stops the file arriving, deletes its part and tells the sender. False when none is, or it is being saved.
    @discardableResult
    public func cancel() -> Bool {
        guard let a = active, !a.saving else { return false }
        if tellsStop() {
            reply(.text(kind: TextKind.xferStop.rawValue, value: String(a.id)))
        }
        finish(deletePart: true, as: .cancelled)
        status(a.id, .cancelled, 0)
        return true
    }

    /// TEXT XFER_STOP from the phone. False when `id` is not the file arriving.
    public func takeStop(id: UInt8) -> Bool {
        guard let a = active, a.id == id else { return false }
        a.stoppedByPeer = true
        return true
    }

    /// The session is over: the part stays, for the next BEGIN of the same name and size.
    public func end() {
        heldBegin = nil
        gone = true
        // A save under way goes on to the end; only its progress is taken down now.
        if let a = active, a.saving {
            changed?(a.name, a.held, a.size, false)
            return
        }
        finish(deletePart: false, as: .sessionEnded)
    }

    /// Free bytes on the volume holding `folder`; -1 when that cannot be read, which refuses the file.
    static func freeSpaceOf(_ folder: String) -> Int64 {
        let attributes = try? FileManager.default.attributesOfFileSystem(forPath: folder)
        return (attributes?[.systemFreeSize] as? NSNumber)?.int64Value ?? -1
    }

    /// The file system of the volume holding `folder` (apfs, hfs, msdos, exfat...), or nil when it cannot be read.
    static func formatOf(_ folder: String) -> String? {
        var info = statfs()
        guard statfs(folder, &info) == 0 else { return nil }
        let capacity = MemoryLayout.size(ofValue: info.f_fstypename)
        return withUnsafePointer(to: &info.f_fstypename) { name in
            name.withMemoryRebound(to: CChar.self, capacity: capacity) { String(cString: $0) }
        }
    }

    /// Whether `folder` is on a FAT volume, which cannot hold a file of `TransferLimits.fatLimit`.
    private func isFat(_ folder: String) -> Bool {
        guard let format = volumeFormat(folder)?.lowercased() else { return false }
        return ["fat", "fat32", "vfat", "msdos"].contains(format)
    }

    /// Drops the file when no chunk has come for `idleTimeout`, keeping its part. One timer per file: when it fires
    /// early because chunks came, it sets itself again for what is left.
    private func watchIdle(_ a: Active, after delay: TimeInterval = TransferLimits.idleTimeout) {
        schedule(delay) { [weak self] in
            guard let self, self.active === a else { return }
            guard !a.preparing, !a.saving else {
                self.watchIdle(a)
                return
            }
            // Held by either end: no idle drop, only the cap, and that ends it as CANCELLED, the part kept. Looked at
            // each idle period, so a release is back under the idle rule within one.
            if let since = a.heldSince {
                if self.clock() - since >= TransferLimits.pauseCap {
                    Log.write("A file from the phone was held too long and was dropped; its part is kept.")
                    self.finish(deletePart: false, as: .timedOut)
                    self.status(a.id, .cancelled, 0)
                } else {
                    self.watchIdle(a)
                }
                return
            }
            let idle = self.clock() - a.lastActive
            if idle >= TransferLimits.idleTimeout {
                Log.write("A file from the phone went quiet and was dropped; its part is kept.")
                self.finish(deletePart: false, as: .timedOut)
                self.status(a.id, .cancelled, 0)
            } else {
                self.watchIdle(a, after: TransferLimits.idleTimeout - idle)
            }
        }
    }

    /// Sets this end's hold, the sender's, or both, and tells the owner when the file starts or stops being held.
    private func setHold(_ a: Active, own: Bool? = nil, peer: Bool? = nil) {
        let was = a.paused || a.peerPaused
        a.paused = own ?? a.paused
        a.peerPaused = peer ?? a.peerPaused
        let held = a.paused || a.peerPaused
        a.heldSince = held ? (a.heldSince ?? clock()) : nil
        if held != was {
            pausedChanged?(held)
        }
    }

    private func partPathOf(_ key: String, _ size: UInt64) -> String {
        "\(partialFolder)/\(key).\(size)\(TransferLimits.partialExtension)"
    }

    /// Opens the part, new or held. With `blocks` (`bigfiles` in force) the digest is per block: a sealed sidecar that
    /// matches the part gives the whole blocks' digests and only the tail after them is read; without one the whole
    /// part is read once, as in the plain scheme, and a new sidecar is built from that read.
    private func open(
        id: UInt8, size: UInt64, name: String, key: String, folder: String?, blocks: Bool, top: String?
    ) throws {
        let partPath = partPathOf(key, size)
        var known = blocks ? PartSidecar.load(partPath, blockBytes: blockBytes) : nil
        if !FileManager.default.fileExists(atPath: partPath) {
            let made = FileManager.default.createFile(
                atPath: partPath, contents: nil, attributes: [.posixPermissions: 0o600])
            guard made else { throw CocoaError(.fileWriteUnknown) }
        }
        let file = try FileHandle(forUpdating: URL(fileURLWithPath: partPath))
        do {
            var held = try file.seekToEnd()
            if held > size {
                try file.truncate(atOffset: 0)
                held = 0
                known = nil
            }
            // What is held is hashed again from disk: the digest at the far end is of the whole file, not of this run.
            // With a matching sidecar, only the tail after its whole blocks is.
            let hash = SHA256()
            let hasher = blocks ? BlockHasher(blockBytes: blockBytes) : nil
            if let hasher, let known {
                hasher.done = known
            }
            let start = UInt64((hasher?.done.count ?? 0) * blockBytes)
            try file.seek(toOffset: start)
            // The same file as one saved whose SAVED was never confirmed: answered as all here but its last byte, so
            // that END brings the digest to check the saved file against. The byte left over lets a mismatch be
            // answered with PROGRESS 0, which every sender takes as a rewind of the whole file.
            let copy = held == 0 && size > 0 ? savedBefore(key, size, folder) : nil
            if copy != nil { held = size - 1 }
            let made = Active(
                id: id, size: size, name: name, key: key, folder: folder, partPath: partPath, file: file, hash: hash,
                held: held, lastActive: clock())
            made.top = top
            made.blocks = hasher
            made.copy = copy
            made.unread = copy == nil && held > start ? held - start : 0
            made.preparing = made.unread > inlineHashBytes
            if !made.preparing {
                while try readHeld(made) {}
                try ready(made)
            }
            active = made
            changed?(name, held, size, true)
            watchIdle(made)
            if made.preparing {
                // PAUSED stops the phone's wait for READY from running out; RESUME and READY follow the read.
                status(id, .paused, held)
                schedule(0) { [weak self] in self?.prepare(made) }
            } else {
                status(id, .ready, held)
            }
        } catch {
            try? file.close()
            active = nil
            throw error
        }
    }

    /// The unconfirmed save this file may be again, when that file is still where this one would go, as it was saved.
    private func savedBefore(_ key: String, _ size: UInt64, _ folder: String?) -> UnconfirmedSaves.Save? {
        guard let save = unconfirmed?.find(peer: peer, key: key, size: size, link: token, at: clock()) else {
            return nil
        }
        let into = folder.map { "\(destination)/\($0)" } ?? destination
        let there = save.path == "\(into)/\((save.path as NSString).lastPathComponent)"
        return there && save.unchanged ? save : nil
    }

    /// END of a file answered as held: the saved file is read again, off the main thread when it is big.
    private func verify(_ a: Active, _ copy: UnconfirmedSaves.Save, _ sha256: [UInt8]) {
        let blockBytes = a.blocks == nil ? nil : self.blockBytes
        let check = { Self.contentDigest(copy.path, blockBytes) == sha256 }
        guard a.size > inlineHashBytes else {
            verified(a, copy, check())
            return
        }
        a.saving = true
        let back = foreground
        background {
            let same = check()
            back { self.verified(a, copy, same) }
        }
    }

    /// SAVED, with nothing written, when the saved file is still as it was and has the sender's digest. Else the file
    /// is taken from its start, as any other.
    private func verified(_ a: Active, _ copy: UnconfirmedSaves.Save, _ same: Bool) {
        guard active === a else { return }
        defer { takeHeldBegin() }
        if same, copy.unchanged {
            finish(deletePart: true, as: .saved)
            keep(a, copy.path)
            status(a.id, .saved, a.size)
            arrived?(copy.path)
            return
        }
        unconfirmed?.forget(copy)
        guard !gone, !a.cancelled else {
            finish(deletePart: true, as: gone ? .sessionEnded : a.stoppedByPeer ? .stopped : .cancelled)
            return
        }
        a.copy = nil
        a.saving = false
        a.held = 0
        a.reported = 0
        a.lastActive = clock()
        do {
            try a.file.seek(toOffset: 0)
        } catch {
            finish(deletePart: true, as: .writeFailed)
            status(a.id, .writeFailed, 0)
            return
        }
        status(a.id, .progress, 0)
    }

    /// The digest of the file at `path` as the sender takes it: per block when `blockBytes` is given. Nil when it
    /// cannot be read.
    private static func contentDigest(_ path: String, _ blockBytes: Int?) -> [UInt8]? {
        if let blockBytes {
            return BlockDigest.of(path: path, blockBytes: blockBytes, stop: Cancellation())
        }
        guard let file = try? FileHandle(forReadingFrom: URL(fileURLWithPath: path)) else { return nil }
        defer { try? file.close() }
        var hash = SHA256()
        do {
            while let block = try file.read(upToCount: 64 * 1024), !block.isEmpty {
                hash.update(data: block)
            }
        } catch {
            return nil
        }
        return Array(hash.finalize())
    }

    /// The file at `path` is saved: counts it and keeps it as unconfirmed.
    private func keep(_ a: Active, _ path: String) {
        if let wire = a.top, let counted = folderTops[wire] {
            folderTops[wire] = (counted.local, counted.files + 1)
        }
        let found = try? FileManager.default.attributesOfItem(atPath: path)
        if let modified = found?[.modificationDate] as? Date {
            unconfirmed?.add(
                UnconfirmedSaves.Save(
                    peer: peer, key: a.key, size: a.size, path: path, modified: modified, at: clock(), link: token))
        }
    }

    /// Takes one block of what is held into the digest; false at its end. read(upToCount:) answers nil at the end of
    /// the file, and an empty Data is treated the same.
    private func readHeld(_ a: Active) throws -> Bool {
        guard let block = try a.file.read(upToCount: 64 * 1024), !block.isEmpty else { return false }
        if let blocks = a.blocks {
            blocks.append(block)
        } else {
            a.hash.update(data: block)
        }
        return true
    }

    /// What is held is hashed: the file goes to its end for the chunks, and the block scheme starts its sidecar.
    private func ready(_ a: Active) throws {
        try a.file.seek(toOffset: a.held)
        a.sidecar = a.blocks.flatMap { PartSidecar.create(a.partPath, digests: $0.done) }
    }

    /// One slice of a big part, then the next in a later turn of the main loop. A file finished meanwhile ends it.
    private func prepare(_ a: Active) {
        guard active === a else { return }
        do {
            var read = 0
            while read < Self.hashSliceBytes {
                guard try readHeld(a) else {
                    try ready(a)
                    a.preparing = false
                    a.lastActive = clock()
                    if !a.paused {
                        status(a.id, .resume, a.held)
                        status(a.id, .ready, a.held)
                    }
                    return
                }
                read += 64 * 1024
            }
            schedule(0) { [weak self] in self?.prepare(a) }
        } catch {
            Log.write("A part from the phone could not be read: \(error.localizedDescription)")
            finish(deletePart: false, as: .writeFailed)
            status(a.id, .writeFailed, 0)
        }
    }

    private func save(_ a: Active) {
        // Read here, on the main thread: the move may run off it.
        let taken = a.folder == nil ? Set(folderTops.values.map { $0.local.lowercased() }) : []
        let folder = a.folder.map { "\(destination)/\($0)" } ?? destination
        let (part, name, file, stamp) = (a.partPath, a.name, a.file, self.mark)
        let (rename, copy) = (self.rename, self.copy)
        let move = { Self.moveIntoPlace(file, part, folder, name, taken, stamp, rename, copy) }
        // A save can take longer than the phone's silence limit (a destination on another volume is a copy).
        guard a.size > inlineHashBytes else {
            saved(a, move())
            return
        }
        a.saving = true
        // Held strongly: the save finishes even when the session ends meanwhile.
        let back = foreground
        background {
            let path = move()
            back { self.saved(a, path) }
        }
    }

    /// Flushes, marks and moves the part into `folder`; the path it got, or nil when it could not.
    private static func moveIntoPlace(
        _ file: FileHandle, _ part: String, _ folder: String, _ name: String, _ taken: Set<String>,
        _ mark: ((String) -> Void)?, _ rename: (String, String) throws -> Bool,
        _ copy: (String, String) throws -> Void
    ) -> String? {
        let manager = FileManager.default
        var source = part
        var temporary: String?
        defer { if let temporary { writing.remove(temporary) } }
        do {
            try file.synchronize()
            try? file.close()
            mark?(part)
            try manager.createDirectory(atPath: folder, withIntermediateDirectories: true)
            while true {
                let free = SafeFileName.unique(name) {
                    manager.fileExists(atPath: "\(folder)/\($0)") || taken.contains($0.lowercased())
                }
                let candidate = "\(folder)/\(free)"
                // A rename never replaces: a file that appeared since the check makes it throw, and the loop names
                // around it.
                do {
                    if try rename(source, candidate) {
                        // A part that will not delete is purged by age.
                        if temporary != nil { try? manager.removeItem(atPath: part) }
                        return candidate
                    }
                    guard temporary == nil else { throw CocoaError(.fileWriteUnknown) }
                    // Another volume: the copy is made beside its place, and only a whole one is renamed. The part
                    // stays until then.
                    let beside = "\(folder)/\(UUID().uuidString)\(temporaryExtension)"
                    temporary = beside
                    writing.add(beside)
                    try copy(part, beside)
                    source = beside
                } catch {
                    guard manager.fileExists(atPath: candidate) else { throw error }
                }
            }
        } catch {
            if let temporary { try? manager.removeItem(atPath: temporary) }
            Log.write("A file from the phone could not be saved: \(error.localizedDescription)")
            return nil
        }
    }

    /// Renames without ever copying or replacing. False when `to` is on another volume; throws when the name is taken
    /// or the rename fails.
    static func renameWithoutCopy(_ from: String, _ to: String) throws -> Bool {
        if renamex_np(from, to, UInt32(RENAME_EXCL)) == 0 { return true }
        var failure = errno
        // A file system without the exclusive rename: a plain one, after a look, as it would replace.
        if failure == ENOTSUP, !FileManager.default.fileExists(atPath: to) {
            if Darwin.rename(from, to) == 0 { return true }
            failure = errno
        }
        if failure == EXDEV { return false }
        throw NSError(domain: NSPOSIXErrorDomain, code: Int(failure))
    }

    /// Copies to a new file, with its quarantine attribute and permissions, and flushes it to disk.
    static func copyAndFlush(_ from: String, _ to: String) throws {
        try FileManager.default.copyItem(atPath: from, toPath: to)
        let file = try FileHandle(forUpdating: URL(fileURLWithPath: to))
        defer { try? file.close() }
        try file.synchronize()
    }

    private func saved(_ a: Active, _ finalPath: String?) {
        guard active === a else { return }
        // After the owner has heard how this file ended, so the next file's progress never comes before it.
        defer { takeHeldBegin() }
        guard let finalPath else {
            finish(deletePart: false, as: .writeFailed)
            status(a.id, .writeFailed, 0)
            return
        }
        finish(deletePart: false, as: .saved)
        keep(a, finalPath)
        status(a.id, .saved, a.size)
        arrived?(finalPath)
    }

    private func takeHeldBegin() {
        guard let held = heldBegin else { return }
        heldBegin = nil
        status(held.id, .resume, 0)
        _ = take(begin: held.id, size: held.size, name: held.name)
    }

    private func finish(deletePart: Bool, as code: XferCode? = nil) {
        guard let a = active else { return }
        active = nil
        a.close()
        // A part kept for a resume gets its sidecar sealed; a part saved (moved away) or deleted takes its sidecar.
        if !deletePart, FileManager.default.fileExists(atPath: a.partPath) {
            a.sidecar?.seal()
        } else {
            a.sidecar?.delete()
        }
        changed?(a.name, a.held, a.size, false)
        if let code {
            ended?(a.name, code)
        }
        if a.heldSince != nil {
            pausedChanged?(false)
        }
        if deletePart {
            // A part that will not delete is purged by age.
            try? FileManager.default.removeItem(atPath: a.partPath)
        }
    }

    /// Copies an app that quit mid-save left in the destination: ours by their suffix, and nothing else there is
    /// touched, nor one being written now.
    private static func purgeCopies(_ destination: String, _ now: Date) {
        let manager = FileManager.default
        guard let found = manager.enumerator(atPath: destination) else { return }
        for case let name as String in found where name.hasSuffix(temporaryExtension) {
            let path = "\(destination)/\(name)"
            let modified = (try? manager.attributesOfItem(atPath: path))?[.modificationDate] as? Date
            if !writing.has(path), let modified, now.timeIntervalSince(modified) > TransferLimits.partialKept {
                try? manager.removeItem(atPath: path)
            }
        }
    }

    private func purge(_ now: Date) {
        let manager = FileManager.default
        guard let names = try? manager.contentsOfDirectory(atPath: partialFolder) else { return }
        // Parts and their sidecars (name.size.part.blocks).
        let sidecar = TransferLimits.partialExtension + PartSidecar.fileExtension
        for name in names where name.hasSuffix(TransferLimits.partialExtension) || name.hasSuffix(sidecar) {
            let path = "\(partialFolder)/\(name)"
            let modified = (try? manager.attributesOfItem(atPath: path))?[.modificationDate] as? Date
            if let modified, now.timeIntervalSince(modified) > TransferLimits.partialKept {
                try? manager.removeItem(atPath: path)
            }
        }
    }

    private func status(_ id: UInt8, _ code: XferCode, _ offset: UInt64) {
        switch code {
        case .saved, .badHash, .rejected, .writeFailed, .cancelled:
            answered = (id, code, offset)
        default:
            break
        }
        reply(.xferStatus(id: id, status: code.rawValue, offset: offset))
    }
}
