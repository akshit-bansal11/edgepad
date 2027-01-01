import XCTest

@testable import EdgepadCore

final class SessionWakeTests: SessionTestCase {
    private let mac = "3c22fb0a1b2c"

    private func liveFrames(wakeOn: Bool, macAddress: String?) -> [Frame] {
        let session = makeSession(wakeOn: { wakeOn }, macAddress: { macAddress })
        heldSession = session
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        return transport.frames()
    }

    private func macFrames(_ frames: [Frame]) -> [Frame] {
        frames.filter { frame in
            guard case .text(let kind, _) = frame else { return false }
            return kind == TextKind.macAddress.rawValue
        }
    }

    func testWakeOnOverANetworkLinkNamesWakeAndSendsTheMacAfterFeatures() {
        let frames = liveFrames(wakeOn: true, macAddress: mac)
        let features = frames.firstIndex(of: .text(kind: TextKind.features.rawValue, value: "capture/qrpair/wake"))
        let address = frames.firstIndex(of: .text(kind: TextKind.macAddress.rawValue, value: mac))
        XCTAssertNotNil(features)
        XCTAssertEqual(address, features.map { $0 + 1 })
        XCTAssertEqual(macFrames(frames).count, 1)
    }

    func testWakeOffSendsNoMacAndNamesNoWake() {
        let frames = liveFrames(wakeOn: false, macAddress: mac)
        XCTAssertTrue(frames.contains(.text(kind: TextKind.features.rawValue, value: "capture/qrpair")))
        XCTAssertEqual(macFrames(frames), [])
    }

    func testTheSwitchMovedWhileLinkedNamesWakeAgainOrNoLonger() {
        var on = true
        let session = makeSession(wakeOn: { on }, macAddress: { nil })
        heldSession = session
        session.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        on = false
        session.wakeChanged()
        let said = transport.frames().last { frame in
            guard case .text(let kind, _) = frame else { return false }
            return kind == TextKind.features.rawValue
        }
        XCTAssertEqual(said, .text(kind: TextKind.features.rawValue, value: "capture/qrpair"))
    }

    func testBluetoothHasNoMacToSend() {
        let frames = liveFrames(wakeOn: true, macAddress: nil)
        XCTAssertTrue(frames.contains(.text(kind: TextKind.features.rawValue, value: "capture/qrpair/wake")))
        XCTAssertEqual(macFrames(frames), [])
    }
}
