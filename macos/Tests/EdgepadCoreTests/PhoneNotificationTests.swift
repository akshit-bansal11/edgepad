import CryptoKit
import XCTest

@testable import EdgepadCore

/// The Swift twin of the shared core's PhoneNotificationTests, plus the dispatcher's phonenotify gate and the switch.
final class PhoneNotificationTests: XCTestCase {
    private func decode(_ label: String, _ body: String) -> PhoneNotification? {
        PhoneNotification.decode(label: label, data: Array(body.utf8))
    }

    func testWhatThePhoneSendsDecodesToTheSameFields() {
        XCTAssertEqual(
            decode("a7/r", "Chat\nAsha\nSee you at 6"),
            PhoneNotification(id: "a7", canReply: true, app: "Chat", title: "Asha", body: "See you at 6"))
    }

    func testNoReplyFlagMeansNoReply() {
        XCTAssertEqual(decode("12/", "App\nTitle\nBody")?.canReply, false)
    }

    func testFieldsOverTheirCapsAreCut() throws {
        let app = String(repeating: "a", count: 50)
        let title = String(repeating: "t", count: 70)
        let text = String(repeating: "b", count: 250)
        let body = app + "\n" + title + "\n" + text
        let notification = try XCTUnwrap(decode("1/", body))

        XCTAssertEqual(notification.app, String(repeating: "a", count: PhoneNotification.maxAppCodePoints))
        XCTAssertEqual(notification.title, String(repeating: "t", count: PhoneNotification.maxTitleCodePoints))
        XCTAssertEqual(notification.body, String(repeating: "b", count: PhoneNotification.maxBodyCodePoints))
    }

    func testCapsCountCodePointsNotCharacters() throws {
        // Each flag is two code points, one character and 8 bytes: 120 of them stay under the 1024-byte limit and
        // still run past the 200 code-point cap, which is what the phone counts.
        let notification = try XCTUnwrap(decode("1/", "A\nT\n" + String(repeating: "\u{1F1EE}\u{1F1F3}", count: 120)))

        XCTAssertEqual(notification.body.unicodeScalars.count, PhoneNotification.maxBodyCodePoints)
    }

    func testControlCharactersAndExtraLineFeedsBecomeSpaces() throws {
        let notification = try XCTUnwrap(decode("1/", "A\u{07}pp\r\nT\u{1B}itle\nline one\nline\rtwo\u{00}"))

        XCTAssertEqual(notification.app, "A pp ")
        XCTAssertEqual(notification.title, "T itle")
        XCTAssertEqual(notification.body, "line one line two ")
    }

    func testAMissingLineFeedIsRefused() {
        for body in ["App", "App\nTitle", ""] {
            XCTAssertNil(decode("1/r", body), body)
        }
    }

    func testNothingToShowIsRefused() {
        XCTAssertNil(decode("1/", "App\n \n\u{01}"))
    }

    func testABodyOverTheByteCapIsRefused() {
        let oversize = Array(("A\nT\n" + String(repeating: "b", count: PhoneNotification.maxBytes)).utf8)

        XCTAssertNil(PhoneNotification.decode(label: "1/", data: oversize))
    }

    func testBytesThatAreNotUtf8AreRefused() {
        let bytes: [UInt8] = [UInt8(ascii: "A"), 0x0A, 0xC3, 0x28, 0x0A, UInt8(ascii: "b")]

        XCTAssertNil(PhoneNotification.decode(label: "1/", data: bytes))
    }

    func testAMalformedLabelIsRefused() {
        let labels = [
            "", "1", "/r", "1/R", "1/r/x", "1 2/r", "\u{e9}1/r", "1/rrrrrrrrr", "123456789012345678901234567890123/r",
        ]
        for label in labels {
            XCTAssertNil(decode(label, "App\nTitle\nBody"), label)
        }
    }

    func testAnUnknownFlagIsIgnored() {
        XCTAssertEqual(decode("ab-_9/xr", "App\nTitle\nBody")?.canReply, true)
    }

    func testAReplyIsTheIdATabAndTheCutText() {
        XCTAssertEqual(PhoneNotification.reply(id: "a7", text: "ok\tsee\nyou"), "a7\tok see you")
        XCTAssertEqual(
            PhoneNotification.reply(id: "a7", text: String(repeating: "x", count: 300)),
            "a7\t" + String(repeating: "x", count: PhoneNotification.maxBodyCodePoints))
    }

    // MARK: The dispatcher's gate

    private var shown: [PhoneNotification] = []

    private lazy var dispatcher = Dispatcher(
        input: FakeInput(),
        speakers: FakeLevel(level: Level(percent: 50, muted: false)),
        microphone: FakeLevel(level: Level(percent: 50, muted: false)),
        brightness: FakeBrightness(level: 50),
        display: FakeDisplay(rates: [60], current: 0))

    private func sendNotification(_ label: String = "a7/r", _ body: String = "Chat\nAsha\nSee you at 6") {
        let data = Array(body.utf8)
        dispatcher.handle(
            .blobBegin(kind: BlobKind.phoneNotification.rawValue, size: UInt32(data.count), label: label))
        dispatcher.handle(.blobChunk(seq: 0, data: data))
        dispatcher.handle(.blobEnd(sha256: Array(SHA256.hash(data: data))))
    }

    private func switchOn() {
        dispatcher.showPhoneNotification = { [unowned self] in self.shown.append($0) }
    }

    private func phoneNames(_ tokens: String) {
        dispatcher.handle(.text(kind: TextKind.phoneFeatures.rawValue, value: tokens))
    }

    func testShownOnlyWhenBothSidesNamedIt() {
        switchOn()
        phoneNames("bigfiles/phonenotify")

        sendNotification()

        XCTAssertEqual(
            shown, [PhoneNotification(id: "a7", canReply: true, app: "Chat", title: "Asha", body: "See you at 6")])
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testWithTheSwitchOffNothingIsShownAndTheBlobIsDropped() {
        phoneNames("phonenotify")

        sendNotification()

        XCTAssertTrue(shown.isEmpty)
        XCTAssertFalse(dispatcher.phoneNotifyOn)
        XCTAssertEqual(dispatcher.dropped, 1)
    }

    func testAPhoneThatDidNotNameItIsNotShown() {
        switchOn()
        phoneNames("bigfiles")

        sendNotification()

        XCTAssertTrue(shown.isEmpty)
        XCTAssertEqual(dispatcher.dropped, 1)
    }

    func testAMalformedNotificationIsDroppedAndCounted() {
        switchOn()
        phoneNames("phonenotify")

        sendNotification("bad label/r")

        XCTAssertTrue(shown.isEmpty)
        XCTAssertEqual(dispatcher.dropped, 1)
    }

    func testANotificationDoesNotReachTheClipboard() {
        switchOn()
        phoneNames("phonenotify")

        sendNotification()
        // A clipboard blob after it still goes where it did: with no clipboard set, dropped and counted.
        dispatcher.handle(.blobBegin(kind: BlobKind.clipText.rawValue, size: 1, label: ""))

        XCTAssertEqual(shown.count, 1)
        XCTAssertEqual(dispatcher.dropped, 1)
    }

    // MARK: The switch

    func testTheSwitchIsOffUntilTurnedOn() throws {
        let suite = "edgepad-phonenotify-\(UUID())"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        addTeardownBlock { defaults.removePersistentDomain(forName: suite) }

        XCTAssertFalse(PhoneNotifySetting.isOn(defaults))
        PhoneNotifySetting.set(true, defaults)
        XCTAssertTrue(PhoneNotifySetting.isOn(defaults))
        PhoneNotifySetting.set(false, defaults)
        XCTAssertFalse(PhoneNotifySetting.isOn(defaults))
    }
}
