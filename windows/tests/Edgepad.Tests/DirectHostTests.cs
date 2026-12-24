using Edgepad.Network;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class DirectHostTests
{
    private sealed class FakeRadio : IDirectRadio
    {
        public string? Ip { get; set; } = "192.168.137.1";

        public Action? WhileStarting { get; set; }

        public int Starts { get; private set; }

        public int Stops { get; private set; }

        public string? Start(string ssid, string passphrase, int way, string peer)
        {
            Starts++;
            WhileStarting?.Invoke();
            return Ip;
        }

        public int Mhz { get; set; } = 5745;

        public (int Mhz, string Why) Frequency() => (Mhz, Mhz > 0 ? "" : "Wi-Fi is not connected");

        public void Stop() => Stops++;

        public bool Up { get; set; } = true;
    }

    [Fact]
    public void AnAbortedGroupIsNeverOfferedAndIsStopped()
    {
        using var host = Host();
        var owner = new object();
        Assert.NotEqual("", host.Ask(owner, () => true, () => false));
        radio.Up = false;
        Assert.Equal("", host.Ask(owner, () => true, () => false));
        Assert.Equal(1, radio.Stops);
    }

    private readonly FakeRadio radio = new();
    private long clock = 100_000;

    private DirectHost Host() => new(radio, () => clock);

    [Fact]
    public void OneGroupAtATimeAndTheSameOfferToItsOwner()
    {
        using var host = Host();
        var first = new object();
        var offer = host.Ask(first, () => true, () => false);
        Assert.NotNull(DirectOffer.Parse(offer));
        Assert.Equal(offer, host.Ask(first, () => true, () => false));
        Assert.Equal("", host.Ask(new object(), () => true, () => false));
        Assert.Equal(1, radio.Starts);
    }

    [Fact]
    public void TheOwnersEndStopsItAndNobodyElses()
    {
        using var host = Host();
        var owner = new object();
        _ = host.Ask(owner, () => true, () => false);
        host.Stop(new object());
        Assert.Equal(0, radio.Stops);
        host.Stop(owner);
        host.Stop(owner);
        Assert.Equal(1, radio.Stops);
    }

    [Fact]
    public void ASessionThatEndsWhileTheRadioStartsGetsNothing()
    {
        using var host = Host();
        var owner = new object();
        radio.WhileStarting = () => host.Stop(owner);
        Assert.Equal("", host.Ask(owner, () => true, () => false));
        Assert.Equal(1, radio.Stops);
        Assert.Equal("", host.Ask(owner, () => false, () => false));
        Assert.Equal(1, radio.Starts);
    }

    [Fact]
    public void ARadioThatCannotAnswersEmptyAndStartsAreSpaced()
    {
        using var host = Host();
        radio.Ip = null;
        Assert.Equal("", host.Ask(new object(), () => true, () => false));
        Assert.Equal("", host.Ask(new object(), () => true, () => false));
        Assert.Equal(1, radio.Starts);
        clock += (long)DirectHost.StartSpacing.TotalMilliseconds;
        _ = host.Ask(new object(), () => true, () => false);
        Assert.Equal(2, radio.Starts);
    }

    [Fact]
    public void AnUnusedGroupGoesAfterTheIdleLimit()
    {
        using var host = Host();
        var busy = true;
        _ = host.Ask(new object(), () => true, () => busy);
        clock += 120_000;
        host.Tick();
        Assert.Equal(0, radio.Stops);
        busy = false;
        host.Tick();
        clock += (long)DirectHost.IdleLimit.TotalMilliseconds;
        host.Tick();
        Assert.Equal(1, radio.Stops);
    }

    [Theory]
    [InlineData(5745)]
    [InlineData(0)]
    public void TheOfferCarriesTheGroupsFrequencyWhenKnown(int mhz)
    {
        using var host = Host();
        radio.Mhz = mhz;
        var offer = DirectOffer.Parse(host.Ask(new object(), () => true, () => false));
        Assert.Equal(mhz, offer?.Frequency);
        Assert.True(host.Serves(System.Net.IPAddress.Parse("192.168.137.1")));
        Assert.False(host.Serves(System.Net.IPAddress.Parse("192.168.137.2")));
    }

    [Theory]
    [InlineData(1u, 2412)]
    [InlineData(13u, 2472)]
    [InlineData(14u, 2484)]
    [InlineData(36u, 5180)]
    [InlineData(149u, 5745)]
    [InlineData(0u, 0)]
    [InlineData(20u, 0)]
    [InlineData(233u, 0)]
    public void AChannelNumberNamesItsFrequency(uint channel, int mhz) => Assert.Equal(mhz, StationChannel.Megahertz(channel));

    [Fact]
    public void TheNextWayTakesTheLastOneDownFirst()
    {
        using var host = Host();
        var owner = new object();
        _ = host.Ask(owner, () => true, () => false, "1\n");
        var paired = host.Ask(owner, () => true, () => false, "2\nPhone");
        Assert.Equal(5, paired.Split('\n').Length);
        Assert.Equal(2, radio.Starts);
        Assert.Equal(1, radio.Stops);
    }

    [Fact]
    public void QuittingStopsIt()
    {
        var host = Host();
        _ = host.Ask(new object(), () => true, () => false);
        host.Dispose();
        Assert.Equal(1, radio.Stops);
    }
}
