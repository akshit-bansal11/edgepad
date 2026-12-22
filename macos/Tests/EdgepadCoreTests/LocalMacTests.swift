import XCTest

@testable import EdgepadCore

final class LocalMacTests: XCTestCase {
    private let wifiMac: [UInt8] = [0x3C, 0x22, 0xFB, 0x0A, 0x1B, 0x2C]
    private let ethernetMac: [UInt8] = [0x00, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E]
    private let noMac: [UInt8] = [0, 0, 0, 0, 0, 0]
    private let linkLocal = LocalNetwork.bytes("fe80::1") ?? []

    private var adapters: [LocalMac.Adapter] {
        [
            LocalMac.Adapter(mac: [], addresses: [[127, 0, 0, 1]], loopback: true),
            LocalMac.Adapter(mac: noMac, addresses: [[10, 8, 0, 2]], loopback: false),
            LocalMac.Adapter(mac: ethernetMac, addresses: [[192, 168, 42, 129]], loopback: false),
            LocalMac.Adapter(mac: wifiMac, addresses: [[192, 168, 1, 10], linkLocal], loopback: false),
        ]
    }

    func testPicksTheAdapterThatOwnsTheLinksLocalAddress() {
        XCTAssertEqual(LocalMac.pick(adapters, local: [192, 168, 1, 10]), "3c22fb0a1b2c")
        XCTAssertEqual(LocalMac.pick(adapters, local: LocalNetwork.bytes("::ffff:192.168.1.10") ?? []), "3c22fb0a1b2c")
        XCTAssertEqual(LocalMac.pick(adapters, local: linkLocal), "3c22fb0a1b2c")
        XCTAssertEqual(LocalMac.pick(adapters, local: [192, 168, 42, 129]), "001a2b3c4d5e")
    }

    func testAnAddressStillOnAnInterfaceIsHeldAndOneThatIsGoneIsNot() {
        XCTAssertTrue(LocalMac.holds(adapters, local: [192, 168, 1, 10]))
        XCTAssertFalse(LocalMac.holds(adapters, local: [10, 9, 9, 9]))
        XCTAssertFalse(LocalMac.holds(adapters, local: [127, 0, 0, 1]))
    }

    func testNilWhenNoAdapterWithHardwareOwnsIt() {
        XCTAssertNil(LocalMac.pick(adapters, local: [192, 168, 1, 11]))
        XCTAssertNil(LocalMac.pick(adapters, local: [127, 0, 0, 1]))
        XCTAssertNil(LocalMac.pick(adapters, local: [10, 8, 0, 2]))
    }

    func testFormatsSixBytesAsTwelveLowercaseHexDigits() {
        XCTAssertEqual(LocalMac.format(wifiMac), "3c22fb0a1b2c")
    }

    func testFormatRefusesAnAllZeroOrWrongLengthAddress() {
        XCTAssertNil(LocalMac.format(noMac))
        XCTAssertNil(LocalMac.format([]))
        XCTAssertNil(LocalMac.format([1, 2, 3, 4, 5, 6, 7, 8]))
    }

    func testTheWakeSwitchIsOffUntilTurnedOn() throws {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "LocalMacTests-\(UUID().uuidString)"))
        XCTAssertFalse(WakeSetting.isOn(defaults))
        WakeSetting.set(true, defaults)
        XCTAssertTrue(WakeSetting.isOn(defaults))
    }
}
