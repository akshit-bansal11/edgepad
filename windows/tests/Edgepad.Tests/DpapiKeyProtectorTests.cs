using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class DpapiKeyProtectorTests : IDisposable
{
    private static readonly byte[] Key = [.. Enumerable.Range(0, 32).Select(i => (byte)i)];
    private static readonly byte[] NotABlob = [1, 2, 3];

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-dpapi-" + Guid.NewGuid().ToString("N"));

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void AKeyRoundTripsAndIsNotTheKey()
    {
        var protector = new DpapiKeyProtector();

        var stored = protector.Protect(Key);

        Assert.NotNull(stored);
        Assert.NotEqual(Key, stored);
        Assert.Equal(Key, protector.Unprotect(stored));
        Assert.Null(protector.Unprotect(NotABlob));
    }

    [Fact]
    public void PairingsAreKeptUnderDpapiAndNeverInTheClear()
    {
        var legacy = Path.Combine(dir, "paired-links.txt");
        Directory.CreateDirectory(dir);
        File.WriteAllText(legacy, $"00112233445566778899aabbccddeeff\t{Convert.ToBase64String(Key)}\tPixel\n");

        var links = new PairedLinks(legacy, protector: new DpapiKeyProtector());

        Assert.True(links.TryGet("00112233445566778899aabbccddeeff", out var key, out _));
        Assert.Equal(Key, key);
        Assert.False(File.Exists(legacy));
        var text = File.ReadAllText(Path.Combine(dir, PairedLinks.FileName));
        Assert.Contains("\tdpapi\t", text, StringComparison.Ordinal);
        Assert.DoesNotContain(Convert.ToBase64String(Key), text, StringComparison.Ordinal);
    }
}
