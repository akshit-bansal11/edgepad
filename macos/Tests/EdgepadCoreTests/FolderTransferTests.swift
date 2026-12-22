import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

/// Folders over the transfer lanes: the WIREPATH pairs of protocol/transfer-vectors.txt (which the C# and Kotlin suites
/// read too), the folder walker, a folder arriving and a file of one going out.
final class FolderTransferTests: XCTestCase {
    private var root = URL(fileURLWithPath: "/")
    private var destination: String { root.appendingPathComponent("Downloads").path }
    private var partial: String { root.appendingPathComponent("Partial").path }
    private var replies: [Frame] = []
    private var arrived: [String] = []
    private var announced: [FolderAnnouncement] = []
    private var sent: [Frame] = []
    private var shown: [String] = []

    override func setUpWithError() throws {
        root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: root)
    }

    // MARK: Vectors

    func testEveryWirePathVector() throws {
        let cases = try Fixtures.lines("transfer-vectors.txt").filter { $0.hasPrefix("WIREPATH ") }
        XCTAssertGreaterThanOrEqual(cases.count, 25)
        for line in cases {
            let split = try XCTUnwrap(line.range(of: " => "), line)
            let head = String(line[line.index(line.startIndex, offsetBy: 9)..<split.lowerBound])
            let input = MacroVectorTests.unescape(head)
            let expected = String(line[split.upperBound...])
            let wanted: String? = expected == "<none>" ? nil : MacroVectorTests.unescape(expected)
            XCTAssertEqual(WirePath.clean(input), wanted, line)
        }
    }

    func testAnAnnouncementRoundTripsAndRefusesWhatIsNotPlain() {
        let made = FolderAnnouncement(files: 12, bytes: 3456, name: "Photos")
        XCTAssertEqual(made.format, "12/3456/Photos")
        XCTAssertEqual(FolderAnnouncement.parse("12/3456/Photos"), made)
        for bad in ["", "12/3456", "+1/2/x", "1/-2/x", "1/2/a/b", "1/2/..", "1/2/CON", "x/2/y"] {
            XCTAssertNil(FolderAnnouncement.parse(bad), bad)
        }
    }

    // MARK: Walking

    private func write(_ relative: String, _ text: String = "x") throws {
        let url = root.appendingPathComponent("In").appendingPathComponent(relative)
        try FileManager.default.createDirectory(
            at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data(text.utf8).write(to: url)
    }

    func testTheWalkerNamesFilesFromTheTopSortsThemAndSkipsEmptyFoldersAndLinks() throws {
        try write("b.txt", "bb")
        try write("a/z.txt", "z")
        try write("a/sub/y.txt", "yyy")
        let base = root.appendingPathComponent("In")
        try FileManager.default.createDirectory(
            at: base.appendingPathComponent("empty"), withIntermediateDirectories: true)
        try FileManager.default.createSymbolicLink(
            at: base.appendingPathComponent("link"), withDestinationURL: base.appendingPathComponent("b.txt"))
        let plan = FolderWalker.walk(base.path)
        XCTAssertEqual(plan.top, "In")
        XCTAssertEqual(plan.items.map(\.wireName), ["In/a/sub/y.txt", "In/a/z.txt", "In/b.txt"])
        XCTAssertEqual(plan.items.map { ($0.path as NSString).lastPathComponent }, ["y.txt", "z.txt", "b.txt"])
        XCTAssertEqual(plan.bytes, 6)
        XCTAssertFalse(plan.tooMany)
    }

    func testTheWalkerCleansANameWithAColonInsteadOfLeavingItOut() throws {
        try write("notes 10:30.txt")
        try write("a:b/c.txt")
        let plan = FolderWalker.walk(root.appendingPathComponent("In").path)
        XCTAssertEqual(plan.items.map(\.wireName), ["In/a_b/c.txt", "In/notes 10_30.txt"])
        XCTAssertEqual(plan.skipped, 0)
    }

    func testTheWalkerRefusesAFolderOverTheFileLimitWhole() throws {
        try write("1.txt")
        try write("2.txt")
        let plan = FolderWalker.walk(root.appendingPathComponent("In").path, maxFiles: 1)
        XCTAssertTrue(plan.tooMany)
        XCTAssertTrue(plan.items.isEmpty)
    }

    // MARK: Receiving

    private func receiver(folders: Bool) -> TransferReceiver {
        let made = TransferReceiver(
            destination: destination, partialFolder: partial, arrived: { [unowned self] in self.arrived.append($0) },
            folders: { folders })
        made.reply = { [unowned self] in self.replies.append($0) }
        made.folderAnnounced = { [unowned self] in self.announced.append($0) }
        return made
    }

    private func receive(_ incoming: TransferReceiver, name: String, body: String) {
        let bytes = Array(body.utf8)
        _ = incoming.take(begin: 1, size: UInt64(bytes.count), name: name)
        _ = incoming.take(chunk: 1, offset: 0, data: bytes)
        _ = incoming.take(end: 1, sha256: Array(SHA256.hash(data: bytes)))
    }

    func testTheFilesOfAFolderLandUnderItAndASecondFolderOfThatNameIsNamedAround() throws {
        let incoming = receiver(folders: true)
        XCTAssertTrue(incoming.takeFolder("2/2/Top"))
        receive(incoming, name: "Top/sub/a.txt", body: "a")
        receive(incoming, name: "Top/b.txt", body: "b")
        XCTAssertEqual(announced, [FolderAnnouncement(files: 2, bytes: 2, name: "Top")])
        XCTAssertEqual(arrived, [destination + "/Top/sub/a.txt", destination + "/Top/b.txt"])
        XCTAssertTrue(incoming.takeFolder("1/1/Top"))
        receive(incoming, name: "Top/a.txt", body: "c")
        XCTAssertEqual(arrived.last, destination + "/Top (1)/a.txt")
    }

    func testAFileTriedAgainAfterALaterFolderStillJoinsItsOwn() {
        let incoming = receiver(folders: true)
        XCTAssertTrue(incoming.takeFolder("2/2/Top"))
        receive(incoming, name: "Top/a.txt", body: "a")
        XCTAssertTrue(incoming.takeFolder("20001/5/Big"))
        XCTAssertTrue(incoming.takeFolder("1/1/Other"))
        receive(incoming, name: "Other/c.txt", body: "c")
        receive(incoming, name: "Top/b.txt", body: "b")
        XCTAssertEqual(arrived.last, destination + "/Top/b.txt")
        receive(incoming, name: "Big/a.txt", body: "a")
        XCTAssertEqual(arrived.count, 3)
    }

    func testABadPathIsRejectedAndNothingIsWritten() {
        let incoming = receiver(folders: true)
        receive(incoming, name: "Top/../../x.txt", body: "x")
        XCTAssertEqual(replies.first, .xferStatus(id: 1, status: XferCode.rejected.rawValue, offset: 0))
        XCTAssertTrue(arrived.isEmpty)
    }

    func testAFolderAnnouncedOverTheFileLimitHasItsFilesRefused() {
        let incoming = receiver(folders: true)
        XCTAssertTrue(incoming.takeFolder("20001/5/Big"))
        receive(incoming, name: "Big/a.txt", body: "a")
        XCTAssertEqual(replies.first, .xferStatus(id: 1, status: XferCode.rejected.rawValue, offset: 0))
        XCTAssertTrue(announced.isEmpty)
    }

    func testWithoutFoldersASlashNameIsCutToItsLastSegmentAndTextFiftyIsDropped() {
        let incoming = receiver(folders: false)
        XCTAssertFalse(incoming.takeFolder("1/1/Top"))
        receive(incoming, name: "Top/a.txt", body: "a")
        XCTAssertEqual(arrived, [destination + "/a.txt"])
    }

    // MARK: Sending

    func testASecondFolderIsAnnouncedOnlyWhenItsFirstFileStarts() throws {
        let path = root.appendingPathComponent("a.txt").path
        try Data("a".utf8).write(to: URL(fileURLWithPath: path))
        let outgoing = TransferSender(link: .network, schedule: { _, _ in }, lastInput: { -.infinity })
        outgoing.output = { [unowned self] in
            self.sent.append($0)
            return true
        }
        let one = FolderAnnouncement(files: 1, bytes: 1, name: "One")
        let two = FolderAnnouncement(files: 1, bytes: 1, name: "Two")
        outgoing.send(path: path, name: "One/a.txt", announce: one) { _ in }
        outgoing.send(path: path, name: "Two/a.txt", announce: two) { _ in }
        let first: [Frame] = [
            .text(kind: TextKind.xferFolder.rawValue, value: "1/1/One"), .xferBegin(id: 1, size: 1, name: "One/a.txt"),
        ]
        XCTAssertEqual(sent, first)
        XCTAssertTrue(outgoing.take(status: XferCode.saved.rawValue, id: 1, offset: 1))
        XCTAssertEqual(
            sent,
            first + [
                .text(kind: TextKind.xferFolder.rawValue, value: "1/1/Two"),
                .xferBegin(id: 2, size: 1, name: "Two/a.txt"),
            ])
    }

    func testAFileOfAFolderGoesOutUnderItsWireNameAndTheCardShowsItsOwn() throws {
        let path = root.appendingPathComponent("a.txt").path
        try Data("a".utf8).write(to: URL(fileURLWithPath: path))
        let outgoing = TransferSender(link: .network, schedule: { _, _ in }, lastInput: { -.infinity })
        outgoing.output = { [unowned self] in
            self.sent.append($0)
            return true
        }
        outgoing.changed = { [unowned self] name, _, _, _ in self.shown.append(name) }
        outgoing.send(path: path, name: "Top/sub/a.txt") { _ in }
        XCTAssertEqual(sent, [.xferBegin(id: 1, size: 1, name: "Top/sub/a.txt")])
        XCTAssertEqual(shown, ["a.txt"])
    }
}
