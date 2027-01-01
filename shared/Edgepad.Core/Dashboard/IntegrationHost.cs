using System.Text;
using Edgepad.Blob;
using Edgepad.Hooks;
using Edgepad.Protocol;

namespace Edgepad.Dashboard;

/// <summary>
/// The process-wide dashboard pieces a laptop app holds while the matching integration is on; each is null while it is off.
/// One set is shared by every <see cref="IntegrationHost"/>.
/// </summary>
internal sealed class DashboardParts
{
    /// <summary>Claude or Codex on.</summary>
    public SessionBoard? Sessions { get; init; }

    public LimitsBoard? Limits { get; init; }

    public SpendBoard? Spend { get; init; }

    public PermissionBroker? Broker { get; init; }

    /// <summary>Codex on.</summary>
    public CodexWatcher? Codex { get; init; }

    /// <summary>Claude on: reads Claude Code's spend from its transcripts.</summary>
    public ClaudeSpendWatcher? Claude { get; init; }

    /// <summary>Whether the agent's hook was heard since it was connected (<see cref="UsageStore.LastHeard"/> at least 0). Null counts every agent as heard.</summary>
    public Func<string, bool>? AgentHeard { get; init; }
}

/// <summary>
/// One phone link's side of the dashboard; a platform session makes one per link and disposes it when the link ends. Nothing runs
/// until the phone asks: <see cref="OnWatch"/> (DASH_WATCH) starts the stats reporter for bits 0, 1 and 5, and sends limit and spend
/// snapshots for bit 3 and then their changes. Bits 2 and 4 are reserved and ignored. Sessions are sent on
/// every change whatever the mask. Approvals go out as urgent BLOB PERM_ASK, their end as TEXT PERM_GONE. Blob sends and network
/// calls never run on the caller's thread (the session's read thread calls <see cref="OnWatch"/>). A send that fails because the
/// link died is dropped; the session notices the dead link itself.
/// </summary>
internal sealed class IntegrationHost : IDisposable
{
    public const int WidgetsBit = StatsReporter.WidgetsBit;
    public const int ScreenBit = StatsReporter.ScreenBit;
    public const int NetBit = StatsReporter.NetBit;
    public const int AiBit = CodexWatcher.AiBit;

    // The last MaxGone ask ids that ended, so a PERM_ASK blob still queued for one is never sent.
    private const int MaxGone = 64;

    private readonly Action<Frame> send;
    private readonly BlobSender blobs;
    private readonly IntegrationSettings settings;
    private readonly DashboardParts parts;
    private readonly IStatsSource? stats;
    private readonly INetInfoSource? net;
    private readonly SpeedTest speed;
    private readonly Func<Action, TimeSpan, IDisposable> startTimer;
    private readonly Action<Action> run;
    private readonly Lock gate = new();

    // The last MaxGone ask ids that ended, so a PERM_ASK blob still queued for one is never sent.
    private readonly HashSet<string> gone = [];
    private readonly Queue<string> goneOrder = new();

    private StatsReporter? reporter;
    private int watch;
    private volatile bool disposed;

    /// <param name="send">Writes one frame to this phone. May throw once the link is dead.</param>
    /// <param name="blobs">This session's blob sender.</param>
    /// <param name="stats">The laptop's numbers, when this platform has a source.</param>
    /// <param name="startTimer">Runs the action now and then every interval on another thread until disposed. Tests pass their own.</param>
    /// <param name="run">Runs blocking work (a blob, a network call) off the caller's thread. Tests run it inline.</param>
    /// <param name="net">The laptop's connection facts, when this platform has them; with it the phone gets NET_INFO and may run a speed test.</param>
    /// <param name="speedTest">The speed test runner; tests pass one with a fake transport.</param>
    public IntegrationHost(
        Action<Frame> send,
        BlobSender blobs,
        IntegrationSettings settings,
        DashboardParts parts,
        IStatsSource? stats = null,
        Func<Action, TimeSpan, IDisposable>? startTimer = null,
        Action<Action>? run = null,
        INetInfoSource? net = null,
        SpeedTest? speedTest = null)
    {
        this.send = send;
        this.blobs = blobs;
        this.settings = settings;
        this.parts = parts;
        this.stats = stats;
        this.net = net;
        speed = speedTest ?? new SpeedTest();
        this.startTimer = startTimer ?? ((action, every) => new Timer(_ => action(), null, TimeSpan.Zero, every));
        this.run = run ?? (work => Task.Run(work));

        if (parts.Sessions is { } sessions)
        {
            sessions.Changed += SendSessions;
        }

        if (parts.Limits is { } limits)
        {
            limits.Changed += LimitsChanged;
        }

        if (parts.Spend is { } spend)
        {
            spend.Changed += SpendChanged;
        }

        if (parts.Broker is { } broker)
        {
            broker.Asked += Ask;
            broker.Gone += Gone;
        }
    }

    private bool Heard(string agent) => parts.AgentHeard?.Invoke(agent) ?? true;

    private bool AgentsOn => AgentTokens.Any(settings.Active);

    private static readonly string[] AgentTokens = [AgentToken.Claude, AgentToken.Codex, AgentToken.Gemini, AgentToken.OpenCode];

    /// <summary>Call once the session has sent FEATURES: sends the current sessions and lets the Codex watcher see the new phone.</summary>
    public void Start()
    {
        parts.Codex?.Evaluate();
        parts.Claude?.Evaluate();
        if (settings.Active(IntegrationSettings.Claude) && parts.Sessions is { } board && parts.Claude is { } claude)
        {
            run(() => board.Seed(claude.ListSessions()));
        }

        if (AgentsOn && parts.Sessions is not null)
        {
            SendSessions();
        }
    }

    /// <summary>The FEATURES tokens of the switches that are on and usable now.</summary>
    public IReadOnlyList<string> Features()
    {
        var features = new List<string>();
        if (settings.Flag(IntegrationSettings.Developer))
        {
            features.Add(Feature.Developer);
        }

        if (settings.Flag(IntegrationSettings.Stats) && stats is not null)
        {
            features.Add(Feature.Stats);
            if (net is not null)
            {
                features.Add(Feature.NetInfo);
            }
        }

        // An agent counts once it actually works with Edgepad (heard from, Codex trusted), not as soon as its switch is on.
        if (settings.Active(IntegrationSettings.Claude) && parts.Sessions is not null && Heard(AgentToken.Claude))
        {
            features.Add(Feature.Claude);
        }

        if (settings.Active(IntegrationSettings.Codex) && parts.Sessions is not null && Heard(AgentToken.Codex) && settings.Flag(IntegrationSettings.CodexTrusted))
        {
            features.Add(Feature.Codex);
        }

        if (settings.Active(AgentToken.Gemini) && parts.Sessions is not null && Heard(AgentToken.Gemini))
        {
            features.Add(Feature.Gemini);
        }

        if (settings.Active(AgentToken.OpenCode) && parts.Sessions is not null && Heard(AgentToken.OpenCode))
        {
            features.Add(Feature.OpenCode);
        }

        return features;
    }

    /// <summary>The TEXT UNAVAILABLE entries (<c>feature:reason</c>): stats switched off here, or on but without a source.</summary>
    public IReadOnlyList<string> Unavailable()
    {
        var reasons = new List<string>();
        if (!settings.Flag(IntegrationSettings.Stats))
        {
            reasons.Add($"{Feature.Stats}:{UnavailableReason.Off}");
        }
        else if (stats is null)
        {
            reasons.Add($"{Feature.Stats}:{UnavailableReason.Unsupported}");
        }

        // The AI tools the phone has a tile for: off here is said, so it does not read as missing.
        if (!settings.Active(IntegrationSettings.Claude))
        {
            reasons.Add($"{Feature.Claude}:{UnavailableReason.Off}");
        }

        if (!settings.Active(IntegrationSettings.Codex))
        {
            reasons.Add($"{Feature.Codex}:{UnavailableReason.Off}");
        }

        return reasons;
    }

    /// <summary>The phone's DASH_WATCH, 0..63 (the Dispatcher drops anything larger). Bits 2 and 4 are reserved and ignored.</summary>
    public void OnWatch(int mask)
    {
        bool aiGained;
        bool netGained;
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            var before = watch;
            watch = mask;
            aiGained = (before & AiBit) == 0 && (mask & AiBit) != 0;
            netGained = (before & NetBit) == 0 && (mask & NetBit) != 0;

            if ((mask & (WidgetsBit | ScreenBit | NetBit)) != 0 && reporter is null && stats is not null && settings.Flag(IntegrationSettings.Stats))
            {
                reporter = new StatsReporter(stats, Push, action => startTimer(action, TimeSpan.FromSeconds(1)), net: net);
            }

            reporter?.SetWatch(mask);
        }

        parts.Codex?.SetWatch(mask, this);
        parts.Claude?.SetWatch(mask, this);
        if (aiGained && AgentsOn)
        {
            SendLimits();
            SendSpend();
        }

        if (netGained && speed.Last is { } last)
        {
            Push(new Text((byte)TextKind.SpeedResult, SpeedWire.Encode(last)));
        }
    }

    /// <summary>
    /// The phone's SPEED_TEST: true starts one speed test (ignored while one runs, and when this laptop does not name
    /// <see cref="Feature.NetInfo"/>), false cancels the running one. The result is pushed as TEXT SPEED_RESULT. Never blocks the caller.
    /// </summary>
    public void OnSpeedTest(bool start)
    {
        if (disposed)
        {
            return;
        }

        if (!start)
        {
            speed.Cancel();
        }
        else if (net is not null && stats is not null && settings.Flag(IntegrationSettings.Stats))
        {
            speed.Start(result => Push(new Text((byte)TextKind.SpeedResult, SpeedWire.Encode(result))));
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            disposed = true;
            reporter?.Dispose();
            reporter = null;
            speed.Dispose();
        }

        if (parts.Sessions is { } sessions)
        {
            sessions.Changed -= SendSessions;
        }

        if (parts.Limits is { } limits)
        {
            limits.Changed -= LimitsChanged;
        }

        if (parts.Spend is { } spend)
        {
            spend.Changed -= SpendChanged;
        }

        if (parts.Broker is { } broker)
        {
            broker.Asked -= Ask;
            broker.Gone -= Gone;

            // The platform no longer counts this phone, so with no phone left every waiting ask goes back to the agent's own prompt.
            broker.PhonesChanged();
        }

        parts.Codex?.SetWatch(0, this);
        parts.Claude?.SetWatch(0, this);
        parts.Codex?.Evaluate();
        parts.Claude?.Evaluate();
    }

    private bool Watching(int bit)
    {
        lock (gate)
        {
            return !disposed && (watch & bit) != 0;
        }
    }

    private void SendSessions()
    {
        if (parts.Sessions is { } sessions && !disposed)
        {
            Push(new Text((byte)TextKind.Sessions, DashWire.EncodeSessions(sessions.Snapshot())));
        }
    }

    private void LimitsChanged()
    {
        if (Watching(AiBit))
        {
            SendLimits();
        }
    }

    private void SpendChanged()
    {
        if (Watching(AiBit))
        {
            SendSpend();
        }
    }

    private void SendLimits()
    {
        if (parts.Limits is { } limits)
        {
            Push(new Text((byte)TextKind.Limits, DashWire.EncodeLimits([.. limits.Snapshot().Where(l => l.Window != LimitWindow.Context)])));
        }
    }

    private void SendSpend()
    {
        if (parts.Spend is { } spend)
        {
            Push(new Text((byte)TextKind.Spend, DashWire.EncodeSpend(spend.Snapshot())));
        }
    }

    private void Ask(PermPrompt prompt)
    {
        if (disposed)
        {
            return;
        }

        var body = Encoding.UTF8.GetBytes(prompt.Body);
        var label = DashWire.PermLabel(prompt.Id, prompt.Complete);
        var id = prompt.Id;

        // An ask that ended before (or while) its blob went out is never completed: the phone would show a sheet nobody waits on.
        run(() => Guard(() =>
        {
            if (!Ended(id))
            {
                blobs.Send(BlobKind.PermAsk, label, body, abandoned: () => Ended(id), urgent: true);
            }
        }));
    }

    private void Gone(string id)
    {
        lock (gate)
        {
            if (gone.Add(id))
            {
                goneOrder.Enqueue(id);
                while (goneOrder.Count > MaxGone)
                {
                    gone.Remove(goneOrder.Dequeue());
                }
            }
        }

        Push(new Text((byte)TextKind.PermGone, id));
    }

    private bool Ended(string id)
    {
        lock (gate)
        {
            return gone.Contains(id);
        }
    }

    private void Push(Text text) => Guard(() => send(text));

    // The link died under a send: the session sees that on its own read and ends; nothing to do here.
    private static void Guard(Action action)
    {
        try
        {
            action();
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or InvalidOperationException)
        {
            // Dropped with the link.
        }
    }
}
