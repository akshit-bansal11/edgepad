using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class LinuxKeyProtectorTests : IDisposable
{
    private const string Phone = "00112233445566778899aabbccddeeff";
    private const string Other = "ffeeddccbbaa99887766554433221100";

    private static readonly byte[] Key = [.. Enumerable.Range(0, 32).Select(i => (byte)i)];
    private static readonly byte[] Wrap = [.. Enumerable.Range(50, 32).Select(i => (byte)i)];
    private static readonly byte[] OtherWrap = [.. Enumerable.Range(150, 32).Select(i => (byte)i)];

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-keyring-" + Guid.NewGuid().ToString("N"));

    private string Legacy => Path.Combine(dir, "paired-links.txt");

    private string Pairings => Path.Combine(dir, PairedLinks.FileName);

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    private static LinuxKeyProtector With(byte[]? wrap) => new(_ => wrap);

    [Fact]
    public void AKeyRoundTripsAndIsNotTheKey()
    {
        var protector = With(Wrap);

        var stored = protector.Protect(Key);

        Assert.NotNull(stored);
        Assert.Equal(12 + Key.Length + 16, stored.Length);
        Assert.False(stored.AsSpan().IndexOf(Key) >= 0);
        Assert.Equal(Key, protector.Unprotect(stored));
        Assert.Null(protector.Unprotect([1, 2, 3]));
    }

    [Fact]
    public void AChangedByteGivesNull()
    {
        var protector = With(Wrap);
        var stored = protector.Protect(Key)!;

        foreach (var at in new[] { 0, 12, stored.Length - 1 })
        {
            var tampered = stored.ToArray();
            tampered[at] ^= 1;
            Assert.Null(protector.Unprotect(tampered));
        }
    }

    [Fact]
    public void AWrongWrappingKeyGivesNull()
    {
        var stored = With(Wrap).Protect(Key)!;

        Assert.Null(With(OtherWrap).Unprotect(stored));
        Assert.Null(With(null).Unprotect(stored));
    }

    [Fact]
    public void WithNoKeyringTheKeysStayPlainAndThePairingStillWorks()
    {
        var links = new PairedLinks(Legacy, protector: With(null));

        Assert.True(links.Add(Phone, Key, "Pixel"));

        Assert.Contains("\tplain\t", File.ReadAllText(Pairings), StringComparison.Ordinal);
        Assert.True(new PairedLinks(Legacy, protector: With(null)).TryGet(Phone, out var key, out _));
        Assert.Equal(Key, key);
    }

    [Fact]
    public void WithNoKeyringThe529FileStillMovesOver()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllText(Legacy, $"{Phone}\t{Convert.ToBase64String(Key)}\tPixel\n");

        Assert.True(new PairedLinks(Legacy, protector: With(null)).TryGet(Phone, out var key, out _));

        Assert.Equal(Key, key);
        Assert.False(File.Exists(Legacy));
        Assert.Contains("\tplain\t", File.ReadAllText(Pairings), StringComparison.Ordinal);
    }

    [Fact]
    public void The529KeysMoveOverEncrypted()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllText(Legacy, $"{Phone}\t{Convert.ToBase64String(Key)}\tPixel\n");

        Assert.True(new PairedLinks(Legacy, protector: With(Wrap)).TryGet(Phone, out var key, out _));

        Assert.Equal(Key, key);
        Assert.False(File.Exists(Legacy));
        var text = File.ReadAllText(Pairings);
        Assert.Contains("\tsecretservice\t", text, StringComparison.Ordinal);
        Assert.DoesNotContain(Convert.ToBase64String(Key), text, StringComparison.Ordinal);
    }

    [Fact]
    public void PlainRowsAreEncryptedTheNextTimeTheFileIsWritten()
    {
        // A 5.3.0 build before this one, or a start with no keyring, left the key plain.
        Assert.True(new PairedLinks(Legacy, protector: With(null)).Add(Phone, Key, "Pixel"));

        var links = new PairedLinks(Legacy, protector: With(Wrap));
        Assert.True(links.TryGet(Phone, out var key, out _));
        Assert.Equal(Key, key);
        Assert.True(links.Add(Other, Key, "Tablet"));

        var text = File.ReadAllText(Pairings);
        Assert.DoesNotContain("\tplain\t", text, StringComparison.Ordinal);
        Assert.DoesNotContain(Convert.ToBase64String(Key), text, StringComparison.Ordinal);
        Assert.True(new PairedLinks(Legacy, protector: With(Wrap)).TryGet(Phone, out key, out _));
        Assert.Equal(Key, key);
    }

    [Fact]
    public void AnEncryptedKeyWithTheKeyringGoneMeansThePhonePairsAgain()
    {
        Assert.True(new PairedLinks(Legacy, protector: With(Wrap)).Add(Phone, Key, "Pixel"));
        var told = new List<string>();
        var links = new PairedLinks(Legacy, protector: With(null)) { KeyUnreadable = told.Add };

        Assert.False(links.TryGet(Phone, out _, out _));
        Assert.Equal(["Pixel"], told);
    }

    [Fact]
    public void ALockedKeyringMakesThePhoneWaitAndTheKeyOpensOnceItIsUnlocked()
    {
        Assert.True(new PairedLinks(Legacy, protector: With(Wrap)).Add(Phone, Key, "Pixel"));
        var locked = true;
        var told = new List<string>();
        var links = new PairedLinks(Legacy, protector: new LinuxKeyProtector(_ => locked ? null : Wrap, () => locked)) { KeyUnreadable = told.Add };

        Assert.False(links.TryGet(Phone, out _, out _, out var later));
        Assert.True(later);
        Assert.Empty(told);

        locked = false;
        Assert.True(links.TryGet(Phone, out var key, out _, out later));
        Assert.False(later);
        Assert.Equal(Key, key);
    }
}
