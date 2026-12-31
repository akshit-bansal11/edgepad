using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The rate rules against made-up connections, one judged second at a time.</summary>
public sealed class RateControlTests
{
    private readonly RateControl rate = new();
    private long now;

    public RateControlTests() => rate.Tick(0);

    private void Seconds(int count, int roundTrip = 20, int missed = 0, double work = 5)
    {
        for (var i = 0; i < count; i++)
        {
            var due = rate.Fps;
            for (var n = 0; n < due - missed; n++)
            {
                rate.Sent();
                rate.Acked(roundTrip);
                rate.Worked(work);
            }

            for (var n = 0; n < missed; n++)
            {
                rate.Missed();
            }

            rate.Tick(now += 1000);
        }
    }

    [Fact]
    public void AGoodConnectionClimbsToTheCapAndItsBitrateCeiling()
    {
        rate.Ask(120, fixedRate: false);
        Assert.Equal(60, rate.Fps);
        Seconds(5);
        Assert.Equal(90, rate.Fps);
        Seconds(5);
        Assert.Equal(120, rate.Fps);
        Seconds(120);
        Assert.Equal(120, rate.Fps);
        Assert.Equal(30_000_000, rate.Bitrate);
    }

    [Fact]
    public void ASlowConnectionLowersTheBitrateBeforeTheRate()
    {
        Seconds(1);
        Seconds(1, missed: 20);
        Assert.Equal((60, 4_500_000), (rate.Fps, rate.Bitrate));
        Seconds(1, missed: 20);
        Assert.Equal(60, rate.Fps);
        Seconds(1, missed: 20);
        Assert.Equal(45, rate.Fps);
        Seconds(30, missed: 20);
        Assert.Equal(24, rate.Fps);
        Assert.Equal(SendWindow.MinBitrate, rate.Bitrate);
    }

    [Fact]
    public void ALateRoundTripIsTroubleAndShrinksTheWindow()
    {
        Seconds(2, roundTrip: 100);
        var wide = rate.InFlight;
        Assert.Equal(7, wide);
        Seconds(1, roundTrip: 180);
        Assert.True(rate.Bitrate < SendWindow.StartBitrate);
        Assert.True(rate.InFlight < wide);
    }

    [Fact]
    public void AStepUpThatFailsAtOnceDoublesTheWait()
    {
        rate.Ask(90, fixedRate: false);
        Seconds(5);
        Assert.Equal(90, rate.Fps);
        Seconds(1, work: 10);
        Assert.Equal(60, rate.Fps);
        Seconds(9);
        Assert.Equal(60, rate.Fps);
        Seconds(1);
        Assert.Equal(90, rate.Fps);
    }

    [Fact]
    public void WorkAboveItsShareStepsDownAtOnceAndKeepsTheBitrate()
    {
        Seconds(1, work: 15);
        Assert.Equal((45, SendWindow.StartBitrate), (rate.Fps, rate.Bitrate));
    }

    [Theory]
    [InlineData(30, 30)]
    [InlineData(50, 50)]
    [InlineData(120, 60)]
    public void TheCapIsAStepAndTheStartIsNeverAboveIt(int asked, int start)
    {
        rate.Ask(asked, fixedRate: false);
        Assert.Equal(start, rate.Fps);
        Seconds(20);
        Assert.Equal(asked, rate.Fps);
    }

    [Fact]
    public void AFixedRateStaysAndOnlyTheBitrateMoves()
    {
        rate.Ask(100, fixedRate: true);
        Seconds(10, missed: 40, work: 50);
        Assert.Equal((100, SendWindow.MinBitrate), (rate.Fps, rate.Bitrate));
    }

    [Fact]
    public void TheScreenAndThePathBoundEvenAFixedRate()
    {
        rate.Ask(120, fixedRate: true);
        rate.Bound(60, 120);
        Assert.Equal(60, rate.Fps);
        rate.Bound(144, 30);
        Assert.Equal(30, rate.Fps);
        rate.Bound(144, 120);
        Assert.Equal(120, rate.Fps);
    }

    [Fact]
    public void TheWindowHoldsTheRateTimesTheRoundTripAndOne()
    {
        Assert.Equal(3, rate.InFlight);
        rate.Acked(50);
        Assert.Equal(4, rate.InFlight);
        rate.Acked(5);
        rate.Ask(120, fixedRate: true);
        Seconds(1, roundTrip: 500);
        Assert.InRange(rate.InFlight, 3, 12);
    }

    [Fact]
    public void AStillScreenIsNeitherCalmNorTrouble()
    {
        rate.Ask(120, fixedRate: false);
        for (var i = 0; i < 30; i++)
        {
            rate.Tick(now += 1000);
        }

        Assert.Equal((60, SendWindow.StartBitrate), (rate.Fps, rate.Bitrate));
    }

    [Fact]
    public void ANearlyStillScreenWithSlowRoundTripsKeepsItsRateAndBitrate()
    {
        Seconds(1, roundTrip: 14);
        for (var i = 0; i < 60; i++)
        {
            Few(3, i % 2 == 0 ? 31 : 77);
        }

        Assert.Equal((60, SendWindow.StartBitrate), (rate.Fps, rate.Bitrate));
        Seconds(2, roundTrip: 14);
        Assert.Equal((60, SendWindow.StartBitrate), (rate.Fps, rate.Bitrate));
    }

    [Fact]
    public void FewPicturesWithAMissedOneStillLowerTheBitrate()
    {
        Few(3, 20, missed: 1);
        Assert.True(rate.Bitrate < SendWindow.StartBitrate);
    }

    [Fact]
    public void FewPicturesThatTakeTooLongToMakeStillStepDown()
    {
        Few(3, 20, work: 500);
        Assert.Equal(45, rate.Fps);
    }

    [Fact]
    public void TenLatePicturesASecondStillLowerTheBitrate()
    {
        Seconds(1, roundTrip: 14);
        Few(10, 77);
        Assert.True(rate.Bitrate < SendWindow.StartBitrate);
    }

    private void Few(int pictures, int roundTrip, int missed = 0, double work = 5)
    {
        for (var n = 0; n < pictures; n++)
        {
            rate.Sent();
            rate.Acked(roundTrip);
            rate.Worked(work);
        }

        for (var n = 0; n < missed; n++)
        {
            rate.Missed();
        }

        rate.Tick(now += 1000);
    }
}
