import XCTest

@testable import EdgepadCore

/// The For developers window's rules that need no window: its rows, its developer-mode gate and the host wiring it
/// relies on.
final class DevelopersWiringTests: XCTestCase {
    private var folder = ""
    private var settings: IntegrationSettings!

    override func setUpWithError() throws {
        try super.setUpWithError()
        folder = (NSTemporaryDirectory() as NSString).appendingPathComponent("devwin-" + UUID().uuidString)
        try FileManager.default.createDirectory(atPath: folder, withIntermediateDirectories: true)
        settings = IntegrationSettings(path: folder + "/" + IntegrationSettings.fileName)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(atPath: folder)
        try super.tearDownWithError()
    }

    private func provider(_ id: String) throws -> DevProvider {
        try XCTUnwrap(DevProviders.find(id))
    }

    private func input(_ change: (inout DevRowInput) -> Void) -> DevRowInput {
        var input = DevRowInput()
        input.developerOn = true
        change(&input)
        return input
    }

    // ---- the registry and the gate

    func testTheRegistryListsFourAiTools() {
        XCTAssertEqual(DevProviders.of(.ai).map(\.id), ["claude", "codex", "gemini", "opencode"])
        XCTAssertEqual(DevProviders.all.map(\.id), ["claude", "codex", "gemini", "opencode"])
    }

    func testEveryDeveloperKeyNeedsDeveloperMode() {
        for provider in DevProviders.all {
            settings.setFlag(provider.id, true)
            settings.setFlag(IntegrationSettings.developer, false)
            XCTAssertFalse(settings.active(provider.id), provider.id)
            settings.setFlag(IntegrationSettings.developer, true)
            XCTAssertTrue(settings.active(provider.id), provider.id)
        }
        settings.setFlag(IntegrationSettings.developer, false)
        settings.setFlag(IntegrationSettings.stats, true)
        XCTAssertTrue(settings.active(IntegrationSettings.stats))
    }

    // ---- rows

    func testAnAiRowOffersConnectThenDisconnect() throws {
        let claude = try provider("claude")
        let off = DevRowModel.view(claude, input { $0.agent = .notConnected })
        XCTAssertEqual(off.button, .connect)
        XCTAssertTrue(off.buttonEnabled)
        XCTAssertTrue(off.canHowTo)
        XCTAssertFalse(off.dot)

        let onInput = input {
            $0.connected = true
            $0.agent = .connected
        }
        let on = DevRowModel.view(claude, onInput)
        XCTAssertEqual(on.button, .disconnect)
        XCTAssertTrue(on.dot)
        XCTAssertFalse(on.canHowTo)
        XCTAssertEqual(on.line, .agent(.connected))
    }

    func testABusyAiRowSaysWorkingAndLocksItsButton() throws {
        let busy = DevRowModel.view(try provider("gemini"), input { $0.busy = true })
        XCTAssertEqual(busy.line, .working)
        XCTAssertFalse(busy.buttonEnabled)
        XCTAssertFalse(busy.canHowTo)
    }

    func testWithDeveloperModeOffEveryButtonIsDisabled() {
        for provider in DevProviders.all {
            var off = DevRowInput()
            off.developerOn = false
            XCTAssertFalse(DevRowModel.view(provider, off).buttonEnabled, provider.id)
        }
    }

    // ---- the host

    private func host(_ parts: DashboardParts) -> IntegrationHost {
        IntegrationHost(
            send: { _ in }, blobs: nil, settings: settings, parts: parts, onMain: { $0() },
            startTimer: { _, _ in Stoppable {} })
    }

    func testGeminiAndOpenCodeNameThemselvesOnceHeardAndOnlyWithDeveloperMode() {
        for tool in [AgentToken.gemini, AgentToken.opencode] {
            settings.setFlag(tool.rawValue, true)
            let parts = DashboardParts(sessions: SessionBoard(), agentHeard: { _ in true })
            let host = host(parts)
            let feature = DevProviders.find(tool.rawValue)?.featureToken ?? ""
            XCTAssertFalse(host.features().contains(feature), tool.rawValue)
            settings.setFlag(IntegrationSettings.developer, true)
            XCTAssertTrue(host.features().contains(feature), tool.rawValue)
            host.dispose()
            settings.setFlag(IntegrationSettings.developer, false)
        }
        settings.setFlag(IntegrationSettings.developer, true)
        let silent = host(DashboardParts(sessions: SessionBoard(), agentHeard: { _ in false }))
        XCTAssertFalse(silent.features().contains(Feature.gemini.rawValue))
        silent.dispose()
    }
}
