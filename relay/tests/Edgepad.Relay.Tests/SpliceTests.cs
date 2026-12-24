using System.Security.Cryptography;
using Xunit;

namespace Edgepad.Relay.Tests;

public sealed class SpliceTests
{
    private static CancellationToken Ct => TestContext.Current.CancellationToken;

    private static async Task<(Client Waiting, Client Joining)> Pair(Relay relay)
    {
        var waiting = await relay.Wait();
        var joining = await relay.Send("/v1/join");
        await waiting.ReadHead();
        await joining.ReadHead();
        await waiting.Read(1);
        await joining.Read(1);
        return (waiting, joining);
    }

    [Fact]
    public async Task BothSidesAreUpgradedAndToldTheyAreJoined()
    {
        await using var relay = await Relay.Start();
        var waiting = await relay.Wait();

        var joining = await relay.Send("/v1/join");

        var first = await waiting.ReadHead();
        var second = await joining.ReadHead();
        Assert.StartsWith("HTTP/1.1 101", first);
        Assert.StartsWith("HTTP/1.1 101", second);
        Assert.Contains("Upgrade: edgepad-relay", first);
        Assert.Contains("Upgrade: edgepad-relay", second);
        Assert.Equal(new byte[] { 1 }, await waiting.Read(1));
        Assert.Equal(new byte[] { 1 }, await joining.Read(1));
    }

    [Fact]
    public async Task BytesPassBothWaysUnchanged()
    {
        await using var relay = await Relay.Start();
        var (waiting, joining) = await Pair(relay);
        var up = RandomNumberGenerator.GetBytes(1024 * 1024);
        var down = RandomNumberGenerator.GetBytes(1024 * 1024);

        var sent = Task.WhenAll(waiting.Stream.WriteAsync(up, Ct).AsTask(), joining.Stream.WriteAsync(down, Ct).AsTask());
        var received = await Task.WhenAll(joining.Read(up.Length), waiting.Read(down.Length));
        await sent;

        Assert.Equal(up, received[0]);
        Assert.Equal(down, received[1]);
    }

    [Fact]
    public async Task TheLastBytesArriveAndThenTheOtherSideIsClosed()
    {
        await using var relay = await Relay.Start();
        var (waiting, joining) = await Pair(relay);

        await waiting.Write("bye");
        var last = await joining.ReadText(3);
        waiting.HalfClose();

        Assert.Equal("bye", last);
        Assert.True(await joining.Closed());
    }

    [Fact]
    public async Task ASilentSpliceIsCut()
    {
        await using var relay = await Relay.Start(new RelayOptions { Idle = TimeSpan.FromSeconds(1) });

        var (waiting, joining) = await Pair(relay);

        Assert.True(await waiting.Closed());
        Assert.True(await joining.Closed());
    }

    [Fact]
    public async Task BytesKeepASpliceAlivePastTheIdleTime()
    {
        await using var relay = await Relay.Start(new RelayOptions { Idle = TimeSpan.FromSeconds(2) });
        var (waiting, joining) = await Pair(relay);

        var echoed = await SlowExchange(waiting, joining, times: 6, gap: TimeSpan.FromMilliseconds(500));

        Assert.Equal("xxxxxx", echoed);
    }

    private static async Task<string> SlowExchange(Client from, Client to, int times, TimeSpan gap)
    {
        var got = "";
        for (var i = 0; i < times; i++)
        {
            await Task.Delay(gap, Ct);
            await from.Write("x");
            got += await to.ReadText(1);
        }

        return got;
    }

    [Fact]
    public async Task StoppingAnswersWaitersAndEndsSplices()
    {
        await using var relay = await Relay.Start();
        var (waiting, joining) = await Pair(relay);
        var lonely = await relay.Wait(id: 'c');

        await relay.Stop();

        Assert.Equal(503, await lonely.ReadStatus());
        Assert.True(await waiting.Closed());
        Assert.True(await joining.Closed());
    }
}
