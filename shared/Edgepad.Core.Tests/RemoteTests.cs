using System.Security.Cryptography;
using System.Text;
using Edgepad.Net;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class RemoteTests : IDisposable
{
    private const string Account = "000102030405060708090a0b0c0d0e0f";
    private const string Phone = "101112131415161718191a1b1c1d1e1f";
    private const string Laptop = "202122232425262728292a2b2c2d2e2f";
    private const string Sid = "303132333435363738393a3b3c3d3e3f";
    private const string Np = "AAECAwQFBgcICQoLDA0ODw";

    // 04, then 64 bytes of 1 to 64.
    private static readonly string Pk = Convert.ToBase64String([4, .. Enumerable.Range(1, 64).Select(i => (byte)i)])
        .TrimEnd('=').Replace('+', '-').Replace('/', '_');

    private static readonly byte[] Key = [.. Enumerable.Range(0, 32).Select(i => (byte)i)];
    private static readonly byte[] Text = Encoding.UTF8.GetBytes("""{"k":"hello"}""");
    private static readonly SignalRoute Route = new(Account, Phone, Laptop, Sid);

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-remote-" + Guid.NewGuid().ToString("N"));

    private string FilePath => Path.Combine(dir, RemoteStore.FileName);

    private static RemoteRecord Record => new(1, true, Account, Laptop, [new RemotePhone(Sid, Phone, Pk, false)]);

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void TheVectorsHold()
    {
        var seen = 0;
        foreach (var p in Fixtures.Lines("remote-vectors.txt").Select(line => line.Split(' ')))
        {
            switch (p[0])
            {
                case "KEYS":
                    Assert.Equal(p[2], Convert.ToHexStringLower(RemoteCrypto.Key(Convert.FromHexString(p[1]), SignalDirection.PhoneToLaptop)));
                    Assert.Equal(p[3], Convert.ToHexStringLower(RemoteCrypto.Key(Convert.FromHexString(p[1]), SignalDirection.LaptopToPhone)));
                    break;
                case "SEAL":
                    var direction = p[1] == "p2l" ? SignalDirection.PhoneToLaptop : SignalDirection.LaptopToPhone;
                    var route = new SignalRoute(p[2], p[3], p[4], p[5]);
                    var json = Convert.FromHexString(p[7]);
                    Assert.Equal(p[8], RemoteCrypto.SealWith(Convert.FromHexString(p[6]), Key, direction, route, json));
                    Assert.True(RemoteCrypto.TryOpen(Key, direction, route, p[8], out var opened));
                    Assert.Equal(json, opened);
                    break;
                case "AUTH":
                    Assert.Equal(p[5], Convert.ToHexStringLower(RemoteCrypto.AuthText(p[1], p[2], p[3], p[4])));
                    break;
                case "CREATE":
                    Assert.Equal(p[6], Convert.ToHexStringLower(RemoteCrypto.CreateText(p[1], p[2], p[3], p[4], p[5])));
                    break;
                default:
                    Assert.Fail("Unknown vector line");
                    break;
            }

            seen++;
        }

        Assert.Equal(5, seen);
    }

    [Fact]
    public void EveryMessageHasItsOwnNonce()
    {
        var one = RemoteCrypto.Seal(Key, SignalDirection.PhoneToLaptop, Route, Text);
        var two = RemoteCrypto.Seal(Key, SignalDirection.PhoneToLaptop, Route, Text);

        Assert.NotEqual(one[..16], two[..16]);
    }

    [Fact]
    public void AChangedBodyAnotherRouteOrTheOtherWayDoesNotOpen()
    {
        var body = RemoteCrypto.Seal(Key, SignalDirection.PhoneToLaptop, Route, Text);
        var changed = (body[0] == 'A' ? "B" : "A") + body[1..];
        var otherKey = Enumerable.Range(1, 32).Select(i => (byte)i).ToArray();

        Assert.True(Opens(Key, SignalDirection.PhoneToLaptop, Route, body));
        Assert.False(Opens(Key, SignalDirection.PhoneToLaptop, Route, changed));
        Assert.False(Opens(otherKey, SignalDirection.PhoneToLaptop, Route, body));
        Assert.False(Opens(Key, SignalDirection.LaptopToPhone, Route, body));
        Assert.False(Opens(Key, SignalDirection.PhoneToLaptop, Route with { AccountId = Sid }, body));
        Assert.False(Opens(Key, SignalDirection.PhoneToLaptop, Route with { From = Laptop, To = Phone }, body));
        Assert.False(Opens(Key, SignalDirection.PhoneToLaptop, Route with { Sid = Account }, body));
    }

    [Fact]
    public void WhatIsTooLongOrNotBase64UrlIsRefused()
    {
        var longest = new byte[RemoteCrypto.MaxJsonLength];
        var body = RemoteCrypto.Seal(Key, SignalDirection.PhoneToLaptop, Route, longest);

        Assert.True(body.Length <= RemoteCrypto.MaxBodyLength);
        Assert.Throws<ArgumentException>(() => RemoteCrypto.Seal(Key, SignalDirection.PhoneToLaptop, Route, new byte[RemoteCrypto.MaxJsonLength + 1]));
        Assert.False(Opens(Key, SignalDirection.PhoneToLaptop, Route, new string('A', RemoteCrypto.MaxBodyLength + 1)));
        Assert.False(Opens(Key, SignalDirection.PhoneToLaptop, Route, "AAAA"));
        Assert.False(Opens(Key, SignalDirection.PhoneToLaptop, Route, body[..^1] + "="));
        Assert.Throws<ArgumentException>(() => RemoteCrypto.AuthText("host\nmore", Account, Phone, new string('A', 43)));
    }

    [Fact]
    public void AnOfferIsAcceptedOnceAndOnlyInTime()
    {
        var gate = new OfferGate();
        var nl = gate.Ready(Phone, Np, 0);
        Assert.NotNull(nl);
        Assert.Null(gate.Ready(Phone, Np, 1_999));

        Assert.False(gate.Accept(Phone, Np, Np, 10));
        Assert.False(gate.Accept(Laptop, Np, nl, 10));
        Assert.True(gate.Accept(Phone, Np, nl, 10));
        Assert.False(gate.Accept(Phone, Np, nl, 11));

        var late = gate.Ready(Phone, Np, 5_000);
        Assert.NotNull(late);
        Assert.NotEqual(nl, late);
        Assert.False(gate.Accept(Phone, Np, late, 35_001));
        Assert.Null(gate.Ready(Phone, "short", 40_000));
    }

    [Fact]
    public void ARecordIsKeptSealedAndWiped()
    {
        var store = new RemoteStore(FilePath, new Flip());
        Assert.Null(store.Load());

        Assert.True(store.Save(Record));

        var loaded = new RemoteStore(FilePath, new Flip()).Load();
        Assert.NotNull(loaded);
        Assert.Equal(Record.Phones, loaded.Phones);
        Assert.Equal((Account, Laptop, true), (loaded.AccountId, loaded.Dev, loaded.On));
        Assert.DoesNotContain(Account, Encoding.UTF8.GetString(File.ReadAllBytes(FilePath)), StringComparison.Ordinal);
        Assert.True(store.Wipe());
        Assert.Null(store.Load());
        Assert.False(File.Exists(FilePath));
    }

    [Theory]
    [InlineData("not json")]
    [InlineData("""{"v":1,"on":true,"accountId":"000102030405060708090a0b0c0d0e0f","dev":"202122232425262728292a2b2c2d2e2f"}""")]
    [InlineData("""{"v":1,"on":true,"accountId":"000102030405060708090a0b0c0d0e0f","dev":"202122232425262728292a2b2c2d2e2f","phones":[null]}""")]
    [InlineData("""{"v":1,"on":true,"accountId":"000102030405060708090a0b0c0d0e0f","dev":"202122232425262728292a2b2c2d2e2f","phones":[],"x":1}""")]
    [InlineData("""{"v":2,"on":true,"accountId":"000102030405060708090a0b0c0d0e0f","dev":"202122232425262728292a2b2c2d2e2f","phones":[]}""")]
    [InlineData("""{"v":1,"on":true,"accountId":"short","dev":"202122232425262728292a2b2c2d2e2f","phones":[]}""")]
    public void ADamagedRecordReadsAsOff(string json)
    {
        var protector = new Flip();
        Directory.CreateDirectory(dir);
        File.WriteAllBytes(FilePath, protector.Protect(Encoding.UTF8.GetBytes(json)) ?? []);

        Assert.Null(new RemoteStore(FilePath, protector).Load());
    }

    [Fact]
    public void NothingIsWrittenWhenItCannotBeSealedOrIsTooBig()
    {
        Assert.False(new RemoteStore(FilePath, new Flip { Broken = true }).Save(Record));
        var seven = Enumerable.Range(0, RemoteStore.MaxPhones + 1)
            .Select(_ => new RemotePhone(RemoteCrypto.NewId(), RemoteCrypto.NewId(), Pk, false))
            .ToList();
        Assert.False(new RemoteStore(FilePath, new Flip()).Save(Record with { Phones = seven }));
        Assert.False(File.Exists(FilePath));

        Directory.CreateDirectory(dir);
        File.WriteAllBytes(FilePath, RandomNumberGenerator.GetBytes(16 * 1024 + 1));
        Assert.Null(new RemoteStore(FilePath, new Flip()).Load());
    }

    private static bool Opens(byte[] key, SignalDirection direction, SignalRoute route, string body) =>
        RemoteCrypto.TryOpen(key, direction, route, body, out _);

    // Flips every bit: not secret, but enough to see that the file is not the record itself.
    private sealed class Flip : IKeyProtector
    {
        public bool Broken { get; init; }

        public string Scheme => "flip";

        public byte[]? Protect(byte[] key) => Broken ? null : [.. key.Select(b => (byte)~b)];

        public byte[]? Unprotect(byte[] stored) => [.. stored.Select(b => (byte)~b)];
    }
}
