using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class PairedLinksTests : IDisposable
{
    private const string Phone = "00112233445566778899aabbccddeeff";
    private const string Other = "ffeeddccbbaa99887766554433221100";

    private static readonly byte[] Key = [.. Enumerable.Range(0, 32).Select(i => (byte)i)];
    private static readonly byte[] NewerKey = [.. Enumerable.Range(100, 32).Select(i => (byte)i)];

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));

    // The file the pairings are kept in, and the one 5.2.9 kept them in.
    private string FilePath => Path.Combine(dir, PairedLinks.FileName);

    private string LegacyPath => Path.Combine(dir, "paired-links.txt");

    private PairedLinks NewLinks() => new(LegacyPath);

    [Fact]
    public void APairingIsKeptAcrossRestarts()
    {
        Assert.True(NewLinks().Add(Phone, Key, "Pixel"));

        Assert.True(NewLinks().TryGet(Phone.ToUpperInvariant(), out var key, out var name));
        Assert.Equal(Key, key);
        Assert.Equal("Pixel", name);
        Assert.False(NewLinks().TryGet(Other, out _, out _));
    }

    [Fact]
    public void ANameIsStoredCleaned()
    {
        Assert.True(NewLinks().Add(Phone, Key, "My \"Pixel\"\u202E"));

        Assert.Equal("My Pixel", Assert.Single(NewLinks().List()).Name);
    }

    [Fact]
    public void ForgettingOnePairingKeepsTheOthersAndListsThem()
    {
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");
        links.Add(Other, Key, "Tablet");
        Assert.Equal([(Phone, "Pixel"), (Other, "Tablet")], links.List());

        Assert.True(links.ForgetOne(Phone.ToUpperInvariant()));

        Assert.Equal([(Other, "Tablet")], NewLinks().List());
        Assert.False(NewLinks().TryGet(Phone, out _, out _));
        Assert.True(links.ForgetOne(Other));
        Assert.Empty(NewLinks().List());
    }

    [Fact]
    public void AForgetOneThatCannotBeWrittenRefusesThatPairingForTheRestOfTheRun()
    {
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");

        using (new Blocked(FilePath))
        {
            Assert.False(links.ForgetOne(Phone));
        }

        Assert.False(links.TryGet(Phone, out _, out _));
        Assert.True(links.Forget());
    }

    [Fact]
    public void PairingAgainReplacesTheOldKey()
    {
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");
        links.Add(Other, Key, "Tablet");
        links.Add(Phone, NewerKey, "Pixel 2");

        Assert.True(links.TryGet(Phone, out var key, out var name));
        Assert.Equal(NewerKey, key);
        Assert.Equal("Pixel 2", name);
        Assert.Equal(2, File.ReadAllLines(FilePath).Length);
    }

    [Fact]
    public void ANameCannotBreakItsLine()
    {
        Assert.True(NewLinks().Add(Phone, Key, "evil\nffeeddccbbaa99887766554433221100\tAAAA\tx"));

        Assert.Single(File.ReadAllLines(FilePath));
        Assert.False(NewLinks().TryGet(Other, out _, out _));
    }

    [Fact]
    public void AnUnreadableFileRefusesEveryPhoneAndIsNotWrittenOver()
    {
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");

        using (new Blocked(FilePath))
        {
            Assert.False(links.TryGet(Phone, out _, out _));
            Assert.False(links.Add(Other, Key, "Tablet"));
            Assert.True(links.CanForget);
        }

        Assert.True(links.TryGet(Phone, out _, out _));
        Assert.False(links.TryGet(Other, out _, out _));
    }

    [Fact]
    public void ALineEdgepadWouldNotWriteRefusesEveryPhone()
    {
        NewLinks().Add(Phone, Key, "Pixel");
        File.AppendAllText(FilePath, "not a pairing\n");

        Assert.False(NewLinks().TryGet(Phone, out _, out _));
    }

    [Fact]
    public void ForgetClearsEveryPairing()
    {
        var links = NewLinks();
        Assert.False(links.CanForget);
        links.Add(Phone, Key, "Pixel");
        Assert.True(links.CanForget);

        Assert.True(links.Forget());
        Assert.False(links.TryGet(Phone, out _, out _));
        Assert.False(links.CanForget);
    }

    [Fact]
    public void OnUnixTheFileIsPrivateToItsOwner()
    {
        if (OperatingSystem.IsWindows())
        {
            return;
        }

        NewLinks().Add(Phone, Key, "Pixel");

        Assert.Equal(UnixFileMode.UserRead | UnixFileMode.UserWrite, File.GetUnixFileMode(FilePath));
    }

    [Fact]
    public void ANewPairingLiftsTheRefusalAFailedForgetOneLeft()
    {
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");

        using (new Blocked(FilePath))
        {
            Assert.False(links.ForgetOne(Phone));
        }

        Assert.False(links.TryGet(Phone, out _, out _));
        Assert.True(links.Add(Phone, NewerKey, "Pixel"));
        Assert.True(links.TryGet(Phone, out var key, out _));
        Assert.Equal(NewerKey, key);
    }

    private void WriteLegacy(params string[] lines)
    {
        Directory.CreateDirectory(dir);
        File.WriteAllLines(LegacyPath, lines);
    }

    private static string LegacyLine(string id, byte[] key, string name) => $"{id}\t{Convert.ToBase64String(key)}\t{name}";

    [Fact]
    public void The529PairingsMoveOverWithNothingLost()
    {
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"), LegacyLine(Other, NewerKey, "Tablet"));

        var links = NewLinks();

        Assert.True(links.TryGet(Phone, out var key, out var name));
        Assert.Equal(Key, key);
        Assert.Equal("Pixel", name);
        Assert.True(links.TryGet(Other, out key, out _));
        Assert.Equal(NewerKey, key);
        Assert.False(File.Exists(LegacyPath));
        Assert.Equal([(Phone, "Pixel"), (Other, "Tablet")], NewLinks().List());
    }

    [Fact]
    public void WhenTheMoveCannotBeWrittenThe529FileKeepsWorkingAndIsKept()
    {
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"));

        // A folder where the new file would go: the write fails the same way on Windows and Linux.
        Directory.CreateDirectory(FilePath);
        var links = NewLinks();

        Assert.True(links.TryGet(Phone, out var key, out _));
        Assert.Equal(Key, key);
        Assert.True(File.Exists(LegacyPath));

        // A Forget made meanwhile reaches the old file, so the next start cannot move that phone back in.
        Assert.True(links.ForgetOne(Phone));
        Directory.Delete(FilePath);
        Assert.False(NewLinks().TryGet(Phone, out _, out _));
    }

    [Fact]
    public void A529FileEdgepadWouldNotWriteStillRefusesEveryPhoneAndIsKept()
    {
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"), "not a pairing");

        Assert.False(NewLinks().TryGet(Phone, out _, out _));
        Assert.True(File.Exists(LegacyPath));
        Assert.True(NewLinks().Forget());
        Assert.False(File.Exists(LegacyPath));
    }

    [Fact]
    public void ForgetTakesThe529FileToo()
    {
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"));
        Directory.CreateDirectory(FilePath);
        var links = NewLinks();
        Assert.True(links.TryGet(Phone, out _, out _));
        Directory.Delete(FilePath);

        Assert.True(links.Forget());

        Assert.False(File.Exists(LegacyPath));
        Assert.Empty(NewLinks().List());
    }

    [Fact]
    public void ADeviceIdIsKeptAndTheSamePhonesOlderPairingGoes()
    {
        const string Device = "0123456789abcdef0123456789abcdef";
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");
        links.Add(Other, NewerKey, "Pixel (new)");
        var generation = links.Generation;

        Assert.Empty(links.SetDeviceId(Phone, Device));
        Assert.Equal([(Phone, "Pixel")], links.SetDeviceId(Other, Device));

        Assert.False(NewLinks().TryGet(Phone, out _, out _));
        Assert.True(NewLinks().TryGet(Other, out _, out _));
        Assert.Equal(generation, links.Generation);

        // Pairing the same id again keeps its device id: a later pairing with it still replaces this one.
        links.Add(Other, Key, "Pixel (new)");
        links.Add(Phone, Key, "Pixel");
        Assert.Equal([(Other, "Pixel (new)")], links.SetDeviceId(Phone, Device));
    }

    [Fact]
    public void APairingWithNoDeviceIdUnusedFor30DaysGoesAndOneWithADeviceIdStays()
    {
        var clock = DateTimeOffset.Parse("2026-12-01T00:00:00Z", System.Globalization.CultureInfo.InvariantCulture);
        var links = new PairedLinks(LegacyPath, () => clock);
        links.Add(Phone, Key, "Old phone");
        links.Add(Other, Key, "New phone");
        Assert.Empty(links.SetDeviceId(Other, "0123456789abcdef0123456789abcdef"));
        const string Third = "00000000000000000000000000000003";
        links.Add(Third, Key, "Seen lately");
        var seen = clock.AddDays(20);
        DateTimeOffset? LastConnected(string address) => address == PairedLinks.AddressOf(Third) ? seen : null;

        // Not yet 30 days: nothing goes.
        clock = clock.AddHours((29 * 24) + 12);
        Assert.True(links.SweepDue);
        Assert.Empty(links.SweepIfDue(LastConnected));
        Assert.False(links.SweepDue);

        // Past 30 days, but the sweep already ran less than a day ago.
        clock = clock.AddHours(18);
        Assert.False(links.SweepDue);
        Assert.Empty(links.SweepIfDue(LastConnected));

        clock = clock.AddHours(8);
        Assert.True(links.SweepDue);
        Assert.Equal([(Phone, "Old phone")], links.SweepIfDue(LastConnected));
        Assert.Equal([(Other, "New phone"), (Third, "Seen lately")], NewLinks().List());
    }

    [Fact]
    public void ASkippedSweepWaitsADayBeforeTheNextTry()
    {
        var clock = DateTimeOffset.Parse("2026-12-01T00:00:00Z", System.Globalization.CultureInfo.InvariantCulture);
        var links = new PairedLinks(LegacyPath, () => clock);
        Assert.True(links.SweepDue);

        links.SweepSkipped();
        Assert.False(links.SweepDue);

        clock = clock.AddHours(23);
        Assert.False(links.SweepDue);
        clock = clock.AddHours(1);
        Assert.True(links.SweepDue);
    }

    [Fact]
    public void AfterADowngradeAndBackThePairingsMadeSinceStayAndThe529LineWinsForTheSamePhone()
    {
        const string Third = "00000000000000000000000000000003";
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");
        links.Add(Third, Key, "Made in 5.3");

        // 5.2.9 ran meanwhile and paired Pixel again, and a new phone: its file is back beside ours.
        WriteLegacy(LegacyLine(Phone, NewerKey, "Pixel"), LegacyLine(Other, Key, "Tablet"));
        var again = NewLinks();

        Assert.Equal(3, again.List().Count);
        Assert.True(again.TryGet(Phone, out var key, out _));
        Assert.Equal(NewerKey, key);
        Assert.True(again.TryGet(Third, out key, out _));
        Assert.Equal(Key, key);
        Assert.True(again.TryGet(Other, out _, out _));
        Assert.False(File.Exists(LegacyPath));
    }

    [Fact]
    public void The529PairingsSurviveTheSweepOnTheFirstStartHoweverLongAgoTheyWereUsed()
    {
        // The update's first start: the move runs on the server's first read, which is the startup sweep.
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"), LegacyLine(Other, NewerKey, "Tablet"));
        var clock = DateTimeOffset.Parse("2026-12-01T00:00:00Z", System.Globalization.CultureInfo.InvariantCulture);
        var links = new PairedLinks(LegacyPath, () => clock);
        var longAgo = clock.AddDays(-90);

        Assert.Empty(links.SweepIfDue(_ => longAgo));
        Assert.Equal([(Phone, "Pixel"), (Other, "Tablet")], NewLinks().List());
        Assert.False(File.Exists(LegacyPath));
        Assert.True(links.TryGet(Phone, out var key, out _));
        Assert.Equal(Key, key);
    }

    /// <summary>Flips every bit: not secret, but a key it protected is not the key, and it can be told to fail.</summary>
    private sealed class FlipProtector(bool protects = true, bool opens = true) : IKeyProtector
    {
        public string Scheme => "flip";

        public byte[]? Protect(byte[] key) => protects ? [.. key.Select(b => (byte)~b)] : null;

        public byte[]? Unprotect(byte[] stored) => opens ? [.. stored.Select(b => (byte)~b)] : null;
    }

    private PairedLinks Protected(bool protects = true, bool opens = true) =>
        new(LegacyPath, protector: new FlipProtector(protects, opens));

    [Fact]
    public void The529KeysAreProtectedWhenTheyMoveAndStillOpen()
    {
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"));

        Assert.True(Protected().TryGet(Phone, out var key, out _));

        Assert.Equal(Key, key);
        Assert.False(File.Exists(LegacyPath));
        var text = File.ReadAllText(FilePath);
        Assert.Contains("\tflip\t", text, StringComparison.Ordinal);
        Assert.DoesNotContain(Convert.ToBase64String(Key), text, StringComparison.Ordinal);
    }

    [Fact]
    public void ANewPairingIsStoredProtected()
    {
        Assert.True(Protected().Add(Phone, Key, "Pixel"));

        Assert.DoesNotContain(Convert.ToBase64String(Key), File.ReadAllText(FilePath), StringComparison.Ordinal);
        Assert.True(Protected().TryGet(Phone, out var key, out _));
        Assert.Equal(Key, key);
    }

    [Fact]
    public void WhenKeysCannotBeProtectedThe529FileMovesOverPlainAndIsProtectedLater()
    {
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"));

        Assert.True(Protected(protects: false).TryGet(Phone, out var key, out _));

        Assert.Equal(Key, key);
        Assert.False(File.Exists(LegacyPath));
        Assert.Contains("\tplain\t", File.ReadAllText(FilePath), StringComparison.Ordinal);

        // The next write with a working protector seals the plain row.
        var links = Protected();
        Assert.True(links.Add(Other, NewerKey, "Tablet"));
        Assert.DoesNotContain("\tplain\t", File.ReadAllText(FilePath), StringComparison.Ordinal);
        Assert.True(links.TryGet(Phone, out key, out _));
        Assert.Equal(Key, key);
    }

    [Fact]
    public void AGarbledNewFileRefusesEveryPhoneAndTheOldFileIsNotReadInItsPlace()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllText(FilePath, "not a pairing");
        WriteLegacy(LegacyLine(Phone, Key, "Pixel"));

        Assert.False(NewLinks().TryGet(Phone, out _, out _));
        Assert.Equal("not a pairing", File.ReadAllText(FilePath));
        Assert.True(File.Exists(LegacyPath));
    }

    private sealed class SwitchProtector : IKeyProtector
    {
        public bool Works { get; set; }

        public bool Garbles { get; set; }

        public string Scheme => "flip";

        public byte[]? Protect(byte[] key) => Works ? [.. key.Select(b => (byte)~b)] : null;

        public byte[]? Unprotect(byte[] stored) => [.. stored.Select(b => Garbles ? b : (byte)~b)];
    }

    [Fact]
    public void ForgetOneOnTheOldFileAlsoTakesThePhoneOutOfTheNewFile()
    {
        var protector = new SwitchProtector { Works = true };
        Assert.True(new PairedLinks(LegacyPath, protector: protector).Add(Phone, Key, "Pixel"));
        WriteLegacy(LegacyLine(Other, NewerKey, "Tablet"));

        // The move reads back a key that is not the one written, so it is undone and this run stays on the old file.
        protector.Garbles = true;
        var links = new PairedLinks(LegacyPath, protector: protector);

        Assert.True(links.ForgetOne(Phone));

        Assert.False(File.Exists(FilePath));
        Assert.DoesNotContain(Phone, File.ReadAllText(LegacyPath), StringComparison.Ordinal);
        Assert.Equal([(Other, "Tablet")], Protected().List());
        Assert.False(Protected().TryGet(Phone, out _, out _));
    }

    [Fact]
    public void APlainRowIsSealedByALookupOnceTheProtectorWorks()
    {
        var protector = new SwitchProtector();
        var links = new PairedLinks(LegacyPath, protector: protector);
        Assert.True(links.Add(Phone, Key, "Pixel"));
        Assert.Contains("\tplain\t", File.ReadAllText(FilePath), StringComparison.Ordinal);

        protector.Works = true;

        Assert.True(links.TryGet(Phone, out var key, out _));
        Assert.Equal(Key, key);
        Assert.DoesNotContain("\tplain\t", File.ReadAllText(FilePath), StringComparison.Ordinal);
    }

    [Fact]
    public void AFailingProtectorIsAskedToResealAtMostEveryTenSeconds()
    {
        var clock = DateTimeOffset.FromUnixTimeSeconds(1_800_000_000);
        var protector = new SwitchProtector();
        var links = new PairedLinks(LegacyPath, () => clock, protector);
        Assert.True(links.Add(Phone, Key, "Pixel"));

        // The lookup asks and fails; one straight after does not ask, so the row stays plain though it would work now.
        Assert.True(links.TryGet(Phone, out _, out _));
        protector.Works = true;
        Assert.True(links.TryGet(Phone, out _, out _));
        Assert.Contains("\tplain\t", File.ReadAllText(FilePath), StringComparison.Ordinal);

        clock += TimeSpan.FromSeconds(10);
        Assert.True(links.TryGet(Phone, out _, out _));
        Assert.DoesNotContain("\tplain\t", File.ReadAllText(FilePath), StringComparison.Ordinal);
    }

    [Fact]
    public void AKeyThatCannotBeOpenedIsReportedOnceAndThePhonePairsAgain()
    {
        Protected().Add(Phone, Key, "Pixel");
        var told = new List<string>();
        var links = Protected(opens: false);
        links.KeyUnreadable = told.Add;

        Assert.False(links.TryGet(Phone, out _, out _));
        Assert.False(links.TryGet(Phone, out _, out _));
        Assert.Equal(["Pixel"], told);
        Assert.Equal([(Phone, "Pixel")], links.List());

        // Pairing again replaces it, and a build that can open it reads the new key.
        Assert.True(links.Add(Phone, NewerKey, "Pixel"));
        Assert.True(Protected().TryGet(Phone, out var key, out _));
        Assert.Equal(NewerKey, key);
    }

    [Theory]
    [InlineData("")]
    [InlineData("0123456789ABCDEF0123456789ABCDEF")]
    [InlineData("0123456789abcdef0123456789abcde")]
    [InlineData("0123456789abcdef0123456789abcdeg")]
    [InlineData("0123456789abcdef0123456789abcdef0")]
    public void AMalformedDeviceIdChangesNothing(string deviceId)
    {
        var links = NewLinks();
        links.Add(Phone, Key, "Pixel");
        var before = File.ReadAllText(FilePath);

        Assert.False(PairedLinks.IsDeviceId(deviceId));
        Assert.Empty(links.SetDeviceId(Phone, deviceId));
        Assert.Equal(before, File.ReadAllText(FilePath));
    }

    [Fact]
    public void ATrustAddressLeadsToItsPairingAndBack()
    {
        // The trust file keeps a network phone as link:<id>; Forget in the Security window must reach the bare id.
        Assert.Equal(Phone, PairedLinks.IdOf("link:" + Phone));
        Assert.Equal(Phone.ToUpperInvariant(), PairedLinks.IdOf("LINK:" + Phone.ToUpperInvariant()));
        Assert.Null(PairedLinks.IdOf("AA:BB:CC:DD:EE:FF"));
        Assert.Null(PairedLinks.IdOf(Phone));
        Assert.Equal("link:" + Phone, PairedLinks.AddressOf(Phone.ToUpperInvariant()));
    }

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }
}
