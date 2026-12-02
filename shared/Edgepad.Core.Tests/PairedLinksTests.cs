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

    private string FilePath => Path.Combine(dir, "paired-links.txt");

    private PairedLinks NewLinks() => new(FilePath);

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
