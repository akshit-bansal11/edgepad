import XCTest

@testable import EdgepadCore

final class LocalNetworkTests: XCTestCase {
    // A Wi-Fi /24 and a global IPv6 /64, as a Mac might have them.
    private let own = [
        LocalNetwork.Subnet(address: [192, 168, 1, 10], mask: [255, 255, 255, 0]),
        LocalNetwork.Subnet(
            address: LocalNetwork.bytes("2001:db8:1:2::5") ?? [],
            mask: Array(repeating: 0xFF, count: 8) + Array(repeating: 0, count: 8)),
    ]

    func testAPhoneOnTheMacsOwnNetworksIsLocal() {
        let local = [
            "192.168.1.23", "::ffff:192.168.1.23", "2001:db8:1:2:abcd::9", "fe80::1234", "169.254.3.4", "127.0.0.1",
            "::1",
        ]
        for remote in local {
            XCTAssertTrue(LocalNetwork.isLocal(remote, among: own), remote)
        }
    }

    func testAnyOtherAddressIsNot() {
        for remote in ["192.168.2.23", "8.8.8.8", "2001:db8:1:3::9", "2a00:1450::1", "", "not an address"] {
            XCTAssertFalse(LocalNetwork.isLocal(remote, among: own), remote)
        }
    }

    func testATailscalePeerIsLocalThoughTheUtunIsASingleAddress() {
        // Tailscale gives the Mac a /32 and a /128 on its utun; its peers are elsewhere in the tailnet's ranges.
        let tunnel = [
            LocalNetwork.Subnet(address: [100, 64, 5, 6], mask: [255, 255, 255, 255]),
            LocalNetwork.Subnet(
                address: LocalNetwork.bytes("fd7a:115c:a1e0::5") ?? [], mask: Array(repeating: 0xFF, count: 16)),
        ]
        for remote in ["100.101.102.103", "100.127.0.9", "fd7a:115c:a1e0::77"] {
            XCTAssertTrue(LocalNetwork.isLocal(remote, among: tunnel), remote)
        }
        for remote in ["100.128.0.9", "fd7a:115c:a1e1::77"] {
            XCTAssertFalse(LocalNetwork.isLocal(remote, among: tunnel), remote)
        }
    }

    func testACarrierGradeNatLinkKeepsItsOwnPrefix() {
        // A provider's 100.64.0.0/10 address with a real prefix: its other customers are not this Mac's network.
        let cgnat = [LocalNetwork.Subnet(address: [100, 70, 1, 2], mask: [255, 255, 252, 0])]
        XCTAssertTrue(LocalNetwork.isLocal("100.70.3.9", among: cgnat))
        XCTAssertFalse(LocalNetwork.isLocal("100.90.3.9", among: cgnat))
    }

    func testAnUnreadableInterfaceListLetsTheConnectionThrough() {
        XCTAssertTrue(LocalNetwork.isLocal("8.8.8.8", among: nil))
    }

    func testThisMacHasAtLeastItsLoopback() {
        XCTAssertTrue(LocalNetwork.current()?.contains { $0.address == [127, 0, 0, 1] } ?? false)
    }
}
