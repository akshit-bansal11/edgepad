using System.Collections.Concurrent;
using System.Net;
using Edgepad.Net;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Pairing by QR code: the text the code carries, the vectors the Kotlin and Swift ports check themselves against
/// (protocol/qr-vectors.txt), and the laptop's side end to end, <see cref="LinkInitiator.QrPair"/> as the phone.
/// </summary>
public sealed class QrPairingTests : IDisposable
{
    private const string PhoneName = "Pixel";

    private static readonly byte[] PhoneId = [.. Enumerable.Range(0xA0, 16).Select(i => (byte)i)];
    private static readonly byte[] LaptopId = [.. Enumerable.Range(0x80, 16).Select(i => (byte)i)];
    private static readonly TimeSpan Wait = TimeSpan.FromSeconds(5);

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly LinkIdentity laptop = new(LaptopId, "Laptop");
    private readonly PairedLinks paired;
    private readonly TrustStore trust;
    private readonly PairingLimiter limiter = new(() => 0);
    private readonly NoPrompt prompt = new();
    private readonly ConcurrentQueue<string> logs = new();
    private readonly ConcurrentQueue<string?> spent = new();
    private readonly QrPairing qr;
    private DateTimeOffset now = new(2026, 12, 4, 12, 0, 0, TimeSpan.Zero);

    public QrPairingTests()
    {
        paired = new PairedLinks(Path.Combine(dir, "paired-links.txt"), protector: new FlipProtector());
        trust = new TrustStore(Path.Combine(dir, "trusted-phone.txt"));
        qr = new QrPairing(() => now) { Allowed = true };
        qr.Spent += spent.Enqueue;
    }

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    private static Dictionary<string, string> Fields(string line) =>
        line.Split(' ').Skip(1).Select(f => f.Split('=', 2)).ToDictionary(kv => kv[0], kv => kv[1]);

    private static Dictionary<string, string> Line(string file, string name) =>
        Fields(Fixtures.Lines(file).Single(l => l.StartsWith(name + " ", StringComparison.Ordinal)));

    private static byte[] Hex(string text) => Convert.FromHexString(text);

    [Fact]
    public void TheProofsAndKeysMatchTheSharedVectors()
    {
        var input = Line("link-vectors.txt", "PAIR_INPUT");
        var z = Hex(Line("link-vectors.txt", "PAIR")["z"]);
        var s = Hex(Line("qr-vectors.txt", "QR_INPUT")["s"]);
        var want = Line("qr-vectors.txt", "QR");

        var th = LinkCrypto.PairTranscript(
            Hex(input["phoneId"]), Hex(input["laptopId"]), Hex(input["nameP"]), Hex(input["nameL"]),
            Hex(input["pkP"]), Hex(input["nP"]), Hex(input["pkL"]), Hex(input["nL"]), LinkWire.ModeQrPair);
        var prk = LinkCrypto.PairPrk(th, z);

        Assert.Equal(want["th"], Convert.ToHexStringLower(th));
        Assert.Equal(want["proofP"], Convert.ToHexStringLower(LinkCrypto.QrPhoneProof(s, th)));
        Assert.Equal(want["proofL"], Convert.ToHexStringLower(LinkCrypto.QrLaptopProof(s, th)));
        Assert.Equal(want["prk"], Convert.ToHexStringLower(prk));
        Assert.Equal(want["pk"], Convert.ToHexStringLower(LinkCrypto.PairingKey(prk)));
    }

    [Fact]
    public void TheQrTextRoundTrips()
    {
        var want = Line("qr-vectors.txt", "QR_URI");
        var read = QrText.TryRead(want["uri"]);

        Assert.NotNull(read);
        Assert.Equal(want["id"], Convert.ToHexStringLower(read.LaptopId));
        Assert.Equal(want["s"], Convert.ToHexStringLower(read.Secret));
        Assert.Equal(want["port"], read.Port.ToString(System.Globalization.CultureInfo.InvariantCulture));
        Assert.Equal(want["hosts"], string.Join(',', read.Hosts.Select(h => h.ToString())));
        Assert.Equal(want["name"], read.Name);

        var written = new QrText(Hex(want["id"]), Hex(want["s"]), 47321, [.. want["hosts"].Split(',').Select(IPAddress.Parse)], want["name"]).Write();
        Assert.Equal(want["uri"], written);
    }

    [Fact]
    public void TextOutOfShapeIsRefused()
    {
        var bad = Fixtures.Lines("qr-vectors.txt").Where(l => l.StartsWith("QR_BAD ", StringComparison.Ordinal)).ToList();

        Assert.NotEmpty(bad);
        Assert.All(bad, line => Assert.Null(QrText.TryRead(Fields(line)["uri"])));
    }

    private Task<LinkResult?> Laptop(Stream end) => Task.Run(
        () =>
        {
            LinkResult? result = null;
            try
            {
                result = LinkResponder.Accept(end, laptop, paired, limiter, prompt, trust, logs.Enqueue, end.Dispose, CancellationToken.None, Wait, Wait, qr: qr);
                return result;
            }
            finally
            {
                if (result is null)
                {
                    end.Dispose();
                }
            }
        },
        TestContext.Current.CancellationToken);

    private async Task<(Initiated Phone, LinkResult? Laptop)> ScanAsync(byte[] secret, byte[]? laptopId = null, Func<byte[], byte[]>? proofFor = null)
    {
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        var phone = LinkInitiator.QrPair(phoneEnd, PhoneId, PhoneName, laptopId ?? LaptopId, secret, proofFor);
        if (phone.Secure is null)
        {
            phoneEnd.Dispose();
        }

        try
        {
            return (phone, await laptopSide);
        }
        catch (IOException)
        {
            // The phone walked away mid-handshake: the laptop's read ended under it, and it kept nothing.
            return (phone, null);
        }
    }

    private void AssertNotPaired()
    {
        Assert.False(paired.TryGet(Convert.ToHexStringLower(PhoneId), out _, out _, out _));
        Assert.Empty(trust.TrustedPhones);
    }

    [Fact]
    public async Task APlayerTwoQrPairingNeverTakesATrustedPhonesId()
    {
        var (owners, result) = await ScanAsync(qr.Issue());
        Assert.NotNull(result);
        var file = Path.Combine(dir, "trusted-phone.txt");
        var before = File.ReadAllBytes(file);

        var (phone, refused) = await ScanAsync(qr.Issue(playerTwoOnly: true));

        // The phone was given nothing to keep a key on, and the one it has still resumes.
        Assert.Null(refused);
        Assert.Null(phone.Secure);
        Assert.True(paired.TryGet(Convert.ToHexStringLower(PhoneId), out var key, out _, out _));
        Assert.Equal(owners.PairingKey, key);
        Assert.Equal(before, File.ReadAllBytes(file));

        var (againEnd, resumeEnd) = Duplex.Create();
        var resumeSide = Laptop(resumeEnd);
        var again = LinkInitiator.Resume(againEnd, PhoneId, LaptopId, owners.PairingKey);
        Assert.NotNull(again.Secure);
        Assert.NotNull(await resumeSide);
    }

    [Fact]
    public async Task AQrPairingShownAsFullControlLetsAMarkedPhoneInAsTheMainPhone()
    {
        var address = LinkResponder.AddressOf(PhoneId);
        Assert.True(trust.Grant(address, playerTwoOnly: true));

        var (_, result) = await ScanAsync(qr.Issue(promised: trust.Restrictions));

        Assert.NotNull(result);
        var rules = Admission<object>.For(trust, () => false, _ => { });
        var session = new object();
        Assert.True(rules.AddCandidate(session, address));
        Assert.True(rules.Admit(session, out _, out _));
        Assert.False(rules.IsGuest(session));
    }

    [Fact]
    public async Task APlayerTwoPairingWinsOverAnOlderFullControlCode()
    {
        var address = LinkResponder.AddressOf(PhoneId);
        var secret = qr.Issue(promised: trust.Restrictions);
        Assert.True(trust.Grant(address, playerTwoOnly: true));

        var (_, result) = await ScanAsync(secret);

        Assert.Null(result);
        Assert.True(trust.IsPlayerTwoOnly(address));
    }

    [Fact]
    public async Task AScannedCodePairsWithoutTypingAndIsSpent()
    {
        var secret = qr.Issue();

        var (phone, result) = await ScanAsync(secret);

        Assert.NotNull(phone.Secure);
        Assert.NotNull(result);
        Assert.True(result.JustPaired);
        Assert.True(paired.TryGet(Convert.ToHexStringLower(PhoneId), out var key, out _, out _));
        Assert.Equal(phone.PairingKey, key);
        Assert.Single(trust.TrustedPhones);
        Assert.Equal(0, prompt.Shown);
        Assert.False(qr.Showing);
        Assert.Equal(PhoneName, Assert.Single(spent));

        phone.Secure.Write([7]);
        phone.Secure.Flush();
        Assert.Equal(7, result.Secure.ReadByte());

        // Nothing secret is logged: neither the secret nor the code text that carries it.
        var text = new QrText(LaptopId, secret, 47321, [IPAddress.Loopback], "Laptop").Write();
        Assert.DoesNotContain(logs, l => l.Contains(Convert.ToHexStringLower(secret), StringComparison.Ordinal) || l.Contains(text[QrText.Prefix.Length..], StringComparison.Ordinal));
    }

    [Fact]
    public async Task ACodeIsGoodOnce()
    {
        var secret = qr.Issue();
        var (first, _) = await ScanAsync(secret);
        Assert.NotNull(first.Secure);

        var (again, result) = await ScanAsync(secret);

        Assert.Equal(LinkWire.StatusQrGone, again.Status);
        Assert.Null(result);
    }

    [Fact]
    public async Task ACodeRunsOutAfterTwoMinutes()
    {
        var secret = qr.Issue();
        now += QrPairing.Lifetime;

        var (phone, result) = await ScanAsync(secret);

        Assert.Equal(LinkWire.StatusQrGone, phone.Status);
        Assert.Null(result);
        AssertNotPaired();
    }

    [Fact]
    public async Task ANewCodeKillsTheOldOne()
    {
        var old = qr.Issue();
        _ = qr.Issue();

        var (phone, result) = await ScanAsync(old);

        Assert.Null(phone.Secure);
        Assert.Null(result);
        AssertNotPaired();
    }

    [Fact]
    public async Task ALaptopWithAnotherIdIsLeftBeforeThePhoneRevealsAnything()
    {
        var secret = qr.Issue();

        var (phone, result) = await ScanAsync(secret, laptopId: [.. Enumerable.Repeat((byte)1, 16)]);

        Assert.Equal(LinkWire.StatusOk, phone.Status);
        Assert.Null(phone.Secure);
        Assert.Null(result);
        AssertNotPaired();
    }

    [Fact]
    public async Task AProofForAnotherConnectionIsRefusedAndLeavesTheCodeShowing()
    {
        var secret = qr.Issue();

        // The right secret over another transcript: what a relay replaying one connection's proof on another has.
        var (phone, result) = await ScanAsync(secret, proofFor: th => LinkCrypto.QrPhoneProof(secret, LinkCrypto.Hash(th)));

        Assert.Null(phone.Secure);
        Assert.Null(result);
        AssertNotPaired();
        Assert.True(qr.Showing);
        Assert.Empty(spent);
    }

    [Fact]
    public async Task AProofOfTheWrongLengthIsRefusedAndLeavesTheCodeShowing()
    {
        var secret = qr.Issue();

        var (phone, result) = await ScanAsync(secret, proofFor: _ => new byte[16]);

        Assert.Null(phone.Secure);
        Assert.Null(result);
        AssertNotPaired();
        Assert.True(qr.Showing);
        Assert.Empty(spent);
    }

    [Fact]
    public async Task AWrongProofCannotTakeTheCodeFromTheOwnersPhone()
    {
        var secret = qr.Issue();

        // Anyone on the network can run the exchange and send a bad proof; the owner's scan still pairs after it.
        var (intruder, _) = await ScanAsync(secret, proofFor: _ => new byte[32]);
        var (owner, result) = await ScanAsync(secret);

        Assert.Null(intruder.Secure);
        Assert.NotNull(owner.Secure);
        Assert.NotNull(result);
        Assert.True(result.JustPaired);
        Assert.False(qr.Showing);
        Assert.Equal(PhoneName, Assert.Single(spent));
    }

    [Fact]
    public void QrPairingIsOffUntilTurnedOn()
    {
        Assert.False(new QrPairing().Allowed);
        Assert.False(QrSetting.In(dir).Enabled);
    }

    [Fact]
    public void TheQrSettingIsRememberedAndOffAgain()
    {
        var setting = QrSetting.In(dir);
        Assert.True(setting.Set(true));
        Assert.True(QrSetting.In(dir).Enabled);

        Assert.True(setting.Set(false));
        Assert.False(QrSetting.In(dir).Enabled);
    }

    [Fact]
    public async Task AQrPairingWhileQrIsOffIsRefusedEvenWithACodeShowing()
    {
        var secret = qr.Issue();
        qr.Allowed = false;

        var (phone, result) = await ScanAsync(secret);

        Assert.Equal(LinkWire.StatusQrGone, phone.Status);
        Assert.Null(result);
        AssertNotPaired();
        Assert.Contains(logs, l => l.Contains("pairing with a QR code is off", StringComparison.Ordinal));

        // Turning it back on does not bring the old code back.
        qr.Allowed = true;
        Assert.False(qr.Showing);
    }

    [Fact]
    public async Task AQrPairingWithNoCodeShowingIsRefused()
    {
        var (phone, result) = await ScanAsync(new byte[QrPairing.SecretLength]);

        Assert.Equal(LinkWire.StatusQrGone, phone.Status);
        Assert.Null(result);
        AssertNotPaired();
    }

    /// <summary>A QR pairing never asks the owner to type anything.</summary>
    private sealed class NoPrompt : IPairingPrompt
    {
        public int Shown { get; private set; }

        public IPairingQuestion Show(string phoneName, Action<string> onTyped, Action onOwnerCancelled)
        {
            Shown++;
            onOwnerCancelled();
            return new Question();
        }

        private sealed class Question : IPairingQuestion
        {
            public void Matched()
            {
            }

            public void Mismatched()
            {
            }

            public void Finished(bool paired)
            {
            }

            public void Dispose()
            {
            }
        }
    }

    private sealed class FlipProtector : IKeyProtector
    {
        public string Scheme => "flip";

        public byte[]? Protect(byte[] key) => [.. key.Select(b => (byte)~b)];

        public byte[]? Unprotect(byte[] stored) => [.. stored.Select(b => (byte)~b)];
    }
}
