namespace Edgepad.Dashboard;

/// <summary>
/// The first start of 5.2.5 deletes what the removed git and weather features stored: the git hosts' secrets in the OS store and
/// their keys, and the weather's, in <c>integrations.txt</c>. Runs once; <see cref="DoneKey"/> marks it finished.
/// </summary>
internal static class LegacyCleanup
{
    public const string DoneKey = "legacyCleanup";

    private static readonly string[] Hosts = ["github", "gitlab", "gitea", "bitbucket", "gitee"];

    private static readonly string[] Secrets =
    [
        "github.token", "github.refresh", "github.expires", "github.client", "github.resign",
        "gitlab.token", "gitlab.refresh", "gitlab.expires", "gitlab.client", "gitlab.expired",
        "gitea.token", "bitbucket.token", "gitee.token",
    ];

    private static readonly string[] Keys =
    [
        "weather", "city", "lat", "lon", "place",
        .. Hosts.SelectMany(host => new[] { host, host + "Login", host + "Url", host + "User" }),
    ];

    /// <summary>Deletes the old secrets and settings keys, then sets <see cref="DoneKey"/>; does nothing once that is set.</summary>
    public static void Run(ISecretStore? store, IntegrationSettings settings)
    {
        if (settings.Flag(DoneKey))
        {
            return;
        }

        foreach (var name in Secrets)
        {
            store?.Delete(name);
        }

        // An empty value removes the key; a key that is not there is skipped, so the file is not rewritten for nothing.
        foreach (var key in Keys.Where(key => settings.Text(key).Length > 0))
        {
            settings.Set(key, string.Empty);
        }

        settings.SetFlag(DoneKey, true);
    }
}
