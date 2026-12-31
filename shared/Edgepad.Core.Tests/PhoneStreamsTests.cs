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
    public void TurningThePictureAsksAgainAndLeavesItAsItWas()
    {
        var streams = Streams();
        streams.Turn(3, front: true);
        Assert.Empty(sent);

        streams.Ask(3);
        streams.Heard("camera/live");
        streams.Showing(3, true);
        streams.Turn(3, front: true);

        Assert.Equal(StreamState.Live, streams.State(3));
        Assert.Equal(["camera/start/back", "camera/start/front"], sent);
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
    public void ThePhonesWordThatItIsOffStillLeavesTheStopInForce()
    {
        var streams = Streams();
        streams.Ask(2);

        Assert.Equal(2, streams.Heard("screen/off"));
        streams.Block(2);

        Assert.False(streams.Accepts(2, hearsAsks: true));
    }

    [Fact]
    public void AStoppedStreamIsRefusedUntilTheLaptopAsksAgain()
    {
        var cooldown = new ShareCooldown();
        var first = new PhoneStreams(sent.Add, TimeSpan.FromSeconds(5), cooldown, "phone");
        first.Ask(3);
        first.Block(3);
        first.Stop(3);
        var again = new PhoneStreams(sent.Add, TimeSpan.FromSeconds(5), cooldown, "phone");

        Assert.False(again.Accepts(3, hearsAsks: false));
        again.Ask(3);
        Assert.True(again.Accepts(3, hearsAsks: true));
    }

    [Fact]
    public void ACameraNobodyAskedForIsRefusedSaveFromAnOlderPhone()
    {
        var streams = Streams();

        Assert.False(streams.Accepts(3, hearsAsks: true));
        Assert.True(streams.Accepts(3, hearsAsks: false));
        Assert.True(streams.Accepts(2, hearsAsks: true));
    }

    [Fact]
    public void ThePhoneCannotAllowItsOwnCamera()
    {
        var time = 0L;
        var streams = new PhoneStreams(sent.Add, TimeSpan.FromSeconds(5), clock: () => time);
        void Claim()
        {
            streams.Heard("camera/live");
            Assert.False(streams.Accepts(3, hearsAsks: true));
        }

        Claim();
        streams.Stop(3);
        Claim();
        streams.Block(3);
        Claim();
        time += ShareCooldown.Milliseconds;
        Claim();
        streams.Ask(3);
        streams.Heard("camera/error");
        Claim();
    }

    [Fact]
    public void AnAskStandsForTenSecondsPastALostLink()
    {
        var time = 0L;
        var asks = new PhoneAsks();
        PhoneStreams Session() => new(sent.Add, TimeSpan.FromSeconds(5), phone: "phone", clock: () => time, asks: asks);
        var first = Session();
        first.Ask(3);
        first.Lost();

        time = PhoneAsks.Grace - 1;
        Assert.True(Session().Accepts(3, hearsAsks: true));
        time = PhoneAsks.Grace;
        Assert.False(Session().Accepts(3, hearsAsks: true));
    }

    [Fact]
    public void LeavingThePageWhileLiveIsOffAtOnceAndStartWorksAgain()
    {
        var streams = Streams();
        streams.Ask(3);
        streams.Heard("camera/starting");
        streams.Showing(3, true);
        streams.Heard("camera/live");

        // The page is left: the socket is taken from its reader, which then never says it ended.
        streams.Block(3);
        streams.Stop(3);
        Assert.Equal(StreamState.Off, streams.State(3));

        streams.Ask(3);
        Assert.Equal(StreamState.Asking, streams.State(3));
        Assert.True(streams.Accepts(3, hearsAsks: true));
        streams.Stop(3);
        streams.Stop(3);
        Assert.Equal(StreamState.Off, streams.State(3));
    }

    [Theory]
    [InlineData(2, null, PhoneStreams.AnswerMs)]
    [InlineData(3, "camera/asking", PhoneStreams.AnswerMs)]
    [InlineData(2, "screen/starting", PhoneStreams.PictureMs)]
    [InlineData(3, "camera/live", PhoneStreams.PictureMs)]
    public void AStartWithNoAnswerOrNoPictureEndsWithAReason(int stream, string? heard, long limit)
    {
        var time = 0L;
        var streams = new PhoneStreams(sent.Add, TimeSpan.FromSeconds(5), clock: () => time);
        streams.Ask(stream);
        if (heard is not null)
        {
            streams.Heard(heard);
        }

        time = limit - 1;
        Assert.NotEqual(StreamState.Error, streams.State(stream));
        time = limit;
        // A camera question nobody answered is a no.
        var end = stream == 3 && limit == PhoneStreams.AnswerMs ? StreamState.Denied : StreamState.Error;
        Assert.Equal(end, streams.State(stream));
        Assert.Equal(end, streams.State(stream));
        Assert.Equal(2, sent.Count);
        streams.Heard(stream == 2 ? "screen/off" : "camera/off");
        Assert.Equal(end, streams.State(stream));
        streams.Stop(stream);
        Assert.Equal(StreamState.Off, streams.State(stream));
    }

    [Fact]
    public void EveryRefusalHasItsOwnReason()
    {
        Assert.Equal(StreamRefusal.NoPhone, PhoneStreams.Refusal(false, false, false));
        Assert.Equal(StreamRefusal.NeedsNetwork, PhoneStreams.Refusal(true, false, true));
        Assert.Equal(StreamRefusal.OldPhone, PhoneStreams.Refusal(true, true, false));
        Assert.Null(PhoneStreams.Refusal(true, true, true));
    }

    [Fact]
    public void AStopWithNoSessionRefusesTheSocketThatComesBack()
    {
        var asks = new PhoneAsks();
        var cooldown = new ShareCooldown();
        var before = new PhoneStreams(sent.Add, TimeSpan.FromSeconds(5), cooldown, "p", () => 0, asks);
        before.Ask(3);

        PhoneStreams.Bar(asks, cooldown, "p", 3, 0);

        var after = new PhoneStreams(sent.Add, TimeSpan.FromSeconds(5), cooldown, "p", () => 0, asks);
        Assert.False(after.Accepts(3, hearsAsks: true));
    }

    [Fact]
    public async Task APictureLostForGoodIsLostThenOffOnce()
    {
        var output = new Output();
        var ends = new VideoEnd(TimeSpan.FromMilliseconds(50));

        ends.Gone(3, onPurpose: false, output);
        ends.Gone(3, onPurpose: false, output);
        await Task.Delay(500, TestContext.Current.CancellationToken);

        Assert.Equal([PhoneVideoState.Lost, PhoneVideoState.Lost, PhoneVideoState.Off], output.Said);
    }

    [Fact]
    public async Task APictureBackInTimeIsNeverSaidOff()
    {
        var output = new Output();
        var ends = new VideoEnd(TimeSpan.FromMilliseconds(200));

        ends.Gone(3, onPurpose: false, output);
        ends.Arrived(3);
        await Task.Delay(600, TestContext.Current.CancellationToken);

        Assert.Equal([PhoneVideoState.Lost], output.Said);
    }

    [Fact]
    public void AKeyFrameThatDoesNotComeIsAskedForAgainAFewTimes()
    {
        var time = 0L;
        var queue = new VideoQueue(() => time);
        var asks = 0;
        for (var i = 0; i < 100; i++)
        {
            queue.Offer(3, false, DeltaUnit, out var ask);
            asks += ask ? 1 : 0;
            time += 100;
        }

        Assert.Equal(VideoQueue.MostAsks, asks);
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

        public List<PhoneVideoState> Said { get; } = [];

        public void State(int stream, PhoneVideoState state, int width, int height)
        {
            States++;
            Said.Add(state);
        }

        public bool Unit(int stream, bool key, byte[] frame)
        {
            Frames.Add(frame);
            return false;
        }
    }
}
