import Foundation
import XCTest

@testable import EdgepadCore

/// 50 MB from the Mac's sender to its receiver through the encrypted records, in memory, with the sender's own delays
/// kept. It logs MB/s (also into EDGEPAD_THROUGHPUT_LOG for CI) and asserts only a loose floor: machines vary.
final class TransferThroughputTests: XCTestCase {
    /// One end of the connection: what is sent is opened and handled by the other end at once.
    private final class Wire: Transport {
        var deliver: ([UInt8]) -> Void = { _ in }
        var backlog: Int { 0 }
        func send(_ bytes: [UInt8]) -> Bool {
            deliver(bytes)
            return true
        }
        func close() {}
    }

    func testAFileCrossesTheEncryptedChannelAboveTheFloor() throws {
        let size = 50_000_000
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: root) }
        let path = root.appendingPathComponent("big.bin")
        try Data((0..<size).map { UInt8(truncatingIfNeeded: $0 &* 31) }).write(to: path)

        let prk = [UInt8](repeating: 7, count: 32)
        let out = Wire()
        let near = SecureTransport(inner: out, prk: prk)
        let far = SecureTransport(inner: Wire(), prk: prk, isPhone: true)

        var jobs: [(due: Date, work: () -> Void)] = []
        let sender = TransferSender(
            link: .network,
            schedule: { delay, work in jobs.append((Date().addingTimeInterval(delay), work)) },
            lastInput: { -.infinity })
        let receiver = TransferReceiver(
            destination: root.appendingPathComponent("saved").path,
            partialFolder: root.appendingPathComponent("partial").path,
            // The save runs in place: this test blocks the main queue.
            background: { $0() }, foreground: { $0() })
        receiver.reply = { frame in
            if case .xferStatus(let id, let status, let offset) = frame {
                _ = sender.take(status: status, id: id, offset: offset)
            }
        }
        let link = BulkLink(
            address: "test", transport: Wire(),
            onFrame: { frame in
                switch frame {
                case .xferBegin(let id, let size, let name): _ = receiver.take(begin: id, size: size, name: name)
                case .xferChunk(let id, let offset, let data): _ = receiver.take(chunk: id, offset: offset, data: data)
                case .xferEnd(let id, let sha256): _ = receiver.take(end: id, sha256: sha256)
                default: break
                }
            }, onClosed: {})
        out.deliver = { bytes in
            guard let plain = far.open(bytes) else { return XCTFail("a record did not open") }
            link.receive(plain)
        }
        sender.output = { frame in near.send(FrameCodec.encode(frame)) }
        sender.onBulkSocket = { true }
        sender.outputBulk = { near.send($0) }

        var result: XferCode?
        let began = Date()
        sender.send(path: path.path) { result = $0 }
        while result == nil, let next = jobs.indices.min(by: { jobs[$0].due < jobs[$1].due }) {
            let job = jobs.remove(at: next)
            Thread.sleep(until: job.due)
            job.work()
        }
        let speed = Double(size) / 1e6 / Date().timeIntervalSince(began)

        XCTAssertEqual(result, .saved)
        let line = String(format: "throughput swift: %.1f MB/s (debug build)", speed)
        print(line)
        if let log = ProcessInfo.processInfo.environment["EDGEPAD_THROUGHPUT_LOG"] {
            let old = (try? String(contentsOfFile: log, encoding: .utf8)) ?? ""
            try (old + line + "\n").write(toFile: log, atomically: true, encoding: .utf8)
        }
        XCTAssertGreaterThan(speed, 1, line)
    }
}
