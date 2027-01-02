using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>
/// Maintains this laptop's signalling WebSocket, mirrors its local phone list to the account, answers sealed
/// WebRTC offers from listed phones, and hands resumed EDGL1 data channels to <paramref name="accept"/> as
/// <see cref="RelayLink"/> instances so remote session admission rules stay in force.
/// Never logs an address, key, SDP, or account id: failures record exception types only.
/// </summary>
internal sealed partial class RemoteHost : IDisposable
{
    /// <summary>Default STUN server for direct ICE gathering (no TURN).</summary>
    public const string DefaultStunUrl = "stun:stun.cloudflare.com:3478";

    /// <summary>Maximum number of incoming data channels accepted per peer connection.</summary>
    public const int MaxChannelsPerPeer = 8;

    /// <summary>Maximum number of concurrent peer sessions (including in-flight answers) per phone.</summary>
    public const int MaxPeersPerPhone = 2;

    /// <summary>Maximum number of offer answers running in parallel across all phones.</summary>
    public const int MaxPendingAnswers = 4;

    private const string MainLabel = "main";
    private const int MaxDeniedStreak = 3;
    private const long QuietNoMs = 2_000;
    private const long StableOnlineMs = 10_000;

    private static readonly TimeSpan DefaultFirstDelay = TimeSpan.FromSeconds(2);
    private static readonly TimeSpan MaxDelay = TimeSpan.FromSeconds(60);
    private static readonly TimeSpan DefaultPingInterval = TimeSpan.FromSeconds(60);
    private static readonly TimeSpan SignInTimeout = TimeSpan.FromSeconds(10);
    private static readonly TimeSpan IceTimeout = TimeSpan.FromSeconds(15);
    private static readonly TimeSpan ChannelAcceptPoll = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan FirstChannelTimeout = TimeSpan.FromSeconds(30);
    private static readonly TimeSpan DisableRemoveTimeout = TimeSpan.FromSeconds(2);

    private readonly LinkIdentity identity;
    private readonly PairedLinks paired;
    private readonly RemoteStore store;
    private readonly IDeviceKey key;
    private readonly Uri server;
    private readonly Action<IPhoneLink> accept;
    private readonly Func<bool> refusing;
    private readonly Action<string> seen;
    private readonly Action<string> log;
    private readonly Func<Uri, string, RemoteSignal> makeSignal;
    private readonly Func<string, IRemotePeer> makePeer;
    private readonly Func<long> clock;
    private readonly TimeSpan firstDelay;
    private readonly TimeSpan pingInterval;
    private readonly string stunUrl;

    private readonly Lock gate = new();
    private readonly OfferGate offerGate = new();
    private readonly HashSet<string> refused = new(StringComparer.OrdinalIgnoreCase);

    /// <summary>Phones the owner ticked that have not answered yet. Kept in memory only: a restart asks nobody.</summary>
    private readonly HashSet<string> asked = new(StringComparer.OrdinalIgnoreCase);

    private readonly HashSet<string> addInFlight = new(StringComparer.Ordinal);
    private readonly Dictionary<string, PhoneState> phones = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, long> lastNoMs = new(StringComparer.Ordinal);
    private readonly Dictionary<string, int> pendingAnswersByPhone = new(StringComparer.OrdinalIgnoreCase);
    private readonly Queue<(string Link, string? Name)> awayQueue = new();

    private RemoteRecord? activeRecord;
    private RemoteSignal? currentSignal;
    private RunHandle? run;
    private RemoteState state;
    private int deniedStreak;
    private int pendingAnswers;
    private int activeDisables;
    private long epoch;
    private bool needsCreate;
    private bool awayDraining;
    private bool disposed;

    /// <summary>Initializes a new <see cref="RemoteHost"/>.</summary>
    public RemoteHost(
        LinkIdentity identity,
        PairedLinks paired,
        RemoteStore store,
        IDeviceKey key,
        Uri server,
        Action<IPhoneLink> accept,
        Func<bool> refusing,
        Action<string> seen,
        Action<string> log,
        Func<Uri, string, RemoteSignal>? makeSignal = null,
        Func<string, IRemotePeer>? makePeer = null,
        Func<long>? clock = null,
        TimeSpan? firstDelay = null,
        TimeSpan? pingInterval = null,
        string stunUrl = DefaultStunUrl)
    {
        this.identity = identity;
        this.paired = paired;
        this.store = store;
        this.key = key;
        this.server = server;
        this.accept = accept;
        this.refusing = refusing;
        this.seen = seen;
        this.log = log;
        this.makeSignal = makeSignal ?? ((uri, accountId) => new RemoteSignal(uri, accountId));
        this.makePeer = makePeer ?? (stun => new NativeRemotePeer(new RtcPeer(stun)));
        this.clock = clock ?? (() => Environment.TickCount64);
        this.firstDelay = firstDelay ?? DefaultFirstDelay;
        this.pingInterval = pingInterval ?? DefaultPingInterval;
        this.stunUrl = stunUrl;
    }

    /// <summary>
    /// Called outside this host's lock, in order, when a phone's first <c>main</c> channel opens (with its name)
    /// and when its last <c>main</c> channel closes (with null).
    /// </summary>
    public Action<string, string?>? Away { get; set; }

    /// <summary>Raised outside the host lock whenever <see cref="State"/> changes.</summary>
    public event Action<RemoteState>? StateChanged;

    /// <summary>The host's current connection state.</summary>
    public RemoteState State
    {
        get
        {
            lock (gate)
            {
                return state;
            }
        }
    }

    /// <summary>
    /// Turns remote access on, reusing an existing saved <c>On</c> record or creating a new account id,
    /// and begins connecting to the signalling server.
    /// </summary>
    public void Enable()
    {
        Action<RemoteState>? handler;
        RemoteState next;
        RunHandle started;
        RemoteRecord record;
        bool create;
        var teardown = new PendingTeardown();

        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            var loaded = activeDisables == 0 ? store.Load() : null;
            if (loaded is { On: true })
            {
                record = loaded;
                create = false;
            }
            else
            {
                record = new RemoteRecord(1, true, RemoteCrypto.NewId(), RemoteCrypto.NewId(), []);
                if (!store.Save(record))
                {
                    log("Remote access could not be saved");
                    return;
                }

                create = true;
            }

            epoch++;
            refused.Clear();
            asked.Clear();
            addInFlight.Clear();
            lastNoMs.Clear();
            deniedStreak = 0;
            needsCreate = create;
            activeRecord = record;
            StopLoopLocked();
            StopAllPeersLocked(teardown);
            started = new RunHandle();
            run = started;
            (handler, next) = SetStateLocked(RemoteState.Connecting);
        }

        teardown.Finish(log);
        DrainAway();
        handler?.Invoke(next);
        _ = Task.Run(() => RunAsync(record, create, started), CancellationToken.None);
    }

    /// <summary>
    /// Stops new work and peers under the lock, sends <c>remove</c> for this laptop's device id with a 2 s limit
    /// on the still-open signal, then cancels the run loop, aborts the signal, and wipes the stored record
    /// unless a newer <see cref="Enable"/> superseded this call.
    /// </summary>
    public void Disable()
    {
        RemoteSignal? signal;
        string? ownDev;
        RunHandle? stoppingRun;
        Action<RemoteState>? handler;
        RemoteState next;
        long gen;
        var teardown = new PendingTeardown();

        lock (gate)
        {
            gen = ++epoch;
            activeDisables++;
            stoppingRun = run;
            run = null;
            signal = currentSignal;
            currentSignal = null;
            ownDev = activeRecord?.Dev;
            activeRecord = null;
            refused.Clear();
            asked.Clear();
            addInFlight.Clear();
            lastNoMs.Clear();
            deniedStreak = 0;
            needsCreate = false;
            StopAllPeersLocked(teardown);
            (handler, next) = SetStateLocked(RemoteState.Off);
        }

        teardown.Finish(log);

        if (signal is not null && ownDev is not null)
        {
            try
            {
                using var limit = new CancellationTokenSource(DisableRemoveTimeout);
                signal.SendRemoveAsync(ownDev, limit.Token).GetAwaiter().GetResult();
            }
            catch (Exception e)
            {
                log($"Remote access: could not remove account ({e.GetType().Name})");
            }
        }

        stoppingRun?.Cancel();
        AbortQuietly(signal);

        var notifyState = false;
        lock (gate)
        {
            activeDisables--;
            if (epoch == gen)
            {
                _ = store.Wipe();
                notifyState = true;
            }
        }

        if (notifyState)
        {
            handler?.Invoke(next);
        }

        DrainAway();
    }

    /// <summary>
    /// The owner ticked this phone: it is asked at its next home connection. False when remote access is off, the id is not
    /// one, or the list is full.
    /// </summary>
    public bool Allow(string id)
    {
        lock (gate)
        {
            if (disposed || !RemoteCrypto.IsId(id) || activeRecord is not { On: true } record)
            {
                return false;
            }

            var listed = record.Phones.Any(p => string.Equals(p.Link, id, StringComparison.OrdinalIgnoreCase));
            if (!listed && !asked.Contains(id) && record.Phones.Count + asked.Count >= RemoteStore.MaxPhones)
            {
                return false;
            }

            _ = refused.Remove(id);
            if (!listed)
            {
                _ = asked.Add(id);
            }

            return true;
        }
    }

    /// <summary>Whether the owner ticked this phone and it has not answered yet.</summary>
    public bool IsAsked(string id)
    {
        lock (gate)
        {
            return asked.Contains(id);
        }
    }

    /// <summary>Stops this phone's active remote peers and refuses new exchanges until re-enabled.</summary>
    public void Refuse(string id)
    {
        var teardown = new PendingTeardown();
        lock (gate)
        {
            _ = refused.Add(id);
            _ = asked.Remove(id);
            if (phones.TryGetValue(id, out var phone))
            {
                StopPhoneSessionsLocked(phone, teardown);
            }
        }

        teardown.Finish(log);
        DrainAway();
    }

    /// <summary>Drops the current signalling socket and active peers and reconnects afresh (e.g. after sleep).</summary>
    public void Restart()
    {
        Action<RemoteState>? handler;
        RemoteState next;
        RunHandle started;
        RemoteRecord record;
        bool create;
        var teardown = new PendingTeardown();

        lock (gate)
        {
            if (disposed || activeRecord is null || state == RemoteState.SetUpAgain)
            {
                return;
            }

            record = activeRecord;
            create = needsCreate;
            addInFlight.Clear();
            StopLoopLocked();
            StopAllPeersLocked(teardown);
            started = new RunHandle();
            run = started;
            (handler, next) = SetStateLocked(RemoteState.Connecting);
        }

        teardown.Finish(log);
        DrainAway();
        handler?.Invoke(next);
        _ = Task.Run(() => RunAsync(record, create, started), CancellationToken.None);
    }

    /// <summary>Stops the signalling loop and all active peer sessions.</summary>
    public void Dispose()
    {
        Action<RemoteState>? handler;
        RemoteState next;
        var teardown = new PendingTeardown();

        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            disposed = true;
            activeRecord = null;
            addInFlight.Clear();
            StopLoopLocked();
            StopAllPeersLocked(teardown);
            (handler, next) = SetStateLocked(RemoteState.Off);
        }

        teardown.Finish(log);
        DrainAway();
        handler?.Invoke(next);
    }

    private bool RecordDenied(RunHandle handle)
    {
        lock (gate)
        {
            return ReferenceEquals(run, handle) && ++deniedStreak >= MaxDeniedStreak;
        }
    }

    private void SetStateForRun(RunHandle handle, RemoteState next)
    {
        Action<RemoteState>? handler = null;
        RemoteState value = next;
        lock (gate)
        {
            if (ReferenceEquals(run, handle))
            {
                (handler, value) = SetStateLocked(next);
            }
        }

        handler?.Invoke(value);
    }

    private (Action<RemoteState>? Handler, RemoteState Value) SetStateLocked(RemoteState next)
    {
        if (state == next)
        {
            return (null, next);
        }

        state = next;
        return (StateChanged, next);
    }

    private void StopLoopLocked()
    {
        run?.Cancel();
        run = null;
        AbortQuietly(currentSignal);
        currentSignal = null;
    }

    private static void AbortQuietly(RemoteSignal? signal)
    {
        if (signal is null)
        {
            return;
        }

        try
        {
            signal.Abort();
        }
        catch (ObjectDisposedException)
        {
            // Already disposed by the run loop.
        }
    }
}
