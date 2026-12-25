using Edgepad.Blob;
using Edgepad.Dashboard;
using Edgepad.DesktopApp;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class DevelopersWindowTests : IDisposable
{
    private static readonly string[] AiIds = ["claude", "codex", "gemini", "opencode"];

    private readonly DirectoryInfo dir = Directory.CreateTempSubdirectory("edgepad-dev-window-");

    public void Dispose() => dir.Delete(recursive: true);

    private IntegrationSettings Settings(params string[] on)
    {
        var settings = new IntegrationSettings(Path.Combine(dir.FullName, IntegrationSettings.FileName));
        foreach (var key in on)
        {
            Assert.True(settings.SetFlag(key, true));
        }

        return settings;
    }

    private static IntegrationHost Host(IntegrationSettings settings, DashboardParts parts) =>
        new(_ => { }, new BlobSender(_ => { }, LinkKind.Bluetooth, () => 0, CancellationToken.None, () => long.MaxValue, _ => true), settings, parts);

    [Theory]
    [InlineData("claude")]
    [InlineData("codex")]
    [InlineData("gemini")]
    [InlineData("opencode")]
    public void EveryDeveloperKeyNeedsDeveloperMode(string key)
    {
        var settings = Settings(key);
        Assert.False(settings.Active(key));
        Assert.True(settings.SetFlag(IntegrationSettings.Developer, true));
        Assert.True(settings.Active(key));
    }

    [Theory]
    [InlineData("gemini", Feature.Gemini)]
    [InlineData("opencode", Feature.OpenCode)]
    public void GeminiAndOpenCodeNameThemselvesOnceHeardAndOnlyWithDeveloperMode(string agent, string feature)
    {
        var settings = Settings(agent);
        var parts = new DashboardParts { Sessions = new SessionBoard(() => DateTimeOffset.UtcNow), AgentHeard = _ => true };
        using var host = Host(settings, parts);
        Assert.DoesNotContain(feature, host.Features());

        Assert.True(settings.SetFlag(IntegrationSettings.Developer, true));
        Assert.Contains(feature, host.Features());
    }

    [Fact]
    public void EveryProviderHasSetupSteps() =>
        Assert.All(DevProviders.All, provider => Assert.True(DevelopersWindow.StepsFor(provider.Id).Length > 0));

    [Fact]
    public void TheRegistryListsFourAiTools() =>
        Assert.Equal(AiIds, DevProviders.Of(DevKind.Ai).Select(p => p.Id));
}
