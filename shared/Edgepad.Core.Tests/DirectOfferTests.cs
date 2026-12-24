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
        Assert.NotNull(DirectOffer.Parse($"{ssid}\n{passphrase}\n192.168.137.1"));
        Assert.NotEqual(passphrase, DirectOffer.NewCredentials().Passphrase);
    }
}
