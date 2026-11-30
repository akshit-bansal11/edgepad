import XCTest

@testable import EdgepadCore

/// An in-memory `SecretStore` that counts deletes.
private final class CleanupSecrets: SecretStore {
    var values: [String: String] = [:]
    var deletes = 0

    func get(_ name: String) -> String? { values[name] }

    func set(_ name: String, _ value: String) -> Bool {
        values[name] = value
        return true
    }

    func delete(_ name: String) {
        deletes += 1
        values[name] = nil
    }
}

final class LegacyCleanupTests: XCTestCase {
    private static let secretNames = [
        "github.token", "github.refresh", "github.expires", "github.client", "github.resign",
        "gitlab.token", "gitlab.refresh", "gitlab.expires", "gitlab.client", "gitlab.expired",
        "gitea.token", "bitbucket.token", "gitee.token",
    ]

    private var dir = ""

    override func setUpWithError() throws {
        try super.setUpWithError()
        dir = (NSTemporaryDirectory() as NSString).appendingPathComponent("edgepad-cleanup-\(UUID().uuidString)")
        try FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(atPath: dir)
        try super.tearDownWithError()
    }

    func testTheOldSecretsAndKeysGoOnceAndEverythingElseStays() throws {
        let store = CleanupSecrets()
        for name in Self.secretNames {
            _ = store.set(name, "x")
        }
        _ = store.set("other.secret", "keep")
        let path = (dir as NSString).appendingPathComponent(IntegrationSettings.fileName)
        let settings = IntegrationSettings(path: path)
        let hosts = ["github", "gitlab", "gitea", "bitbucket", "gitee"]
        let legacy: [String] =
            ["weather", "city", "lat", "lon", "place"] + hosts.flatMap { [$0, $0 + "Login", $0 + "Url", $0 + "User"] }
        for key in legacy {
            XCTAssertTrue(settings.set(key, "1"), key)
        }
        let kept = ["stats", "claude", "developer", IntegrationSettings.pluginVersionKey("claude")]
        for key in kept {
            XCTAssertTrue(settings.set(key, "1"), key)
        }

        LegacyCleanup.run(store: store, settings: settings)

        XCTAssertEqual(store.values, ["other.secret": "keep"])
        let again = IntegrationSettings(path: path)
        for key in legacy {
            XCTAssertEqual(again.text(key), "", key)
        }
        for key in kept {
            XCTAssertEqual(again.text(key), "1", key)
        }
        XCTAssertTrue(again.flag(LegacyCleanup.doneKey))

        let before = store.deletes
        LegacyCleanup.run(store: store, settings: again)
        XCTAssertEqual(store.deletes, before)
    }

    func testWithoutAStoreTheKeysStillGo() {
        let settings = IntegrationSettings(path: (dir as NSString).appendingPathComponent(IntegrationSettings.fileName))
        settings.set("city", "Oslo")

        LegacyCleanup.run(store: nil, settings: settings)

        XCTAssertEqual(settings.text("city"), "")
        XCTAssertTrue(settings.flag(LegacyCleanup.doneKey))
    }
}
