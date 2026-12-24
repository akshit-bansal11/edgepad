import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

/// A file sent again after its SAVED was lost with the link is not saved a second time, and only then. The same cases
/// as the shared core's UnconfirmedSaveTests.
final class UnconfirmedSaveTests: XCTestCase {
    private var root = URL(fileURLWithPath: "/")
    private var destination: String { root.appendingPathComponent("Downloads").path }
    private let saves = UnconfirmedSaves()
    private var now: TimeInterval = 100
    private var replies: [Frame] = []
    private let first = [UInt8](repeating: 1, count: 3000)
    private let second = [UInt8](repeating: 2, count: 3000)

    override func setUpWithError() throws {
        root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: root)
    }

    func testARetryAfterALostSavedKeepsOneCopy() throws {
        send(first, to: link())

        let again = link()
        send(first, to: again, sent: first.count - 1)

        XCTAssertEqual(replies.last, saved())
        XCTAssertEqual(try names(), ["a.bin"])
    }

    func testADeletedSavedFileIsReceivedAgain() throws {
        send(first, to: link())
        try FileManager.default.removeItem(atPath: "\(destination)/a.bin")

        send(first, to: link())

        XCTAssertEqual(try contents("a.bin"), first)
    }

    func testADifferentFileOfTheSameNameAndSizeIsReceivedWhole() throws {
        send(first, to: link())

        let again = link()
        send(second, to: again, sent: second.count - 1)
        XCTAssertEqual(replies.last, .xferStatus(id: 1, status: XferCode.progress.rawValue, offset: 0))
        _ = again.take(chunk: 1, offset: 0, data: second)
        _ = again.take(end: 1, sha256: sha(second))

        XCTAssertEqual(try contents("a.bin"), first)
        XCTAssertEqual(try contents("a (1).bin"), second)
    }

    func testASecondSendAfterAConfirmedSaveMakesASecondCopy() throws {
        let one = link()
        send(first, to: one)
        now += UnconfirmedSaves.grace
        one.heard()

        send(first, to: link())

        XCTAssertEqual(try names(), ["a (1).bin", "a.bin"])
    }

    func testAnotherPhoneSendingTheSameFileGetsItsOwnCopy() throws {
        send(first, to: link())

        send(first, to: link("tablet"))

        XCTAssertEqual(try names(), ["a (1).bin", "a.bin"])
    }

    private func link(_ peer: String = "phone") -> TransferReceiver {
        let made = TransferReceiver(
            destination: destination, partialFolder: root.appendingPathComponent(peer).path,
            clock: { [unowned self] in self.now }, schedule: { _, _ in }, peer: peer, unconfirmed: saves)
        made.reply = { [unowned self] in self.replies.append($0) }
        return made
    }

    /// BEGIN, one chunk of the first `sent` bytes (all by default) and END, as a sender would put them.
    private func send(_ data: [UInt8], to receiver: TransferReceiver, sent: Int? = nil) {
        _ = receiver.take(begin: 1, size: UInt64(data.count), name: "a.bin")
        _ = receiver.take(chunk: 1, offset: 0, data: Array(data.prefix(sent ?? data.count)))
        if let sent {
            // Answered as held but for the last byte.
            XCTAssertEqual(replies.last, .xferStatus(id: 1, status: XferCode.progress.rawValue, offset: UInt64(sent)))
            _ = receiver.take(chunk: 1, offset: UInt64(sent), data: Array(data.suffix(data.count - sent)))
        }
        _ = receiver.take(end: 1, sha256: sha(data))
    }

    private func saved() -> Frame {
        .xferStatus(id: 1, status: XferCode.saved.rawValue, offset: UInt64(first.count))
    }

    private func sha(_ bytes: [UInt8]) -> [UInt8] {
        Array(SHA256.hash(data: bytes))
    }

    private func names() throws -> [String] {
        try FileManager.default.contentsOfDirectory(atPath: destination).sorted()
    }

    private func contents(_ name: String) throws -> [UInt8] {
        [UInt8](try Data(contentsOf: URL(fileURLWithPath: "\(destination)/\(name)")))
    }
}
