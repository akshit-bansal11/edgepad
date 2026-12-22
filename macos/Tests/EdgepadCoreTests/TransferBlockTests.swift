import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

/// The block scheme of FEATURE bigfiles: protocol/transfer-vectors.txt, which the C# and Kotlin suites read too, the
/// lifted cap, the sidecar resume and the pacing. Blocks of 4 bytes, so no test needs a big file. The same cases as the
/// shared core's TransferBlockTests where the two sides do the same thing.
final class TransferBlockTests: XCTestCase {
    private var root = URL(fileURLWithPath: "/")
    private var destination: String { root.appendingPathComponent("Downloads").path }
    private var partial: String { root.appendingPathComponent("Partial").path }
    private var replies: [Frame] = []
    private var sent: [Frame] = []
    private var timers: [(delay: TimeInterval, work: () -> Void)] = []

    override func setUpWithError() throws {
        root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: root)
    }

    // MARK: Vectors

    func testEveryBlockDigestVector() throws {
        let cases = try Fixtures.lines("transfer-vectors.txt").filter { $0.hasPrefix("BLOCKDIGEST ") }
        XCTAssertGreaterThanOrEqual(cases.count, 5)
        for line in cases {
            let split = try XCTUnwrap(line.range(of: " => "), line)
            let fields = line[..<split.lowerBound].split(separator: " ").map(String.init)
            XCTAssertEqual(fields.count, 3, line)
            let blockBytes = try XCTUnwrap(Int(fields[1]), line)
            let data = try XCTUnwrap(fields[2] == "-" ? [] : Self.bytes(fields[2]), line)
            let expected = String(line[split.upperBound...])

            let hasher = BlockHasher(blockBytes: blockBytes)
            // In uneven pieces, as chunks come.
            var at = 0
            while at < data.count {
                let end = min(data.count, at + 3)
                hasher.append(Data(data[at..<end]))
                at = end
            }
            XCTAssertEqual(Self.hex(hasher.digest()), expected, line)

            let path = root.appendingPathComponent("vector.bin").path
            try Data(data).write(to: URL(fileURLWithPath: path))
            let read = BlockDigest.of(path: path, blockBytes: blockBytes, stop: Cancellation())
            XCTAssertEqual(read.map(Self.hex), expected, line)
        }
    }

    func testAStoppedReadGivesNoDigest() throws {
        let path = root.appendingPathComponent("stopped.bin").path
        try Data([1, 2, 3, 4, 5]).write(to: URL(fileURLWithPath: path))
        let stop = Cancellation()
        stop.cancel()
        XCTAssertNil(BlockDigest.of(path: path, blockBytes: 4, stop: stop))
    }

    // MARK: Cap

    func testBluetoothKeepsTwoGibibytesAndBigFilesLiftsItOnANetworkLink() {
        XCTAssertEqual(TransferLimits.capFor(bigFiles: false, bluetooth: false), TransferLimits.maxBytes)
        XCTAssertEqual(TransferLimits.capFor(bigFiles: true, bluetooth: true), TransferLimits.maxBytes)
        XCTAssertGreaterThan(TransferLimits.capFor(bigFiles: true, bluetooth: false), 1 << 50)
    }

    func testAFileOverTwoGibibytesIsTakenOnlyWithBigFilesOffBluetooth() {
        let big = TransferLimits.maxBytes + 1
        _ = receiver(bigFiles: false).take(begin: 1, size: big, name: "a.bin")
        _ = receiver(bluetooth: true).take(begin: 2, size: big, name: "a.bin")
        XCTAssertEqual(replies, [status(1, .rejected), status(2, .rejected)])
        replies = []
        _ = receiver().take(begin: 3, size: big, name: "a.bin")
        XCTAssertEqual(replies, [status(3, .ready)])
    }

    func testOneTebibyteOnASmallDiskIsRefused() {
        let incoming = receiver(freeSpace: 10 << 30)
        _ = incoming.take(begin: 1, size: 1 << 40, name: "huge.bin")
        XCTAssertEqual(replies, [status(1, .rejected)])
    }

    func testAFatVolumeRefusesFourGibibytesButNotLess() {
        _ = receiver(format: "msdos").take(begin: 1, size: TransferLimits.fatLimit, name: "a.bin")
        _ = receiver(format: "msdos").take(begin: 2, size: TransferLimits.fatLimit - 1, name: "b.bin")
        XCTAssertEqual(replies, [status(1, .rejected), status(2, .ready)])
    }

    func testTheDispatcherHasBigFilesOnlyWhenThePhoneNamesIt() {
        let dispatcher = Dispatcher(
            input: FakeInput(), speakers: FakeLevel(level: Level(percent: 50, muted: false)),
            microphone: FakeLevel(level: Level(percent: 50, muted: false)), brightness: FakeBrightness(level: 50),
            display: FakeDisplay(rates: [60], current: 0))
        XCTAssertFalse(dispatcher.bigFilesOn)
        dispatcher.handle(.text(kind: TextKind.phoneFeatures.rawValue, value: "folders/macrolist"))
        XCTAssertFalse(dispatcher.bigFilesOn)
        dispatcher.handle(.text(kind: TextKind.phoneFeatures.rawValue, value: "folders/bigfiles"))
        XCTAssertTrue(dispatcher.bigFilesOn)
    }

    // MARK: Receiving

    func testAResumeCutAtABlockBoundaryEndsWithTheSameDigest() throws {
        try resume(cutAt: 8)
    }

    func testAResumeCutMidBlockEndsWithTheSameDigest() throws {
        try resume(cutAt: 6)
    }

    func testAPartWhoseSidecarIsGoneIsHashedInFullAndStillSaved() throws {
        let body = Array("hello world".utf8)
        let first = receiver()
        _ = first.take(begin: 1, size: 11, name: "w.txt")
        _ = first.take(chunk: 1, offset: 0, data: Array(body[..<6]))
        first.end()
        try FileManager.default.removeItem(atPath: sidecarPath)
        replies = []

        let second = receiver()
        _ = second.take(begin: 2, size: 11, name: "w.txt")
        XCTAssertEqual(replies, [status(2, .ready, 6)])
        _ = second.take(chunk: 2, offset: 6, data: Array(body[6...]))
        _ = second.take(end: 2, sha256: Self.blockDigest(body, 4))
        XCTAssertEqual(replies.last, status(2, .saved, 11))
    }

    func testAPlainDigestIsABadHashWithBigFilesOn() {
        let body = Array("hello".utf8)
        let incoming = receiver()
        _ = incoming.take(begin: 1, size: 5, name: "a.txt")
        _ = incoming.take(chunk: 1, offset: 0, data: body)
        _ = incoming.take(end: 1, sha256: Array(SHA256.hash(data: body)))
        XCTAssertEqual(replies.last, status(1, .badHash))
    }

    // MARK: Sending

    func testTheSenderStartsAtTheOffsetAtOnceAndEndsWithTheBlockDigest() throws {
        let body = (0..<600).map { UInt8($0 % 251) }
        let path = root.appendingPathComponent("out.bin").path
        try Data(body).write(to: URL(fileURLWithPath: path))
        let outgoing = TransferSender(
            link: .network, schedule: { [unowned self] delay, work in self.timers.append((delay, work)) },
            lastInput: { -.infinity }, bigFiles: { true }, blockBytes: 4, background: { $0() })
        outgoing.output = { [unowned self] frame in
            self.sent.append(frame)
            return true
        }
        var results: [XferCode] = []
        outgoing.send(path: path) { results.append($0) }
        _ = outgoing.take(status: XferCode.ready.rawValue, id: 1, offset: 300)
        while let index = timers.firstIndex(where: { $0.delay < 1 }) {
            timers.remove(at: index).work()
        }
        guard case .xferChunk(_, let first, let data)? = sent.dropFirst().first else { return XCTFail("No chunk") }
        XCTAssertEqual(first, 300)
        XCTAssertEqual(data, Array(body[300..<(300 + data.count)]))
        XCTAssertEqual(sent.last, .xferEnd(id: 1, sha256: Self.blockDigest(body, 4)))
        _ = outgoing.take(status: XferCode.saved.rawValue, id: 1, offset: 600)
        XCTAssertEqual(results, [.saved])
    }

    /// The phone keeps the whole-file digest on Bluetooth whatever it names; both Mac ends must too.
    func testBluetoothKeepsThePlainDigestOnBothEndsWithBigFilesNamed() throws {
        let body = (0..<600).map { UInt8($0 % 251) }
        let path = root.appendingPathComponent("plain.bin").path
        try Data(body).write(to: URL(fileURLWithPath: path))
        let outgoing = TransferSender(
            link: .bluetooth, schedule: { [unowned self] delay, work in self.timers.append((delay, work)) },
            lastInput: { -.infinity }, bigFiles: { true }, blockBytes: 4, background: { $0() })
        outgoing.output = { [unowned self] frame in
            self.sent.append(frame)
            return true
        }
        outgoing.send(path: path) { _ in }
        _ = outgoing.take(status: XferCode.ready.rawValue, id: 1, offset: 0)
        while let index = timers.firstIndex(where: { $0.delay < 1 }) {
            timers.remove(at: index).work()
        }
        let plain = Array(SHA256.hash(data: body))
        XCTAssertEqual(sent.last, .xferEnd(id: 1, sha256: plain))

        let incoming = receiver(bluetooth: true)
        _ = incoming.take(begin: 1, size: UInt64(body.count), name: "plain.bin")
        _ = incoming.take(chunk: 1, offset: 0, data: body)
        _ = incoming.take(end: 1, sha256: plain)
        XCTAssertEqual(replies.last, status(1, .saved, UInt64(body.count)))
    }

    // MARK: Pacing

    func testOnlyAQuietNetworkTransferSocketGetsTheBulkBudget() {
        XCTAssertEqual(BlobSender.chunksPerTick(link: .network, bulk: true, inputFresh: false), 1024)
        XCTAssertEqual(
            BlobSender.chunksPerTick(link: .network, bulk: true, inputFresh: true), BlobSender.busyChunksPerTick)
        XCTAssertEqual(
            BlobSender.chunksPerTick(link: .network, bulk: false, inputFresh: false), BlobSender.networkChunksPerTick)
        XCTAssertEqual(
            BlobSender.chunksPerTick(link: .bluetooth, bulk: true, inputFresh: false),
            BlobSender.bluetoothChunksPerTick)
        XCTAssertEqual(BlobSender.busyChunksPerTick, 2)
        XCTAssertEqual(BlobSender.bluetoothChunksPerTick, 16)
    }

    // MARK: Helpers

    private var sidecarPath: String { partial + "/w.txt.11.part" + PartSidecar.fileExtension }

    /// The first receiver takes the bytes before `cut` and ends with the session; the second resumes from the sealed
    /// sidecar and must end with the digest of an uninterrupted send.
    private func resume(cutAt cut: Int) throws {
        let body = Array("hello world".utf8)
        let first = receiver()
        _ = first.take(begin: 1, size: 11, name: "w.txt")
        _ = first.take(chunk: 1, offset: 0, data: Array(body[..<cut]))
        first.end()
        XCTAssertTrue(FileManager.default.fileExists(atPath: sidecarPath))
        replies = []

        let second = receiver()
        _ = second.take(begin: 2, size: 11, name: "w.txt")
        XCTAssertEqual(replies, [status(2, .ready, UInt64(cut))])
        _ = second.take(chunk: 2, offset: UInt64(cut), data: Array(body[cut...]))
        _ = second.take(end: 2, sha256: Self.blockDigest(body, 4))
        XCTAssertEqual(replies.last, status(2, .saved, 11))
        XCTAssertEqual(try Data(contentsOf: URL(fileURLWithPath: destination + "/w.txt")), Data(body))
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: partial), [])
    }

    private func receiver(
        bigFiles: Bool = true, bluetooth: Bool = false, freeSpace: Int64 = Int64.max / 2, format: String = "apfs"
    ) -> TransferReceiver {
        let made = TransferReceiver(
            destination: destination, partialFolder: partial, freeSpace: { _ in freeSpace },
            schedule: { _, _ in }, bigFiles: { bigFiles }, bluetooth: bluetooth, blockBytes: 4,
            volumeFormat: { _ in format })
        made.reply = { [unowned self] in self.replies.append($0) }
        return made
    }

    private func status(_ id: UInt8, _ code: XferCode, _ offset: UInt64 = 0) -> Frame {
        .xferStatus(id: id, status: code.rawValue, offset: offset)
    }

    /// SHA-256 over the SHA-256 of each block, written out here rather than through `BlockHasher`.
    private static func blockDigest(_ body: [UInt8], _ blockBytes: Int) -> [UInt8] {
        let digests = stride(from: 0, to: body.count, by: blockBytes).flatMap { start in
            Array(SHA256.hash(data: body[start..<min(body.count, start + blockBytes)]))
        }
        return Array(SHA256.hash(data: digests))
    }

    private static func hex(_ bytes: [UInt8]) -> String {
        bytes.map { String(format: "%02x", $0) }.joined()
    }

    private static func bytes(_ hex: String) -> [UInt8]? {
        let digits = Array(hex)
        guard digits.count % 2 == 0 else { return nil }
        var out: [UInt8] = []
        for start in stride(from: 0, to: digits.count, by: 2) {
            guard let byte = UInt8(String(digits[start..<(start + 2)]), radix: 16) else { return nil }
            out.append(byte)
        }
        return out
    }
}
