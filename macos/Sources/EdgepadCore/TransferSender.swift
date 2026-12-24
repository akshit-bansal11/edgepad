import CryptoKit
import Foundation

/// Sends files to the phone as XFER_BEGIN, XFER_CHUNKs and XFER_END, one at a time, and tells the caller how each
/// ended. The statuses that answer come in through `take`. One per session: a second file waits for the first. The
/// Swift mirror of the shared core's `TransferSender`, on the main thread like everything in the session, so it
/// schedules its ticks where the shared core blocks a thread of its own.
///
/// It starts where the phone says (READY's offset), hashing the bytes before that from disk without sending them.
/// Pacing is `BlobSender`'s: each chunk is its own send, so a PONG gets between any two, a tick's budget by link kind
/// and the smaller busy budget while the phone is sending input, and no chunk goes while the link holds
/// `maxBacklog`. A file sent again after a cut link resumes.
public final class TransferSender {
    /// Where frames go; false when the link is dead. Set by the session once it has a link to write to.
    public var output: ((Frame) -> Bool)?
    /// What the link still holds. Set by the session along with `output`.
    public var backlog: () -> Int = { 0 }
    /// Told when the file being sent starts or stops being held by either end.
    public var pausedChanged: ((Bool) -> Void)?
    /// Told the name, bytes the phone holds and size of the file being sent when it starts and as the phone answers
    /// PROGRESS, and with `active` false when it ends.
    public var changed: ((_ name: String, _ done: UInt64, _ size: UInt64, _ active: Bool) -> Void)?

    private static let rehashBytesPerTick = 4 * 1024 * 1024

    /// Chunks to a write on the transfer socket: one record.
    private static let batchChunks = 63
    /// The wait before looking again at a transfer socket that is full.
    private static let drainWait: TimeInterval = 0.001

    private enum Phase {
        case awaitingReady
        case sending
        case awaitingFinal
    }

    private final class Run {
        let id: UInt8
        let size: UInt64
        let name: String
        let file: FileHandle
        let finished: (XferCode) -> Void
        var phase = Phase.awaitingReady
        var hash = SHA256()
        /// Where this run starts sending, and how much of what is before it has been hashed.
        var start: UInt64 = 0
        var hashed: UInt64 = 0
        var at: UInt64 = 0
        /// The last offset a PROGRESS named, to tell a receiver repeating itself (a gap) from one keeping up.
        var lastProgress: UInt64?
        /// The offset the receiver named last (READY's before any PROGRESS), for the rule of `take`.
        var reported: UInt64 = 0
        /// Where the last rewind started. A PROGRESS at or below it while sending was already in flight at the
        /// rewind, not a new gap; a higher one ends the rule.
        var rewoundTo: UInt64?
        /// Moves on at a rewind, so ticks scheduled before it do not run a second chain of chunks.
        var epoch = 0
        /// READY has named where to start.
        var started = false
        /// This end holds the file, the receiver does, and whether the owner was last told it is held.
        var paused = false
        var peerPaused = false
        var notifiedHeld = false
        /// Moves on whenever the file starts or stops being held, so a cap armed for one hold cannot end another.
        var holdToken = 0
        /// A hold ended and the receiver's READY at the bytes it holds is awaited before sending goes on.
        var resuming = false
        /// The block scheme (`bigfiles` in force): END carries `digest`, taken on a background thread, and nothing is
        /// hashed here.
        let blocks: Bool
        let stop = Cancellation()
        /// The phone said a person stopped it; its CANCELLED follows.
        var stoppedByPeer = false
        var digest: [UInt8]?
        var digestDone = false
        /// Every chunk went and END waits for the background digest.
        var awaitingDigest = false

        var held: Bool { paused || peerPaused }

        init(
            id: UInt8, size: UInt64, name: String, file: FileHandle, blocks: Bool,
            finished: @escaping (XferCode) -> Void
        ) {
            self.id = id
            self.size = size
            self.name = name
            self.file = file
            self.blocks = blocks
            self.finished = finished
        }
    }

    private let link: LinkKind
    private let clock: () -> TimeInterval
    private let schedule: (TimeInterval, @escaping () -> Void) -> Void
    private let lastInput: () -> TimeInterval
    private let bigFiles: () -> Bool
    private let blockBytes: Int
    private let background: (@escaping () -> Void) -> Void

    /// Whether the frames go on the phone's transfer socket. Set by the session along with `output`: a network link's
    /// transfer socket with no fresh input gets the bulk budget.
    public var onBulkSocket: () -> Bool = { false }

    /// Whether the phone understands TEXT XFER_STOP.
    public var tellsStop: () -> Bool = { false }
    /// Read in a `finished`: every byte had gone when the link was lost, and the phone remembers a file it saved (it
    /// takes XFER_STOP, as new as that memory). Only its answer was missing: sending the file again asks for it.
    public private(set) var unanswered = false

    /// Takes whole encoded frames for the transfer socket, false when the link is dead. Set by the session along with
    /// `output`: with it, a file on that socket goes a record at a time for as long as the socket takes it.
    public var outputBulk: (([UInt8]) -> Bool)?

    private var ended = false
    private var current: Run?
    private var queue: [(path: String, name: String?, announce: FolderAnnouncement?, finished: (XferCode) -> Void)] = []
    private var lastId: UInt8 = 0
    /// Moves on whenever a timeout is armed or disarmed, so a timeout armed for an earlier wait cannot end a later
    /// one.
    private var generation = 0

    public init(
        link: LinkKind,
        clock: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime },
        schedule: @escaping (TimeInterval, @escaping () -> Void) -> Void = { delay, work in
            DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: work)
        },
        lastInput: @escaping () -> TimeInterval,
        bigFiles: @escaping () -> Bool = { false },
        blockBytes: Int = BlockDigest.blockBytes,
        background: @escaping (@escaping () -> Void) -> Void = { work in
            DispatchQueue.global(qos: .utility).async(execute: work)
        }
    ) {
        self.link = link
        self.clock = clock
        self.schedule = schedule
        self.lastInput = lastInput
        self.bigFiles = bigFiles
        self.blockBytes = blockBytes
        self.background = background
    }

    /// Sends the file at `path`, named `name` on the wire (`Top/sub/file` in a folder; its own name when nil). `finished`
    /// is told `.saved` when the phone has it whole and checked; any other
    /// code is how it ended: the phone's own answer, `.cancelled` when `cancel` was called, `.timedOut`,
    /// `.sessionEnded`, or `.writeFailed` for a file that cannot be read. `announce`, on a folder's first file, goes as
    /// TEXT XFER_FOLDER when that file's turn comes: the phone starts a new folder at it, so one sent while an earlier
    /// folder's files were still waiting would split that folder in two.
    public func send(
        path: String, name: String? = nil, announce: FolderAnnouncement? = nil,
        finished: @escaping (XferCode) -> Void
    ) {
        guard !ended else {
            finished(.sessionEnded)
            return
        }
        queue.append((path, name, announce, finished))
        next()
    }

    /// The phone's answer to the file being sent. False when it is not about that file, or not a status this build
    /// knows.
    public func take(status code: UInt8, id: UInt8, offset: UInt64) -> Bool {
        guard let run = current, run.id == id, let known = XferCode(rawValue: code), code <= XferCode.resume.rawValue
        else { return false }
        switch known {
        case .ready:
            run.reported = offset
            if run.phase == .awaitingReady {
                if !run.started {
                    begin(run, at: offset)
                } else if run.resuming, !run.held {
                    continueAfterHold(run, at: offset)
                }
            }
        case .paused:
            run.peerPaused = true
            holdChanged(run)
        case .resume:
            run.peerPaused = false
            holdChanged(run)
        case .progress:
            // A PROGRESS trailing what was sent is normal, the chunks are still in flight. The same offset twice
            // (the receiver answers every chunk it cannot place), or any short answer to END, means a chunk was
            // lost: resend from where the receiver is.
            if let rewound = run.rewoundTo, run.phase == .sending {
                if offset <= rewound { return true }
                run.rewoundTo = nil
            }
            if offset <= run.size {
                changed?(run.name, offset, run.size, true)
            }
            let repeated = run.lastProgress == offset
            run.lastProgress = offset
            // After END on the transfer socket, reports of bytes still queued arrive too. The receiver's periodic ones
            // are each `progressEveryBytes` or more past the one before; its answer to a short END is nearer.
            let behind =
                onBulkSocket() && offset &- run.reported >= TransferLimits.progressEveryBytes
                && offset >= run.reported
            let short = run.phase == .awaitingFinal && !behind
            run.reported = offset
            if run.phase != .awaitingReady, offset < run.at, repeated || short {
                rewind(run, to: offset)
            }
        case .saved, .badHash, .rejected, .writeFailed, .cancelled, .busy, .timedOut, .sessionEnded, .stopped:
            finish(known == .cancelled && run.stoppedByPeer ? .stopped : known)
        }
        return true
    }

    /// TEXT XFER_STOP from the phone. False when `id` is not the file being sent.
    public func takeStop(id: UInt8) -> Bool {
        guard let run = current, run.id == id else { return false }
        run.stoppedByPeer = true
        return true
    }

    /// Whether the transfer socket is quiet on purpose: the file is held by either end, or END has gone and the phone
    /// is saving.
    public var holding: Bool { current.map { $0.held || $0.phase == .awaitingFinal } ?? false }

    /// Holds the file after the chunk in flight: the phone is told with PAUSED and nothing more is sent, and the answer
    /// timeout stops, until `resume`. False when no file is being sent, it is held already, or END has gone (the answer
    /// is then only waited for).
    @discardableResult
    public func pause() -> Bool {
        guard let run = current, run.phase != .awaitingFinal, !run.paused else { return false }
        run.paused = true
        guard emit(.xferStatus(id: run.id, status: XferCode.paused.rawValue, offset: run.at), run) else { return false }
        holdChanged(run)
        return true
    }

    /// Lets go of this end's hold: the phone is told with RESUME, and the file goes on from the offset READY then
    /// names. While the phone still holds it, it stays held. False when this end does not hold it.
    @discardableResult
    public func resume() -> Bool {
        guard let run = current, run.paused else { return false }
        run.paused = false
        guard emit(.xferStatus(id: run.id, status: XferCode.resume.rawValue, offset: run.at), run) else { return false }
        holdChanged(run)
        return true
    }

    /// Stops what is on its way, telling the phone, and drops what was waiting. False when nothing was on its way.
    @discardableResult
    public func cancel() -> Bool {
        let waiting = queue
        queue.removeAll()
        for job in waiting {
            job.finished(.cancelled)
        }
        guard let run = current else { return false }
        if tellsStop() {
            _ = output?(.text(kind: TextKind.xferStop.rawValue, value: String(run.id)))
        }
        _ = output?(.xferStatus(id: run.id, status: XferCode.cancelled.rawValue, offset: run.at))
        finish(.cancelled)
        return true
    }

    /// The session ended. What is on its way stops where it is, and what was waiting never starts.
    public func end() {
        ended = true
        output = nil
        let waiting = queue
        queue.removeAll()
        finish(.sessionEnded)
        // What was waiting never went.
        unanswered = false
        for job in waiting {
            job.finished(.sessionEnded)
        }
    }

    private func next() {
        guard current == nil, !ended, !queue.isEmpty else { return }
        let job = queue.removeFirst()
        // Before the file is opened: the folder's other files need it even when this one cannot be read.
        if let announce = job.announce {
            _ = output?(.text(kind: TextKind.xferFolder.rawValue, value: announce.format))
        }
        guard let file = try? FileHandle(forReadingFrom: URL(fileURLWithPath: job.path)),
            let size = try? file.seekToEnd(), (try? file.seek(toOffset: 0)) != nil
        else {
            job.finished(.writeFailed)
            next()
            return
        }
        let blocks = link != .bluetooth && bigFiles()
        guard size <= TransferLimits.capFor(bigFiles: blocks, bluetooth: link == .bluetooth) else {
            try? file.close()
            job.finished(.rejected)
            next()
            return
        }
        lastId = lastId % 255 + 1
        let wire = job.name ?? URL(fileURLWithPath: job.path).lastPathComponent
        let name = (wire as NSString).lastPathComponent
        let run = Run(id: lastId, size: size, name: name, file: file, blocks: blocks, finished: job.finished)
        current = run
        if blocks {
            takeDigest(run, path: job.path)
        }
        changed?(name, 0, size, true)
        guard emit(.xferBegin(id: run.id, size: size, name: wire), run) else { return }
        armTimeout(run)
    }

    private func begin(_ run: Run, at offset: UInt64) {
        generation += 1
        guard offset <= run.size else {
            _ = output?(.xferStatus(id: run.id, status: XferCode.cancelled.rawValue, offset: 0))
            finish(.rejected)
            return
        }
        // The block scheme starts at the offset at once; the plain one hashes the bytes before it first, from 0.
        if run.blocks {
            guard (try? run.file.seek(toOffset: offset)) != nil else {
                finish(.writeFailed)
                return
            }
        }
        run.started = true
        run.phase = .sending
        run.start = offset
        run.at = offset
        step(run)
    }

    /// The block scheme: the file's digest is taken on a background thread from its own read of the file, while the
    /// chunks go from READY's offset at once, and is waited for only at END. Finishing the run in any way stops it.
    private func takeDigest(_ run: Run, path: String) {
        // ponytail: the background read hashes the whole file, a second read of every byte, not only the blocks before
        // a resume offset; a disk outruns the link many times over. Hash only the head blocks if DT3 shows the disk is
        // the bottleneck.
        let blockBytes = self.blockBytes
        let size = run.size
        let deliver = schedule
        let stop = run.stop
        background {
            let digest = BlockDigest.of(path: path, size: size, blockBytes: blockBytes, stop: stop)
            deliver(0) { [weak self] in
                guard let self, self.current === run else { return }
                run.digest = digest
                run.digestDone = true
                if run.awaitingDigest {
                    run.awaitingDigest = false
                    self.step(run)
                }
            }
        }
    }

    /// The file started or stopped being held by either end. A hold stops the answer timeout and ticks, and is ended
    /// after `pauseCap` as CANCELLED without telling the phone, which has the same cap and so keeps its part; a user's
    /// cancel tells it, as everywhere else. A release waits for READY at the bytes the phone holds.
    private func holdChanged(_ run: Run) {
        guard run.held != run.notifiedHeld else { return }
        run.notifiedHeld = run.held
        run.holdToken += 1
        if run.held {
            generation += 1
            let token = run.holdToken
            schedule(TransferLimits.pauseCap) { [weak self] in
                guard let self, self.current === run, run.holdToken == token else { return }
                self.finish(.cancelled)
            }
        } else {
            run.epoch += 1
            if run.started, run.phase != .awaitingFinal {
                run.phase = .awaitingReady
                run.resuming = true
            }
            armTimeout(run)
        }
        pausedChanged?(run.held)
    }

    /// READY after a hold: on from the bytes the phone holds, back to them when that is less than was sent.
    private func continueAfterHold(_ run: Run, at offset: UInt64) {
        generation += 1
        run.resuming = false
        if offset < run.at {
            rewind(run, to: offset)
        } else {
            run.lastProgress = nil
            run.phase = .sending
            step(run)
        }
    }

    /// Sends again from `offset`: the digest starts over and the bytes before it are hashed from disk, as at a resume.
    /// The block scheme only seeks, its digest is the background one.
    private func rewind(_ run: Run, to offset: UInt64) {
        generation += 1
        run.epoch += 1
        run.awaitingDigest = false
        guard (try? run.file.seek(toOffset: run.blocks ? offset : 0)) != nil else {
            finish(.writeFailed)
            return
        }
        run.hash = SHA256()
        run.hashed = 0
        run.lastProgress = nil
        run.rewoundTo = offset
        run.start = offset
        run.at = offset
        run.phase = .sending
        step(run)
    }

    private func later(_ run: Run, _ delay: TimeInterval) {
        let epoch = run.epoch
        schedule(delay) { [weak self] in
            guard run.epoch == epoch else { return }
            self?.step(run)
        }
    }

    /// One turn: the rest of the bytes before the start are hashed a few MiB at a time, then one tick's worth of
    /// chunks, then the next turn; XFER_END at the end.
    private func step(_ run: Run) {
        guard current === run, run.phase == .sending, !run.held else { return }
        var rehashed = 0
        while !run.blocks, run.hashed < run.start {
            let count = Int(min(UInt64(64 * 1024), run.start - run.hashed))
            guard let block = try? run.file.read(upToCount: count), !block.isEmpty else {
                finish(.writeFailed)
                return
            }
            run.hash.update(data: block)
            run.hashed += UInt64(block.count)
            rehashed += block.count
            if rehashed >= TransferSender.rehashBytesPerTick, run.hashed < run.start {
                later(run, 0)
                return
            }
        }
        if let outputBulk, link != .bluetooth, onBulkSocket() {
            guard stepBulk(run, outputBulk) else { return }
        }
        var sent = 0
        while run.at < run.size {
            if backlog() >= BlobSender.maxBacklog {
                later(run, BlobSender.tick)
                return
            }
            let count = Int(min(UInt64(FrameCodec.maxXferChunkBytes), run.size - run.at))
            guard let block = try? run.file.read(upToCount: count), !block.isEmpty else {
                // The file shrank under the transfer.
                _ = output?(.xferStatus(id: run.id, status: XferCode.cancelled.rawValue, offset: run.at))
                finish(.writeFailed)
                return
            }
            if !run.blocks {
                run.hash.update(data: block)
            }
            guard emit(.xferChunk(id: run.id, offset: run.at, data: Array(block)), run) else { return }
            run.at += UInt64(block.count)
            sent += 1
            if sent >= budget(), run.at < run.size {
                later(run, BlobSender.tick)
                return
            }
        }
        let sum: [UInt8]
        if !run.blocks {
            sum = Array(run.hash.finalize())
        } else {
            // The background digest is still reading: it steps this run again when it is done. A resume near the end
            // of a big file waits long for it, so meanwhile a chunk at an offset no part can hold goes every
            // `keepAlive`: the phone answers it with PROGRESS and counts it as a chunk, so never drops the file idle.
            guard run.digestDone else {
                if run.awaitingDigest {
                    guard emit(.xferChunk(id: run.id, offset: .max, data: [0]), run) else { return }
                }
                run.awaitingDigest = true
                later(run, TransferLimits.keepAlive)
                return
            }
            guard let digest = run.digest else {
                // The file could not be read a second time.
                _ = output?(.xferStatus(id: run.id, status: XferCode.cancelled.rawValue, offset: run.at))
                finish(.writeFailed)
                return
            }
            sum = digest
        }
        guard emit(.xferEnd(id: run.id, sha256: sum), run) else { return }
        run.phase = .awaitingFinal
        armTimeout(run, extra: TransferLimits.saveAllowance(run.size))
    }

    /// The chunks of a file on the transfer socket, a batch to a write. No tick: batches go while the socket holds less
    /// than `maxBacklog`, and it is looked at again a moment later. While the phone is sending input, one batch a tick.
    /// True once every byte has gone; false when another turn is scheduled or the transfer ended.
    private func stepBulk(_ run: Run, _ output: ([UInt8]) -> Bool) -> Bool {
        while run.at < run.size {
            if backlog() >= BlobSender.maxBacklog {
                later(run, TransferSender.drainWait)
                return false
            }
            let want = Int(
                min(UInt64(TransferSender.batchChunks * FrameCodec.maxXferChunkBytes), run.size - run.at))
            guard let block = try? run.file.read(upToCount: want), !block.isEmpty else {
                // The file shrank under the transfer.
                _ = self.output?(.xferStatus(id: run.id, status: XferCode.cancelled.rawValue, offset: run.at))
                finish(.writeFailed)
                return false
            }
            if !run.blocks {
                run.hash.update(data: block)
            }
            let bytes = [UInt8](block)
            var frames: [UInt8] = []
            frames.reserveCapacity(TransferSender.batchChunks * 258)
            for from in stride(from: 0, to: bytes.count, by: FrameCodec.maxXferChunkBytes) {
                let piece = bytes[from..<min(from + FrameCodec.maxXferChunkBytes, bytes.count)]
                FrameCodec.appendXferChunk(to: &frames, id: run.id, offset: run.at + UInt64(from), data: piece)
            }
            run.at += UInt64(bytes.count)
            // A send can bring the answer back, or end the run, before it returns.
            guard output(frames) else {
                if current === run {
                    finish(.sessionEnded)
                }
                return false
            }
            guard current === run, run.phase == .sending, !run.held else { return false }
            if run.at < run.size, clock() - lastInput() < BlobSender.inputQuiet {
                later(run, BlobSender.tick)
                return false
            }
        }
        return true
    }

    private func budget() -> Int {
        BlobSender.chunksPerTick(link: link, inputFresh: clock() - lastInput() < BlobSender.inputQuiet)
    }

    /// The phone has `answerTimeout` to answer READY, and again to answer END.
    private func armTimeout(_ run: Run, extra: TimeInterval = 0) {
        generation += 1
        let armed = generation
        schedule(TransferLimits.answerTimeout + extra) { [weak self] in
            guard let self, self.generation == armed, self.current === run else { return }
            // Tell the phone, or it holds the file and answers BUSY until the link is made again.
            _ = self.output?(.xferStatus(id: run.id, status: XferCode.cancelled.rawValue, offset: run.at))
            self.finish(.timedOut)
        }
    }

    /// False when the link is dead, which ends the transfer.
    private func emit(_ frame: Frame, _ run: Run) -> Bool {
        guard let output, output(frame) else {
            if current === run {
                finish(.sessionEnded)
            }
            return false
        }
        return true
    }

    private func finish(_ code: XferCode) {
        guard let run = current else { return }
        unanswered = code == .sessionEnded && run.started && run.at >= run.size && tellsStop()
        current = nil
        generation += 1
        run.stop.cancel()
        if run.notifiedHeld {
            pausedChanged?(false)
        }
        changed?(run.name, run.at, run.size, false)
        try? run.file.close()
        // A person's Stop on the phone ends the batch, as on the other laptops: what waited is stopped too.
        var waiting = queue
        if code == .stopped {
            queue.removeAll()
        } else {
            waiting.removeAll()
        }
        run.finished(code)
        for job in waiting {
            job.finished(.stopped)
        }
        next()
    }
}
