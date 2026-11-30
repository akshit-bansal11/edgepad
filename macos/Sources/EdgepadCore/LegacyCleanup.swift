import Foundation

/// The first start of 5.2.5 deletes what the removed git and weather features stored: the git hosts' secrets in the
/// Keychain, and their keys and the weather's in `integrations.txt`. Runs once; `doneKey` marks it finished. The twin
/// of the laptop core's LegacyCleanup.
public enum LegacyCleanup {
    public static let doneKey = "legacyCleanup"

    static let hosts = ["github", "gitlab", "gitea", "bitbucket", "gitee"]

    static let secrets = [
        "github.token", "github.refresh", "github.expires", "github.client", "github.resign",
        "gitlab.token", "gitlab.refresh", "gitlab.expires", "gitlab.client", "gitlab.expired",
        "gitea.token", "bitbucket.token", "gitee.token",
    ]

    static let keys: [String] =
        ["weather", "city", "lat", "lon", "place"] + hosts.flatMap { [$0, $0 + "Login", $0 + "Url", $0 + "User"] }

    /// Deletes the old secrets and settings keys, then sets `doneKey`; does nothing once that is set.
    public static func run(store: SecretStore?, settings: IntegrationSettings) {
        guard !settings.flag(doneKey) else { return }
        for name in secrets {
            store?.delete(name)
        }
        // An empty value removes the key; a key that is not there is skipped, so the file is not rewritten for nothing.
        for key in keys where !settings.text(key).isEmpty {
            settings.set(key, "")
        }
        settings.setFlag(doneKey, true)
    }
}
