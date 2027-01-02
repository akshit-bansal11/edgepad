using System.Buffers;
using System.Buffers.Text;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>Overall connection state of <see cref="RemoteHost"/>.</summary>
internal enum RemoteState
{
    Off,
    Connecting,
    Online,
    SetUpAgain,
}

/// <summary>Abstraction over <see cref="RtcPeer"/> so unit tests can run without the native library.</summary>
internal interface IRemotePeer : IDisposable
{
    /// <summary>True once the underlying peer connection has failed or ended.</summary>
    bool Failed { get; }

    /// <summary>Creates an SDP answer for <paramref name="offer"/> after ICE gathering finishes.</summary>
    string Answer(string offer, TimeSpan timeout);

    /// <summary>Returns the next incoming data channel, or null on timeout or close.</summary>
    RtcChannel? AcceptChannel(TimeSpan timeout);
}

/// <summary>
/// Maintains this laptop's signalling WebSocket, mirrors its local phone list to the account, answers sealed
/// WebRTC offers from listed phones, and hands resumed EDGL1 data channels to <paramref name="accept"/> as
/// <see cref="RelayLink"/> instances so remote session admission rules stay in force.
/// Never logs an address, key, SDP, or account id: failures record exception types only.
/// </summary>
internal sealed class RemoteHost : IDisposable
{
    /// <summary>Default STUN server for direct ICE gathering (no TURN).</summary>
    public const string DefaultStunUrl = "stun:stun.cloudflare.com:3478";

    /// <summary>Maximum number of incoming data channels accepted per peer connection.</summary>
    public const int MaxChannelsPerPeer = 8;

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

    private static readonly JsonDocumentOptions ParseOptions = new()
    {
        AllowTrailingCommas = false,
        CommentHandling = JsonCommentHandling.Disallow,
        MaxDepth = 2,
    };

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
    private readonly HashSet<string> addInFlight = new(StringComparer.Ordinal);
    private readonly Dictionary<string, PhoneState> phones = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, long> lastNoMs = new(StringComparer.Ordinal);

    private RemoteRecord? activeRecord;
    private RemoteSignal? currentSignal;
    private RunHandle? run;
    private RemoteState state;
    private int deniedStreak;
    private bool needsCreate;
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
    /// Called under this host's lock when a phone's first <c>main</c> channel opens (with its name)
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

        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            var loaded = store.Load();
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

            refused.Clear();
            addInFlight.Clear();
            lastNoMs.Clear();
            deniedStreak = 0;
            needsCreate = create;
            activeRecord = record;
            StopLoopLocked();
            StopAllPeersLocked();
            started = new RunHandle();
            run = started;
            (handler, next) = SetStateLocked(RemoteState.Connecting);
        }

        handler?.Invoke(next);
        _ = Task.Run(() => RunAsync(record, create, started), CancellationToken.None);
    }

    /// <summary>
    /// Best-effort removes this laptop's device id (deleting the account), stops all peers and connections,
    /// and wipes the stored remote record.
    /// </summary>
    public void Disable()
    {
        RemoteSignal? signal;
        string? ownDev;
        Action<RemoteState>? handler;
        RemoteState next;

        lock (gate)
        {
            signal = currentSignal;
            currentSignal = null;
            ownDev = activeRecord?.Dev;
            activeRecord = null;
            refused.Clear();
            addInFlight.Clear();
            lastNoMs.Clear();
            deniedStreak = 0;
            needsCreate = false;
            StopLoopLocked();
            StopAllPeersLocked();
            (handler, next) = SetStateLocked(RemoteState.Off);
        }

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
            finally
            {
                signal.Abort();
            }
        }

        _ = store.Wipe();
        handler?.Invoke(next);
    }

    /// <summary>Stops this phone's active remote peers and refuses new exchanges until re-enabled.</summary>
    public void Refuse(string id)
    {
        lock (gate)
        {
            _ = refused.Add(id);
            if (phones.TryGetValue(id, out var phone))
            {
                phone.StopAll();
            }
        }
    }

    /// <summary>Drops the current signalling socket and active peers and reconnects afresh (e.g. after sleep).</summary>
    public void Restart()
    {
        Action<RemoteState>? handler;
        RemoteState next;
        RunHandle started;
        RemoteRecord record;
        bool create;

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
            StopAllPeersLocked();
            started = new RunHandle();
            run = started;
            (handler, next) = SetStateLocked(RemoteState.Connecting);
        }

        handler?.Invoke(next);
        _ = Task.Run(() => RunAsync(record, create, started), CancellationToken.None);
    }

    /// <summary>
    /// Brings the active phone list and peers in line with <see cref="RemoteStore"/> and <see cref="PairedLinks"/>:
    /// removes unpaired phones locally and on the server, and sends <c>add</c> for newly joined unlisted phones.
    /// </summary>
    public void Reconcile()
    {
        RemoteSignal? signal = null;
        List<string> toRemove = [];
        List<(string Dev, string Pk)> toAdd = [];
        Action<RemoteState>? handler = null;
        RemoteState next = RemoteState.Off;

        lock (gate)
        {
            if (disposed || activeRecord is null)
            {
                return;
            }

            var stored = store.Load();
            if (stored is not { On: true }
                || stored.AccountId != activeRecord.AccountId
                || stored.Dev != activeRecord.Dev)
            {
                activeRecord = null;
                addInFlight.Clear();
                StopLoopLocked();
                StopAllPeersLocked();
                (handler, next) = SetStateLocked(RemoteState.Off);
            }
            else
            {
                var pairedIds = new HashSet<string>(paired.List().Select(p => p.Id), StringComparer.OrdinalIgnoreCase);
                var kept = new List<RemotePhone>(stored.Phones.Count);
                var changed = false;

                foreach (var phone in stored.Phones)
                {
                    if (!pairedIds.Contains(phone.Link))
                    {
                        changed = true;
                        toRemove.Add(phone.Dev);
                        _ = addInFlight.Remove(phone.Dev);
                        if (phones.TryGetValue(phone.Link, out var entry))
                        {
                            entry.StopAll();
                        }

                        continue;
                    }

                    kept.Add(phone);
                    if (refused.Contains(phone.Link))
                    {
                        if (phones.TryGetValue(phone.Link, out var entry))
                        {
                            entry.StopAll();
                        }

                        continue;
                    }

                    if (!phone.Listed && state == RemoteState.Online && currentSignal is not null && addInFlight.Add(phone.Dev))
                    {
                        toAdd.Add((phone.Dev, phone.Pk));
                    }
                }

                if (changed)
                {
                    var updated = stored with { Phones = kept };
                    if (store.Save(updated))
                    {
                        activeRecord = updated;
                    }
                    else
                    {
                        activeRecord = stored;
                    }
                }
                else
                {
                    activeRecord = stored;
                }

                signal = currentSignal;
            }
        }

        handler?.Invoke(next);
        if (signal is not null && (toRemove.Count > 0 || toAdd.Count > 0))
        {
            _ = Task.Run(() => SendMirrorCommandsAsync(signal, toRemove, toAdd), CancellationToken.None);
        }
    }

    /// <summary>Stops the signalling loop and all active peer sessions.</summary>
    public void Dispose()
    {
        Action<RemoteState>? handler;
        RemoteState next;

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
            StopAllPeersLocked();
            (handler, next) = SetStateLocked(RemoteState.Off);
        }

        handler?.Invoke(next);
    }

    private async Task RunAsync(RemoteRecord initialRecord, bool isCreate, RunHandle handle)
    {
        var ended = handle.Token;
        var delay = firstDelay;
        string? lastTrouble = null;

        try
        {
            while (!ended.IsCancellationRequested)
            {
                var signal = makeSignal(server, initialRecord.AccountId);
                CancellationTokenSource? pingCts = null;
                Task? pingTask = null;
                var stopForDenied = false;
                var stopRemoved = false;
                long onlineSince = -1;
                string? trouble = null;

                try
                {
                    lock (gate)
                    {
                        if (ended.IsCancellationRequested || !ReferenceEquals(run, handle))
                        {
                            return;
                        }

                        currentSignal = signal;
                        addInFlight.Clear();
                    }

                    await signal.ConnectAsync(ended).ConfigureAwait(false);

                    using (var signInLimit = CancellationTokenSource.CreateLinkedTokenSource(ended))
                    {
                        signInLimit.CancelAfter(SignInTimeout);
                        var first = await signal.ReceiveAsync(signInLimit.Token).ConfigureAwait(false);
                        if (first is not SignalHello hello)
                        {
                            if (signal.CloseStatus == RemoteSignal.CloseRemoved)
                            {
                                stopRemoved = true;
                            }
                            else
                            {
                                trouble = "unexpected opening message";
                            }

                            goto endAttempt;
                        }

                        string sig;
                        if (isCreate)
                        {
                            var pk = Base64Url.EncodeToString(key.PublicKey);
                            var text = RemoteCrypto.CreateText(signal.Host, initialRecord.AccountId, initialRecord.Dev, hello.Nonce, pk);
                            sig = Base64Url.EncodeToString(key.Sign(text));
                            await signal.SendCreateAsync(initialRecord.Dev, pk, sig, signInLimit.Token).ConfigureAwait(false);
                        }
                        else
                        {
                            var text = RemoteCrypto.AuthText(signal.Host, initialRecord.AccountId, initialRecord.Dev, hello.Nonce);
                            sig = Base64Url.EncodeToString(key.Sign(text));
                            await signal.SendAuthAsync(initialRecord.Dev, sig, signInLimit.Token).ConfigureAwait(false);
                        }

                        var reply = await signal.ReceiveAsync(signInLimit.Token).ConfigureAwait(false);
                        if (reply is SignalOk ok)
                        {
                            isCreate = false;
                            lock (gate)
                            {
                                needsCreate = false;
                                deniedStreak = 0;
                            }

                            onlineSince = clock();
                            lastTrouble = null;
                            SetState(RemoteState.Online);
                            if (!await HandleOkAsync(signal, ok.Devices, ended).ConfigureAwait(false))
                            {
                                stopRemoved = true;
                                goto endAttempt;
                            }
                        }
                        else if (reply is SignalErr { Code: "denied" } || signal.CloseStatus == RemoteSignal.CloseDenied)
                        {
                            trouble = "sign-in denied";
                            int streak;
                            lock (gate)
                            {
                                streak = ++deniedStreak;
                            }

                            if (streak >= MaxDeniedStreak)
                            {
                                stopForDenied = true;
                            }

                            goto endAttempt;
                        }
                        else if (reply is SignalErr { Code: "update" })
                        {
                            trouble = "server requires an update";
                            goto endAttempt;
                        }
                        else if (signal.CloseStatus == RemoteSignal.CloseRemoved)
                        {
                            stopRemoved = true;
                            goto endAttempt;
                        }
                        else
                        {
                            trouble = "sign-in failed";
                            goto endAttempt;
                        }
                    }

                    pingCts = CancellationTokenSource.CreateLinkedTokenSource(ended);
                    pingTask = RunPingLoopAsync(signal, pingCts.Token);

                    while (!ended.IsCancellationRequested)
                    {
                        var ev = await signal.ReceiveAsync(ended).ConfigureAwait(false);
                        if (ev is null)
                        {
                            if (signal.CloseStatus == RemoteSignal.CloseDenied)
                            {
                                int streak;
                                lock (gate)
                                {
                                    streak = ++deniedStreak;
                                }

                                if (streak >= MaxDeniedStreak)
                                {
                                    stopForDenied = true;
                                }
                            }
                            else if (signal.CloseStatus == RemoteSignal.CloseRemoved)
                            {
                                stopRemoved = true;
                            }
                            else if (signal.CloseStatus == RemoteSignal.CloseReplaced)
                            {
                                trouble = "connection replaced";
                            }

                            break;
                        }

                        switch (ev)
                        {
                            case SignalOk ok:
                                if (!await HandleOkAsync(signal, ok.Devices, ended).ConfigureAwait(false))
                                {
                                    stopRemoved = true;
                                    goto endAttempt;
                                }

                                break;
                            case SignalRemoved removed:
                                if (HandleRemoved(removed.Dev))
                                {
                                    stopRemoved = true;
                                    goto endAttempt;
                                }

                                break;
                            case SignalMsg msg:
                                await HandleMsgAsync(signal, msg, ended).ConfigureAwait(false);
                                break;
                            case SignalErr err:
                                log($"Remote access: server error ({err.Code})");
                                break;
                            case SignalPong:
                                break;
                            default:
                                // Drop anything unexpected in the online state.
                                break;
                        }
                    }

                endAttempt:
                    ;
                }
                catch (OperationCanceledException) when (ended.IsCancellationRequested)
                {
                    return;
                }
                catch (Exception e)
                {
                    trouble = $"could not reach server ({e.GetType().Name})";
                }
                finally
                {
                    if (pingCts is not null)
                    {
                        await pingCts.CancelAsync().ConfigureAwait(false);
                        if (pingTask is not null)
                        {
                            try
                            {
                                await pingTask.ConfigureAwait(false);
                            }
                            catch (OperationCanceledException)
                            {
                                // Expected during teardown.
                            }
                        }

                        pingCts.Dispose();
                    }

                    lock (gate)
                    {
                        if (ReferenceEquals(currentSignal, signal))
                        {
                            currentSignal = null;
                        }
                    }

                    signal.Dispose();
                }

                if (ended.IsCancellationRequested)
                {
                    return;
                }

                if (stopRemoved)
                {
                    Action<RemoteState>? handler = null;
                    RemoteState next = RemoteState.Off;
                    lock (gate)
                    {
                        if (!ReferenceEquals(run, handle))
                        {
                            return;
                        }

                        activeRecord = null;
                        run = null;
                        addInFlight.Clear();
                        StopAllPeersLocked();
                        (handler, next) = SetStateLocked(RemoteState.Off);
                    }

                    _ = store.Wipe();
                    log("Remote access: account removed");
                    handler?.Invoke(next);
                    return;
                }

                if (stopForDenied)
                {
                    Action<RemoteState>? handler = null;
                    RemoteState next = RemoteState.Off;
                    lock (gate)
                    {
                        if (!ReferenceEquals(run, handle))
                        {
                            return;
                        }

                        run = null;
                        addInFlight.Clear();
                        StopAllPeersLocked();
                        (handler, next) = SetStateLocked(RemoteState.SetUpAgain);
                    }

                    log("Remote access: denied three times; set up again");
                    handler?.Invoke(next);
                    return;
                }

                if (trouble is not null && trouble != lastTrouble)
                {
                    log($"Remote access: {trouble}");
                    lastTrouble = trouble;
                }

                if (onlineSince >= 0 && clock() - onlineSince >= StableOnlineMs)
                {
                    delay = firstDelay;
                }

                SetState(RemoteState.Connecting);
                try
                {
                    await Task.Delay(delay, ended).ConfigureAwait(false);
                }
                catch (OperationCanceledException)
                {
                    return;
                }

                delay = delay * 2 < MaxDelay ? delay * 2 : MaxDelay;
            }
        }
        finally
        {
            handle.Finish();
        }
    }

    private async Task RunPingLoopAsync(RemoteSignal signal, CancellationToken cancellationToken)
    {
        while (!cancellationToken.IsCancellationRequested)
        {
            await Task.Delay(pingInterval, cancellationToken).ConfigureAwait(false);
            try
            {
                await signal.SendPingAsync(cancellationToken).ConfigureAwait(false);
            }
            catch (OperationCanceledException)
            {
                return;
            }
            catch (Exception)
            {
                signal.Abort();
                return;
            }
        }
    }

    private async Task<bool> HandleOkAsync(RemoteSignal signal, IReadOnlyList<SignalDevice> devices, CancellationToken cancellationToken)
    {
        List<string> toRemove = [];
        List<(string Dev, string Pk)> toAdd = [];

        lock (gate)
        {
            if (activeRecord is not { } record)
            {
                return false;
            }

            if (!devices.Any(d => d.Role == "laptop" && d.Dev == record.Dev))
            {
                return false;
            }

            var pairedIds = new HashSet<string>(paired.List().Select(p => p.Id), StringComparer.OrdinalIgnoreCase);
            var serverPhones = new Dictionary<string, SignalDevice>(StringComparer.Ordinal);
            foreach (var d in devices)
            {
                if (d.Role == "phone")
                {
                    serverPhones[d.Dev] = d;
                }
            }

            var kept = new List<RemotePhone>(record.Phones.Count);
            var changed = false;

            foreach (var phone in record.Phones)
            {
                if (!pairedIds.Contains(phone.Link))
                {
                    changed = true;
                    _ = addInFlight.Remove(phone.Dev);
                    if (phones.TryGetValue(phone.Link, out var entry))
                    {
                        entry.StopAll();
                    }

                    if (serverPhones.ContainsKey(phone.Dev))
                    {
                        toRemove.Add(phone.Dev);
                    }

                    continue;
                }

                if (serverPhones.ContainsKey(phone.Dev))
                {
                    _ = addInFlight.Remove(phone.Dev);
                    if (!phone.Listed)
                    {
                        changed = true;
                        kept.Add(phone with { Listed = true });
                    }
                    else
                    {
                        kept.Add(phone);
                    }
                }
                else if (phone.Listed)
                {
                    // Previously listed on the server and now gone: delete locally.
                    changed = true;
                    _ = addInFlight.Remove(phone.Dev);
                    if (phones.TryGetValue(phone.Link, out var entry))
                    {
                        entry.StopAll();
                    }
                }
                else
                {
                    kept.Add(phone);
                    if (addInFlight.Add(phone.Dev))
                    {
                        toAdd.Add((phone.Dev, phone.Pk));
                    }
                }
            }

            var localDevs = new HashSet<string>(kept.Select(p => p.Dev), StringComparer.Ordinal);
            foreach (var serverDev in serverPhones.Keys)
            {
                if (!localDevs.Contains(serverDev) && !toRemove.Contains(serverDev))
                {
                    toRemove.Add(serverDev);
                }
            }

            if (changed)
            {
                var updated = record with { Phones = kept };
                if (store.Save(updated))
                {
                    activeRecord = updated;
                }
                else
                {
                    activeRecord = record with { Phones = kept };
                }
            }
        }

        foreach (var dev in toRemove)
        {
            await signal.SendRemoveAsync(dev, cancellationToken).ConfigureAwait(false);
        }

        foreach (var (dev, pk) in toAdd)
        {
            await signal.SendAddAsync(dev, pk, cancellationToken).ConfigureAwait(false);
        }

        return true;
    }

    private bool HandleRemoved(string dev)
    {
        lock (gate)
        {
            if (activeRecord is not { } record)
            {
                return true;
            }

            if (dev == record.Dev)
            {
                return true;
            }

            var removed = record.Phones.FirstOrDefault(p => p.Dev == dev);
            if (removed is null)
            {
                return false;
            }

            _ = addInFlight.Remove(dev);
            if (phones.TryGetValue(removed.Link, out var entry))
            {
                entry.StopAll();
            }

            var updated = record with { Phones = record.Phones.Where(p => p.Dev != dev).ToList() };
            _ = store.Save(updated);
            activeRecord = updated;
            return false;
        }
    }

    private async Task HandleMsgAsync(RemoteSignal signal, SignalMsg msg, CancellationToken cancellationToken)
    {
        string accountId;
        string ownDev;
        RemotePhone? phone;
        bool isRefused;

        lock (gate)
        {
            if (activeRecord is not { } record)
            {
                return;
            }

            accountId = record.AccountId;
            ownDev = record.Dev;
            phone = record.Phones.FirstOrDefault(p => p.Dev == msg.From);
            if (phone is null)
            {
                return;
            }

            isRefused = refused.Contains(phone.Link);
        }

        if (!paired.TryGet(phone.Link, out var pairingKey, out _))
        {
            return;
        }

        try
        {
            var incomingRoute = new SignalRoute(accountId, msg.From, ownDev, msg.Sid);
            if (!RemoteCrypto.TryOpen(pairingKey, SignalDirection.PhoneToLaptop, incomingRoute, msg.Body, out var plain))
            {
                return;
            }

            if (!TryParseSealed(plain, out var helloNp, out var offerNp, out var offerNl, out var offerSdp))
            {
                return;
            }

            var now = clock();
            if (helloNp is not null)
            {
                var busy = refusing();
                if (busy || isRefused)
                {
                    lock (gate)
                    {
                        if (lastNoMs.TryGetValue(phone.Dev, out var last) && now - last < QuietNoMs)
                        {
                            return;
                        }

                        lastNoMs[phone.Dev] = now;
                    }

                    var noJson = EncodeNo(helloNp, busy ? "busy" : "off");
                    var outgoingRoute = new SignalRoute(accountId, ownDev, msg.From, msg.Sid);
                    var body = RemoteCrypto.Seal(pairingKey, SignalDirection.LaptopToPhone, outgoingRoute, noJson);
                    await signal.SendMsgAsync(msg.From, msg.Sid, body, cancellationToken).ConfigureAwait(false);
                    return;
                }

                var nl = offerGate.Ready(phone.Dev, helloNp, now);
                if (nl is null)
                {
                    return;
                }

                var readyJson = EncodeReady(helloNp, nl);
                var readyRoute = new SignalRoute(accountId, ownDev, msg.From, msg.Sid);
                var readyBody = RemoteCrypto.Seal(pairingKey, SignalDirection.LaptopToPhone, readyRoute, readyJson);
                await signal.SendMsgAsync(msg.From, msg.Sid, readyBody, cancellationToken).ConfigureAwait(false);
                return;
            }

            if (offerNp is null || offerNl is null || offerSdp is null)
            {
                return;
            }

            if (isRefused || refusing() || !offerGate.Accept(phone.Dev, offerNp, offerNl, now))
            {
                return;
            }

            var capturedPhone = phone;
            _ = Task.Run(
                () => AnswerAsync(signal, accountId, ownDev, capturedPhone, msg.Sid, offerNp, offerNl, offerSdp, cancellationToken),
                CancellationToken.None);
        }
        finally
        {
            CryptographicOperations.ZeroMemory(pairingKey);
        }
    }

    private async Task AnswerAsync(
        RemoteSignal signal,
        string accountId,
        string ownDev,
        RemotePhone phone,
        string sid,
        string np,
        string nl,
        string offerSdp,
        CancellationToken cancellationToken)
    {
        IRemotePeer? peer = null;
        var ownedBySession = false;

        try
        {
            if (cancellationToken.IsCancellationRequested || refusing() || IsRefused(phone.Link))
            {
                return;
            }

            peer = makePeer(stunUrl);
            var answerSdp = peer.Answer(offerSdp, IceTimeout);
            if (Encoding.UTF8.GetByteCount(answerSdp) is 0 or > RtcPeer.MaxSdp)
            {
                return;
            }

            if (cancellationToken.IsCancellationRequested || refusing() || IsRefused(phone.Link))
            {
                return;
            }

            if (!paired.TryGet(phone.Link, out var pairingKey, out _))
            {
                return;
            }

            string answerBody;
            try
            {
                var answerJson = EncodeAnswer(np, nl, answerSdp);
                var outgoingRoute = new SignalRoute(accountId, ownDev, phone.Dev, sid);
                answerBody = RemoteCrypto.Seal(pairingKey, SignalDirection.LaptopToPhone, outgoingRoute, answerJson);
            }
            finally
            {
                CryptographicOperations.ZeroMemory(pairingKey);
            }

            await signal.SendMsgAsync(phone.Dev, sid, answerBody, cancellationToken).ConfigureAwait(false);

            PeerSession session;
            lock (gate)
            {
                if (disposed || activeRecord is null || refused.Contains(phone.Link) || refusing())
                {
                    return;
                }

                if (!phones.TryGetValue(phone.Link, out var entry))
                {
                    entry = new PhoneState(phone.Link);
                    phones[phone.Link] = entry;
                }

                session = new PeerSession(phone.Link, peer, entry);
                entry.Sessions.Add(session);
                ownedBySession = true;
            }

            AcceptChannels(session);
        }
        catch (OperationCanceledException)
        {
            // Ending cleanly.
        }
        catch (Exception e)
        {
            log($"Remote access: could not answer offer ({e.GetType().Name})");
        }
        finally
        {
            if (!ownedBySession)
            {
                peer?.Dispose();
            }
        }
    }

    private void AcceptChannels(PeerSession session)
    {
        var acceptedCount = 0;
        var startedAt = clock();
        var gotMain = false;

        try
        {
            while (!session.Stopped && !session.Peer.Failed)
            {
                if (!gotMain && clock() - startedAt > (long)FirstChannelTimeout.TotalMilliseconds)
                {
                    break;
                }

                var channel = session.Peer.AcceptChannel(ChannelAcceptPoll);
                if (channel is null)
                {
                    continue;
                }

                if (acceptedCount >= MaxChannelsPerPeer)
                {
                    channel.Dispose();
                    continue;
                }

                string label;
                try
                {
                    label = channel.Label;
                }
                catch (IOException)
                {
                    channel.Dispose();
                    continue;
                }

                if (label is not (MainLabel or "bulk" or "media"))
                {
                    channel.Dispose();
                    continue;
                }

                acceptedCount++;
                if (label == MainLabel)
                {
                    gotMain = true;
                }

                _ = Task.Run(() => HandOn(session, channel, label), CancellationToken.None);
            }
        }
        catch (Exception e)
        {
            if (!session.Stopped)
            {
                log($"Remote access: channel loop ended ({e.GetType().Name})");
            }
        }
        finally
        {
            session.Stop();
            lock (gate)
            {
                _ = session.Phone.Sessions.Remove(session);
            }
        }
    }

    private void HandOn(PeerSession session, RtcChannel channel, string label)
    {
        void Abort() => channel.Dispose();

        LinkResult? result;
        try
        {
            result = LinkResponder.AcceptResume(channel, identity, paired, PairedLinks.AddressOf(session.Link), log, Abort);
        }
        catch (Exception e)
        {
            log($"Remote access: could not resume phone ({e.GetType().Name})");
            channel.Dispose();
            return;
        }

        if (result is null)
        {
            channel.Dispose();
            return;
        }

        RelayLink? link = null;
        link = new RelayLink(
            Abort,
            new DeviceIdTap(result.Secure, static _ => { }),
            result.Address,
            result.PhoneName,
            () => ChannelClosed(session, link!, label));

        lock (gate)
        {
            if (disposed || session.Stopped || refusing() || refused.Contains(session.Link))
            {
                link.Release();
                return;
            }

            session.Links.Add(link);
            if (label == MainLabel)
            {
                session.Mains++;
                if (session.Phone.Mains++ == 0)
                {
                    Away?.Invoke(session.Link, result.PhoneName);
                }
            }
        }

        seen(result.Address);
        try
        {
            accept(link);
        }
        catch (Exception e)
        {
            log($"A phone from away could not be served: {e.GetType().Name}");
            link.Release();
        }
    }

    private void ChannelClosed(PeerSession session, RelayLink link, string label)
    {
        var closePeer = false;
        lock (gate)
        {
            if (!session.Links.Remove(link))
            {
                return;
            }

            if (label == MainLabel)
            {
                if (--session.Mains == 0)
                {
                    closePeer = true;
                }

                if (--session.Phone.Mains == 0)
                {
                    Away?.Invoke(session.Link, null);
                }
            }
        }

        if (closePeer)
        {
            session.Stop();
        }
    }

    private async Task SendMirrorCommandsAsync(RemoteSignal signal, List<string> toRemove, List<(string Dev, string Pk)> toAdd)
    {
        try
        {
            using var limit = new CancellationTokenSource(SignInTimeout);
            foreach (var dev in toRemove)
            {
                await signal.SendRemoveAsync(dev, limit.Token).ConfigureAwait(false);
            }

            foreach (var (dev, pk) in toAdd)
            {
                await signal.SendAddAsync(dev, pk, limit.Token).ConfigureAwait(false);
            }
        }
        catch (Exception e)
        {
            log($"Remote access: could not update device list ({e.GetType().Name})");
        }
    }

    private bool IsRefused(string link)
    {
        lock (gate)
        {
            return refused.Contains(link);
        }
    }

    private void SetState(RemoteState next)
    {
        Action<RemoteState>? handler;
        RemoteState value;
        lock (gate)
        {
            (handler, value) = SetStateLocked(next);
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
        currentSignal?.Abort();
        currentSignal = null;
    }

    private void StopAllPeersLocked()
    {
        foreach (var phone in phones.Values)
        {
            phone.StopAll();
        }

        phones.Clear();
    }

    private static bool TryParseSealed(
        byte[] json,
        out string? helloNp,
        out string? offerNp,
        out string? offerNl,
        out string? offerSdp)
    {
        helloNp = null;
        offerNp = null;
        offerNl = null;
        offerSdp = null;

        try
        {
            using var doc = JsonDocument.Parse(json, ParseOptions);
            var root = doc.RootElement;
            if (root.ValueKind != JsonValueKind.Object)
            {
                return false;
            }

            var fields = new Dictionary<string, JsonElement>(StringComparer.Ordinal);
            foreach (var prop in root.EnumerateObject())
            {
                if (!fields.TryAdd(prop.Name, prop.Value))
                {
                    return false;
                }
            }

            if (!fields.TryGetValue("k", out var kindEl) || kindEl.ValueKind != JsonValueKind.String)
            {
                return false;
            }

            switch (kindEl.GetString())
            {
                case "hello":
                    if (fields.Count != 2 || !fields.TryGetValue("np", out var hnp) || hnp.ValueKind != JsonValueKind.String)
                    {
                        return false;
                    }

                    var hnpValue = hnp.GetString();
                    if (!RemoteCrypto.IsExchangeNonce(hnpValue))
                    {
                        return false;
                    }

                    helloNp = hnpValue;
                    return true;

                case "offer":
                    if (fields.Count != 4
                        || !fields.TryGetValue("np", out var onp) || onp.ValueKind != JsonValueKind.String
                        || !fields.TryGetValue("nl", out var onl) || onl.ValueKind != JsonValueKind.String
                        || !fields.TryGetValue("sdp", out var osdp) || osdp.ValueKind != JsonValueKind.String)
                    {
                        return false;
                    }

                    var npValue = onp.GetString();
                    var nlValue = onl.GetString();
                    var sdpValue = osdp.GetString();
                    if (!RemoteCrypto.IsExchangeNonce(npValue)
                        || !RemoteCrypto.IsExchangeNonce(nlValue)
                        || sdpValue is null
                        || Encoding.UTF8.GetByteCount(sdpValue) is 0 or > RtcPeer.MaxSdp)
                    {
                        return false;
                    }

                    offerNp = npValue;
                    offerNl = nlValue;
                    offerSdp = sdpValue;
                    return true;

                default:
                    return false;
            }
        }
        catch (JsonException)
        {
            return false;
        }
    }

    private static byte[] EncodeReady(string np, string nl)
    {
        var buffer = new ArrayBufferWriter<byte>(128);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("k", "ready");
            writer.WriteString("np", np);
            writer.WriteString("nl", nl);
            writer.WriteEndObject();
        }

        return buffer.WrittenSpan.ToArray();
    }

    private static byte[] EncodeAnswer(string np, string nl, string sdp)
    {
        var buffer = new ArrayBufferWriter<byte>(Math.Min(RemoteCrypto.MaxJsonLength, sdp.Length + 128));
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("k", "answer");
            writer.WriteString("np", np);
            writer.WriteString("nl", nl);
            writer.WriteString("sdp", sdp);
            writer.WriteEndObject();
        }

        return buffer.WrittenSpan.ToArray();
    }

    private static byte[] EncodeNo(string np, string why)
    {
        var buffer = new ArrayBufferWriter<byte>(96);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("k", "no");
            writer.WriteString("np", np);
            writer.WriteString("why", why);
            writer.WriteEndObject();
        }

        return buffer.WrittenSpan.ToArray();
    }

    private sealed class NativeRemotePeer(RtcPeer inner) : IRemotePeer
    {
        public bool Failed => inner.Failed;

        public string Answer(string offer, TimeSpan timeout) => inner.Answer(offer, timeout);

        public RtcChannel? AcceptChannel(TimeSpan timeout) => inner.AcceptChannel(timeout);

        public void Dispose() => inner.Dispose();
    }

    private sealed class PhoneState(string link)
    {
        public string Link => link;

        public List<PeerSession> Sessions { get; } = [];

        public int Mains { get; set; }

        public void StopAll()
        {
            foreach (var session in Sessions.ToList())
            {
                session.Stop();
            }
        }
    }

    private sealed class PeerSession(string link, IRemotePeer peer, PhoneState phone)
    {
        private int stopped;

        public string Link => link;

        public IRemotePeer Peer => peer;

        public PhoneState Phone => phone;

        public List<RelayLink> Links { get; } = [];

        public int Mains { get; set; }

        public bool Stopped => Volatile.Read(ref stopped) != 0;

        public void Stop()
        {
            if (Interlocked.Exchange(ref stopped, 1) == 0)
            {
                foreach (var item in Links.ToList())
                {
                    item.Close();
                }

                peer.Dispose();
            }
        }
    }

    // Owns one connection loop's CancellationTokenSource and disposes it only after the loop finishes.
    private sealed class RunHandle
    {
        private readonly CancellationTokenSource cts = new();
        private readonly Lock sync = new();
        private bool finished;

        public CancellationToken Token => cts.Token;

        public void Cancel()
        {
            lock (sync)
            {
                if (!finished)
                {
                    cts.Cancel();
                }
            }
        }

        public void Finish()
        {
            lock (sync)
            {
                finished = true;
                cts.Dispose();
            }
        }
    }
}
