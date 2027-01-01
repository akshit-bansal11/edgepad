using System.Text;
using Edgepad.Blob;
using Edgepad.Dashboard;
using Edgepad.Hooks;
using Edgepad.Net;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

public sealed class IntegrationHostTests : IDisposable
{
    private readonly DirectoryInfo dir = Directory.CreateTempSubdirectory("edgepad-host");
    private readonly FakeClock clock = new();
    private readonly List<Frame> frames = [];
    private readonly List<FakeTimer> timers = [];
    private readonly IntegrationSettings settings;
    private readonly SessionBoard sessions;
    private readonly UsageStore usage;
    private readonly PermissionBroker broker;

    public IntegrationHostTests()
    {
        settings = new IntegrationSettings(Path.Combine(dir.FullName, IntegrationSettings.FileName));
        sessions = new SessionBoard(() => clock.Now);
        usage = new UsageStore(Path.Combine(dir.FullName, UsageStore.FileName), clock.Now);
        broker = new PermissionBroker(sessions, () => true, () => clock.Now, TimeSpan.FromSeconds(10));
    }

    private static CancellationToken Ct => TestContext.Current.CancellationToken;

    public void Dispose() => dir.Delete(recursive: true);

    private void AllOn()
    {
        foreach (var key in new[] { IntegrationSettings.Stats, IntegrationSettings.Claude, IntegrationSettings.Codex, IntegrationSettings.Developer })
        {
            settings.SetFlag(key, true);
        }

        settings.SetFlag(IntegrationSettings.CodexTrusted, true);
    }

    private IntegrationHost New(bool withParts = true, bool withStats = true, DashboardParts? shared = null)
    {
        var parts = shared ?? (withParts ? NewParts() : new DashboardParts());
        var blobs = new BlobSender(Record, LinkKind.Bluetooth, () => 0, Ct, () => long.MaxValue, _ => true);
        return new IntegrationHost(Record, blobs, settings, parts, withStats ? new Source() : null, StartTimer, work => work());
    }

    private DashboardParts NewParts() => new()
    {
        Sessions = sessions,
        Limits = new LimitsBoard(usage),
        Spend = new SpendBoard(usage),
        Broker = broker,
    };

    private void Record(Frame frame)
    {
        lock (frames)
        {
            frames.Add(frame);
        }
    }

    private FakeTimer StartTimer(Action action, TimeSpan every)
    {
        var timer = new FakeTimer(action, every);
        timers.Add(timer);
        return timer;
    }

    private List<Text> Texts(TextKind kind) => [.. frames.OfType<Text>().Where(t => t.Kind == (byte)kind)];

    private List<BlobBegin> Blobs(BlobKind kind) => [.. frames.OfType<BlobBegin>().Where(b => b.Kind == (byte)kind)];

    [Fact]
    public void AllSwitchesOffNamesNothingAndStartsNothing()
    {
        using var host = New(withParts: false);
        Assert.Empty(host.Features());
        Assert.Equal(["stats:off", "claude:off", "codex:off"], host.Unavailable());

        host.OnWatch(31);
        host.Start();

        Assert.Empty(timers);
        Assert.Empty(frames);
    }

    [Fact]
    public void FeaturesNameOnlyUsableSwitches()
    {
        AllOn();
        using var host = New();
        Assert.Equal([Feature.Developer, Feature.Stats, Feature.Claude, Feature.Codex], host.Features());

        using var noStats = New(withStats: false);
        Assert.DoesNotContain(Feature.Stats, noStats.Features());
        Assert.Equal([$"{Feature.Stats}:{UnavailableReason.Unsupported}"], noStats.Unavailable());
    }

    // Off here, on and usable, on without a source; a switch moved while linked reads at once.
    [Theory]
    [InlineData(false, true, "stats:off")]
    [InlineData(false, false, "stats:off")]
    [InlineData(true, true, "")]
    [InlineData(true, false, "stats:unsupported")]
    public void TheStatsSwitchIsSaidAsItIs(bool on, bool source, string said)
    {
        using var host = New(withStats: source);
        settings.SetFlag(IntegrationSettings.Stats, on);
        Assert.Equal(said, string.Join('/', host.Unavailable().Where(entry => entry.StartsWith("stats:", StringComparison.Ordinal))));
    }

    // TEXT 24 is one frame. Windows sends the host's entries; the three media ones are counted at their longest reason.
    [Fact]
    public void TheLongestUnavailableListOnWindowsFitsOneFrame()
    {
        AllOn();
        using var host = New(withStats: false);
        string[] media = [Feature.Screen, Feature.PhoneScreen, Feature.Camera];

        var longest = string.Join('/', host.Unavailable().Concat(media.Select(feature => $"{feature}:{UnavailableReason.NoPermission}")));

        Assert.InRange(System.Text.Encoding.UTF8.GetByteCount(longest), 1, FrameCodec.MaxTextBytes);
    }

    [Fact]
    public void TheRemovedSwitchesAreNeverNamedEvenWhenAnOlderVersionLeftThemOn()
    {
        AllOn();
        foreach (var key in new[] { "weather", "github", "gitlab", "gitea", "bitbucket", "gitee" })
        {
            settings.SetFlag(key, true);
        }

        using var host = New();

        Assert.Equal([Feature.Developer, Feature.Stats, Feature.Claude, Feature.Codex], host.Features());
        Assert.Empty(host.Unavailable());
    }

    [Fact]
    public void AnAgentIsNamedOnlyOnceItsHookWasHeard()
    {
        settings.SetFlag(IntegrationSettings.Claude, true);
        settings.SetFlag(IntegrationSettings.Codex, true);
        settings.SetFlag(IntegrationSettings.Developer, true);
        var parts = new DashboardParts { Sessions = sessions, AgentHeard = agent => usage.LastHeard(agent) >= 0 };
        using var host = New(shared: parts);
        Assert.Equal([Feature.Developer], host.Features());

        usage.Touch(AgentToken.Claude, clock.Now);
        Assert.Equal([Feature.Developer, Feature.Claude], host.Features());

        // Codex heard but not yet trusted in /hooks is not named; trusted but never heard is not either.
        usage.Touch(AgentToken.Codex, clock.Now);
        Assert.DoesNotContain(Feature.Codex, host.Features());
        settings.SetFlag(IntegrationSettings.CodexTrusted, true);
        Assert.Equal([Feature.Developer, Feature.Claude, Feature.Codex], host.Features());

        usage.Forget(AgentToken.Codex);
        Assert.Equal([Feature.Developer, Feature.Claude], host.Features());
    }

    [Fact]
    public void TheDeveloperAgentsAreNamedOnlyWhileDeveloperModeIsOn()
    {
        AllOn();
        settings.SetFlag(IntegrationSettings.Developer, false);
        using var host = New();
        Assert.Equal([Feature.Stats], host.Features());

        settings.SetFlag(IntegrationSettings.Developer, true);
        Assert.Equal([Feature.Developer, Feature.Stats, Feature.Claude, Feature.Codex], host.Features());
    }

    [Fact]
    public void MaskOneStartsTheReporterOnceAndMaskZeroStopsEverything()
    {
        AllOn();
        using var host = New();

        host.OnWatch(1);
        host.OnWatch(1);
        Assert.Single(timers, t => t.Every == TimeSpan.FromSeconds(1));

        host.OnWatch(31);
        Assert.Single(timers);

        host.OnWatch(0);
        Assert.All(timers, t => Assert.True(t.Disposed));
    }

    [Fact]
    public void TheReservedBitsStartNothingAndSendNothing()
    {
        // Bit 2 (4) was the weather widget and bit 4 (16) the GitHub screen until 5.2.5; an older phone may still set them.
        AllOn();
        using var host = New();

        host.OnWatch(4 | 16);

        Assert.Empty(timers);
        Assert.Empty(frames);
    }

    [Fact]
    public async Task AnAskGoesOutUrgentlyAndItsAnswerEndsIt()
    {
        AllOn();
        using var host = New();

        var request = broker.RequestAsync(new PermRequest("T", AgentToken.Claude, "s1", "/w", "Bash", new ToolInput("ls -la", null, null)), Ct);
        var begin = Assert.Single(Blobs(BlobKind.PermAsk));
        Assert.True(DashWire.TryParsePermLabel(begin.Label, out var id, out var complete));
        Assert.True(complete);
        Assert.Equal((uint)Encoding.UTF8.GetByteCount("claude\nBash\nls -la"), begin.Size);

        Assert.True(broker.Answer(id + "/a"));
        Assert.Equal(PermDecision.Allow, await request);
        Assert.Equal(id, Assert.Single(Texts(TextKind.PermGone)).Value);
        Assert.False(broker.Answer(id + "/a"));
        Assert.False(broker.Answer("garbage"));
    }

    [Fact]
    public void SessionsAreSentOnEveryChangeWhateverTheMask()
    {
        AllOn();
        using var host = New();
        host.Start();
        Assert.Equal(string.Empty, Assert.Single(Texts(TextKind.Sessions)).Value);

        sessions.Apply(new HookEvent(AgentToken.Claude, "s1", SessionEvent.Prompt, "/work/app"));
        Assert.Equal("claude:busy:-1:app", Texts(TextKind.Sessions)[^1].Value);
    }

    [Fact]
    public void Bit3SendsLimitAndSpendSnapshotsThenTheirChanges()
    {
        AllOn();
        using var host = New();
        new LimitsBoard(usage).Update(AgentToken.Claude, [new RawLimit("five_hour", 12, null)], null, clock.Now);
        Assert.Empty(Texts(TextKind.Limits));

        host.OnWatch(IntegrationHost.AiBit);
        Assert.Single(Texts(TextKind.Limits));
        Assert.Single(Texts(TextKind.Spend));
        Assert.StartsWith("claude:300:12:", Texts(TextKind.Limits)[0].Value, StringComparison.Ordinal);
    }

    [Fact]
    public void DisposeStopsTimersAndListening()
    {
        AllOn();
        var host = New();
        host.OnWatch(31);
        host.Dispose();

        Assert.NotEmpty(timers);
        Assert.All(timers, t => Assert.True(t.Disposed));
        var before = frames.Count;
        sessions.Apply(new HookEvent(AgentToken.Claude, "s1", SessionEvent.Prompt, "/work/app"));
        host.OnWatch(31);
        Assert.Equal(before, frames.Count);
    }

    [Fact]
    public async Task DisposingTheLastPhoneDefersItsWaitingAsks()
    {
        AllOn();
        var linked = true;
        var lone = new PermissionBroker(sessions, () => linked, () => clock.Now, TimeSpan.FromSeconds(10));
        var blobs = new BlobSender(Record, LinkKind.Bluetooth, () => 0, Ct, () => long.MaxValue, _ => true);
        var host = new IntegrationHost(Record, blobs, settings, new DashboardParts { Sessions = sessions, Broker = lone }, null, StartTimer, work => work());

        var request = lone.RequestAsync(new PermRequest("T", AgentToken.Claude, "s1", "/w", "Bash", new ToolInput("ls", null, null)), Ct);
        linked = false;
        host.Dispose();

        Assert.Equal(PermDecision.Defer, await request);
    }

    [Fact]
    public async Task AnAskThatEndedBeforeItsBlobWentOutIsNeverSent()
    {
        AllOn();
        var queued = new List<Action>();
        var id = string.Empty;
        broker.Asked += p => id = p.Id;
        var blobs = new BlobSender(Record, LinkKind.Bluetooth, () => 0, Ct, () => long.MaxValue, _ => true);
        using var host = new IntegrationHost(Record, blobs, settings, new DashboardParts { Sessions = sessions, Broker = broker }, null, StartTimer, queued.Add);

        var request = broker.RequestAsync(new PermRequest("T", AgentToken.Claude, "s1", "/w", "Bash", new ToolInput("ls", null, null)), Ct);
        Assert.Single(queued);
        Assert.True(broker.Answer(id, false));
        Assert.Equal(PermDecision.Deny, await request);

        queued[0]();
        Assert.Empty(Blobs(BlobKind.PermAsk));
        Assert.Equal(id, Assert.Single(Texts(TextKind.PermGone)).Value);
    }

    private sealed class FakeTimer(Action action, TimeSpan every) : IDisposable
    {
        public TimeSpan Every { get; } = every;

        public bool Disposed { get; private set; }

        public void Fire() => action();

        public void Dispose() => Disposed = true;
    }

    private sealed class Source : IStatsSource
    {
        public StatsSample ReadFast() => new(1, 2, 3, 4, 5, 6, -1, -1, 7, 8, 9);

        public StatsInfo ReadInfo() => new("cpu", 1024, "gpu", 512, "net");

        public IReadOnlyList<DiskEntry> ReadDisks() => [];

        public ValueTask<int> PingAsync(CancellationToken cancel) => ValueTask.FromResult(1);
    }
}
