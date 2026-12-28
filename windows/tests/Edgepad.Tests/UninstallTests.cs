using Edgepad.Dashboard;
using Edgepad.Network;
using Edgepad.Protocol;
using Edgepad.Startup;
using Xunit;

namespace Edgepad.Tests;

public sealed class UninstallTests : IDisposable
{
    private const string Exe = @"C:\Users\Owner\AppData\Local\Programs\Edgepad\Edgepad.exe";

    private readonly string dir = Directory.CreateDirectory(Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"))).FullName;

    [Fact]
    public void TheWakeSettingIsPutBackOnlyWhenItWasChanged()
    {
        var scripts = new List<string>();

        Uninstall.TakeWake(dir, scripts.Add);
        Assert.Empty(scripts);

        File.WriteAllText(Path.Combine(dir, "wake-before.txt"), "Ethernet\tDisabled\t0");
        Uninstall.TakeWake(dir, scripts.Add);
        Assert.Contains("wake-before.txt", Assert.Single(scripts), StringComparison.Ordinal);
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public void TheFirewallStepIsForgottenOnlyWithThisCopysRule(bool ours)
    {
        var memory = FirewallMemory.ForCurrentUser(dir);
        memory.Remember(Exe);
        var removed = false;

        Uninstall.TakeRule(ours, () => removed = true, memory);

        Assert.Equal(ours, removed);
        Assert.Equal(ours, FirewallMemory.IsNew(memory.Load(), Exe));
    }

    [Fact]
    public void OnlyThisCopysProgramsAreDisconnectedAndAFailureDoesNotStopTheRest()
    {
        var settings = Settings();
        settings.Set(IntegrationSettings.PluginAppKey(AgentToken.Gemini), Exe.ToUpperInvariant());
        settings.Set(IntegrationSettings.PluginAppKey(AgentToken.OpenCode), @"C:\Downloads\Edgepad.exe");
        settings.Set(IntegrationSettings.PluginAppKey(AgentToken.Claude), Exe);
        var asked = new List<string>();

        Uninstall.DisconnectAgents(
            settings,
            Exe,
            (agent, _) =>
            {
                asked.Add(agent);
                throw new InvalidOperationException("no");
            },
            TimeSpan.FromSeconds(30));

        Assert.Equal(new[] { AgentToken.Gemini, AgentToken.Claude }, asked);
    }

    [Fact]
    public void AProgramThatHangsDoesNotHoldTheUninstall()
    {
        var settings = Settings();
        settings.Set(IntegrationSettings.PluginAppKey(AgentToken.Claude), Exe);
        var never = new TaskCompletionSource();

        // Returns at all, or the test run's own timeout fails it.
        Uninstall.DisconnectAgents(settings, Exe, (_, _) => never.Task, TimeSpan.FromMilliseconds(100));

        Assert.False(never.Task.IsCompleted);
    }

    public void Dispose() => Directory.Delete(dir, recursive: true);

    private IntegrationSettings Settings() => new(Path.Combine(dir, IntegrationSettings.FileName));
}
