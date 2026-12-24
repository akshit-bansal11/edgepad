using System.Net;
using Xunit;

namespace Edgepad.Relay.Tests;

public sealed class AddressLimitTests
{
    /// <summary>The tests' own loopback address stands in for the proxy.</summary>
    private static readonly IPNetwork Proxy = IPNetwork.Parse("127.0.0.0/8");

    [Theory]
    [InlineData("192.0.2.1", "192.0.2.1", 429)]
    [InlineData("192.0.2.1", "192.0.2.2", 101)]
    [InlineData("2001:db8:0:1::1", "2001:db8:0:1::2", 429)]
    [InlineData("2001:db8:0:1::1", "2001:db8:0:2::1", 101)]
    public async Task OneAddressHoldsOnlySoManyConnections(string first, string second, int status)
    {
        await using var relay = await Relay.Start(new RelayOptions { TrustedProxy = Proxy, ConnectionsPerAddress = 1 });
        await relay.Wait(from: first);
        await relay.Wait(id: 'c', from: "198.51.100.9");

        var next = await relay.Send("/v1/join", id: 'c', from: second);

        Assert.Equal(status, await next.ReadStatus());
    }

    [Fact]
    public async Task OneAddressMakesOnlySoManyRequestsAMinute()
    {
        await using var relay = await Relay.Start(new RelayOptions { TrustedProxy = Proxy, RequestsPerMinute = 2 });
        var one = await relay.Send("/v1/join", from: "192.0.2.1");
        await one.ReadStatus();
        var two = await relay.Send("/v1/join", from: "192.0.2.1");
        await two.ReadStatus();

        var three = await relay.Send("/v1/join", from: "192.0.2.1");
        var other = await relay.Send("/v1/join", from: "192.0.2.2");

        var refused = await three.ReadHead();
        Assert.StartsWith("HTTP/1.1 429", refused);
        Assert.Contains("Retry-After: 1", refused);
        Assert.Equal(404, await other.ReadStatus());
    }

    [Fact]
    public async Task OnlyTheProxysOwnEntryInXForwardedForCounts()
    {
        await using var relay = await Relay.Start(new RelayOptions { TrustedProxy = Proxy, RequestsPerMinute = 1 });
        var one = await relay.Send("/v1/join", from: "192.0.2.1, 192.0.2.9");
        await one.ReadStatus();

        var two = await relay.Send("/v1/join", from: "192.0.2.2, 192.0.2.9");

        Assert.Equal(429, await two.ReadStatus());
    }

    [Fact]
    public async Task XForwardedForFromAnyoneElseIsIgnored()
    {
        await using var relay = await Relay.Start(new RelayOptions { RequestsPerMinute = 1 });
        var one = await relay.Send("/v1/join", from: "192.0.2.1");
        await one.ReadStatus();

        var two = await relay.Send("/v1/join", from: "192.0.2.2");

        Assert.Equal(429, await two.ReadStatus());
    }

    [Theory]
    [InlineData(null)]
    [InlineData("not-an-address")]
    public async Task AProxyThatNamesNoClientIsRefused(string? from)
    {
        await using var relay = await Relay.Start(new RelayOptions { TrustedProxy = Proxy });

        var client = await relay.Send("/v1/wait", from: from);

        Assert.Equal(403, await client.ReadStatus());
    }
}
