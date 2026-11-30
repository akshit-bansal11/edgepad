using Edgepad.Dashboard;
using Xunit;

namespace Edgepad.Tests;

public sealed class LegacyCleanupTests : IDisposable
{
    private static readonly string[] OldSecrets =
    [
        "github.token", "github.refresh", "github.expires", "github.client", "github.resign",
        "gitlab.token", "gitlab.refresh", "gitlab.expires", "gitlab.client", "gitlab.expired",
        "gitea.token", "bitbucket.token", "gitee.token",
    ];

    private static readonly string[] OldKeys =
    [
        "weather", "city", "lat", "lon", "place",
        "github", "githubLogin", "githubUrl", "githubUser",
        "gitlab", "gitlabLogin", "gitlabUrl", "gitlabUser",
        "gitea", "giteaLogin", "giteaUrl", "giteaUser",
        "bitbucket", "bitbucketLogin", "bitbucketUrl", "bitbucketUser",
        "gitee", "giteeLogin", "giteeUrl", "giteeUser",
    ];

    private readonly DirectoryInfo dir = Directory.CreateTempSubdirectory("edgepad-cleanup");

    private string FilePath => Path.Combine(dir.FullName, IntegrationSettings.FileName);

    public void Dispose() => dir.Delete(recursive: true);

    [Fact]
    public void TheFirstRunDeletesEveryOldSecretAndKeyAndKeepsEverythingElse()
    {
        var store = new CleanupSecrets();
        foreach (var name in OldSecrets)
        {
            store.Set(name, "old");
        }

        store.Set("other.token", "keep");
        File.WriteAllText(FilePath, string.Concat(OldKeys.Select(key => key + "=1\n")) + "stats=1\nclaude=1\ndeveloper=1\npluginVersion.claude=1.2\n");
        var settings = new IntegrationSettings(FilePath);

        LegacyCleanup.Run(store, settings);

        Assert.All(OldSecrets, name => Assert.Null(store.Get(name)));
        Assert.Equal("keep", store.Get("other.token"));
        var again = new IntegrationSettings(FilePath);
        Assert.All(OldKeys, key => Assert.Equal(string.Empty, again.Text(key)));
        Assert.True(again.Flag(IntegrationSettings.Stats));
        Assert.True(again.Flag(IntegrationSettings.Claude));
        Assert.True(again.Flag(IntegrationSettings.Developer));
        Assert.Equal("1.2", again.Text(IntegrationSettings.PluginVersionKey("claude")));
        Assert.Equal("1", again.Text(LegacyCleanup.DoneKey));
    }

    [Fact]
    public void ASecondRunTouchesNothing()
    {
        var store = new CleanupSecrets();
        var settings = new IntegrationSettings(FilePath);
        LegacyCleanup.Run(store, settings);
        var deletes = store.Deletes;

        store.Set("github.token", "saved after the cleanup");
        LegacyCleanup.Run(store, new IntegrationSettings(FilePath));

        Assert.Equal(OldSecrets.Length, deletes);
        Assert.Equal(deletes, store.Deletes);
        Assert.Equal("saved after the cleanup", store.Get("github.token"));
    }

    [Fact]
    public void NoSecretStoreStillCleansTheSettings()
    {
        File.WriteAllText(FilePath, "weather=1\ncity=Oslo\nstats=1\n");
        var settings = new IntegrationSettings(FilePath);

        LegacyCleanup.Run(null, settings);

        Assert.Equal(string.Empty, settings.Text("weather"));
        Assert.Equal(string.Empty, settings.Text("city"));
        Assert.True(settings.Flag(IntegrationSettings.Stats));
        Assert.True(settings.Flag(LegacyCleanup.DoneKey));
    }

    private sealed class CleanupSecrets : ISecretStore
    {
        private readonly Dictionary<string, string> values = [];

        public int Deletes { get; private set; }

        public string? Get(string name) => values.GetValueOrDefault(name);

        public bool Set(string name, string value)
        {
            values[name] = value;
            return true;
        }

        public void Delete(string name)
        {
            Deletes++;
            values.Remove(name);
        }
    }
}
