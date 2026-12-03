using System.Net;
using Edgepad.Net;
using Xunit;

namespace Edgepad.Tests;

public sealed class LocalNetworkTests
{
    // A Wi-Fi /24, a USB tether /24 and a global IPv6 /64, as a laptop might have them.
    private static readonly (IPAddress, int)[] Own =
    [
        (IPAddress.Parse("192.168.1.10"), 24),
        (IPAddress.Parse("192.168.42.129"), 24),
        (IPAddress.Parse("2001:db8:1:2::5"), 64),
    ];

    [Theory]
    [InlineData("192.168.1.23")]
    [InlineData("::ffff:192.168.1.23")]
    [InlineData("192.168.42.17")]
    [InlineData("2001:db8:1:2:abcd::9")]
    [InlineData("fe80::1234")]
    [InlineData("169.254.3.4")]
    [InlineData("127.0.0.1")]
    [InlineData("::1")]
    public void APhoneOnTheLaptopsOwnNetworksIsLocal(string remote) =>
        Assert.True(LocalNetwork.IsLocal(IPAddress.Parse(remote), Own));

    [Theory]
    [InlineData("192.168.2.23")]
    [InlineData("8.8.8.8")]
    [InlineData("2001:db8:1:3::9")]
    [InlineData("2a00:1450::1")]
    [InlineData("255.255.255.255")]
    public void AnyOtherAddressIsNot(string remote) =>
        Assert.False(LocalNetwork.IsLocal(IPAddress.Parse(remote), Own));

    [Theory]
    [InlineData("100.101.102.103", true)]
    [InlineData("100.127.0.9", true)]
    [InlineData("100.128.0.9", false)]
    [InlineData("fd7a:115c:a1e0::77", true)]
    [InlineData("fd7a:115c:a1e1::77", false)]
    public void ATailscalePeerIsLocalThoughTheTunnelIsASingleAddress(string remote, bool local)
    {
        // Tailscale gives the laptop a /32 and a /128 on its tunnel; its peers are elsewhere in the tailnet's ranges.
        (IPAddress, int)[] tunnel = [(IPAddress.Parse("100.64.5.6"), 32), (IPAddress.Parse("fd7a:115c:a1e0::5"), 128)];
        Assert.Equal(local, LocalNetwork.IsLocal(IPAddress.Parse(remote), tunnel));
    }

    [Fact]
    public void ACarrierGradeNatLinkKeepsItsOwnPrefix()
    {
        // A provider's 100.64.0.0/10 address with a real prefix: its other customers are not this laptop's network.
        (IPAddress, int)[] cgnat = [(IPAddress.Parse("100.70.1.2"), 22)];
        Assert.True(LocalNetwork.IsLocal(IPAddress.Parse("100.70.3.9"), cgnat));
        Assert.False(LocalNetwork.IsLocal(IPAddress.Parse("100.90.3.9"), cgnat));
    }

    [Fact]
    public void APrefixThatEndsInsideAByteIsHonoured()
    {
        (IPAddress, int)[] own = [(IPAddress.Parse("10.0.0.130"), 25)];

        Assert.True(LocalNetwork.IsLocal(IPAddress.Parse("10.0.0.200"), own));
        Assert.False(LocalNetwork.IsLocal(IPAddress.Parse("10.0.0.100"), own));
    }
}
