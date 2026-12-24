using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class DirectOfferTests
{
    [Fact]
    public void TheSharedVectorsParseOrAreRefused()
    {
        var lines = Fixtures.Lines("direct-vectors.txt");
        Assert.NotEmpty(lines);
        foreach (var line in lines)
        {
            var cut = line.IndexOf(' ');
            var payload = line[(cut + 1)..].Replace("\\n", "\n", StringComparison.Ordinal);
            var offer = DirectOffer.Parse(payload);
            if (line[..cut] == "ok")
            {
                Assert.Equal(payload, offer?.Format());
            }
            else
            {
                Assert.True(offer is null, line);
            }
        }
    }

    [Fact]
    public void NewCredentialsMakeAValidOfferAndAreNewEveryTime()
    {
        var (ssid, passphrase) = DirectOffer.NewCredentials();
        Assert.Equal(0, DirectOffer.Parse(DirectOffer.Format(ssid, passphrase, "192.168.137.1", 0))?.Frequency);
        Assert.Equal(5745, DirectOffer.Parse(DirectOffer.Format(ssid, passphrase, "192.168.137.1", 5745))?.Frequency);
        Assert.NotEqual(passphrase, DirectOffer.NewCredentials().Passphrase);
    }
}
