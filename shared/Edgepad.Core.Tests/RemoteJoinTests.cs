using System.Buffers.Text;
using System.Security.Cryptography;
using Edgepad.Net;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class RemoteJoinTests : IDisposable
{
    private const string AccountId = "000102030405060708090a0b0c0d0e0f";
    private const string LaptopDev = "202122232425262728292a2b2c2d2e2f";
    private const string PhoneDev = "101112131415161718191a1b1c1d1e1f";
    private const string NewPhoneDev = "303132333435363738393a3b3c3d3e3f";
    private const string OtherDev = "404142434445464748494a4b4c4d4e4f";
    private const string PhoneLink = "a0a1a2a3a4a5a6a7a8a9aaabacadaeaf";
    private const string OtherLink = "b0b1b2b3b4b5b6b7b8b9babbbcbdbebf";

    private static readonly byte[] LaptopId = [.. Enumerable.Range(0x80, 16).Select(i => (byte)i)];
    private static readonly byte[] PhoneKey = [.. Enumerable.Range(0, 32).Select(i => (byte)i)];
    private static readonly string PhonePk = Base64Url.EncodeToString([4, .. Enumerable.Range(1, 64).Select(i => (byte)i)]);
    private static readonly string NewPhonePk = Base64Url.EncodeToString([4, .. Enumerable.Range(2, 64).Select(i => (byte)i)]);

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-remotejoin-" + Guid.NewGuid().ToString("N"));
    private readonly LinkIdentity laptop = new(LaptopId, "Laptop");
    private readonly PairedLinks paired;
    private readonly RemoteStore store;
    private readonly TestDeviceKey key = new();

    public RemoteJoinTests()
    {
        paired = new PairedLinks(Path.Combine(dir, "paired-links.txt"));
        store = new RemoteStore(Path.Combine(dir, RemoteStore.FileName), new FlipProtector());
    }

    public void Dispose()
    {
        key.Dispose();
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void EncodeAndParseRoundTrip()
    {
        Assert.Equal($"1\n{AccountId}\n{LaptopDev}", RemoteJoin.Encode(AccountId, LaptopDev));

        Assert.True(RemoteJoin.TryParseJoined($"{AccountId}\n{PhoneDev}\n{PhonePk}", out var accountId, out var dev, out var pk));
        Assert.Equal(AccountId, accountId);
        Assert.Equal(PhoneDev, dev);
        Assert.Equal(PhonePk, pk);

        Assert.True(RemoteJoin.TryParseJoined($"no\n{AccountId}", out var noAccount, out var noDev, out var noPk));
        Assert.Equal(AccountId, noAccount);
        Assert.Null(noDev);
        Assert.Null(noPk);
    }

    [Theory]
    [InlineData("")]
    [InlineData("no")]
    [InlineData("no\nBAD")]
    [InlineData("no\n000102030405060708090a0b0c0d0e0f\nextra")]
    [InlineData("000102030405060708090a0b0c0d0e0f\r\n101112131415161718191a1b1c1d1e1f")]
    public void InvalidJoinedPayloadsAreRejected(string payload) =>
        Assert.False(RemoteJoin.TryParseJoined(payload, out _, out _, out _));

    [Fact]
    public void JoinMessageAndHandleJoinedRespectStoredList()
    {
        Assert.True(paired.Add(PhoneLink, PhoneKey, "Phone"));
        Assert.True(paired.Add(OtherLink, PhoneKey, "Other"));
        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [new RemotePhone(PhoneLink, PhoneDev, PhonePk, Listed: true)])));

        using var host = new RemoteHost(
            laptop,
            paired,
            store,
            key,
            new Uri("ws://127.0.0.1:1"),
            _ => { },
            () => false,
            _ => { },
            _ => { },
            (uri, id) => new RemoteSignal(uri, id, allowLoopback: true),
            _ => throw new InvalidOperationException("No peers expected"),
            () => 0,
            TimeSpan.FromMinutes(10),
            TimeSpan.FromMinutes(10));
        host.Enable();

        Assert.Equal($"1\n{AccountId}\n{LaptopDev}", host.JoinMessage(PhoneLink));
        Assert.Equal("", host.JoinMessage(OtherLink));
        Assert.Null(host.JoinMessage("not-an-id"));

        // Unlisted phone cannot enroll itself.
        Assert.False(host.HandleJoined(OtherLink, $"{AccountId}\n{OtherDev}\n{NewPhonePk}"));
        // Wrong account id or laptop's own dev id is rejected.
        Assert.False(host.HandleJoined(PhoneLink, $"{OtherDev}\n{NewPhoneDev}\n{NewPhonePk}"));
        Assert.False(host.HandleJoined(PhoneLink, $"{AccountId}\n{LaptopDev}\n{NewPhonePk}"));

        // Listed phone rotating its key saves with Listed = false.
        Assert.True(host.HandleJoined(PhoneLink, $"{AccountId}\n{NewPhoneDev}\n{NewPhonePk}"));
        var updated = store.Load();
        Assert.NotNull(updated);
        var entry = Assert.Single(updated.Phones);
        Assert.Equal(NewPhoneDev, entry.Dev);
        Assert.Equal(NewPhonePk, entry.Pk);
        Assert.False(entry.Listed);

        // "no" answer removes the phone.
        Assert.True(host.HandleJoined(PhoneLink, $"no\n{AccountId}"));
        var afterNo = store.Load();
        Assert.NotNull(afterNo);
        Assert.Empty(afterNo.Phones);
        Assert.Equal("", host.JoinMessage(PhoneLink));
    }

    [Fact]
    public void ATickedPhoneIsAskedAndListedOnlyOnceItSaysYes()
    {
        Assert.True(paired.Add(OtherLink, PhoneKey, "Other"));
        Assert.True(store.Save(new RemoteRecord(1, true, AccountId, LaptopDev, [])));

        using var host = new RemoteHost(
            laptop,
            paired,
            store,
            key,
            new Uri("ws://127.0.0.1:1"),
            _ => { },
            () => false,
            _ => { },
            _ => { },
            (uri, id) => new RemoteSignal(uri, id, allowLoopback: true),
            _ => throw new InvalidOperationException("No peers expected"),
            () => 0,
            TimeSpan.FromMinutes(10),
            TimeSpan.FromMinutes(10));
        Assert.False(host.Allow(OtherLink));
        host.Enable();
        Assert.False(host.Allow("not-an-id"));
        Assert.True(host.Allow(OtherLink));
        Assert.True(host.IsAsked(OtherLink));
        Assert.Equal($"1\n{AccountId}\n{LaptopDev}", host.JoinMessage(OtherLink));
        Assert.Empty(store.Load()!.Phones);

        // "no" ends the asking, and a phone that is not asked any more cannot list itself.
        Assert.True(host.HandleJoined(OtherLink, $"no\n{AccountId}"));
        Assert.False(host.IsAsked(OtherLink));
        Assert.Equal("", host.JoinMessage(OtherLink));
        Assert.False(host.HandleJoined(OtherLink, $"{AccountId}\n{OtherDev}\n{NewPhonePk}"));

        // Unticked before it answered.
        Assert.True(host.Allow(OtherLink));
        host.Refuse(OtherLink);
        Assert.False(host.HandleJoined(OtherLink, $"{AccountId}\n{OtherDev}\n{NewPhonePk}"));

        Assert.True(host.Allow(OtherLink));
        Assert.True(host.HandleJoined(OtherLink, $"{AccountId}\n{OtherDev}\n{NewPhonePk}"));
        Assert.False(host.IsAsked(OtherLink));
        var entry = Assert.Single(store.Load()!.Phones);
        Assert.Equal((OtherLink, OtherDev, NewPhonePk, false), (entry.Link, entry.Dev, entry.Pk, entry.Listed));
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
