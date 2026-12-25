using Edgepad.DesktopApp;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public class PhoneStreamsTests
{
    private static readonly byte[] KeyUnit = [0, 0, 0, 1, 0x67, 1, 2, 3];
    private static readonly byte[] DeltaUnit = [0, 0, 0, 1, 0x41, 1, 2, 3];

    private readonly List<string> sent = [];

    private PhoneStreams Streams() => new(sent.Add, TimeSpan.FromSeconds(5));

    [Fact]
    public void EachStreamIsStoppedOnceHoweverOftenItIsAsked()
    {
        var streams = Streams();
        streams.Ask(2);
        streams.Ask(3, front: true);

        Assert.True(streams.Stop(2));
        streams.StopAll();
        streams.StopAll();

        Assert.Equal(["screen/start", "camera/start/front", "screen/stop", "camera/stop"], sent);
    }

    [Fact]
    public void WhatThePhoneEndedIsNotStopped()
    {
        var streams = Streams();
        streams.Ask(3);
        streams.Heard("camera/denied");

        Assert.Equal(StreamState.Denied, streams.State(3));
        Assert.False(streams.Stop(3));
        Assert.Equal(["camera/start/back"], sent);
    }

    [Fact]
    public void APictureThePhoneStartedItselfIsLiveAndStopped()
    {
        var streams = Streams();
        streams.Showing(2, true);

        Assert.Equal(StreamState.Live, streams.State(2));
        Assert.True(streams.Stop(2));
        Assert.Equal(["screen/stop"], sent);
    }

    [Fact]
    public void AStuckLinkDelaysAStopNoLongerThanTheLimit()
    {
        using var stuck = new ManualResetEventSlim();
        var streams = new PhoneStreams(_ => stuck.Wait(), TimeSpan.FromMilliseconds(50));
        var started = Environment.TickCount64;

        streams.Ask(3);
        streams.StopAll();

        Assert.InRange(Environment.TickCount64 - started, 0, 5000);
        stuck.Set();
    }

    [Fact]
    public void EveryRefusalHasItsOwnError()
    {
        Assert.Equal(DesktopError.NoPhone, PhoneStreams.Refusal(false, false, false));
        Assert.Equal(DesktopError.NeedsNetwork, PhoneStreams.Refusal(true, false, true));
        Assert.Equal(DesktopError.OldPhone, PhoneStreams.Refusal(true, true, false));
        Assert.Null(PhoneStreams.Refusal(true, true, true));
    }

    [Fact]
    public void ThirdUnitIsDroppedAndAllUpToTheNextKeyFrame()
    {
        var queue = new VideoQueue();

        Assert.False(queue.Offer(2, false, DeltaUnit, out var ask));
        Assert.True(ask);
        Assert.True(queue.Offer(2, true, KeyUnit, out _));
        Assert.True(queue.Offer(2, false, DeltaUnit, out _));
        Assert.False(queue.Offer(2, false, DeltaUnit, out ask));
        Assert.True(ask);
        Assert.NotNull(queue.Take());
        Assert.False(queue.Offer(2, false, DeltaUnit, out ask));
        Assert.False(ask);
        Assert.True(queue.Offer(2, true, KeyUnit, out _));
    }

    [Fact]
    public void AStoppedStreamPassesNothingOn()
    {
        var output = new Output();
        var live = true;
        var picture = new AppPicture(3, output, () => live, () => { });
        picture.Configure(1280, 720);
        picture.Show(KeyUnit);
        live = false;

        picture.Show(KeyUnit);
        picture.State(MediaCode.Live);

        Assert.Equal(1, output.States);
        var frame = Assert.Single(output.Frames);
        Assert.Equal((3, 1), (frame[0], frame[1]));
        Assert.Equal(KeyUnit, frame[10..]);
    }

    private sealed class Output : IPhoneVideoOut
    {
        public int States { get; private set; }

        public List<byte[]> Frames { get; } = [];

        public void State(int stream, DesktopVideoState state, int width, int height) => States++;

        public bool Unit(int stream, bool key, byte[] frame)
        {
            Frames.Add(frame);
            return false;
        }
    }
}
