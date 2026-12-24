using Xunit;

namespace Edgepad.Relay.Tests;

public sealed class PairingTests
{
    private static CancellationToken Ct => TestContext.Current.CancellationToken;

    [Fact]
    public async Task HealthzAnswers200()
    {
        await using var relay = await Relay.Start();
        var client = await relay.Connect();

        await client.Write("GET /healthz HTTP/1.1\r\nHost: relay\r\n\r\n");

        Assert.Equal(200, await client.ReadStatus());
    }

    [Theory]
    [InlineData("Edgepad-Id: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "Edgepad-Id: aaaa")]
    [InlineData("Edgepad-Id: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "Edgepad-Id: AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")]
    [InlineData("Edgepad-Id: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "Edgepad-Id: gggggggggggggggggggggggggggggggg")]
    [InlineData("Edgepad-Token: bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Edgepad-Token: bbbb")]
    [InlineData("Edgepad-Kind: main", "Edgepad-Kind: other")]
    [InlineData("Upgrade: edgepad-relay", "Upgrade: websocket")]
    [InlineData("Connection: Upgrade", "Connection: keep-alive")]
    public async Task ABadRequestIsAnswered400(string good, string bad)
    {
        await using var relay = await Relay.Start();
        var client = await relay.Connect();
        var request = "GET /v1/wait HTTP/1.1\r\nHost: relay\r\nConnection: Upgrade\r\nUpgrade: edgepad-relay\r\n"
            + $"Edgepad-Id: {new string('a', 32)}\r\nEdgepad-Token: {new string('b', 64)}\r\nEdgepad-Kind: main\r\n\r\n";

        await client.Write(request.Replace(good, bad, StringComparison.Ordinal));

        Assert.Equal(400, await client.ReadStatus());
    }

    [Theory]
    [InlineData('a', 'c', "main")]
    [InlineData('c', 'b', "main")]
    [InlineData('a', 'b', "bulk")]
    public async Task AJoinThatMatchesNoWaiterIs404AndTheWaiterStays(char id, char token, string kind)
    {
        await using var relay = await Relay.Start();
        await relay.Wait();

        var joining = await relay.Send("/v1/join", id, token, kind);

        Assert.Equal(404, await joining.ReadStatus());
        Assert.Equal(1, relay.Pairing.Waiting);
    }

    [Fact]
    public async Task AnotherTokenCannotTakeAWaitersPlace()
    {
        await using var relay = await Relay.Start();
        var first = await relay.Wait();

        var second = await relay.Send("/v1/wait", token: 'c');
        Assert.Equal(409, await second.ReadStatus());
        await relay.Send("/v1/join");

        Assert.Equal(101, await first.ReadStatus());
    }

    [Fact]
    public async Task TheSameTokenReplacesTheWaiter()
    {
        await using var relay = await Relay.Start();
        var old = await relay.Wait();

        var next = await relay.Send("/v1/wait");
        Assert.Equal(410, await old.ReadStatus());
        await relay.Send("/v1/join");

        Assert.Equal(101, await next.ReadStatus());
    }

    [Fact]
    public async Task AWaiterWithNoPartnerExpires()
    {
        await using var relay = await Relay.Start(new RelayOptions { WaitExpiry = TimeSpan.FromSeconds(1) });

        var waiting = await relay.Send("/v1/wait");
        var status = await waiting.ReadStatus();
        var late = await relay.Send("/v1/join");

        Assert.Equal(408, status);
        Assert.Equal(404, await late.ReadStatus());
    }

    [Fact]
    public async Task AWaiterThatLeavesIsForgotten()
    {
        await using var relay = await Relay.Start();
        var waiting = await relay.Wait();

        waiting.Dispose();
        await Relay.Until(() => relay.Pairing.Waiting == 0);
        var late = await relay.Send("/v1/join");

        Assert.Equal(404, await late.ReadStatus());
    }

    [Fact]
    public async Task WaitersPastTheLimitAreRefused()
    {
        await using var relay = await Relay.Start(new RelayOptions { MaxWaiters = 1 });
        await relay.Wait();

        var over = await relay.Send("/v1/wait", id: 'c');

        Assert.Equal(503, await over.ReadStatus());
    }

    [Fact]
    public async Task SplicesPastTheLimitAreRefusedAndTheWaiterStays()
    {
        await using var relay = await Relay.Start(new RelayOptions { MaxSplices = 1 });
        var first = await relay.Wait();
        await relay.Send("/v1/join");
        await first.ReadHead();
        await relay.Wait(id: 'c');

        var over = await relay.Send("/v1/join", id: 'c');

        Assert.Equal(503, await over.ReadStatus());
        Assert.Equal(1, relay.Pairing.Waiting);
    }

    [Fact]
    public async Task RequestHeadersOverTheSizeLimitAreRefused()
    {
        await using var relay = await Relay.Start();
        var client = await relay.Connect();

        await client.Write($"GET /healthz HTTP/1.1\r\nHost: relay\r\nX-Big: {new string('a', 5000)}\r\n\r\n");

        Assert.Equal(431, await client.ReadStatus());
    }

    [Fact]
    public async Task AClientThatNeverFinishesItsHeadersIsCutOff()
    {
        await using var relay = await Relay.Start(new RelayOptions { HeaderTimeout = TimeSpan.FromSeconds(1) });
        var client = await relay.Connect();

        await client.Write("GET /healthz HTTP/1.1\r\nHost: relay\r\n");
        await Task.Delay(TimeSpan.FromSeconds(1), Ct);

        Assert.True(await client.Closed());
    }
}
