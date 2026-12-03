import XCTest

@testable import EdgepadCore

/// A Keychain in memory, which can be told to refuse saving.
private final class PairingSecrets: SecretStore {
    var items: [String: String] = [:]
    var refuses = false
    var readFails = false

    func get(_ name: String) -> String? { readFails ? nil : items[name] }

    func lookup(_ name: String) -> Result<String?, SecretReadError> {
        readFails ? .failure(SecretReadError()) : .success(items[name])
    }

    func set(_ name: String, _ value: String) -> Bool {
        guard !refuses else { return false }
        items[name] = value
        return true
    }

    func delete(_ name: String) { items[name] = nil }
}

final class PairedLinksTests: XCTestCase {
    private let directory = URL(fileURLWithPath: NSTemporaryDirectory())
        .appendingPathComponent("edgepad-pairings-" + UUID().uuidString)
    private let phone = String(repeating: "ab", count: 16)
    private let other = String(repeating: "cd", count: 16)
    private let key = [UInt8](repeating: 7, count: 32)
    private let device = "0123456789abcdef0123456789abcdef"

    private var legacyPath: String { directory.appendingPathComponent("paired-links.txt").path }
    private var filePath: String { directory.appendingPathComponent(PairedLinks.fileName).path }

    override func tearDown() {
        try? FileManager.default.removeItem(at: directory)
        super.tearDown()
    }

    private func writeLegacy(_ lines: [String]) throws {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try lines.map { $0 + "\n" }.joined().write(toFile: legacyPath, atomically: true, encoding: .utf8)
    }

    private func legacyLine(_ id: String, _ key: [UInt8], _ name: String) -> String {
        "\(id)\t\(Data(key).base64EncodedString())\t\(name)"
    }

    func testThe529PairingsMoveIntoTheKeychainWithNothingLost() throws {
        try writeLegacy([legacyLine(phone, key, "Pixel")])
        let secrets = PairingSecrets()

        let found = PairedLinks(path: legacyPath, store: secrets).find(phone)

        XCTAssertEqual(found?.key, key)
        XCTAssertEqual(found?.name, "Pixel")
        XCTAssertFalse(FileManager.default.fileExists(atPath: legacyPath))
        let text = try String(contentsOfFile: filePath, encoding: .utf8)
        XCTAssertTrue(text.contains("\tkeychain\t"))
        XCTAssertFalse(text.contains(Data(key).base64EncodedString()))
        XCTAssertEqual(PairedLinks(path: legacyPath, store: secrets).find(phone)?.key, key)
    }

    func testWhenTheKeychainRefusesThe529FileKeepsWorkingAndIsKept() throws {
        try writeLegacy([legacyLine(phone, key, "Pixel")])
        let secrets = PairingSecrets()
        secrets.refuses = true

        XCTAssertEqual(PairedLinks(path: legacyPath, store: secrets).find(phone)?.key, key)
        XCTAssertTrue(FileManager.default.fileExists(atPath: legacyPath))
    }

    func testThe529PairingsSurviveTheSweepOnTheFirstStartHoweverLongAgoTheyWereUsed() throws {
        // The update's first start: the move runs on the server's first read, which is the startup sweep.
        try writeLegacy([legacyLine(phone, key, "Pixel"), legacyLine(other, key, "Tablet")])
        let clock = Date(timeIntervalSince1970: 1_800_000_000)
        let links = PairedLinks(path: legacyPath, store: PairingSecrets(), now: { clock })
        let longAgo = clock - 90 * 24 * 3600

        XCTAssertEqual(links.sweepIfDue(lastConnected: { _ in longAgo }), [])
        XCTAssertEqual(links.list().map(\.id), [phone, other])
        XCTAssertFalse(FileManager.default.fileExists(atPath: legacyPath))
        XCTAssertEqual(links.find(phone)?.key, key)
    }

    func testAfterADowngradeAndBackThePairingsMadeSinceStayAndThe529LineWinsForTheSamePhone() throws {
        let secrets = PairingSecrets()
        let third = String(repeating: "ef", count: 16)
        let newer = [UInt8](repeating: 9, count: 32)
        let links = PairedLinks(path: legacyPath, store: secrets)
        XCTAssertTrue(links.add(phone, key: key, name: "Pixel", since: links.generation))
        XCTAssertTrue(links.add(third, key: key, name: "Made in 5.3", since: links.generation))

        // 5.2.9 ran meanwhile and paired Pixel again, and a new phone: its file is back beside ours.
        try writeLegacy([legacyLine(phone, newer, "Pixel"), legacyLine(other, key, "Tablet")])
        let again = PairedLinks(path: legacyPath, store: secrets)

        XCTAssertEqual(again.find(phone)?.key, newer)
        XCTAssertEqual(again.find(third)?.key, key)
        XCTAssertEqual(again.find(other)?.key, key)
        XCTAssertEqual(again.list().count, 3)
        XCTAssertFalse(FileManager.default.fileExists(atPath: legacyPath))
    }

    func testWhenTheMoveCannotBeWrittenThe529FileKeepsWorkingAndIsKept() throws {
        try writeLegacy([legacyLine(phone, key, "Pixel")])
        // A folder where the new file would go, so writing it fails.
        try FileManager.default.createDirectory(atPath: filePath, withIntermediateDirectories: true)

        XCTAssertEqual(PairedLinks(path: legacyPath, store: PairingSecrets()).find(phone)?.key, key)
        XCTAssertTrue(FileManager.default.fileExists(atPath: legacyPath))
    }

    func testPairingWhileTheKeychainWillNotBeReadKeepsEveryOtherKey() {
        let secrets = PairingSecrets()
        let first = PairedLinks(path: legacyPath, store: secrets)
        XCTAssertTrue(first.add(phone, key: key, name: "Pixel", since: first.generation))

        // After an update the owner denies the Keychain: pairing another phone must not write over the item.
        secrets.readFails = true
        let denied = PairedLinks(path: legacyPath, store: secrets)
        let otherKey = [UInt8](repeating: 9, count: 32)
        XCTAssertNil(denied.find(phone))
        XCTAssertTrue(denied.add(other, key: otherKey, name: "Tablet", since: denied.generation))
        XCTAssertEqual(denied.find(other)?.key, otherKey)

        // Allowed again, in the same run and the next: both phones' keys are there.
        secrets.readFails = false
        XCTAssertEqual(denied.find(phone)?.key, key)
        let next = PairedLinks(path: legacyPath, store: secrets)
        XCTAssertEqual(next.find(phone)?.key, key)
        XCTAssertEqual(next.find(other)?.key, otherKey)
    }

    func testAKeyGoneFromTheKeychainIsReportedOnceAndThePhonePairsAgain() {
        let secrets = PairingSecrets()
        let links = PairedLinks(path: legacyPath, store: secrets)
        XCTAssertTrue(links.add(phone, key: key, name: "Pixel", since: links.generation))
        secrets.items = [:]
        let later = PairedLinks(path: legacyPath, store: secrets)
        var told: [String] = []
        later.keyUnreadable = { told.append($0) }

        XCTAssertNil(later.find(phone))
        XCTAssertNil(later.find(phone))
        XCTAssertEqual(told, ["Pixel"])
        XCTAssertTrue(later.add(phone, key: key, name: "Pixel", since: later.generation))
        XCTAssertEqual(PairedLinks(path: legacyPath, store: secrets).find(phone)?.key, key)
    }

    func testADeviceIdIsKeptAndTheSamePhonesOlderPairingGoes() {
        let links = PairedLinks(path: legacyPath)
        XCTAssertTrue(links.add(phone, key: key, name: "Pixel", since: links.generation))
        XCTAssertTrue(links.add(other, key: key, name: "Pixel (new)", since: links.generation))
        let generation = links.generation

        XCTAssertEqual(links.setDeviceId(phone, device), [])
        XCTAssertEqual(links.setDeviceId(other, device), [phone])
        XCTAssertEqual(links.setDeviceId(other, "NOT-A-DEVICE-ID"), [])

        XCTAssertEqual(PairedLinks(path: legacyPath).list().map(\.id), [other])
        XCTAssertEqual(links.generation, generation)
    }

    func testAPairingWithNoDeviceIdUnusedFor30DaysGoes() {
        var clock = Date(timeIntervalSince1970: 1_800_000_000)
        let links = PairedLinks(path: legacyPath, now: { clock })
        XCTAssertTrue(links.add(phone, key: key, name: "Old", since: links.generation))
        XCTAssertTrue(links.add(other, key: key, name: "Has id", since: links.generation))
        _ = links.setDeviceId(other, device)

        clock += 29 * 24 * 3600
        XCTAssertTrue(links.sweepDue)
        XCTAssertEqual(links.sweepIfDue(lastConnected: { _ in nil }), [])
        XCTAssertFalse(links.sweepDue)
        clock += 2 * 24 * 3600
        XCTAssertTrue(links.sweepDue)
        XCTAssertEqual(links.sweepIfDue(lastConnected: { _ in nil }), [phone])
        XCTAssertEqual(PairedLinks(path: legacyPath).list().map(\.id), [other])
    }

    func testASkippedSweepWaitsADayBeforeTheNextTry() {
        var clock = Date(timeIntervalSince1970: 1_800_000_000)
        let links = PairedLinks(path: legacyPath, now: { clock })
        XCTAssertTrue(links.sweepDue)
        links.sweepSkipped()
        XCTAssertFalse(links.sweepDue)
        clock += 25 * 3600
        XCTAssertTrue(links.sweepDue)
    }

    func testForgetTakesThe529FileAndTheKeychainItemToo() throws {
        try writeLegacy([legacyLine(phone, key, "Pixel")])
        let secrets = PairingSecrets()
        let links = PairedLinks(path: legacyPath, store: secrets)
        XCTAssertNotNil(links.find(phone))

        XCTAssertTrue(links.forget())

        XCTAssertTrue(secrets.items.isEmpty)
        XCTAssertTrue(PairedLinks(path: legacyPath, store: secrets).list().isEmpty)
    }

    func testForgettingTheLastPhoneTakesItsKeyOutOfTheKeychain() {
        let secrets = PairingSecrets()
        let links = PairedLinks(path: legacyPath, store: secrets)
        XCTAssertTrue(links.add(phone, key: key, name: "Pixel", since: links.generation))
        XCTAssertFalse(secrets.items.isEmpty)

        XCTAssertTrue(links.forgetOne(phone))

        XCTAssertTrue(secrets.items.isEmpty)
    }

    func testARemovalThatCannotBeWrittenKeepsTheRemovedPhonesKeyInTheKeychain() throws {
        let secrets = PairingSecrets()
        let links = PairedLinks(path: legacyPath, store: secrets)
        XCTAssertTrue(links.add(phone, key: key, name: "Pixel", since: links.generation))
        XCTAssertTrue(links.add(other, key: key, name: "Tablet", since: links.generation))
        // A folder where the temporary file goes, so the rewrite fails.
        try FileManager.default.createDirectory(atPath: filePath + ".tmp", withIntermediateDirectories: true)

        XCTAssertFalse(links.forgetOne(phone))

        XCTAssertEqual(PairedLinks(path: legacyPath, store: secrets).find(phone)?.key, key)
        XCTAssertEqual(PairedLinks(path: legacyPath, store: secrets).find(other)?.key, key)
    }
}
