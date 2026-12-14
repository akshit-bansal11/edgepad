import XCTest

@testable import EdgepadCore

/// A QR pairing never asks the owner to type anything.
private final class QrNoPrompt: PairingPrompt {
    private(set) var shown = 0

    private final class Question: PairingQuestion {
        func matched() {}
        func mismatched() {}
        func finished(paired: Bool) {}
        func withdraw() {}
    }

    func show(
        phoneName: String, onTyped: @escaping (String) -> Void, onCancelled: @escaping () -> Void
    ) -> PairingQuestion {
        shown += 1
        onCancelled()
        return Question()
    }
}

/// Pairing by QR code, as the C# `QrPairingTests` has it: the text the code carries, the vectors every port checks
/// itself against (protocol/qr-vectors.txt), and the Mac's side end to end with this test as the phone.
final class QrPairingTests: XCTestCase {
    private let directory = URL(fileURLWithPath: NSTemporaryDirectory())
        .appendingPathComponent("edgepad-qr-" + UUID().uuidString)
    private let phoneId = Array(UInt8(0xA0)..<0xB0)
    private let identity = LinkIdentity(id: Array(UInt8(0x80)..<0x90), name: "Laptop")
    private let prompt = QrNoPrompt()
    private let limiter = PairingLimiter(now: { 0 })
    private var now: TimeInterval = 1000

    private lazy var trust = TrustStore(path: directory.appendingPathComponent("trusted-phone.txt").path)
    private lazy var paired = PairedLinks(path: directory.appendingPathComponent("paired-links.txt").path)
    private lazy var qr: QrPairing = {
        let qr = QrPairing(now: { [unowned self] in self.now })
        qr.allowed = true
        qr.onSpent = { [unowned self] name in self.spent.append(name) }
        return qr
    }()

    private var sent: [[UInt8]] = []
    private var results: [LinkResult?] = []
    private var spent: [String?] = []

    override func tearDown() {
        try? FileManager.default.removeItem(at: directory)
        super.tearDown()
    }

    // MARK: The shared vectors

    private func fields(_ line: String) -> [String: String] {
        var fields: [String: String] = [:]
        for part in line.split(separator: " ").dropFirst() {
            let pair = part.split(separator: "=", maxSplits: 1)
            fields[String(pair[0])] = pair.count == 2 ? String(pair[1]) : ""
        }
        return fields
    }

    private func line(_ file: String, _ name: String) throws -> [String: String] {
        fields(try XCTUnwrap(try Fixtures.lines(file).first { $0.hasPrefix(name + " ") }, "no \(name) line"))
    }

    private func hex(_ fields: [String: String], _ key: String) throws -> [UInt8] {
        try XCTUnwrap(Hex.bytes(try XCTUnwrap(fields[key], "no \(key)")), "\(key) is not hex")
    }

    func testTheProofsAndKeysMatchTheSharedVectors() throws {
        let input = try line("link-vectors.txt", "PAIR_INPUT")
        let z = try hex(try line("link-vectors.txt", "PAIR"), "z")
        let s = try hex(try line("qr-vectors.txt", "QR_INPUT"), "s")
        let want = try line("qr-vectors.txt", "QR")

        let th = LinkCrypto.pairTranscript(
            phoneId: try hex(input, "phoneId"), laptopId: try hex(input, "laptopId"),
            phoneName: try hex(input, "nameP"), laptopName: try hex(input, "nameL"), phonePublic: try hex(input, "pkP"),
            phoneNonce: try hex(input, "nP"), laptopPublic: try hex(input, "pkL"), laptopNonce: try hex(input, "nL"),
            mode: LinkWire.modeQrPair)
        let prk = LinkCrypto.pairPrk(th, z)

        XCTAssertEqual(Hex.string(th), want["th"])
        XCTAssertEqual(Hex.string(LinkCrypto.qrPhoneProof(s, th)), want["proofP"])
        XCTAssertEqual(Hex.string(LinkCrypto.qrLaptopProof(s, th)), want["proofL"])
        XCTAssertEqual(Hex.string(prk), want["prk"])
        XCTAssertEqual(Hex.string(LinkCrypto.pairingKey(prk)), want["pk"])
    }

    func testTheQrTextRoundTrips() throws {
        let want = try line("qr-vectors.txt", "QR_URI")
        let uri = try XCTUnwrap(want["uri"])
        let read = try XCTUnwrap(QrText.read(uri))

        XCTAssertEqual(Hex.string(read.laptopId), want["id"])
        XCTAssertEqual(Hex.string(read.secret), want["s"])
        XCTAssertEqual(String(read.port), want["port"])
        XCTAssertEqual(read.hosts.joined(separator: ","), want["hosts"])
        XCTAssertEqual(read.name, want["name"])

        let hosts = try XCTUnwrap(want["hosts"]).split(separator: ",").map { String($0) }
        let written = QrText(
            laptopId: try hex(want, "id"), secret: try hex(want, "s"), port: 47321, hosts: hosts,
            name: try XCTUnwrap(want["name"])
        ).write()
        XCTAssertEqual(written, uri)
    }

    func testTextOutOfShapeIsRefused() throws {
        let bad = try Fixtures.lines("qr-vectors.txt").filter { $0.hasPrefix("QR_BAD ") }

        XCTAssertFalse(bad.isEmpty)
        for line in bad {
            let uri = try XCTUnwrap(fields(line)["uri"])
            XCTAssertNil(QrText.read(uri), uri)
        }
    }

    // MARK: The Mac's side

    private func responder(qr: QrPairing?) -> LinkResponder {
        sent = []
        results = []
        return LinkResponder(
            identity: identity, paired: paired, limiter: limiter, prompt: prompt, trust: trust, qr: qr,
            send: { [weak self] bytes in
                self?.sent.append(bytes)
                return true
            },
            schedule: { _, _ in },
            onDone: { [weak self] result in self?.results.append(result) })
    }

    /// The body of the last message sent.
    private func reply() throws -> [UInt8] {
        let last = try XCTUnwrap(sent.last)
        XCTAssertEqual(Int(last[0]) | Int(last[1]) << 8, last.count - 2)
        return Array(last.dropFirst(2))
    }

    /// The phone's half: the request, the reveal and the proof, as a phone that scanned `secret` sends them. The
    /// status the Mac answered, and the pairing key when the Mac proved itself back.
    private func scan(
        _ secret: [UInt8], proofFor: (([UInt8]) -> [UInt8])? = nil
    ) throws -> (status: UInt8, key: [UInt8]?) {
        let link = responder(qr: qr)
        let key = LinkCrypto.newKeyPair()
        let nonce = Hex.random(16)
        let publicKey = LinkCrypto.publicKey(key)
        link.receive(
            LinkWire.message(
                LinkWire.qrPairRequest(phoneId: phoneId, name: "Pixel", commit: LinkCrypto.commit(publicKey, nonce))))
        var offer = LinkFieldReader(try reply())
        let status = try offer.byte()
        guard status == LinkWire.statusOk else { return (status, nil) }
        XCTAssertEqual(try offer.bytes(16), identity.id)
        let laptopName = try offer.nameField()
        let laptopPublic = try offer.bytes(65)
        let laptopNonce = try offer.bytes(16)
        try offer.end()

        link.receive(LinkWire.message(LinkWire.reveal(publicKey: publicKey, nonce: nonce)))
        let th = LinkCrypto.pairTranscript(
            phoneId: phoneId, laptopId: identity.id, phoneName: LinkWire.nameField("Pixel"), laptopName: laptopName,
            phonePublic: publicKey, phoneNonce: nonce, laptopPublic: laptopPublic, laptopNonce: laptopNonce,
            mode: LinkWire.modeQrPair)
        let prk = LinkCrypto.pairPrk(th, try LinkCrypto.agree(key, laptopPublic))
        let sentBefore = sent.count
        link.receive(LinkWire.message(proofFor?(th) ?? LinkCrypto.qrPhoneProof(secret, th)))
        // The phone keeps nothing unless the Mac's proof verifies.
        guard sent.count > sentBefore, try reply() == LinkCrypto.qrLaptopProof(secret, th) else { return (status, nil) }
        return (status, LinkCrypto.pairingKey(prk))
    }

    private var address: String { LinkResponder.address(of: phoneId) }

    private func assertNotPaired(file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertNil(paired.find(Hex.string(phoneId)), file: file, line: line)
        XCTAssertTrue(trust.trustedPhones.isEmpty, file: file, line: line)
    }

    func testAScannedCodePairsWithoutTypingAndIsSpent() throws {
        let secret = qr.issue()

        let phone = try scan(secret)

        let key = try XCTUnwrap(phone.key)
        let result = try XCTUnwrap(results.first ?? nil)
        XCTAssertTrue(result.justPaired)
        XCTAssertEqual(result.address, address)
        XCTAssertEqual(paired.find(Hex.string(phoneId))?.key, key)
        XCTAssertEqual(trust.trustedPhones, [address])
        XCTAssertEqual(prompt.shown, 0)
        XCTAssertFalse(qr.showing)
        XCTAssertEqual(spent, ["Pixel"])
    }

    func testACodeIsGoodOnce() throws {
        let secret = qr.issue()
        XCTAssertNotNil(try scan(secret).key)

        let again = try scan(secret)

        XCTAssertEqual(again.status, LinkWire.statusQrGone)
        XCTAssertNil(again.key)
        XCTAssertNil(try XCTUnwrap(results.first))
    }

    func testACodeRunsOutAfterTwoMinutes() throws {
        let secret = qr.issue()
        now += QrPairing.lifetimeSeconds

        let phone = try scan(secret)

        XCTAssertEqual(phone.status, LinkWire.statusQrGone)
        XCTAssertNil(try XCTUnwrap(results.first))
        assertNotPaired()
    }

    func testANewCodeKillsTheOldOne() throws {
        let old = qr.issue()
        _ = qr.issue()

        let phone = try scan(old)

        XCTAssertNil(phone.key)
        XCTAssertNil(try XCTUnwrap(results.first))
        assertNotPaired()
        XCTAssertTrue(qr.showing, "a proof for the old code spent the new one")
        XCTAssertEqual(spent, [])
    }

    func testAProofForAnotherConnectionIsRefusedAndLeavesTheCodeShowing() throws {
        let secret = qr.issue()

        // The right secret over another transcript: what a relay replaying one connection's proof on another has.
        let phone = try scan(secret, proofFor: { th in LinkCrypto.qrPhoneProof(secret, LinkCrypto.hash([th])) })

        XCTAssertNil(phone.key)
        XCTAssertNil(try XCTUnwrap(results.first))
        assertNotPaired()
        XCTAssertTrue(qr.showing)
        XCTAssertEqual(spent, [])
    }

    func testAProofOfTheWrongLengthIsRefusedAndLeavesTheCodeShowing() throws {
        let secret = qr.issue()

        let phone = try scan(secret, proofFor: { th in Array(LinkCrypto.qrPhoneProof(secret, th).prefix(5)) })

        XCTAssertNil(phone.key)
        XCTAssertNil(try XCTUnwrap(results.first))
        assertNotPaired()
        XCTAssertTrue(qr.showing)
        XCTAssertEqual(spent, [])
    }

    func testAWrongProofCannotTakeTheCodeFromTheOwnersPhone() throws {
        let secret = qr.issue()

        // Anyone on the network can run the exchange and send a bad proof; the owner's scan still pairs after it.
        let intruder = try scan(secret, proofFor: { _ in [UInt8](repeating: 0, count: 32) })
        let owner = try scan(secret)

        XCTAssertNil(intruder.key)
        XCTAssertNotNil(owner.key)
        XCTAssertEqual(paired.find(Hex.string(phoneId))?.key, owner.key)
        XCTAssertFalse(qr.showing)
        XCTAssertEqual(spent, ["Pixel"])
    }

    func testAQrPairingWithNoCodeShowingIsRefused() throws {
        let phone = try scan([UInt8](repeating: 0, count: QrPairing.secretLength))

        XCTAssertEqual(phone.status, LinkWire.statusQrGone)
        XCTAssertNil(try XCTUnwrap(results.first))
        assertNotPaired()
        XCTAssertTrue(limiter.tryBegin(), "a refused QR pairing held the pairing slot")
    }

    func testAMacWithNoQrCodeAtAllRefusesAQrPairing() throws {
        let link = responder(qr: nil)
        link.receive(
            LinkWire.message(LinkWire.qrPairRequest(phoneId: phoneId, name: "Pixel", commit: Hex.random(32))))

        XCTAssertEqual(try reply(), [LinkWire.statusQrGone])
        XCTAssertNil(try XCTUnwrap(results.first))
    }

    func testQrPairingIsOffUntilTurnedOn() {
        XCTAssertFalse(QrPairing().allowed)
    }

    func testAQrPairingWhileQrIsOffIsRefusedEvenWithACodeShowing() throws {
        let secret = qr.issue()
        qr.allowed = false

        let phone = try scan(secret)

        XCTAssertEqual(phone.status, LinkWire.statusQrGone)
        XCTAssertNil(try XCTUnwrap(results.first))
        assertNotPaired()

        // Turning it back on does not bring the old code back.
        qr.allowed = true
        XCTAssertFalse(qr.showing)
    }

    func testAWithdrawnCodeIsGone() {
        _ = qr.issue()
        qr.withdraw()

        XCTAssertFalse(qr.showing)
        let taken = qr.take(ifProves: { _ in true })
        XCTAssertNil(taken.secret)
        XCTAssertFalse(taken.showing)
    }
}
