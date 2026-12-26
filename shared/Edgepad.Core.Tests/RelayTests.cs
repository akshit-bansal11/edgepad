using System.Collections.Concurrent;
using System.Text;
using System.Threading.Channels;
using Edgepad.Net;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class RelayTests : IDisposable
{
    private const string Key = "abcdefghijklmnopqrstuvwxyz012345";
    private const string Url = "https://relay.example.com/" + Key;

    private static readonly TimeSpan Patience = TimeSpan.FromSeconds(10);
    private static readonly byte[] LaptopId = [.. Enumerable.Range(0x80, 16).Select(i => (byte)i)];
    private static readonly byte[] PhoneId = [.. Enumerable.Range(0xA0, 16).Select(i => (byte)i)];
    private static readonly byte[] OtherId = [.. Enumerable.Range(0xC0, 16).Select(i => (byte)i)];
    private static readonly byte[] PhoneKey = [.. Enumerable.Range(0, 32).Select(i => (byte)i)];
    private static readonly byte[] OtherKey = [.. Enumerable.Range(32, 32).Select(i => (byte)i)];

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly LinkIdentity laptop = new(LaptopId, "Laptop");
    private readonly PairedLinks paired;
    private readonly ConcurrentQueue<string> logs = new();
    private readonly Channel<Dialled> dials = Channel.CreateUnbounded<Dialled>();
    private readonly Channel<IPhoneLink> accepted = Channel.CreateUnbounded<IPhoneLink>();
    private volatile bool refusing;
    private int dialled;

    public RelayTests() => paired = new PairedLinks(Path.Combine(dir, "paired-links.txt"));

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void TheIdAndTokenMatchTheSharedVector()
    {
        var parts = Fixtures.Lines("relay-vectors.txt").Single(line => line.StartsWith("KEYS ", StringComparison.Ordinal)).Split(' ');
        var key = Convert.FromHexString(parts[1]);

        Assert.Equal(parts[2], RelayKeys.Id(key));
        Assert.Equal(parts[3], RelayKeys.Token(key));
    }

    [Fact]
    public void OnlyAnHttpsAddressWithAKeyIsTaken()
    {
        foreach (var parts in Fixtures.Lines("relay-vectors.txt").Select(line => line.Split(' ')))
        {
            if (parts[0] == "ADDRESS")
            {
                var address = RelayAddress.Parse(parts[1]);
                Assert.NotNull(address);
                Assert.Equal(parts[2], address.Host);
                Assert.Equal(int.Parse(parts[3], System.Globalization.CultureInfo.InvariantCulture), address.Port);
            }
            else if (parts[0] == "REJECT")
            {
                Assert.Null(RelayAddress.Parse(parts[1]));
            }
        }

        Assert.Null(RelayAddress.Parse(Url + "\n"));
    }

    [Fact]
    public void TheCertificateIsCheckedAgainstTheHostByThePlatform()
    {
        var options = RelayClient.TlsOptions(RelayAddress.Parse(Url)!);

        Assert.Equal("relay.example.com", options.TargetHost);
        Assert.Null(options.RemoteCertificateValidationCallback);
        Assert.Null(options.ApplicationProtocols);
    }

    [Fact]
    public void TheSavedAddressIsProtectedAndEmptyIsOff()
    {
        var setting = RelaySetting.In(dir, new FlipProtector());
        Assert.Null(setting.Load());

        Assert.True(setting.Save(RelayAddress.Parse(Url)));
        Assert.Equal(Url, setting.Load()?.Text);
        Assert.DoesNotContain(Key, Encoding.ASCII.GetString(Convert.FromBase64String(File.ReadAllText(Path.Combine(dir, RelaySetting.FileName)))), StringComparison.Ordinal);

        Assert.True(setting.Save(null));
        Assert.Null(setting.Load());
        Assert.False(File.Exists(Path.Combine(dir, RelaySetting.FileName)));
    }

    [Theory]
    [InlineData(0)]
    [InlineData(1)]
    [InlineData(3)]
    public async Task FromTheRelayOnlyAResumeIsAnswered(int mode)
    {
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var answer = Task.Run(() => LinkResponder.AcceptResume(laptopEnd, laptop, paired, LinkResponder.AddressOf(PhoneId), logs.Enqueue, laptopEnd.Dispose), TestContext.Current.CancellationToken);

        // INFO, PAIR and QR PAIR.
        byte[] body = mode switch
        {
            0 => [.. "EDGL"u8, 1, 0],
            1 => LinkWire.EncodePairRequest(PhoneId, "P", new byte[32]),
            _ => LinkWire.EncodeQrPairRequest(PhoneId, "P", new byte[32]),
        };
        LinkWire.Write(phoneEnd, body);

        Assert.Equal(LinkWire.Status(LinkWire.StatusUnsupported), LinkWire.Read(phoneEnd));
        Assert.Null(await answer);
        Assert.Empty(paired.List());
    }

    [Fact]
    public async Task WithNoAddressNothingIsEverDialled()
    {
        Pair(PhoneId, PhoneKey);
        using var host = Host();
        paired.Changed = host.Reconcile;

        host.Use(null);
        Pair(OtherId, OtherKey);
        host.Restart();
        await Task.Delay(100, TestContext.Current.CancellationToken);

        Assert.Equal(0, dialled);
        Assert.Equal("", host.AddressText);
    }

    [Fact]
    public async Task WhileTheOwnerHoldsPhonesOffNothingIsDialled()
    {
        Pair(PhoneId, PhoneKey);
        refusing = true;
        using var host = Host();

        host.Use(RelayAddress.Parse(Url));
        await Task.Delay(100, TestContext.Current.CancellationToken);

        Assert.Equal(0, dialled);
    }

    [Fact]
    public async Task APairedPhoneThatResumesIsHandedOnAndItsOtherSocketsAreWaitedFor()
    {
        Pair(PhoneId, PhoneKey);
        using var host = Host();
        host.Use(RelayAddress.Parse(Url));

        var main = await Dial();
        var request = await Join(main);
        Assert.StartsWith($"GET /{Key}/v1/wait HTTP/1.1\r\nHost: relay.example.com\r\n", request, StringComparison.Ordinal);
        Assert.Contains($"Edgepad-Id: {RelayKeys.Id(PhoneKey)}\r\nEdgepad-Token: {RelayKeys.Token(PhoneKey)}\r\nEdgepad-Kind: main\r\n", request, StringComparison.Ordinal);
        var phone = await Task.Run(() => LinkInitiator.Resume(main.Relay, PhoneId, LaptopId, PhoneKey), TestContext.Current.CancellationToken);

        var link = await Accepted();
        Assert.NotNull(phone.Secure);
        Assert.Equal(LinkResponder.AddressOf(PhoneId), link.Address);
        Assert.Equal(LinkKind.Network, link.Kind);
        Assert.True(Assert.IsType<RelayLink>(link).Remote);

        // Main again, for a reconnect, and bulk and media while this one lives.
        var waits = new List<Dialled>();
        var kinds = new List<string>();
        for (var i = 0; i < 3; i++)
        {
            var next = await Dial();
            waits.Add(next);
            kinds.Add((await ReadRequest(next)).Split("Edgepad-Kind: ")[1].Split('\r')[0]);
        }

        Assert.Equal(["bulk", "main", "media"], kinds.Order());

        // The session ends: its transfer and media waits end with it, the main one stays.
        link.Close();
        await Until(() => waits.Where((_, i) => kinds[i] != "main").All(wait => wait.Aborted));
        Assert.False(waits[kinds.IndexOf("main")].Aborted);
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public async Task ForgettingThePhoneOrClearingTheAddressEndsItsWaitsAndLinks(bool forget)
    {
        Pair(PhoneId, PhoneKey);
        using var host = Host();
        paired.Changed = host.Reconcile;
        host.Use(RelayAddress.Parse(Url));
        var main = await Dial();
        _ = await Join(main);
        _ = await Task.Run(() => LinkInitiator.Resume(main.Relay, PhoneId, LaptopId, PhoneKey), TestContext.Current.CancellationToken);
        _ = await Accepted();
        Dialled[] waits = [await Dial(), await Dial(), await Dial()];

        if (forget)
        {
            Assert.True(paired.ForgetOne(Convert.ToHexStringLower(PhoneId)));
        }
        else
        {
            host.Use(null);
        }

        await Until(() => main.Aborted && waits.All(wait => wait.Aborted));
        var after = dialled;
        await Task.Delay(100, TestContext.Current.CancellationToken);
        Assert.Equal(after, dialled);
    }

    [Fact]
    public async Task AnotherPairingsResumeOnThisWaitIsDropped()
    {
        Pair(PhoneId, PhoneKey);
        using var host = Host();
        host.Use(RelayAddress.Parse(Url));
        var main = await Dial();
        _ = await Join(main);

        // Paired only now, with no one told, so it has no wait of its own.
        Pair(OtherId, OtherKey);
        // Not so much as a reply: the phone reads the end of the connection, not a status.
        await Assert.ThrowsAnyAsync<IOException>(() => Task.Run(() => LinkInitiator.Resume(main.Relay, OtherId, LaptopId, OtherKey), TestContext.Current.CancellationToken));

        await Until(() => main.Aborted);
        Assert.False(accepted.Reader.TryRead(out _));
    }

    [Fact]
    public async Task ARelayThatExpiresAWaitAtOnceIsRedialledEverMoreSlowly()
    {
        Pair(PhoneId, PhoneKey);
        using var host = Host();
        host.Use(RelayAddress.Parse(Url));

        var answered = 0;
        using var stop = CancellationTokenSource.CreateLinkedTokenSource(TestContext.Current.CancellationToken);
        stop.CancelAfter(TimeSpan.FromMilliseconds(500));
        try
        {
            while (true)
            {
                var next = await dials.Reader.ReadAsync(stop.Token);
                _ = await ReadRequest(next);
                next.Relay.Write("HTTP/1.1 408 Request Timeout\r\n\r\n"u8);
                answered++;
            }
        }
        catch (OperationCanceledException)
        {
            // Half a second of answers.
        }

        // 10, 20, 40, 80, 160 and 320 ms apart: no more than a handful, where no back-off would be hundreds.
        Assert.InRange(answered, 1, 8);
    }

    [Fact]
    public async Task AStoppedPhoneIsNotWaitedForAgainUntilTheAddressIsSaved()
    {
        Pair(PhoneId, PhoneKey);
        using var host = Host();
        var news = new ConcurrentQueue<string?>();
        host.Away = (_, name) => news.Enqueue(name);
        host.Use(RelayAddress.Parse(Url));
        var main = await Dial();
        _ = await Join(main);
        _ = await Task.Run(() => LinkInitiator.Resume(main.Relay, PhoneId, LaptopId, PhoneKey), TestContext.Current.CancellationToken);
        _ = await Accepted();
        Dialled[] waits = [await Dial(), await Dial(), await Dial()];

        host.Refuse(Convert.ToHexStringLower(PhoneId));

        await Until(() => main.Aborted && waits.All(wait => wait.Aborted));
        Assert.Equal(["Phone", null], news);

        // A wake and a change to the pairings bring nothing back.
        var after = dialled;
        host.Restart();
        host.Reconcile();
        await Task.Delay(100, TestContext.Current.CancellationToken);
        Assert.Equal(after, dialled);

        host.Use(RelayAddress.Parse(Url));
        _ = await Dial();
    }

    [Fact]
    public async Task TheLastAddressAskedForIsTheOneLeft()
    {
        using var host = Host();
        using var held = new ManualResetEventSlim();

        var first = host.Change(() => held.Wait(Patience), RelayAddress.Parse(Url));
        var second = host.Change(() => { }, null);
        // The caller was not held up, and the second change waits for the first.
        Assert.False(first.IsCompleted);
        Assert.False(second.IsCompleted);
        held.Set();
        await second.WaitAsync(Patience, TestContext.Current.CancellationToken);

        Assert.Equal("", host.AddressText);
    }

    [Fact]
    public async Task NothingSecretIsLogged()
    {
        Pair(PhoneId, PhoneKey);
        using var host = new RelayHost(laptop, paired, _ => { }, () => false, _ => { }, logs.Enqueue,
            (_, _) => throw new IOException("No such host: relay.example.com/" + Key), TimeSpan.FromMilliseconds(10));

        host.Use(RelayAddress.Parse(Url));
        await Until(() => !logs.IsEmpty);
        await Task.Delay(100, TestContext.Current.CancellationToken);

        var line = Assert.Single(logs);
        string[] secrets = [Key, "example.com", RelayKeys.Id(PhoneKey), RelayKeys.Token(PhoneKey)];
        foreach (var secret in secrets)
        {
            Assert.DoesNotContain(secret, line, StringComparison.Ordinal);
        }
    }

    [Fact]
    public void TheSessionsOwnSilenceLimitsAreWellInsideTheRelays()
    {
        // The relay cuts a joined pair with nothing passing for two minutes; a live link is never quiet that long.
        Assert.True(SilenceWatch.PhoneSilence < TimeSpan.FromMinutes(2));
        Assert.True(Handshake.BulkSilenceLimit < TimeSpan.FromMinutes(2));
    }

    private void Pair(byte[] id, byte[] key) => Assert.True(paired.Add(Convert.ToHexStringLower(id), key, "Phone"));

    private RelayHost Host() => new(
        laptop,
        paired,
        link => Assert.True(accepted.Writer.TryWrite(link)),
        () => refusing,
        _ => { },
        logs.Enqueue,
        (_, _) =>
        {
            Interlocked.Increment(ref dialled);
            var (relay, laptopEnd) = Duplex.Create();
            var made = new Dialled(relay);
            Assert.True(dials.Writer.TryWrite(made));
            return Task.FromResult(new RelayPipe(laptopEnd, () =>
            {
                made.Aborted = true;
                laptopEnd.Dispose();
            }));
        },
        TimeSpan.FromMilliseconds(10));

    private async Task<Dialled> Dial() => await dials.Reader.ReadAsync(TestContext.Current.CancellationToken).AsTask().WaitAsync(Patience, TestContext.Current.CancellationToken);

    private async Task<IPhoneLink> Accepted() => await accepted.Reader.ReadAsync(TestContext.Current.CancellationToken).AsTask().WaitAsync(Patience, TestContext.Current.CancellationToken);

    private static Task<string> ReadRequest(Dialled dialledTo) => Task.Run(
        () =>
        {
            var head = new StringBuilder();
            while (!head.ToString().EndsWith("\r\n\r\n", StringComparison.Ordinal))
            {
                var next = dialledTo.Relay.ReadByte();
                Assert.NotEqual(-1, next);
                head.Append((char)next);
            }

            return head.ToString();
        },
        TestContext.Current.CancellationToken);

    /// <summary>The relay's half of a join: reads the wait, answers 101 and sends its byte.</summary>
    private static async Task<string> Join(Dialled dialledTo)
    {
        var request = await ReadRequest(dialledTo);
        dialledTo.Relay.Write("HTTP/1.1 101 Switching Protocols\r\nConnection: Upgrade\r\n\r\n\u0001"u8);
        return request;
    }

    private static async Task Until(Func<bool> done)
    {
        var deadline = Environment.TickCount64 + (long)Patience.TotalMilliseconds;
        while (!done())
        {
            Assert.True(Environment.TickCount64 < deadline, "Waited too long");
            await Task.Delay(10, TestContext.Current.CancellationToken);
        }
    }

    private sealed class Dialled(Stream relay)
    {
        private volatile bool aborted;

        public Stream Relay => relay;

        public bool Aborted
        {
            get => aborted;
            set => aborted = value;
        }
    }

    private sealed class FlipProtector : IKeyProtector
    {
        public string Scheme => "flip";

        public byte[]? Protect(byte[] key) => [.. key.Select(b => (byte)~b)];

        public byte[]? Unprotect(byte[] stored) => [.. stored.Select(b => (byte)~b)];
    }
}
