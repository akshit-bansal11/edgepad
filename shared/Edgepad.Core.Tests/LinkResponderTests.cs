using System.Collections.Concurrent;
using System.Net;
using System.Security.Cryptography;
using System.Threading.Channels;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// EDGL1 end to end: <see cref="LinkInitiator"/> as the phone on the test's thread, <see cref="LinkResponder"/> as the
/// laptop on another, joined by an in-memory <see cref="Duplex"/>. The owner at the laptop is <see cref="Owner"/>: it
/// types whatever the test says, given the code the phone showed, or cancels, or never answers.
/// </summary>
public sealed class LinkResponderTests : IDisposable
{
    private const string PhoneName = "Pixel";

    // a0a1a2...: a letter after every digit, so no six-digit code can turn up inside a logged address by chance.
    private static readonly byte[] PhoneId = [.. Enumerable.Range(0xA0, 16).Select(i => (byte)i)];
    private static readonly byte[] LaptopId = [.. Enumerable.Range(0x80, 16).Select(i => (byte)i)];
    private static readonly string Address = "link:" + Convert.ToHexStringLower(PhoneId);

    // Long enough for a busy CI runner, short enough that a test waiting on one is still quick.
    private static readonly TimeSpan MessageWait = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan NoAnswerWait = TimeSpan.FromMilliseconds(300);

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly LinkIdentity laptop = new(LaptopId, "Laptop");
    private readonly LockableProtector protector = new();
    private readonly PairedLinks paired;
    private readonly TrustStore trust;
    private readonly PairingLimiter limiter;
    private readonly Owner owner = new();
    private readonly ConcurrentQueue<string> logs = new();
    private readonly ConcurrentQueue<string> codesShown = new();
    private readonly CancellationTokenSource ended = new();

    // Milliseconds on the limiter's clock, moved by hand.
    private long time;

    public LinkResponderTests()
    {
        paired = new PairedLinks(Path.Combine(dir, "paired-links.txt"), protector: protector);
        trust = new TrustStore(Path.Combine(dir, "trusted-phone.txt"));
        limiter = new PairingLimiter(() => time);
    }

    /// <summary>The laptop, accepting on <paramref name="end"/>; when it gives no link it closes the end, as the listener will.</summary>
    private Task<LinkResult?> Laptop(Stream end, TimeSpan? ownerWait = null, bool refusing = false, IPAddress? remote = null, TimeSpan? messageWait = null, Func<bool>? peerGone = null) => Task.Run(
        () =>
        {
            LinkResult? result = null;
            try
            {
                result = LinkResponder.Accept(end, laptop, paired, limiter, owner, trust, logs.Enqueue, end.Dispose, ended.Token, messageWait ?? MessageWait, ownerWait ?? MessageWait, () => refusing, remote, peerGone);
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

    private void ShowOnPhone(string code)
    {
        codesShown.Enqueue(code);
        owner.PhoneShows(code);
    }

    private static string NotThe(string code) => code == "000000" ? "000001" : "000000";

    /// <summary>A whole pairing, the owner typing the phone's code; returns the phone's side.</summary>
    private async Task<(Initiated Phone, LinkResult Laptop)> PairAsync()
    {
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        var phone = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);
        var result = await laptopSide;
        Assert.NotNull(result);
        return (phone, result);
    }

    private static void AssertTheyTalk(Stream phone, Stream laptop)
    {
        byte[] sent = [7, 8, 9];
        phone.Write(sent);
        phone.Flush();
        var got = new byte[3];
        laptop.ReadExactly(got);
        Assert.Equal(sent, got);

        laptop.WriteByte(42);
        Assert.Equal(42, phone.ReadByte());
    }

    private void AssertNotPaired()
    {
        Assert.False(paired.TryGet(Convert.ToHexStringLower(PhoneId), out _, out _));
        Assert.Empty(trust.TrustedPhones);
    }

    [Fact]
    public async Task InfoSaysWhoTheLaptopIsAndCloses()
    {
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        var info = LinkInitiator.Info(phoneEnd);

        Assert.Null(await laptopSide);
        Assert.Equal(LaptopId, info.LaptopId);
        Assert.Equal(ProtocolConstants.Version, info.ProtocolVersion);
        Assert.Equal("Laptop", info.Name);
        Assert.Equal(0, owner.Shown);
    }

    [Fact]
    public async Task AnotherLinkVersionIsToldSoAndClosed()
    {
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        LinkWire.Write(phoneEnd, [.. "EDGL"u8, 2, LinkWire.ModePair]);

        Assert.Equal(LinkWire.Status(LinkWire.StatusUnsupported), LinkWire.Read(phoneEnd));
        Assert.Null(await laptopSide);
    }

    [Fact]
    public async Task ThePhonesCodeTypedOnTheLaptopPairsAndTrustsIt()
    {
        var (phone, result) = await PairAsync();

        Assert.NotNull(phone.Secure);
        Assert.True(result.JustPaired);
        Assert.Equal(Address, result.Address);
        Assert.Equal(PhoneName, result.PhoneName);
        Assert.Equal(PhoneName, owner.LastPhoneName);
        Assert.Equal(1, owner.Withdrawn);
        Assert.Equal(["matched", "finished:True"], owner.Told);
        AssertTheyTalk(phone.Secure, result.Secure);

        Assert.True(paired.TryGet(Convert.ToHexStringLower(PhoneId), out var key, out _));
        Assert.Equal(phone.PairingKey, key);
        Assert.True(trust.Admit(Address, () => throw new InvalidOperationException("a paired phone was asked about")));
    }

    [Fact]
    public async Task APlayerTwoCodePairingNeverTakesATrustedPhonesId()
    {
        var (owners, _) = await PairAsync();
        var file = Path.Combine(dir, "trusted-phone.txt");
        var before = File.ReadAllBytes(file);
        trust.JoinsAsPlayerTwo = _ => true;

        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        var refused = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);

        // The phone was given nothing to keep a key on, and the one it has still resumes.
        Assert.Null(await laptopSide);
        Assert.Null(refused.Secure);
        Assert.Contains("refused", owner.Told);
        Assert.True(paired.TryGet(Convert.ToHexStringLower(PhoneId), out var key, out _));
        Assert.Equal(owners.PairingKey, key);
        Assert.Equal(before, File.ReadAllBytes(file));

        var (againEnd, resumeEnd) = Duplex.Create();
        var resumeSide = Laptop(resumeEnd);
        var again = LinkInitiator.Resume(againEnd, PhoneId, LaptopId, owners.PairingKey);
        Assert.NotNull(again.Secure);
        Assert.NotNull(await resumeSide);
    }

    [Fact]
    public async Task ATypedCodePairingLeavesAMarkedPhonePlayerTwo()
    {
        Assert.True(trust.Grant(Address, playerTwoOnly: true));

        _ = await PairAsync();

        Assert.True(trust.IsPlayerTwoOnly(Address));
        var rules = Admission<object>.For(trust, () => false, _ => { });
        var session = new object();
        Assert.True(rules.AddCandidate(session, Address));
        Assert.False(rules.Admit(session, out _, out _));
    }

    [Fact]
    public async Task AMarkSetWhileThePhoneIsPairingWinsOverThePairing()
    {
        Assert.True(trust.Grant(Address));
        owner.Types = code =>
        {
            Assert.True(trust.SetPlayerTwoOnly(Address, true));
            return code;
        };
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        _ = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);

        Assert.Null(await laptopSide);
        Assert.True(trust.IsPlayerTwoOnly(Address));
    }

    [Fact]
    public async Task AFailedPlayerTwoPairingReleasesTheAddress()
    {
        trust.JoinsAsPlayerTwo = _ => true;
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        _ = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone, confirmationFor: tag => tag[..5]);

        Assert.Null(await laptopSide);
        Assert.True(trust.Grant(Address));
    }

    [Fact]
    public async Task AWrongCodeIsRefusedCountedAndNeverConfirmed()
    {
        owner.Types = NotThe;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        var phone = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);

        Assert.Null(await laptopSide);
        Assert.Null(phone.Secure);
        AssertNotPaired();
        Assert.Contains(logs, line => line.Contains("not the one that phone shows", StringComparison.Ordinal));
        Assert.Equal(["mismatched"], owner.Told);

        // It counted: four more and pairing is locked.
        for (var i = 0; i < 4; i++)
        {
            (phoneEnd, laptopEnd) = Duplex.Create();
            laptopSide = Laptop(laptopEnd);
            LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);
            await laptopSide;
        }

        (phoneEnd, laptopEnd) = Duplex.Create();
        laptopSide = Laptop(laptopEnd);
        Assert.Equal(LinkWire.StatusBusy, LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone).Status);
        Assert.Null(await laptopSide);

        // And unlocks on the clock.
        time += 300_000;
        owner.Types = code => code;
        (phoneEnd, laptopEnd) = Duplex.Create();
        laptopSide = Laptop(laptopEnd);
        Assert.NotNull(LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone).Secure);
        Assert.NotNull(await laptopSide);
    }

    [Fact]
    public async Task AMalformedConfirmationIsRefusedAndCounted()
    {
        // Five in a row lock pairing, as five wrong codes do: a confirmation cut short is a wrong one, not an
        // unanswered prompt.
        owner.Types = code => code;
        for (var i = 0; i < 5; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var laptopSide = Laptop(laptopEnd);
            LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone, confirmationFor: tag => tag[..5]);
            Assert.Null(await laptopSide);
        }

        AssertNotPaired();
        Assert.Contains(logs, line => line.Contains("did not confirm the same keys", StringComparison.Ordinal));

        var (lastPhone, lastLaptop) = Duplex.Create();
        var last = Laptop(lastLaptop);
        Assert.Equal(LinkWire.StatusBusy, LinkInitiator.Pair(lastPhone, PhoneId, PhoneName, ShowOnPhone).Status);
        Assert.Null(await last);
    }

    [Fact]
    public async Task APhoneThatRunsTheWholeExchangeWithoutTheOwnerTypingIsNeverPaired()
    {
        // The rogue on the same network: it works out its own code, as anyone on the connection can, and goes
        // straight on to confirm it. The laptop's owner never types anything, so the laptop never reads that
        // confirmation, never sends its own, and never trusts it.
        owner.Types = null;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd, NoAnswerWait);

        using var own = LinkCrypto.NewKeyPair();
        var nonce = RandomNumberGenerator.GetBytes(LinkWire.NonceLength);
        LinkWire.Write(phoneEnd, LinkWire.EncodePairRequest(PhoneId, "Rogue", LinkCrypto.Commit(own.PublicKey, nonce)));
        var offer = LinkWire.DecodeReply(LinkWire.ModePair, LinkWire.Read(phoneEnd));
        LinkWire.Write(phoneEnd, LinkWire.Reveal(own.PublicKey, nonce));
        var transcript = LinkCrypto.PairTranscript(PhoneId, offer.LaptopId, LinkWire.NameField("Rogue"), offer.NameField, own.PublicKey, nonce, offer.PublicKey, offer.Nonce);
        var prk = LinkCrypto.PairPrk(transcript, LinkCrypto.Agree(own, offer.PublicKey));
        LinkWire.Write(phoneEnd, LinkWire.Tag(LinkCrypto.PhoneTag(prk, transcript, pairing: true)));

        Assert.Null(await laptopSide);
        Assert.Equal(1, owner.Shown);
        AssertNotPaired();
        Assert.Contains(logs, line => line.Contains("no code was typed", StringComparison.Ordinal));

        // Nothing came back that depends on the code: the laptop closed without a confirmation.
        Assert.Throws<EndOfStreamException>(() => LinkWire.Read(phoneEnd));
    }

    [Fact]
    public async Task ANameChangedOnTheWayIsNotPairedOnTheOwnersCode()
    {
        // A relay renames the phone, so the laptop asks about "Owner's phone" while the phone in the owner's hand
        // says "Pixel". The names are in the transcript as sent, so the code the phone shows is not the laptop's.
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        using var own = LinkCrypto.NewKeyPair();
        var nonce = RandomNumberGenerator.GetBytes(LinkWire.NonceLength);
        LinkWire.Write(phoneEnd, LinkWire.EncodePairRequest(PhoneId, "Owner's phone", LinkCrypto.Commit(own.PublicKey, nonce)));
        var offer = LinkWire.DecodeReply(LinkWire.ModePair, LinkWire.Read(phoneEnd));
        LinkWire.Write(phoneEnd, LinkWire.Reveal(own.PublicKey, nonce));
        ShowOnPhone(LinkCrypto.Sas(LinkCrypto.PairTranscript(
            PhoneId, offer.LaptopId, LinkWire.NameField(PhoneName), offer.NameField, own.PublicKey, nonce, offer.PublicKey, offer.Nonce)));

        Assert.Null(await laptopSide);
        Assert.Equal("Owner's phone", owner.LastPhoneName);
        AssertNotPaired();
        Assert.Contains(logs, line => line.Contains("not the one that phone shows", StringComparison.Ordinal));
        Assert.Throws<EndOfStreamException>(() => LinkWire.Read(phoneEnd));
    }

    [Fact]
    public async Task AnHonestPhoneTheOwnerDoesNotAnswerIsNotPairedEither()
    {
        owner.Types = null;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd, NoAnswerWait);

        var phone = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);

        Assert.Null(await laptopSide);
        Assert.Null(phone.Secure);
        AssertNotPaired();
        Assert.Empty(owner.Told);
        Assert.Equal(1, owner.Withdrawn);
    }

    [Fact]
    public async Task AMatchedCodeThePhonesOwnerNeverConfirmsEndsAsNotFinished()
    {
        // The phone's owner never taps Yes: the laptop said the code matched, then gives up on the confirmation.
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        // 3 s, not 1: the wait also covers the phone's side reaching the code, which a slow CI runner took over 1 s to do.
        var laptopSide = Laptop(laptopEnd, TimeSpan.FromSeconds(3));

        using var own = LinkCrypto.NewKeyPair();
        var nonce = RandomNumberGenerator.GetBytes(LinkWire.NonceLength);
        LinkWire.Write(phoneEnd, LinkWire.EncodePairRequest(PhoneId, PhoneName, LinkCrypto.Commit(own.PublicKey, nonce)));
        var offer = LinkWire.DecodeReply(LinkWire.ModePair, LinkWire.Read(phoneEnd));
        LinkWire.Write(phoneEnd, LinkWire.Reveal(own.PublicKey, nonce));
        ShowOnPhone(LinkCrypto.Sas(LinkCrypto.PairTranscript(
            PhoneId, offer.LaptopId, LinkWire.NameField(PhoneName), offer.NameField, own.PublicKey, nonce, offer.PublicKey, offer.Nonce)));
        _ = LinkWire.Read(phoneEnd);

        Assert.Null(await laptopSide);
        AssertNotPaired();
        Assert.Equal(["matched", "finished:False"], owner.Told);
    }

    [Fact]
    public async Task NoPairingStartsWhileTheOwnerHoldsPhonesOff()
    {
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd, refusing: true);

        Assert.Equal(LinkWire.StatusBusy, LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone).Status);

        Assert.Null(await laptopSide);
        Assert.Equal(0, owner.Shown);
        AssertNotPaired();
    }

    [Fact]
    public async Task ThePhonesNameIsCleanedBeforeItIsShown()
    {
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        var phone = LinkInitiator.Pair(phoneEnd, PhoneId, "Pixel‮\n\"Trusted\"", ShowOnPhone);
        var result = await laptopSide;

        Assert.NotNull(phone.Secure);
        Assert.NotNull(result);
        Assert.Equal("PixelTrusted", owner.LastPhoneName);
        Assert.Equal("PixelTrusted", result.PhoneName);
    }

    [Fact]
    public async Task AForgetWhileTheOwnerIsAskedKeepsAndTrustsNothing()
    {
        // The owner chooses Forget trusted phones while the pairing question is still open, then types the code
        // anyway: the Forget is the later word, so the pairing neither keeps the key nor trusts the phone.
        owner.Types = code =>
        {
            Assert.True(trust.Forget());
            Assert.True(paired.Forget());
            return code;
        };
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        var phone = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);

        Assert.Null(await laptopSide);
        Assert.Null(phone.Secure);
        AssertNotPaired();
        Assert.Contains(logs, line => line.Contains("forgotten while it was pairing", StringComparison.Ordinal));

        // Not counted against the lock, and a pairing begun after the Forget goes through.
        await PairAsync();
        Assert.Equal([Address], trust.TrustedPhones);
    }

    [Fact]
    public void AGrantOrAnAddReadBeforeAForgetIsRefused()
    {
        var trustGeneration = trust.Generation;
        var pairedGeneration = paired.Generation;
        Assert.True(trust.Forget());
        Assert.True(paired.Forget());

        Assert.False(trust.Grant(Address, trustGeneration));
        Assert.False(paired.Add(Convert.ToHexStringLower(PhoneId), new byte[32], PhoneName, pairedGeneration));
        AssertNotPaired();

        Assert.True(trust.Grant(Address, trust.Generation));
        Assert.True(paired.Add(Convert.ToHexStringLower(PhoneId), new byte[32], PhoneName, paired.Generation));
    }

    [Fact]
    public async Task TheOwnerCancellingRefusesWithoutCounting()
    {
        owner.Cancels = true;
        for (var i = 0; i < 6; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var laptopSide = Laptop(laptopEnd);
            var phone = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);
            Assert.Equal(LinkWire.StatusOk, phone.Status);
            Assert.Null(phone.Secure);
            Assert.Null(await laptopSide);
        }

        AssertNotPaired();
        Assert.Equal(6, owner.Shown);
        Assert.Empty(owner.Told);
    }

    [Fact]
    public async Task FiveUnansweredPromptsDoNotLockPairing()
    {
        owner.Types = null;
        for (var i = 0; i < 5; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var laptopSide = Laptop(laptopEnd, NoAnswerWait);
            // The code is not passed to the owner: nobody reads it, and a stale one would be typed into the next prompt.
            Assert.Null(LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, _ => { }).Secure);
            Assert.Null(await laptopSide);
        }

        owner.Types = code => code;
        var (lastPhone, lastLaptop) = Duplex.Create();
        var lastSide = Laptop(lastLaptop);
        Assert.NotNull(LinkInitiator.Pair(lastPhone, PhoneId, PhoneName, ShowOnPhone).Secure);
        Assert.NotNull(await lastSide);
    }

    [Fact]
    public async Task ATimedOutPromptRefusesThatHostFor60Seconds()
    {
        owner.Types = null;
        var host = IPAddress.Parse("192.168.1.20");
        Assert.Equal(LinkWire.StatusOk, await PairFrom(host));
        Assert.Equal(1, owner.Shown);

        // The same host over a dual-stack socket is still the same host.
        Assert.Equal(LinkWire.StatusBusy, await PairFrom(IPAddress.Parse("::ffff:192.168.1.20")));
        Assert.Equal(1, owner.Shown);

        Assert.Equal(LinkWire.StatusOk, await PairFrom(IPAddress.Parse("192.168.1.21")));
        Assert.Equal(2, owner.Shown);

        time += 60_000;
        Assert.Equal(LinkWire.StatusOk, await PairFrom(host));
        Assert.Equal(3, owner.Shown);
    }

    [Fact]
    public async Task ACancelledPromptRefusesThatHost()
    {
        owner.Cancels = true;
        var host = IPAddress.Parse("10.0.0.5");
        Assert.Equal(LinkWire.StatusOk, await PairFrom(host));
        Assert.Equal(LinkWire.StatusBusy, await PairFrom(host));
        Assert.Equal(1, owner.Shown);
        AssertNotPaired();
    }

    [Fact]
    public async Task ABadCommitStillCounts()
    {
        for (var i = 0; i < 5; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var laptopSide = Laptop(laptopEnd);
            using var own = LinkCrypto.NewKeyPair();
            var revealed = new byte[LinkWire.NonceLength];
            revealed[0] = 1;
            LinkWire.Write(phoneEnd, LinkWire.EncodePairRequest(PhoneId, PhoneName, LinkCrypto.Commit(own.PublicKey, new byte[LinkWire.NonceLength])));
            LinkWire.Read(phoneEnd);
            LinkWire.Write(phoneEnd, LinkWire.Reveal(own.PublicKey, revealed));
            Assert.Null(await laptopSide);
        }

        owner.Types = code => code;
        var (lastPhone, lastLaptop) = Duplex.Create();
        var lastSide = Laptop(lastLaptop);
        Assert.Equal(LinkWire.StatusBusy, LinkInitiator.Pair(lastPhone, PhoneId, PhoneName, ShowOnPhone).Status);
        Assert.Null(await lastSide);
        Assert.Equal(0, owner.Shown);
    }

    [Fact]
    public async Task SilentRequestsBeforeAnyPromptDoNotSpendTheHoursPrompts()
    {
        owner.Cancels = true;
        for (var i = 0; i < 11; i++)
        {
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var laptopSide = Laptop(laptopEnd, remote: IPAddress.Parse($"192.168.1.{i + 30}"), messageWait: NoAnswerWait);
            using var own = LinkCrypto.NewKeyPair();
            LinkWire.Write(phoneEnd, LinkWire.EncodePairRequest(PhoneId, PhoneName, LinkCrypto.Commit(own.PublicKey, new byte[LinkWire.NonceLength])));
            LinkWire.Read(phoneEnd);

            // No key sent: the laptop gives up before asking the owner.
            Assert.Null(await laptopSide);
        }

        Assert.Equal(0, owner.Shown);
        Assert.Equal(LinkWire.StatusBusy, await PairFrom(IPAddress.Parse("192.168.1.30")));
        Assert.Equal(LinkWire.StatusOk, await PairFrom(IPAddress.Parse("192.168.1.99")));
        Assert.Equal(1, owner.Shown);
    }

    [Fact]
    public async Task AScopedAndUnscopedAddressOfOneHostShareAStreak()
    {
        owner.Cancels = true;
        Assert.Equal(LinkWire.StatusOk, await PairFrom(IPAddress.Parse("fe80::1%3")));
        Assert.Equal(LinkWire.StatusBusy, await PairFrom(IPAddress.Parse("fe80::1")));
        Assert.Equal(1, owner.Shown);
    }

    [Fact]
    public async Task AReadThatFailsAfterTheCodeIsTypedRefusesThatHost()
    {
        owner.Types = code => code;
        var host = IPAddress.Parse("10.0.0.7");
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd, remote: host);

        using var own = LinkCrypto.NewKeyPair();
        var nonce = RandomNumberGenerator.GetBytes(LinkWire.NonceLength);
        LinkWire.Write(phoneEnd, LinkWire.EncodePairRequest(PhoneId, PhoneName, LinkCrypto.Commit(own.PublicKey, nonce)));
        var offer = LinkWire.DecodeReply(LinkWire.ModePair, LinkWire.Read(phoneEnd));
        LinkWire.Write(phoneEnd, LinkWire.Reveal(own.PublicKey, nonce));
        ShowOnPhone(LinkCrypto.Sas(LinkCrypto.PairTranscript(
            PhoneId, offer.LaptopId, LinkWire.NameField(PhoneName), offer.NameField, own.PublicKey, nonce, offer.PublicKey, offer.Nonce)));

        // The laptop said the code matched; the phone hangs up instead of confirming.
        LinkWire.Read(phoneEnd);
        phoneEnd.Dispose();
        try
        {
            Assert.Null(await laptopSide);
        }
        catch (IOException)
        {
            // The confirmation read ended on a closed link: still a pairing that ended under the prompt.
        }

        AssertNotPaired();
        owner.Types = null;
        Assert.Equal(LinkWire.StatusBusy, await PairFrom(host));
    }

    [Fact]
    public async Task DroppingThePendingPromptNeitherRefusesTheHostNorSpendsAPrompt()
    {
        // The owner's DropPending (a Forget, holding phones off) ends the wait as the link ending does.
        owner.Types = null;
        await ended.CancelAsync();
        var host = IPAddress.Parse("10.0.0.8");
        for (var i = 0; i < 11; i++)
        {
            Assert.Equal(LinkWire.StatusOk, await PairFrom(host));
        }

        Assert.Equal(11, owner.Shown);
    }

    // One pairing attempt from remote, with the owner doing whatever the test set; the status the phone was given.
    private async Task<byte> PairFrom(IPAddress remote)
    {
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd, NoAnswerWait, remote: remote);
        var phone = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);
        Assert.Null(phone.Secure);
        Assert.Null(await laptopSide);
        return phone.Status;
    }

    [Fact]
    public async Task AKeyThatDoesNotOpenTheCommitmentIsRefusedBeforeTheOwnerIsAsked()
    {
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        using var own = LinkCrypto.NewKeyPair();
        var committed = new byte[LinkWire.NonceLength];
        var revealed = new byte[LinkWire.NonceLength];
        revealed[0] = 1;
        LinkWire.Write(phoneEnd, LinkWire.EncodePairRequest(PhoneId, PhoneName, LinkCrypto.Commit(own.PublicKey, committed)));
        LinkWire.Read(phoneEnd);
        LinkWire.Write(phoneEnd, LinkWire.Reveal(own.PublicKey, revealed));

        Assert.Null(await laptopSide);
        Assert.Equal(0, owner.Shown);
        AssertNotPaired();
        Assert.Contains(logs, line => line.Contains("not the one it committed to", StringComparison.Ordinal));
    }

    [Fact]
    public async Task APairedPhoneResumesWithoutTheOwner()
    {
        var (first, _) = await PairAsync();
        var shownBefore = owner.Shown;

        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        var phone = LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, first.PairingKey);
        var result = await laptopSide;

        Assert.NotNull(phone.Secure);
        Assert.NotNull(result);
        Assert.False(result.JustPaired);
        Assert.Equal(Address, result.Address);
        Assert.Equal(PhoneName, result.PhoneName);
        Assert.Equal(shownBefore, owner.Shown);
        AssertTheyTalk(phone.Secure, result.Secure);
    }

    /// <summary>Flips every bit to protect a key; while <see cref="Locked"/>, as a locked keyring is, it opens nothing.</summary>
    private sealed class LockableProtector : IKeyProtector
    {
        public bool Locked { get; set; }

        public string Scheme => "flip";

        public byte[]? Protect(byte[] key) => [.. key.Select(b => (byte)~b)];

        public byte[]? Unprotect(byte[] stored) => Locked ? null : [.. stored.Select(b => (byte)~b)];
    }

    [Fact]
    public async Task AResumeWhileTheKeyringIsLockedIsToldBusyAndKeepsThePairing()
    {
        var (first, _) = await PairAsync();
        protector.Locked = true;

        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        var phone = LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, first.PairingKey);

        Assert.Equal(LinkWire.StatusBusy, phone.Status);
        Assert.Null(await laptopSide);
        Assert.Equal([(Convert.ToHexStringLower(PhoneId), PhoneName)], paired.List());
        Assert.Contains(trust.TrustedPhones, address => address == Address);
    }

    [Fact]
    public async Task APhoneNotPairedIsToldToPairAgain()
    {
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);

        var phone = LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, new byte[LinkCrypto.KeyLength]);

        Assert.Equal(LinkWire.StatusUnknownPhone, phone.Status);
        Assert.Null(await laptopSide);
    }

    [Fact]
    public async Task AResumeWithTheWrongKeyFailsBothConfirmations()
    {
        var (first, _) = await PairAsync();
        byte[] wrong = [.. first.PairingKey];
        wrong[0] ^= 1;

        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        var phone = LinkInitiator.Resume(phoneEnd, PhoneId, LaptopId, wrong, confirmAnyway: true);

        Assert.Null(phone.Secure);
        Assert.Null(await laptopSide);
        Assert.Contains(logs, line => line.Contains("does not hold the key", StringComparison.Ordinal));
    }

    [Fact]
    public async Task AResumeWithAPointOffTheCurveIsRefused()
    {
        await PairAsync();

        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        LinkWire.Write(phoneEnd, LinkWire.EncodeResumeRequest(PhoneId, [0x04, .. new byte[64]], new byte[LinkWire.NonceLength]));

        Assert.Null(await laptopSide);
        Assert.Contains(logs, line => line.Contains("not a valid P-256 point", StringComparison.Ordinal));
        Assert.Throws<EndOfStreamException>(() => LinkWire.Read(phoneEnd));
    }

    [Fact]
    public async Task NoCodeOrKeyIsEverLogged()
    {
        var (first, _) = await PairAsync();
        owner.Types = NotThe;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd);
        LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone);
        await laptopSide;

        Assert.NotEmpty(logs);
        Assert.Equal(2, codesShown.Count);
        string[] secrets =
        [
            .. codesShown,
            .. codesShown.Select(NotThe),
            Convert.ToHexString(first.PairingKey),
            Convert.ToHexStringLower(first.PairingKey),
            Convert.ToBase64String(first.PairingKey),
        ];
        Assert.DoesNotContain(logs, line => secrets.Any(secret => line.Contains(secret, StringComparison.Ordinal)));
    }

    [Fact]
    public async Task AnUnreadableTrustFileEndsThePairingUncountedAndNotAsForgotten()
    {
        // Six in a row: five counted failures would lock pairing, so the last still being asked proves none counted.
        var path = Path.Combine(dir, "trusted-phone.txt");
        Assert.True(trust.Grant("link:00112233445566778899aabbccddeeff"));
        for (var i = 0; i < 6; i++)
        {
            Blocked? held = null;
            owner.Types = code =>
            {
                held = new Blocked(path);
                return code;
            };
            var (phoneEnd, laptopEnd) = Duplex.Create();
            var laptopSide = Laptop(laptopEnd);
            try
            {
                Assert.Equal(LinkWire.StatusOk, LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone).Status);
                Assert.Null(await laptopSide);
            }
            finally
            {
                held?.Dispose();
            }
        }

        Assert.Contains(logs, line => line.Contains("the trusted phones cannot be read", StringComparison.Ordinal));
        Assert.DoesNotContain(logs, line => line.Contains("forgotten", StringComparison.Ordinal));
        Assert.Equal(["link:00112233445566778899aabbccddeeff"], trust.TrustedPhones);

        // Its key was saved before the trust failed, and taken back: no pairing is left to resume with.
        Assert.False(paired.TryGet(Convert.ToHexStringLower(PhoneId), out _, out _));
    }

    [Fact]
    public async Task APhoneThatHangsUpUnderThePromptWithdrawsItAtOnceAndIsHeldOff()
    {
        var ct = TestContext.Current.CancellationToken;
        var remote = IPAddress.Parse("192.168.1.77");
        using var gone = new ManualResetEventSlim();
        owner.Types = null;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd, TimeSpan.FromSeconds(30), remote: remote, peerGone: () => gone.IsSet);

        // The code is not passed to the owner: nobody reads it, and a stale one would be typed into the next prompt.
        var phone = Task.Run(() => LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, _ => { }), ct);
        while (owner.Shown == 0)
        {
            await Task.Delay(10, ct);
        }

        gone.Set();
        Assert.Null(await laptopSide.WaitAsync(TimeSpan.FromSeconds(1), ct));
        Assert.Equal(1, owner.Withdrawn);
        Assert.Contains(logs, line => line.Contains("the phone hung up", StringComparison.Ordinal));
        await phone.WaitAsync(MessageWait, ct);

        // The same host is held off, so it cannot raise the prompt again at once.
        Assert.Equal(LinkWire.StatusBusy, await PairFrom(remote));
        Assert.Equal(1, owner.Shown);

        // Not counted toward the lock: another host pairs at once.
        owner.Types = code => code;
        (phoneEnd, laptopEnd) = Duplex.Create();
        laptopSide = Laptop(laptopEnd, remote: IPAddress.Parse("192.168.1.78"));
        Assert.NotNull(LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone).Secure);
        Assert.NotNull(await laptopSide);
    }

    [Fact]
    public async Task AConfirmationAfterTheOwnersWaitIsStillTaken()
    {
        // The phone's minute starts before the code is typed here, so its yes can land after the laptop's own
        // wait would have ended: a grace on top of it lets that through.
        var ownerWait = TimeSpan.FromMilliseconds(500);
        owner.Types = code => code;
        var (phoneEnd, laptopEnd) = Duplex.Create();
        var laptopSide = Laptop(laptopEnd, ownerWait);

        var phone = LinkInitiator.Pair(phoneEnd, PhoneId, PhoneName, ShowOnPhone, confirmAfter: ownerWait + TimeSpan.FromSeconds(3));

        Assert.NotNull(phone.Secure);
        Assert.NotNull(await laptopSide);
    }

    public void Dispose()
    {
        ended.Dispose();
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    /// <summary>
    /// The owner at the laptop. Shown the window, it waits for the code the phone shows and types what
    /// <see cref="Types"/> makes of it; with <see cref="Cancels"/> it cancels at once; with neither it never answers.
    /// </summary>
    private sealed class Owner : IPairingPrompt
    {
        private readonly Channel<string> shownOnPhone = Channel.CreateUnbounded<string>();
        private int shown;
        private int withdrawn;

        public Func<string, string>? Types { get; set; }

        public bool Cancels { get; set; }

        public string? LastPhoneName { get; private set; }

        public int Shown => Volatile.Read(ref shown);

        public int Withdrawn => Volatile.Read(ref withdrawn);

        /// <summary>What every question was told after the code was typed, in order.</summary>
        public List<string> Told => [.. told];

        private readonly ConcurrentQueue<string> told = new();

        public void PhoneShows(string code) => _ = shownOnPhone.Writer.TryWrite(code);

        public IPairingQuestion Show(string phoneName, Action<string> onTyped, Action onOwnerCancelled)
        {
            Interlocked.Increment(ref shown);
            LastPhoneName = phoneName;
            if (Cancels)
            {
                onOwnerCancelled();
            }
            else if (Types is { } types)
            {
                // Off the laptop's thread, as a window's click would be: the phone shows its code only after this returns.
                var token = TestContext.Current.CancellationToken;
                _ = Task.Run(async () => onTyped(types(await shownOnPhone.Reader.ReadAsync(token))), token);
            }

            return new Question(this);
        }

        private sealed class Question(Owner owner) : IPairingQuestion
        {
            public void Matched() => owner.told.Enqueue("matched");

            public void Mismatched() => owner.told.Enqueue("mismatched");

            public void Refused(string reason) => owner.told.Enqueue("refused");

            public void Finished(bool paired) => owner.told.Enqueue($"finished:{paired}");

            public void Dispose() => Interlocked.Increment(ref owner.withdrawn);
        }
    }
}
