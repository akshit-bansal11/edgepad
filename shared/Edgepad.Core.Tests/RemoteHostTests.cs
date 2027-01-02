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
        var fakePeer = new FakePeer(() => Interlocked.Increment(ref answeredPeers));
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

    private void SeedPairedAndStored()
    {
        Assert.True(paired.Add(PhoneLink, PhoneKey, "Phone"));
        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [new RemotePhone(PhoneLink, PhoneDev, PhonePk, Listed: true)])));
    }

    private RemoteHost CreateHost(Uri uri, Func<long> clock, Func<string, IRemotePeer> makePeer) => new(
        laptop,
        paired,
        store,
        deviceKey,
        uri,
        _ => { },
        () => false,
        _ => { },
        logs.Enqueue,
        (serverUri, accountId) => new RemoteSignal(serverUri, accountId, allowLoopback: true),
        makePeer,
        clock,
        TimeSpan.FromMilliseconds(10),
        TimeSpan.FromMinutes(10));

    private static async Task AcceptAndSignInAsync(FakeSignalServer server, CancellationToken ct)
    {
        await server.AcceptAsync(ct);
        var nonce = Base64Url.EncodeToString(RandomNumberGenerator.GetBytes(32));
        await server.SendTextAsync(JsonSerializer.Serialize(new { t = "hello", v = 1, nonce }), ct);
        var auth = await server.ReceiveJsonAsync(ct);
        Assert.Equal("auth", auth.GetProperty("t").GetString());
        Assert.Equal(LaptopDev, auth.GetProperty("dev").GetString());
        await server.SendTextAsync(
            JsonSerializer.Serialize(new
            {
                t = "ok",
                devices = new object[]
                {
                    new { dev = LaptopDev, role = "laptop", added = 1, seen = 1, online = true },
                    new { dev = PhoneDev, role = "phone", added = 1, seen = 1, online = true },
                },
            }),
            ct);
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

    private static async Task Until(Func<bool> condition, CancellationToken ct)
    {
        var deadline = Environment.TickCount64 + (long)Patience.TotalMilliseconds;
        while (!condition())
        {
            Assert.True(Environment.TickCount64 < deadline, "Waited too long");
            await Task.Delay(10, ct);
        }
    }

    private sealed class FakePeer(Action onAnswer) : IRemotePeer
    {
        public bool Failed { get; private set; }

        public string Answer(string offer, TimeSpan timeout)
        {
            onAnswer();
            return AnswerSdp;
        }

        public RtcChannel? AcceptChannel(TimeSpan timeout)
        {
            Thread.Sleep(Math.Min((int)timeout.TotalMilliseconds, 50));
            return null;
        }

        public void Dispose() => Failed = true;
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
