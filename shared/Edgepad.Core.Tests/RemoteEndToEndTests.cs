using System.Buffers.Text;
using System.Collections.Concurrent;
using System.Net.WebSockets;
using System.Security.Cryptography;
using System.Text.Json;
using System.Threading.Channels;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// End-to-end test of remote access through a real local signalling server and the real WebRTC library.
/// native.yml builds the library, starts wrangler dev, and sets EDGEPAD_RTC_TESTS and EDGEPAD_SIGNAL_URL;
/// elsewhere these tests are skipped.
/// </summary>
public sealed class RemoteEndToEndTests : IDisposable
{
    private static readonly TimeSpan Patience = TimeSpan.FromSeconds(30);
    private static readonly byte[] LaptopId = [.. Enumerable.Range(0x80, 16).Select(i => (byte)i)];
    private static readonly byte[] PhoneId = [.. Enumerable.Range(0xA0, 16).Select(i => (byte)i)];
    private static readonly string PhoneLink = Convert.ToHexStringLower(PhoneId);

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-remotee2e-" + Guid.NewGuid().ToString("N"));
    private readonly LinkIdentity laptop = new(LaptopId, "Laptop");
    private readonly PairedLinks paired;
    private readonly RemoteStore store;
    private readonly TestDeviceKey laptopKey = new();
    private readonly ConcurrentQueue<string> logs = new();

    public RemoteEndToEndTests()
    {
        paired = new PairedLinks(Path.Combine(dir, "paired-links.txt"));
        store = new RemoteStore(Path.Combine(dir, RemoteStore.FileName), new FlipProtector());
    }

    public void Dispose()
    {
        laptopKey.Dispose();
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public async Task RemoteHostAndFakePhoneExchange64KiBBothWays()
    {
        var serverUri = NeedsTheStack();
        var ct = TestContext.Current.CancellationToken;
        var accepted = Channel.CreateUnbounded<IPhoneLink>();

        using var host = CreateHost(serverUri, accepted);
        using var session = await EstablishSessionAsync(serverUri, host, accepted, ct);

        session.PhoneChannel.ReadTimeout = (int)Patience.TotalMilliseconds;

        // DeviceIdTap parses incoming bytes as EDGP frames until a MEDIA_HELLO switches it to raw passthrough.
        var mediaHello = FrameCodec.Encode(new MediaHello(ProtocolConstants.Version, 1));
        var sendHello = Task.Run(() => session.PhoneStream.Write(mediaHello, 0, mediaHello.Length), ct);
        var gotHello = new byte[mediaHello.Length];
        var readHello = Task.Run(() => session.HostLink.Input.ReadExactly(gotHello), ct);
        await Task.WhenAll(sendHello, readHello).WaitAsync(Patience, ct);
        Assert.Equal(mediaHello, gotHello);

        var phoneToLaptop = RandomNumberGenerator.GetBytes(64 * 1024);
        var laptopToPhone = RandomNumberGenerator.GetBytes(64 * 1024);

        var sendUp = Task.Run(() => session.PhoneStream.Write(phoneToLaptop, 0, phoneToLaptop.Length), ct);
        var gotUp = new byte[phoneToLaptop.Length];
        var readUp = Task.Run(() => session.HostLink.Input.ReadExactly(gotUp), ct);
        await Task.WhenAll(sendUp, readUp).WaitAsync(Patience, ct);
        Assert.Equal(phoneToLaptop, gotUp);

        var sendDown = Task.Run(() => session.HostLink.Output.Write(laptopToPhone, 0, laptopToPhone.Length), ct);
        var gotDown = new byte[laptopToPhone.Length];
        var readDown = Task.Run(() => session.PhoneStream.ReadExactly(gotDown), ct);
        await Task.WhenAll(sendDown, readDown).WaitAsync(Patience, ct);
        Assert.Equal(laptopToPhone, gotDown);
    }

    [Fact]
    public async Task RemovingPhoneNotifiesFakePhoneAndEndsChannel()
    {
        var serverUri = NeedsTheStack();
        var ct = TestContext.Current.CancellationToken;
        var accepted = Channel.CreateUnbounded<IPhoneLink>();

        using var host = CreateHost(serverUri, accepted);
        using var session = await EstablishSessionAsync(serverUri, host, accepted, ct);

        var channelEnded = Task.Run(() => WaitForChannelEnd(session.PhoneStream), ct);
        var removedMessage = session.Phone.WaitForRemovedAsync(ct);

        var current = store.Load();
        Assert.NotNull(current);
        Assert.True(store.Save(current with { Phones = [] }));
        host.Reconcile();

        await Task.WhenAll(channelEnded, removedMessage).WaitAsync(Patience, ct);
        var removed = await removedMessage;
        Assert.Equal(session.Phone.Dev, removed.Dev);
        Assert.True(await channelEnded);
    }

    private static Uri NeedsTheStack()
    {
        Assert.SkipUnless(
            Environment.GetEnvironmentVariable("EDGEPAD_RTC_TESTS") == "1",
            "The native library is not built here");
        var raw = Environment.GetEnvironmentVariable("EDGEPAD_SIGNAL_URL");
        Assert.SkipUnless(!string.IsNullOrWhiteSpace(raw), "EDGEPAD_SIGNAL_URL is not set");
        Assert.SkipUnless(Uri.TryCreate(raw, UriKind.Absolute, out var uri), "EDGEPAD_SIGNAL_URL is not a valid URI");
        return uri ?? throw new InvalidOperationException("EDGEPAD_SIGNAL_URL is invalid");
    }

    private RemoteHost CreateHost(Uri serverUri, Channel<IPhoneLink> accepted) => new(
        laptop,
        paired,
        store,
        laptopKey,
        serverUri,
        link => Assert.True(accepted.Writer.TryWrite(link)),
        () => false,
        IgnoreSeen,
        logs.Enqueue,
        (uri, accountId) => new RemoteSignal(uri, accountId, allowLoopback: true),
        stunUrl: "");

    private async Task<EstablishedSession> EstablishSessionAsync(
        Uri serverUri,
        RemoteHost host,
        Channel<IPhoneLink> accepted,
        CancellationToken ct)
    {
        var phonePairingKey = RandomNumberGenerator.GetBytes(32);
        var phoneDev = RemoteCrypto.NewId();
        FakePhone? phone = null;
        RtcPeer? phonePeer = null;
        RtcChannel? phoneChannel = null;
        Stream? phoneStream = null;
        IPhoneLink? hostLink = null;
        try
        {
            Assert.True(paired.Add(PhoneLink, phonePairingKey, "Phone"));
            host.Enable();
            await WaitUntilAsync(() => host.State == RemoteState.Online, ct);

            var created = store.Load();
            Assert.NotNull(created);
            var accountId = created.AccountId;
            var laptopDev = created.Dev;

            phone = new FakePhone(serverUri, accountId, phoneDev, phonePairingKey, laptopDev);
            var withPhone = created with
            {
                Phones = [new RemotePhone(PhoneLink, phoneDev, phone.PublicKey, Listed: false)],
            };
            Assert.True(store.Save(withPhone));
            host.Reconcile();

            await WaitUntilAsync(
                () => store.Load()?.Phones.Any(p => p.Dev == phoneDev && p.Listed) == true,
                ct);

            await phone.SignInAsync(ct);

            phonePeer = new RtcPeer();
            phoneChannel = phonePeer.Open("main");

            var np = Base64Url.EncodeToString(RandomNumberGenerator.GetBytes(16));
            var sid = RemoteCrypto.NewId();
            await phone.SendSealedAsync(sid, JsonSerializer.SerializeToUtf8Bytes(new { k = "hello", np }), ct);

            var ready = await phone.ReceiveSealedAsync(sid, ct);
            Assert.Equal("ready", ready.GetProperty("k").GetString());
            Assert.Equal(np, ready.GetProperty("np").GetString());
            var nl = ready.GetProperty("nl").GetString();
            Assert.NotNull(nl);

            var localPeer = phonePeer;
            var offerSdp = await Task.Run(() => localPeer.Offer(Patience), ct).WaitAsync(Patience, ct);
            await phone.SendSealedAsync(sid, JsonSerializer.SerializeToUtf8Bytes(new { k = "offer", np, nl, sdp = offerSdp }), ct);

            var answer = await phone.ReceiveSealedAsync(sid, ct);
            Assert.Equal("answer", answer.GetProperty("k").GetString());
            Assert.Equal(np, answer.GetProperty("np").GetString());
            Assert.Equal(nl, answer.GetProperty("nl").GetString());
            var answerSdp = answer.GetProperty("sdp").GetString();
            Assert.NotNull(answerSdp);

            phonePeer.AcceptAnswer(answerSdp);
            var localChannel = phoneChannel;
            Assert.True(await Task.Run(() => localChannel.WaitOpen(Patience), ct).WaitAsync(Patience, ct));

            var resumed = await Task.Run(() => LinkInitiator.Resume(localChannel, PhoneId, LaptopId, phonePairingKey), ct).WaitAsync(Patience, ct);
            phoneStream = resumed.Secure;
            Assert.NotNull(phoneStream);
            hostLink = await accepted.Reader.ReadAsync(ct).AsTask().WaitAsync(Patience, ct);
            Assert.Equal(PairedLinks.AddressOf(PhoneLink), hostLink.Address);
            Assert.Equal(LinkKind.Network, hostLink.Kind);

            return new EstablishedSession(phone, phonePeer, phoneChannel, phoneStream, hostLink);
        }
        catch
        {
            hostLink?.Close();
            phoneStream?.Dispose();
            phoneChannel?.Dispose();
            phonePeer?.Dispose();
            phone?.Dispose();
            throw;
        }
        finally
        {
            CryptographicOperations.ZeroMemory(phonePairingKey);
        }
    }

    private static void IgnoreSeen(string address)
    {
    }

    private static bool WaitForChannelEnd(Stream stream)
    {
        var buffer = new byte[256];
        try
        {
            while (stream.Read(buffer, 0, buffer.Length) > 0)
            {
            }

            return true;
        }
        catch (Exception e) when (e is EndOfStreamException or IOException or ObjectDisposedException)
        {
            return true;
        }
    }

    private static async Task WaitUntilAsync(Func<bool> condition, CancellationToken ct)
    {
        var deadline = Environment.TickCount64 + (long)Patience.TotalMilliseconds;
        while (!condition())
        {
            Assert.True(Environment.TickCount64 < deadline, "Waited too long");
            await Task.Delay(10, ct);
        }
    }

    private sealed class EstablishedSession(
        FakePhone phone,
        RtcPeer phonePeer,
        RtcChannel phoneChannel,
        Stream phoneStream,
        IPhoneLink hostLink) : IDisposable
    {
        public FakePhone Phone => phone;

        public RtcChannel PhoneChannel => phoneChannel;

        public Stream PhoneStream => phoneStream;

        public IPhoneLink HostLink => hostLink;

        public void Dispose()
        {
            hostLink.Close();
            phoneStream.Dispose();
            phoneChannel.Dispose();
            phonePeer.Dispose();
            phone.Dispose();
        }
    }

    private sealed class FakePhone : IDisposable
    {
        private readonly ClientWebSocket socket = new();
        private readonly TestDeviceKey deviceKey = new();
        private readonly byte[] receiveBuffer = new byte[RemoteSignal.MaxMessageBytes];
        private readonly Uri endpoint;
        private readonly string host;
        private readonly string accountId;
        private readonly string dev;
        private readonly byte[] pairingKey;
        private readonly string laptopDev;

        public FakePhone(Uri serverUri, string accountId, string dev, byte[] pairingKey, string laptopDev)
        {
            endpoint = new UriBuilder(serverUri) { Path = "/v1/a/" + accountId, Query = "", Fragment = "" }.Uri;
            host = serverUri.Authority;
            this.accountId = accountId;
            this.dev = dev;
            this.pairingKey = [.. pairingKey];
            this.laptopDev = laptopDev;
            PublicKey = Base64Url.EncodeToString(deviceKey.PublicKey);
            socket.Options.KeepAliveInterval = Timeout.InfiniteTimeSpan;
        }

        public string Dev => dev;

        public string PublicKey { get; }

        public async Task SignInAsync(CancellationToken ct)
        {
            using var limit = CancellationTokenSource.CreateLinkedTokenSource(ct);
            limit.CancelAfter(Patience);
            await socket.ConnectAsync(endpoint, limit.Token);

            var opening = await ReceiveEventAsync(limit.Token);
            var hello = Assert.IsType<SignalHello>(opening);
            var authText = RemoteCrypto.AuthText(host, accountId, dev, hello.Nonce);
            var sig = Base64Url.EncodeToString(deviceKey.Sign(authText));
            await SendJsonAsync(new { t = "auth", v = 1, dev, sig }, limit.Token);

            var reply = await ReceiveEventAsync(limit.Token);
            var ok = Assert.IsType<SignalOk>(reply);
            Assert.Contains(ok.Devices, d => d.Dev == laptopDev && d.Role == "laptop");
            Assert.Contains(ok.Devices, d => d.Dev == dev && d.Role == "phone");
        }

        public async Task SendSealedAsync(string sid, byte[] plainJson, CancellationToken ct)
        {
            var route = new SignalRoute(accountId, dev, laptopDev, sid);
            var body = RemoteCrypto.Seal(pairingKey, SignalDirection.PhoneToLaptop, route, plainJson);
            await SendJsonAsync(new { t = "msg", to = laptopDev, sid, body }, ct);
        }

        public async Task<JsonElement> ReceiveSealedAsync(string sid, CancellationToken ct)
        {
            using var limit = CancellationTokenSource.CreateLinkedTokenSource(ct);
            limit.CancelAfter(Patience);
            while (true)
            {
                var ev = await ReceiveEventAsync(limit.Token);
                Assert.NotNull(ev);
                if (ev is SignalErr err)
                {
                    Assert.Fail($"Signalling server error: {err.Code}");
                }

                if (ev is SignalMsg msg)
                {
                    Assert.Equal(laptopDev, msg.From);
                    Assert.Equal(sid, msg.Sid);
                    var route = new SignalRoute(accountId, laptopDev, dev, sid);
                    Assert.True(RemoteCrypto.TryOpen(pairingKey, SignalDirection.LaptopToPhone, route, msg.Body, out var plain));
                    using var doc = JsonDocument.Parse(plain);
                    return doc.RootElement.Clone();
                }
            }
        }

        public async Task<SignalRemoved> WaitForRemovedAsync(CancellationToken ct)
        {
            using var limit = CancellationTokenSource.CreateLinkedTokenSource(ct);
            limit.CancelAfter(Patience);
            while (true)
            {
                var ev = await ReceiveEventAsync(limit.Token);
                if (ev is SignalRemoved removed)
                {
                    return removed;
                }

                Assert.NotNull(ev);
                if (ev is SignalErr err)
                {
                    Assert.Fail($"Signalling server error: {err.Code}");
                }
            }
        }

        public void Dispose()
        {
            CryptographicOperations.ZeroMemory(pairingKey);
            socket.Abort();
            socket.Dispose();
            deviceKey.Dispose();
        }

        private async Task SendJsonAsync(object message, CancellationToken ct)
        {
            using var limit = CancellationTokenSource.CreateLinkedTokenSource(ct);
            limit.CancelAfter(Patience);
            var bytes = JsonSerializer.SerializeToUtf8Bytes(message);
            await socket.SendAsync(bytes, WebSocketMessageType.Text, endOfMessage: true, limit.Token);
        }

        private async Task<SignalEvent?> ReceiveEventAsync(CancellationToken ct)
        {
            while (true)
            {
                var total = 0;
                while (true)
                {
                    Assert.True(total < receiveBuffer.Length, "Signalling frame exceeded limit");
                    var result = await socket.ReceiveAsync(receiveBuffer.AsMemory(total), ct);
                    if (result.MessageType == WebSocketMessageType.Close)
                    {
                        return null;
                    }

                    Assert.Equal(WebSocketMessageType.Text, result.MessageType);
                    total += result.Count;
                    if (result.EndOfMessage)
                    {
                        break;
                    }
                }

                if (RemoteSignal.TryParse(receiveBuffer.AsSpan(0, total), out var ev) && ev is not null)
                {
                    return ev;
                }
            }
        }
    }

    private sealed class TestDeviceKey : IDeviceKey, IDisposable
    {
        private readonly ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);

        public TestDeviceKey()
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
}
