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

        public string? Start(string ssid, string passphrase)
        {
            Starts++;
            WhileStarting?.Invoke();
            return Ip;
        }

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

    [Fact]
    public void QuittingStopsIt()
    {
        var host = Host();
        _ = host.Ask(new object(), () => true, () => false);
        host.Dispose();
        Assert.Equal(1, radio.Stops);
    }
}
