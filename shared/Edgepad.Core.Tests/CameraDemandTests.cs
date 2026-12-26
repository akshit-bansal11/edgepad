using Edgepad.Protocol;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public class CameraDemandTests
{
    private readonly CameraDemand demand = new();
    private readonly object link = new();

    // A program opens the camera and the phone is asked for its own.
    private void OpenAndAsk()
    {
        demand.Watch(true, 0);
        Assert.Equal(CameraStep.Ask, demand.Next(link, StreamState.Off, 0));
        Assert.True(demand.Sent(link));
    }

    [Fact]
    public void NothingIsAskedUntilAProgramWatchesAndThenOnlyOnce()
    {
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Off, 0));
        OpenAndAsk();
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Asking, 500));
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Live, 1000));
    }

    [Fact]
    public void APhoneThatConnectsWhileAProgramWatchesIsAsked()
    {
        demand.Watch(true, 0);
        Assert.Equal(CameraStep.None, demand.Next(null, StreamState.Off, 0));
        Assert.Equal(CameraStep.Ask, demand.Next(link, StreamState.Off, 500));
    }

    [Theory]
    [InlineData((int)StreamState.Live)]
    [InlineData((int)StreamState.Locked)]
    [InlineData((int)StreamState.Error)]
    public void AReconnectedPhoneIsAskedAgain(int state)
    {
        var left = (StreamState)state;
        OpenAndAsk();
        Assert.Equal(CameraStep.None, demand.Next(link, left, 500));
        Assert.Equal(CameraStep.None, demand.Next(null, StreamState.Off, 1000));
        Assert.Equal(CameraStep.Ask, demand.Next(new object(), StreamState.Off, 1500));
    }

    // Refused on the phone, or stopped there.
    [Theory]
    [InlineData((int)StreamState.Denied)]
    [InlineData((int)StreamState.Off)]
    public void ARefusalOrThePhonesStopHoldsUntilTheCameraWasLeftAlone(int state)
    {
        var said = (StreamState)state;
        OpenAndAsk();
        Assert.Equal(CameraStep.None, demand.Next(link, said, 500));
        Assert.Equal(CameraStep.None, demand.Next(new object(), StreamState.Off, 1000));

        // A program that only restarts its stream asks nothing.
        demand.Watch(false, 2000);
        demand.Watch(true, 3000);
        Assert.Equal(CameraStep.None, demand.Next(link, said, 3000));

        demand.Watch(false, 4000);
        demand.Watch(true, 9000);
        Assert.Equal(CameraStep.Ask, demand.Next(link, said, 9000));
    }

    [Fact]
    public void AStopNotYetSeenHereStillHoldsWhenTheStreamRestarts()
    {
        OpenAndAsk();
        demand.Watch(false, 100);
        demand.Watch(true, 200);
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Off, 500));
    }

    [Fact]
    public void TheOwnersStopHoldsThroughAStreamRestart()
    {
        OpenAndAsk();
        demand.Stopped(link);
        demand.Watch(false, 1000);
        demand.Watch(true, 2000);
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Off, 2000));
    }

    [Fact]
    public void SwitchingTheCameraOnAgainEndsAStop()
    {
        OpenAndAsk();
        demand.Stopped(link);
        demand.Reopen();
        Assert.Equal(CameraStep.Ask, demand.Next(link, StreamState.Off, 500));
    }

    [Fact]
    public void TheOwnersStopHoldsUntilTheCameraWasLeftAlone()
    {
        demand.Watch(true, 0);
        demand.Stopped(null);
        Assert.False(demand.Sent(link));
        Assert.Equal(CameraStep.None, demand.Next(new object(), StreamState.Off, 500));

        demand.Watch(false, 1000);
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Off, 60_000));
        demand.Watch(true, 61_000);
        Assert.Equal(CameraStep.Ask, demand.Next(link, StreamState.Off, 61_000));
    }

    [Fact]
    public void TheCameraIsStoppedOnceAfterFiveSecondsUnwatched()
    {
        OpenAndAsk();
        demand.Watch(false, 1000);
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Live, 5999));
        Assert.Equal(CameraStep.Stop, demand.Next(link, StreamState.Live, 6000));
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Off, 7000));
    }

    [Fact]
    public void TheOwnersStopInAGapIsToldOnTheNextLink()
    {
        OpenAndAsk();
        demand.Stopped(null);
        Assert.Equal(CameraStep.None, demand.Next(null, StreamState.Off, 1000));
        var next = new object();
        Assert.Equal(CameraStep.Stop, demand.Next(next, StreamState.Off, 2000));
        Assert.Equal(CameraStep.None, demand.Next(next, StreamState.Off, 2500));
        Assert.Equal(CameraStep.Stop, demand.Next(next, StreamState.Live, 3000));
    }

    [Fact]
    public void AnIdleEndInAGapIsToldOnTheNextLink()
    {
        OpenAndAsk();
        demand.Watch(false, 1000);
        Assert.Equal(CameraStep.None, demand.Next(null, StreamState.Off, 60_000));
        Assert.Equal(CameraStep.Stop, demand.Next(new object(), StreamState.Live, 61_000));
    }

    [Theory]
    [InlineData((int)StreamState.Locked)]
    [InlineData((int)StreamState.Error)]
    public void AWatchedCameraIsAskedForAgainEveryFifteenSeconds(int state)
    {
        var said = (StreamState)state;
        OpenAndAsk();
        Assert.Equal(CameraStep.None, demand.Next(link, said, 1000));
        Assert.Equal(CameraStep.None, demand.Next(link, said, 15_999));
        Assert.Equal(CameraStep.Ask, demand.Next(link, said, 16_000));
        Assert.Equal(CameraStep.None, demand.Next(link, said, 17_000));
        demand.Stopped(link);
        Assert.Equal(CameraStep.None, demand.Next(link, said, 60_000));
    }

    [Fact]
    public void AProgramThatComesBackInTimeKeepsTheCamera()
    {
        OpenAndAsk();
        demand.Watch(false, 1000);
        demand.Watch(true, 3000);
        Assert.Equal(CameraStep.None, demand.Next(link, StreamState.Live, 10_000));
        demand.Watch(false, 11_000);
        Assert.Equal(CameraStep.Stop, demand.Next(link, StreamState.Live, 16_000));
    }
}
