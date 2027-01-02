using System.Buffers.Binary;
using System.Buffers.Text;
using System.Collections.Concurrent;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Threading.Channels;
using Edgepad.Net;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class RemoteHostTests : IDisposable
{
    private const string AccountId = "000102030405060708090a0b0c0d0e0f";
    private const string LaptopDev = "202122232425262728292a2b2c2d2e2f";
    private const string PhoneDev = "101112131415161718191a1b1c1d1e1f";
    private const string UnknownDev = "404142434445464748494a4b4c4d4e4f";
    private const string Sid = "303132333435363738393a3b3c3d3e3f";
    private const string Np = "AAECAwQFBgcICQoLDA0ODw";
    private const string OfferSdp = "v=0\r\no=- 1 1 IN IP4 127.0.0.1\r\n";
    private const string AnswerSdp = "v=0\r\no=- 2 2 IN IP4 127.0.0.1\r\n";

    private static readonly TimeSpan Patience = TimeSpan.FromSeconds(10);
    private static readonly byte[] LaptopId = [.. Enumerable.Range(0x80, 16).Select(i => (byte)i)];
    private static readonly byte[] PhoneId = [.. Enumerable.Range(0xA0, 16).Select(i => (byte)i)];
    private static readonly string PhoneLink = Convert.ToHexStringLower(PhoneId);
    private static readonly byte[] PhoneKey = [.. Enumerable.Range(0, 32).Select(i => (byte)i)];
    private static readonly byte[] OtherKey = [.. Enumerable.Range(32, 32).Select(i => (byte)i)];
    private static readonly string PhonePk = Base64Url.EncodeToString([4, .. Enumerable.Range(1, 64).Select(i => (byte)i)]);

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-remotehost-" + Guid.NewGuid().ToString("N"));
    private readonly LinkIdentity laptop = new(LaptopId, "Laptop");
    private readonly PairedLinks paired;
    private readonly RemoteStore store;
    private readonly FakeDeviceKey deviceKey = new();
    private readonly ConcurrentQueue<string> logs = new();

    public RemoteHostTests()
    {
        paired = new PairedLinks(Path.Combine(dir, "paired-links.txt"));
        store = new RemoteStore(Path.Combine(dir, RemoteStore.FileName), new FlipProtector());
    }

    public void Dispose()
    {
        deviceKey.Dispose();
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public async Task ReplayedOfferUsingSameNonceIsIgnored()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        var answeredPeers = 0;
        using var fakePeer = new FakePeer(() => Interlocked.Increment(ref answeredPeers));
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => fakePeer);
        host.Enable();

        await AcceptAndSignInAsync(server, ct);
        await SendSealedAsync(server, PhoneDev, Sid, JsonSerializer.SerializeToUtf8Bytes(new { k = "hello", np = Np }), ct);

        var ready = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);
        Assert.Equal("ready", ready.GetProperty("k").GetString());
        Assert.Equal(Np, ready.GetProperty("np").GetString());
        var nl = ready.GetProperty("nl").GetString()!;

        var offerJson = JsonSerializer.SerializeToUtf8Bytes(new { k = "offer", np = Np, nl, sdp = OfferSdp });
        await SendSealedAsync(server, PhoneDev, Sid, offerJson, ct);

        var answer = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);
        Assert.Equal("answer", answer.GetProperty("k").GetString());
        Assert.Equal(Np, answer.GetProperty("np").GetString());
        Assert.Equal(nl, answer.GetProperty("nl").GetString());
        Assert.Equal(AnswerSdp, answer.GetProperty("sdp").GetString());
        Assert.Equal(1, Volatile.Read(ref answeredPeers));

        // Second use of the same nl (even with a new sid) must be ignored silently.
        await SendSealedAsync(server, PhoneDev, RemoteCrypto.NewId(), offerJson, ct);
        await Task.Delay(150, ct);

        Assert.Equal(1, Volatile.Read(ref answeredPeers));
        Assert.False(server.TryReadSentMsg(out _));
    }

    [Fact]
    public async Task ExpiredNonceOfferIsIgnored()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        long now = 0;
        var answeredPeers = 0;
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => Interlocked.Read(ref now), _ => new FakePeer(() => Interlocked.Increment(ref answeredPeers)));
        host.Enable();

        await AcceptAndSignInAsync(server, ct);
        await SendSealedAsync(server, PhoneDev, Sid, JsonSerializer.SerializeToUtf8Bytes(new { k = "hello", np = Np }), ct);

        var ready = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);
        var nl = ready.GetProperty("nl").GetString()!;

        // Past the 30 s lifetime of nl.
        Interlocked.Exchange(ref now, 30_001);
        var offerJson = JsonSerializer.SerializeToUtf8Bytes(new { k = "offer", np = Np, nl, sdp = OfferSdp });
        await SendSealedAsync(server, PhoneDev, Sid, offerJson, ct);
        await Task.Delay(150, ct);

        Assert.Equal(0, Volatile.Read(ref answeredPeers));
        Assert.False(server.TryReadSentMsg(out _));
    }

    [Fact]
    public async Task UnknownFromIsDroppedSilently()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        var answeredPeers = 0;
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => new FakePeer(() => Interlocked.Increment(ref answeredPeers)));
        host.Enable();

        await AcceptAndSignInAsync(server, ct);

        // Even validly sealed under the paired phone's key, an unlisted `from` must be dropped.
        var route = new SignalRoute(AccountId, UnknownDev, LaptopDev, Sid);
        var body = RemoteCrypto.Seal(PhoneKey, SignalDirection.PhoneToLaptop, route, JsonSerializer.SerializeToUtf8Bytes(new { k = "hello", np = Np }));
        await server.SendTextAsync(JsonSerializer.Serialize(new { t = "msg", from = UnknownDev, sid = Sid, body }), ct);
        await Task.Delay(150, ct);

        Assert.Equal(0, Volatile.Read(ref answeredPeers));
        Assert.False(server.TryReadSentMsg(out _));
    }

    [Fact]
    public async Task ThreeDeniedResponsesStopAndEnterSetUpAgain()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        var states = new ConcurrentQueue<RemoteState>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => new FakePeer(() => { }));
        host.StateChanged += states.Enqueue;
        host.Enable();

        for (var i = 0; i < 3; i++)
        {
            await server.AcceptAsync(ct);
            await server.SendTextAsync(JsonSerializer.Serialize(new { t = "hello", v = 1, nonce = Base64Url.EncodeToString(RandomNumberGenerator.GetBytes(32)) }), ct);
            var auth = await server.ReceiveJsonAsync(ct);
            Assert.Equal("auth", auth.GetProperty("t").GetString());
            await server.SendTextAsync("""{"t":"err","code":"denied"}""", ct);
            await server.CloseAsync(RemoteSignal.CloseDenied, ct);
        }

        await Until(() => host.State == RemoteState.SetUpAgain, ct);
        Assert.Equal(RemoteState.SetUpAgain, host.State);
        Assert.Contains(RemoteState.Connecting, states);
        Assert.Contains(RemoteState.SetUpAgain, states);
    }

    [Fact]
    public void ProductionConstructorRefusesNonWssUri()
    {
        Assert.Throws<ArgumentException>(() => new RemoteSignal(new Uri("ws://127.0.0.1:8787"), AccountId));
        Assert.Throws<ArgumentException>(() => new RemoteSignal(new Uri("https://signal.example.com"), AccountId));
        Assert.Throws<ArgumentException>(() => new RemoteSignal(new Uri("wss://signal.example.com/extra"), AccountId));
        Assert.Throws<ArgumentException>(() => new RemoteSignal(new Uri("ws://example.com:8787"), AccountId, allowLoopback: true));
    }

    [Fact]
    public async Task SignalCapsReceiveAndRejectsBinaryFrames()
    {
        using var server = new FakeSignalServer();
        var ct = TestContext.Current.CancellationToken;

        using (var signal = new RemoteSignal(server.Uri, AccountId, allowLoopback: true))
        {
            var connectTask = signal.ConnectAsync(ct);
            await server.AcceptAsync(ct);
            await connectTask;

            // Oversize frame (> 16,384 bytes) fails closed.
            await server.SendTextAsync(new string('a', RemoteSignal.MaxMessageBytes + 1), ct);
            Assert.Null(await signal.ReceiveAsync(ct));
        }

        using (var signal = new RemoteSignal(server.Uri, AccountId, allowLoopback: true))
        {
            var connectTask = signal.ConnectAsync(ct);
            await server.AcceptAsync(ct);
            await connectTask;

            await server.SendBinaryAsync([1, 2, 3], ct);
            Assert.Null(await signal.ReceiveAsync(ct));
        }
    }

    [Fact]
    public async Task DisableSendsRemoveBeforeCancellingAndWipesStore()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => new FakePeer(() => { }));
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await Until(() => host.State == RemoteState.Online, ct);

        await Task.Run(host.Disable, ct);

        var removed = await server.ReceiveJsonAsync(ct).WaitAsync(Patience, ct);
        Assert.Equal("remove", removed.GetProperty("t").GetString());
        Assert.Equal(LaptopDev, removed.GetProperty("dev").GetString());
        Assert.Equal(RemoteState.Off, host.State);
        Assert.Null(store.Load());
    }

    [Fact]
    public async Task DisableWhenRemoveFailsLogsTypeOnlyAndWipesStore()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => new FakePeer(() => { }));
        host.Enable();
        await server.AcceptRawTcpAsync(ct);

        await Task.Run(host.Disable, ct);

        Assert.Equal(RemoteState.Off, host.State);
        Assert.Null(store.Load());
        var line = Assert.Single(logs, l => l.Contains("could not remove account", StringComparison.Ordinal));
        Assert.Matches(@"could not remove account \([A-Za-z0-9]+Exception\)$", line);
        Assert.DoesNotContain(AccountId, line, StringComparison.OrdinalIgnoreCase);
        Assert.DoesNotContain(LaptopDev, line, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public async Task EnableDuringDisableIsNotUndoneByLateWipe()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        var ct = TestContext.Current.CancellationToken;
        var reenabled = 0;
        RemoteHost? hostRef = null;

        using var host = new RemoteHost(
            laptop,
            paired,
            store,
            deviceKey,
            server.Uri,
            _ => { },
            () => false,
            _ => { },
            message =>
            {
                logs.Enqueue(message);
                if (message.Contains("could not remove account", StringComparison.Ordinal)
                    && Interlocked.CompareExchange(ref reenabled, 1, 0) == 0)
                {
                    hostRef!.Enable();
                }
            },
            (serverUri, accountId) => new RemoteSignal(serverUri, accountId, allowLoopback: true),
            _ => new FakePeer(() => { }),
            () => 0,
            TimeSpan.FromMilliseconds(10),
            TimeSpan.FromMinutes(10));
        hostRef = host;

        host.Enable();
        await server.AcceptRawTcpAsync(ct);

        await Task.Run(host.Disable, ct);

        Assert.Equal(1, Volatile.Read(ref reenabled));
        var saved = store.Load();
        Assert.NotNull(saved);
        Assert.True(saved.On);
        Assert.NotEqual(AccountId, saved.AccountId);
        Assert.Equal(RemoteState.Connecting, host.State);
    }

    [Fact]
    public async Task PhoneRemovedDuringAnswerHandshakeIsDisposedAndNotRegistered()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var inAnswer = new ManualResetEventSlim();
        using var releaseAnswer = new ManualResetEventSlim();
        using var peer = new FakePeer(() =>
        {
            inAnswer.Set();
            _ = releaseAnswer.Wait(Patience);
        });
        var accepted = new ConcurrentQueue<IPhoneLink>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, accepted.Enqueue);
        host.Enable();
        await AcceptAndSignInAsync(server, ct);

        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        Assert.True(inAnswer.Wait(Patience, ct));

        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [])));
        host.Reconcile();
        releaseAnswer.Set();

        await Until(() => peer.Disposed, ct);
        Assert.Empty(accepted);
    }

    [Fact]
    public async Task PhoneRemovedDuringResumeHandshakeIsReleasedAndNotAccepted()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        using var inHandshake = new ManualResetEventSlim();
        var (phoneEnd, laptopEnd) = Duplex.Create();
        using var channel = new FakeChannel("main", new NotifyReadStream(laptopEnd, inHandshake.Set));
        var accepted = new ConcurrentQueue<IPhoneLink>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, accepted.Enqueue);
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        peer.EnqueueChannel(channel);
        Assert.True(inHandshake.Wait(Patience, ct));

        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [])));
        host.Reconcile();

        _ = Task.Run(() =>
        {
            try
            {
                _ = LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, PhoneKey);
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException)
            {
                // Expected when host rejects the removed phone.
            }
        }, CancellationToken.None);

        await Until(() => channel.Disposed && peer.Disposed, ct);
        Assert.Empty(accepted);
    }

    [Fact]
    public async Task ReconcileRemovesPhonesMissingFromStoredRecord()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        var (phoneEnd, laptopEnd) = Duplex.Create();
        using var channel = new FakeChannel("main", laptopEnd);
        var accepted = Channel.CreateUnbounded<IPhoneLink>();
        var away = new ConcurrentQueue<(string Id, string? Name)>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, link => _ = accepted.Writer.TryWrite(link));
        host.Away = (id, name) => away.Enqueue((id, name));
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        peer.EnqueueChannel(channel);
        _ = await Task.Run(() => LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, PhoneKey), ct);
        _ = await accepted.Reader.ReadAsync(ct).AsTask().WaitAsync(Patience, ct);

        // Remove phone from store while keeping it in PairedLinks.
        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [])));
        host.Reconcile();

        var removed = await server.ReceiveJsonAsync(ct).WaitAsync(Patience, ct);
        Assert.Equal("remove", removed.GetProperty("t").GetString());
        Assert.Equal(PhoneDev, removed.GetProperty("dev").GetString());
        await Until(() => peer.Disposed && channel.Disposed, ct);
        (string Id, string? Name)[] expectedAway = [(PhoneLink, "Phone"), (PhoneLink, null)];
        Assert.Equal(expectedAway, away);

        // Add unlisted (puts PhoneDev into addInFlight), remove it, then re-add unlisted: must send `add` again.
        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [new RemotePhone(PhoneLink, PhoneDev, PhonePk, Listed: false)])));
        host.Reconcile();
        var addedFirst = await server.ReceiveJsonAsync(ct).WaitAsync(Patience, ct);
        Assert.Equal("add", addedFirst.GetProperty("t").GetString());
        Assert.Equal(PhoneDev, addedFirst.GetProperty("dev").GetString());

        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [])));
        host.Reconcile();
        var removedAgain = await server.ReceiveJsonAsync(ct).WaitAsync(Patience, ct);
        Assert.Equal("remove", removedAgain.GetProperty("t").GetString());
        Assert.Equal(PhoneDev, removedAgain.GetProperty("dev").GetString());

        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [new RemotePhone(PhoneLink, PhoneDev, PhonePk, Listed: false)])));
        host.Reconcile();
        var addedSecond = await server.ReceiveJsonAsync(ct).WaitAsync(Patience, ct);
        Assert.Equal("add", addedSecond.GetProperty("t").GetString());
        Assert.Equal(PhoneDev, addedSecond.GetProperty("dev").GetString());
    }

    [Fact]
    public async Task RepairingStopsExistingSessionInReconcile()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        var (phoneEnd, laptopEnd) = Duplex.Create();
        using var channel = new FakeChannel("main", laptopEnd);
        var accepted = Channel.CreateUnbounded<IPhoneLink>();
        var away = new ConcurrentQueue<(string Id, string? Name)>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, link => _ = accepted.Writer.TryWrite(link));
        host.Away = (id, name) => away.Enqueue((id, name));
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        peer.EnqueueChannel(channel);
        _ = await Task.Run(() => LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, PhoneKey), ct);
        _ = await accepted.Reader.ReadAsync(ct).AsTask().WaitAsync(Patience, ct);

        Assert.True(paired.Add(PhoneLink, OtherKey, "Phone"));
        host.Reconcile();

        await Until(() => peer.Disposed && channel.Disposed, ct);
        (string Id, string? Name)[] expectedAway = [(PhoneLink, "Phone"), (PhoneLink, null)];
        Assert.Equal(expectedAway, away);
    }

    [Fact]
    public async Task RepairingBeforeHandOnStopsSessionAndReleasesLink()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        using var inHandshake = new ManualResetEventSlim();
        var (phoneEnd, laptopEnd) = Duplex.Create();
        using var channel = new FakeChannel("main", new NotifyReadStream(laptopEnd, inHandshake.Set));
        var accepted = new ConcurrentQueue<IPhoneLink>();
        var away = new ConcurrentQueue<(string Id, string? Name)>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, accepted.Enqueue);
        host.Away = (id, name) => away.Enqueue((id, name));
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        peer.EnqueueChannel(channel);
        Assert.True(inHandshake.Wait(Patience, ct));

        // Re-pair without calling Reconcile(): AcceptResume succeeds with OtherKey, HandOn must still reject old token.
        Assert.True(paired.Add(PhoneLink, OtherKey, "Phone"));
        _ = Task.Run(() =>
        {
            try
            {
                _ = LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, OtherKey);
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException)
            {
                // Expected if released while finishing.
            }
        }, CancellationToken.None);

        await Until(() => channel.Disposed && peer.Disposed, ct);
        Assert.Empty(accepted);
        Assert.Empty(away);
    }

    [Fact]
    public async Task AwayIsInvokedOutsideLockInOrderAndNeverTwice()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        var (phoneEnd, laptopEnd) = Duplex.Create();
        using var channel = new FakeChannel("main", laptopEnd);
        var accepted = Channel.CreateUnbounded<IPhoneLink>();
        var away = new ConcurrentQueue<(string Id, string? Name)>();
        var lockFree = true;
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, link => _ = accepted.Writer.TryWrite(link));
        host.Away = (id, name) =>
        {
            away.Enqueue((id, name));
            // Acquire host lock from another thread; would deadlock if Away ran under gate.
            var check = Task.Run(() => host.State, CancellationToken.None);
            if (!check.Wait(TimeSpan.FromSeconds(2)))
            {
                lockFree = false;
            }
        };
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        peer.EnqueueChannel(channel);
        _ = await Task.Run(() => LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, PhoneKey), ct);
        var link = await accepted.Reader.ReadAsync(ct).AsTask().WaitAsync(Patience, ct);

        link.Close();
        host.Refuse(PhoneLink);
        host.Reconcile();

        await Until(() => away.Count >= 2, ct);
        Assert.True(lockFree);
        (string Id, string? Name)[] expectedAway = [(PhoneLink, "Phone"), (PhoneLink, null)];
        Assert.Equal(expectedAway, away);
    }

    [Fact]
    public async Task PeersPerPhoneLimitIsEnforced()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        long now = 0;
        var peers = new ConcurrentBag<FakePeer>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => Interlocked.Read(ref now), _ =>
        {
            var next = new FakePeer(() => { });
            peers.Add(next);
            return next;
        });
        host.Enable();
        await AcceptAndSignInAsync(server, ct);

        for (var i = 0; i < RemoteHost.MaxPeersPerPhone; i++)
        {
            Interlocked.Exchange(ref now, i * 3_000L);
            await SendOfferExchangeAsync(server, PhoneDev, RemoteCrypto.NewId(), ct);
            var answer = await ReceiveSealedAsync(server, PhoneDev, ct);
            Assert.Equal("answer", answer.GetProperty("k").GetString());
        }

        await Until(() => peers.Count == RemoteHost.MaxPeersPerPhone, ct);
        Interlocked.Exchange(ref now, RemoteHost.MaxPeersPerPhone * 3_000L);
        var thirdSid = RemoteCrypto.NewId();
        await SendSealedAsync(server, PhoneDev, thirdSid, JsonSerializer.SerializeToUtf8Bytes(new { k = "hello", np = Np }), ct);
        var no = await ReceiveSealedAsync(server, PhoneDev, thirdSid, ct);
        Assert.Equal("no", no.GetProperty("k").GetString());
        Assert.Equal("busy", no.GetProperty("why").GetString());
        Assert.Equal(RemoteHost.MaxPeersPerPhone, peers.Count);
    }

    [Fact]
    public async Task ParallelAnswersLimitIsEnforced()
    {
        var devs = Enumerable.Range(0, RemoteHost.MaxPendingAnswers + 1).Select(_ => RemoteCrypto.NewId()).ToArray();
        var links = Enumerable.Range(0, devs.Length).Select(_ => RemoteCrypto.NewId()).ToArray();
        foreach (var link in links)
        {
            Assert.True(paired.Add(link, PhoneKey, "Phone"));
        }

        var phones = devs.Select((dev, i) => new RemotePhone(links[i], dev, PhonePk, Listed: true)).ToArray();
        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, phones)));

        using var server = new FakeSignalServer();
        using var allStarted = new ManualResetEventSlim();
        using var release = new ManualResetEventSlim();
        var started = 0;
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, stunUrl => new FakePeer(() =>
        {
            if (Interlocked.Increment(ref started) == RemoteHost.MaxPendingAnswers)
            {
                allStarted.Set();
            }

            _ = release.Wait(Patience);
        }));
        host.Enable();
        await AcceptAndSignInAsync(server, ct, devs);

        for (var i = 0; i < RemoteHost.MaxPendingAnswers; i++)
        {
            await SendOfferExchangeAsync(server, devs[i], RemoteCrypto.NewId(), ct);
        }

        Assert.True(allStarted.Wait(Patience, ct));

        var extraSid = RemoteCrypto.NewId();
        await SendSealedAsync(server, devs[^1], extraSid, JsonSerializer.SerializeToUtf8Bytes(new { k = "hello", np = Np }), ct);
        var no = await ReceiveSealedAsync(server, devs[^1], extraSid, ct);
        Assert.Equal("no", no.GetProperty("k").GetString());
        Assert.Equal("busy", no.GetProperty("why").GetString());
        Assert.Equal(RemoteHost.MaxPendingAnswers, Volatile.Read(ref started));

        release.Set();
    }

    [Fact]
    public async Task ChannelsPerPeerLimitIsEnforced()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        var accepted = new ConcurrentQueue<IPhoneLink>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, accepted.Enqueue);
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        var total = RemoteHost.MaxChannelsPerPeer + 2;
        var channels = new List<FakeChannel>(total);
        var phoneEnds = new List<Stream>(total);
        for (var i = 0; i < total; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var ch = new FakeChannel(i == 0 ? "main" : "bulk", laptopEnd);
            channels.Add(ch);
            phoneEnds.Add(phoneEnd);
            peer.EnqueueChannel(ch);
        }

        for (var i = 0; i < RemoteHost.MaxChannelsPerPeer; i++)
        {
            var end = phoneEnds[i];
            _ = await Task.Run(() => LinkInitiator.Resume(end, PhoneId, LaptopId, PhoneKey), ct);
        }

        await Until(() => accepted.Count == RemoteHost.MaxChannelsPerPeer, ct);
        await Until(() => channels.Skip(RemoteHost.MaxChannelsPerPeer).All(ch => ch.Disposed), ct);
        Assert.Equal(RemoteHost.MaxChannelsPerPeer, accepted.Count);
    }

    [Fact]
    public async Task NinthChannelWorksAfterOneHasClosed()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        var accepted = new ConcurrentQueue<IPhoneLink>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, accepted.Enqueue);
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        var channels = new List<FakeChannel>(RemoteHost.MaxChannelsPerPeer + 1);
        for (var i = 0; i < RemoteHost.MaxChannelsPerPeer; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var ch = new FakeChannel(i == 0 ? "main" : "bulk", laptopEnd);
            channels.Add(ch);
            peer.EnqueueChannel(ch);
            _ = await Task.Run(() => LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, PhoneKey), ct);
            if (i == 0)
            {
                await Until(() => accepted.Count == 1, ct);
            }
        }

        await Until(() => accepted.Count == RemoteHost.MaxChannelsPerPeer, ct);

        // Close a bulk channel so the main channel keeps the peer alive and one slot opens up.
        var toClose = accepted.Skip(1).First();
        toClose.Close();
        await Until(() => channels.Skip(1).Any(ch => ch.Disposed), ct);

        var (ninthPhone, ninthLaptop) = Duplex.Create();
        using var ninthChannel = new FakeChannel("bulk", ninthLaptop);
        channels.Add(ninthChannel);
        peer.EnqueueChannel(ninthChannel);
        _ = await Task.Run(() => LinkInitiator.Resume(ninthPhone, PhoneId, LaptopId, PhoneKey), ct);

        await Until(() => accepted.Count == RemoteHost.MaxChannelsPerPeer + 1, ct);
        Assert.False(ninthChannel.Disposed);
    }

    [Fact]
    public async Task RefusedChannelReleasesItsSlot()
    {
        SeedPairedAndStored();
        using var server = new FakeSignalServer();
        using var peer = new FakePeer(() => { });
        var accepted = new ConcurrentQueue<IPhoneLink>();
        var ct = TestContext.Current.CancellationToken;

        using var host = CreateHost(server.Uri, () => 0, _ => peer, accepted.Enqueue);
        host.Enable();
        await AcceptAndSignInAsync(server, ct);
        await SendOfferExchangeAsync(server, PhoneDev, Sid, ct);
        _ = await ReceiveSealedAsync(server, PhoneDev, Sid, ct);

        var (badPhone, badLaptop) = Duplex.Create();
        using var badChannel = new FakeChannel("other", badLaptop);
        peer.EnqueueChannel(badChannel);
        badPhone.Dispose();
        await Until(() => badChannel.Disposed, ct);

        for (var i = 0; i < RemoteHost.MaxChannelsPerPeer; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var ch = new FakeChannel(i == 0 ? "main" : "bulk", laptopEnd);
            peer.EnqueueChannel(ch);
            _ = await Task.Run(() => LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, PhoneKey), ct);
        }

        await Until(() => accepted.Count == RemoteHost.MaxChannelsPerPeer, ct);
        Assert.Equal(RemoteHost.MaxChannelsPerPeer, accepted.Count);
    }

    private void SeedPairedAndStored()
    {
        Assert.True(paired.Add(PhoneLink, PhoneKey, "Phone"));
        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [new RemotePhone(PhoneLink, PhoneDev, PhonePk, Listed: true)])));
    }

    private RemoteHost CreateHost(Uri uri, Func<long> clock, Func<string, IRemotePeer> makePeer, Action<IPhoneLink>? accept = null) => new(
        laptop,
        paired,
        store,
        deviceKey,
        uri,
        accept ?? (_ => { }),
        () => false,
        _ => { },
        logs.Enqueue,
        (serverUri, accountId) => new RemoteSignal(serverUri, accountId, allowLoopback: true),
        makePeer,
        clock,
        TimeSpan.FromMilliseconds(10),
        TimeSpan.FromMinutes(10));

    private static async Task AcceptAndSignInAsync(FakeSignalServer server, CancellationToken ct, params string[] phoneDevs)
    {
        var devs = phoneDevs.Length == 0 ? [PhoneDev] : phoneDevs;
        await server.AcceptAsync(ct);
        var nonce = Base64Url.EncodeToString(RandomNumberGenerator.GetBytes(32));
        await server.SendTextAsync(JsonSerializer.Serialize(new { t = "hello", v = 1, nonce }), ct);
        var auth = await server.ReceiveJsonAsync(ct);
        Assert.Equal("auth", auth.GetProperty("t").GetString());
        Assert.Equal(LaptopDev, auth.GetProperty("dev").GetString());
        var devices = new List<object> { new { dev = LaptopDev, role = "laptop", added = 1, seen = 1, online = true } };
        foreach (var dev in devs)
        {
            devices.Add(new { dev, role = "phone", added = 1, seen = 1, online = true });
        }

        await server.SendTextAsync(JsonSerializer.Serialize(new { t = "ok", devices }), ct);
    }

    private static async Task SendOfferExchangeAsync(FakeSignalServer server, string dev, string sid, CancellationToken ct)
    {
        await SendSealedAsync(server, dev, sid, JsonSerializer.SerializeToUtf8Bytes(new { k = "hello", np = Np }), ct);
        var ready = await ReceiveSealedAsync(server, dev, sid, ct);
        Assert.Equal("ready", ready.GetProperty("k").GetString());
        var nl = ready.GetProperty("nl").GetString()!;
        await SendSealedAsync(server, dev, sid, JsonSerializer.SerializeToUtf8Bytes(new { k = "offer", np = Np, nl, sdp = OfferSdp }), ct);
    }

    private static async Task SendSealedAsync(FakeSignalServer server, string from, string sid, byte[] plainJson, CancellationToken ct)
    {
        var route = new SignalRoute(AccountId, from, LaptopDev, sid);
        var body = RemoteCrypto.Seal(PhoneKey, SignalDirection.PhoneToLaptop, route, plainJson);
        await server.SendTextAsync(JsonSerializer.Serialize(new { t = "msg", from, sid, body }), ct);
    }

    private static async Task<JsonElement> ReceiveSealedAsync(FakeSignalServer server, string to, string sid, CancellationToken ct)
    {
        var envelope = await server.ReceiveJsonAsync(ct).WaitAsync(Patience, ct);
        Assert.Equal("msg", envelope.GetProperty("t").GetString());
        Assert.Equal(to, envelope.GetProperty("to").GetString());
        Assert.Equal(sid, envelope.GetProperty("sid").GetString());
        var body = envelope.GetProperty("body").GetString()!;
        var route = new SignalRoute(AccountId, LaptopDev, to, sid);
        Assert.True(RemoteCrypto.TryOpen(PhoneKey, SignalDirection.LaptopToPhone, route, body, out var plain));
        using var doc = JsonDocument.Parse(plain);
        return doc.RootElement.Clone();
    }

    private static async Task<JsonElement> ReceiveSealedAsync(FakeSignalServer server, string to, CancellationToken ct)
    {
        var envelope = await server.ReceiveJsonAsync(ct).WaitAsync(Patience, ct);
        Assert.Equal("msg", envelope.GetProperty("t").GetString());
        Assert.Equal(to, envelope.GetProperty("to").GetString());
        var sid = envelope.GetProperty("sid").GetString()!;
        var body = envelope.GetProperty("body").GetString()!;
        var route = new SignalRoute(AccountId, LaptopDev, to, sid);
        Assert.True(RemoteCrypto.TryOpen(PhoneKey, SignalDirection.LaptopToPhone, route, body, out var plain));
        using var doc = JsonDocument.Parse(plain);
        return doc.RootElement.Clone();
    }

    private static async Task Until(Func<bool> condition, CancellationToken ct)
    {
        var deadline = Environment.TickCount64 + (long)Patience.TotalMilliseconds;
        while (!condition())
        {
            Assert.True(Environment.TickCount64 < deadline, "Waited too long");
            await Task.Delay(10, ct);
        }
    }

    private sealed class FakeChannel(string label, Stream stream) : IRemoteChannel
    {
        private int disposed;

        public string Label => label;

        public Stream Stream => stream;

        public bool Disposed => Volatile.Read(ref disposed) != 0;

        public void Dispose()
        {
            if (Interlocked.Exchange(ref disposed, 1) == 0)
            {
                stream.Dispose();
            }
        }
    }

    private sealed class NotifyReadStream(Stream inner, Action onFirstRead) : Stream
    {
        private int notified;

        public override bool CanRead => inner.CanRead;

        public override bool CanSeek => inner.CanSeek;

        public override bool CanWrite => inner.CanWrite;

        public override long Length => inner.Length;

        public override long Position
        {
            get => inner.Position;
            set => inner.Position = value;
        }

        public override int Read(byte[] buffer, int offset, int count)
        {
            if (Interlocked.Exchange(ref notified, 1) == 0)
            {
                onFirstRead();
            }

            return inner.Read(buffer, offset, count);
        }

        public override int Read(Span<byte> buffer)
        {
            if (Interlocked.Exchange(ref notified, 1) == 0)
            {
                onFirstRead();
            }

            return inner.Read(buffer);
        }

        public override void Write(byte[] buffer, int offset, int count) => inner.Write(buffer, offset, count);

        public override void Flush() => inner.Flush();

        public override long Seek(long offset, SeekOrigin origin) => inner.Seek(offset, origin);

        public override void SetLength(long value) => inner.SetLength(value);

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                inner.Dispose();
            }

            base.Dispose(disposing);
        }
    }

    private sealed class FakePeer(Action onAnswer) : IRemotePeer
    {
        private readonly object sync = new();
        private readonly Queue<IRemoteChannel> incoming = new();
        private int disposed;

        public bool Disposed => Volatile.Read(ref disposed) != 0;

        public bool Failed => Disposed;

        public void EnqueueChannel(IRemoteChannel channel)
        {
            lock (sync)
            {
                incoming.Enqueue(channel);
                Monitor.PulseAll(sync);
            }
        }

        public string Answer(string offer, TimeSpan timeout)
        {
            onAnswer();
            return AnswerSdp;
        }

        public RtcChannel? AcceptChannel(TimeSpan timeout) => null;

        public IRemoteChannel? AcceptRemoteChannel(TimeSpan timeout)
        {
            lock (sync)
            {
                var waitMs = (int)Math.Min(timeout.TotalMilliseconds, 50);
                if (incoming.Count == 0 && !Disposed)
                {
                    _ = Monitor.Wait(sync, waitMs);
                }

                return incoming.Count > 0 && !Disposed ? incoming.Dequeue() : null;
            }
        }

        public void Dispose()
        {
            if (Interlocked.Exchange(ref disposed, 1) == 0)
            {
                lock (sync)
                {
                    Monitor.PulseAll(sync);
                }
            }
        }
    }

    private sealed class FakeDeviceKey : IDeviceKey, IDisposable
    {
        private readonly ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);

        public FakeDeviceKey()
        {
            var q = key.ExportParameters(includePrivateParameters: false).Q;
            PublicKey = [0x04, .. q.X!, .. q.Y!];
        }

        public byte[] PublicKey { get; }

        public byte[] Sign(byte[] data) =>
            key.SignData(data, HashAlgorithmName.SHA256, DSASignatureFormat.IeeeP1363FixedFieldConcatenation);

        public void Dispose() => key.Dispose();
    }

    private sealed class FlipProtector : IKeyProtector
    {
        public string Scheme => "flip";

        public byte[]? Protect(byte[] key) => [.. key.Select(b => (byte)~b)];

        public byte[]? Unprotect(byte[] stored) => [.. stored.Select(b => (byte)~b)];
    }

    // Minimal loopback RFC 6455 server so tests exercise the real RemoteSignal framing and caps.
    private sealed class FakeSignalServer : IDisposable
    {
        private readonly TcpListener listener;
        private readonly Channel<string> received = Channel.CreateUnbounded<string>();
        private TcpClient? client;
        private NetworkStream? stream;
        private CancellationTokenSource? readerCts;

        public FakeSignalServer()
        {
            listener = new TcpListener(IPAddress.Loopback, 0);
            listener.Start();
            var port = ((IPEndPoint)listener.LocalEndpoint).Port;
            Uri = new Uri($"ws://127.0.0.1:{port}");
        }

        public Uri Uri { get; }

        public async Task AcceptRawTcpAsync(CancellationToken ct)
        {
            var nextClient = await listener.AcceptTcpClientAsync(ct);
            CloseCurrent();
            client = nextClient;
            stream = client.GetStream();

            var head = new StringBuilder();
            var one = new byte[1];
            while (!head.ToString().EndsWith("\r\n\r\n", StringComparison.Ordinal))
            {
                await stream.ReadExactlyAsync(one, ct);
                _ = head.Append((char)one[0]);
            }
        }

        public async Task AcceptAsync(CancellationToken ct)
        {
            var nextClient = await listener.AcceptTcpClientAsync(ct);
            CloseCurrent();
            client = nextClient;
            stream = client.GetStream();

            var head = new StringBuilder();
            var one = new byte[1];
            while (!head.ToString().EndsWith("\r\n\r\n", StringComparison.Ordinal))
            {
                await stream.ReadExactlyAsync(one, ct);
                _ = head.Append((char)one[0]);
            }

            var headers = head.ToString().Split("\r\n", StringSplitOptions.RemoveEmptyEntries);
            Assert.DoesNotContain(headers, h => h.StartsWith("Origin:", StringComparison.OrdinalIgnoreCase));
            var keyLine = headers.Single(h => h.StartsWith("Sec-WebSocket-Key:", StringComparison.OrdinalIgnoreCase));
            var wsKey = keyLine[(keyLine.IndexOf(':', StringComparison.Ordinal) + 1)..].Trim();
#pragma warning disable CA5350 // RFC 6455 Sec-WebSocket-Accept requires SHA-1.
            var accept = Convert.ToBase64String(SHA1.HashData(Encoding.ASCII.GetBytes(wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11")));
#pragma warning restore CA5350
            var response = $"HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: {accept}\r\n\r\n";
            await stream.WriteAsync(Encoding.ASCII.GetBytes(response), ct);
            await stream.FlushAsync(ct);

            readerCts = new CancellationTokenSource();
            var localStream = stream;
            var localToken = readerCts.Token;
            _ = Task.Run(() => ReadLoopAsync(localStream, localToken), CancellationToken.None);
        }

        public bool TryReadSentMsg(out string message) => received.Reader.TryRead(out message!);

        public async Task<JsonElement> ReceiveJsonAsync(CancellationToken ct)
        {
            var text = await received.Reader.ReadAsync(ct);
            using var doc = JsonDocument.Parse(text);
            return doc.RootElement.Clone();
        }

        public Task SendTextAsync(string text, CancellationToken ct) => SendFrameAsync(0x1, Encoding.UTF8.GetBytes(text), ct);

        public Task SendBinaryAsync(byte[] data, CancellationToken ct) => SendFrameAsync(0x2, data, ct);

        public Task CloseAsync(int code, CancellationToken ct)
        {
            var payload = new byte[2];
            BinaryPrimitives.WriteUInt16BigEndian(payload, (ushort)code);
            return SendFrameAsync(0x8, payload, ct);
        }

        public void Dispose()
        {
            CloseCurrent();
            listener.Dispose();
        }

        private async Task ReadLoopAsync(NetworkStream active, CancellationToken ct)
        {
            try
            {
                var header = new byte[2];
                while (!ct.IsCancellationRequested)
                {
                    await active.ReadExactlyAsync(header, ct);
                    var opcode = header[0] & 0x0F;
                    var masked = (header[1] & 0x80) != 0;
                    long length = header[1] & 0x7F;
                    if (length == 126)
                    {
                        var ext = new byte[2];
                        await active.ReadExactlyAsync(ext, ct);
                        length = BinaryPrimitives.ReadUInt16BigEndian(ext);
                    }
                    else if (length == 127)
                    {
                        var ext = new byte[8];
                        await active.ReadExactlyAsync(ext, ct);
                        length = BinaryPrimitives.ReadInt64BigEndian(ext);
                    }

                    var mask = new byte[4];
                    if (masked)
                    {
                        await active.ReadExactlyAsync(mask, ct);
                    }

                    var payload = new byte[length];
                    await active.ReadExactlyAsync(payload, ct);
                    if (masked)
                    {
                        for (var i = 0; i < payload.Length; i++)
                        {
                            payload[i] ^= mask[i % 4];
                        }
                    }

                    if (opcode == 0x1)
                    {
                        _ = received.Writer.TryWrite(Encoding.UTF8.GetString(payload));
                    }
                    else if (opcode == 0x8)
                    {
                        return;
                    }
                }
            }
            catch (Exception)
            {
                // Socket closed by client or test teardown.
            }
        }

        private async Task SendFrameAsync(byte opcode, byte[] payload, CancellationToken ct)
        {
            if (stream is null)
            {
                return;
            }

            byte[] header;
            if (payload.Length <= 125)
            {
                header = [(byte)(0x80 | opcode), (byte)payload.Length];
            }
            else if (payload.Length <= ushort.MaxValue)
            {
                header = new byte[4];
                header[0] = (byte)(0x80 | opcode);
                header[1] = 126;
                BinaryPrimitives.WriteUInt16BigEndian(header.AsSpan(2), (ushort)payload.Length);
            }
            else
            {
                header = new byte[10];
                header[0] = (byte)(0x80 | opcode);
                header[1] = 127;
                BinaryPrimitives.WriteInt64BigEndian(header.AsSpan(2), payload.Length);
            }

            await stream.WriteAsync(header, ct);
            await stream.WriteAsync(payload, ct);
            await stream.FlushAsync(ct);
        }

        private void CloseCurrent()
        {
            readerCts?.Cancel();
            readerCts?.Dispose();
            readerCts = null;
            stream?.Dispose();
            stream = null;
            client?.Dispose();
            client = null;
        }
    }
}
