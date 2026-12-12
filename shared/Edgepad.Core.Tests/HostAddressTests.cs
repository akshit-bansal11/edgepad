using System.Net;
using Edgepad.Net;
using Xunit;

namespace Edgepad.Tests;

public sealed class HostAddressTests
{
    [Theory]
    [InlineData("::ffff:192.168.1.23", "192.168.1.23")]
    [InlineData("192.168.1.23", "192.168.1.23")]
    [InlineData("fe80::1%3", "fe80::1")]
    [InlineData("fe80::1", "fe80::1")]
    [InlineData("2001:db8::5", "2001:db8::5")]
    public void OneHostHasOneKey(string seen, string key)
    {
        Assert.Equal(IPAddress.Parse(key), HostAddress.Key(IPAddress.Parse(seen)));
        Assert.Equal(key, HostAddress.Key(IPAddress.Parse(seen)).ToString());
    }

    [Fact]
    public void TheSameLinkLocalHostOnTwoAdaptersIsOneKey() =>
        Assert.Equal(HostAddress.Key(IPAddress.Parse("fe80::1%3")), HostAddress.Key(IPAddress.Parse("fe80::1%7")));

    [Fact]
    public void UnmappedKeepsTheScope() =>
        Assert.Equal(3L, HostAddress.Unmapped(IPAddress.Parse("fe80::1%3")).ScopeId);
}
