using System.Buffers.Binary;
using System.Drawing;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Security;
using Edgepad.Streaming;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The screen stream's platform-free half, and one media socket from HELLO to its end.</summary>
public sealed class StreamingTests
{
    [Theory]
    [InlineData(1920, 1080, 4096, 4096, 1920, 1080)]
    [InlineData(2560, 1440, 4096, 4096, 1920, 1080)]
    [InlineData(1280, 720, 1920, 1080, 1280, 720)]
    [InlineData(1366, 767, 1920, 1080, 1366, 766)]
    [InlineData(1920, 1080, 1280, 1280, 1280, 720)]
    public void FitNeverEnlargesAndKeepsSidesEven(int sw, int sh, int maxW, int maxH, int w, int h) =>
        Assert.Equal((w, h), FrameFit.Fit(sw, sh, maxW, maxH));

    [Fact]
    public void AFourthFrameWaitsForAnAck()
    {
        var window = new SendWindow();
        var first = window.Sent(0);
        window.Sent(10);
        window.Sent(20);
        Assert.False(window.CanSend);

        Assert.False(window.Ack(99, 30, out _));
        Assert.False(window.CanSend);

        Assert.True(window.Ack(first, 45, out var delay));
        Assert.Equal(45, delay);
        Assert.True(window.CanSend);
        Assert.False(window.Ack(first, 46, out _));
    }

    [Fact]
    public void TheRateFallsWhileTheWindowStaysFullAndStopsAtTheFloor()
    {
        var window = new SendWindow();
        Assert.Equal(SendWindow.StartBitrate, window.NextBitrate(0));
        for (var i = 0; i < SendWindow.Size; i++)
        {
            window.Sent(0);
        }

        Assert.Equal(4_500_000, window.NextBitrate(2000));
        for (var now = 4000L; now <= 40_000; now += 2000)
        {
            window.NextBitrate(now);
        }

        Assert.Equal(SendWindow.MinBitrate, window.NextBitrate(42_000));
    }

    [Fact]
    public void TheRateRisesAfterFourCalmSecondsAndStopsAtTheCeiling()
    {
        var window = new SendWindow();
        window.NextBitrate(0);
        Assert.Equal(SendWindow.StartBitrate, window.NextBitrate(2000));
        Assert.Equal(6_600_000, window.NextBitrate(4000));
        for (var now = 6000L; now <= 100_000; now += 2000)
        {
            window.NextBitrate(now);
        }

        Assert.Equal(SendWindow.MaxBitrate, window.NextBitrate(102_000));
    }

    private static readonly CapturedScreen Primary = new(@"\\.\DISPLAY1", new Rectangle(0, 0, 1920, 1080));
    private static readonly BarState Seen = new(Created: true, Visible: true, Iconic: false, Cloaked: false, OnShownScreen: true);

    [Fact]
    public void AFrameLeavesOnlyWithTheBarOnTheScreenAndNothingAgainstIt()
    {
        Assert.True(ViewGate.MayLeave(stopped: false, replaced: false, LockState.Open, Primary, told: true));
        Assert.False(ViewGate.MayLeave(stopped: true, replaced: false, LockState.Open, Primary, told: true));
        Assert.False(ViewGate.MayLeave(stopped: false, replaced: true, LockState.Open, Primary, told: true));
        Assert.False(ViewGate.MayLeave(stopped: false, replaced: false, LockState.Locked, Primary, told: true));
        Assert.False(ViewGate.MayLeave(stopped: false, replaced: false, LockState.Open, null, told: true));
    }

    [Theory]
    [InlineData(false, true, false, false, true)]
    [InlineData(true, false, false, false, true)]
    [InlineData(true, true, true, false, true)]
    [InlineData(true, true, false, true, true)]
    [InlineData(true, true, false, false, false)]
    public void ABarThatIsNotReallyThereStopsTheFrames(bool created, bool visible, bool iconic, bool cloaked, bool onScreen) =>
        Assert.False(new ViewNotice("phone", () => { }).Told(new BarState(created, visible, iconic, cloaked, onScreen).Shown));

    [Fact]
    public void AnotherMonitorOrOtherBoundsIsAnotherScreen()
    {
        Assert.Equal(Primary, new CapturedScreen(@"\\.\DISPLAY1", new Rectangle(0, 0, 1920, 1080)));
        Assert.NotEqual(Primary, Primary with { Device = @"\\.\DISPLAY2" });
        Assert.NotEqual(Primary, Primary with { Bounds = new Rectangle(0, 0, 1280, 720) });
    }

    // Windows' default timer wakes every 15.6 ms; waiting a whole period from each picture would give about 21 a second.
    [Fact]
    public void CoarseTicksStillGiveThirtyPicturesASecond()
    {
        var pacer = new FramePacer(1000.0 / 30);
        var taken = 0;
        for (var now = 0.0; now < 3000; now += 15.6)
        {
            if (pacer.Due(now))
            {
                pacer.Took(now);
                taken++;
            }
        }

        Assert.InRange(taken, 88, 91);
    }

    [Fact]
    public void APauseEarnsNoBurst()
    {
        var pacer = new FramePacer(33);
        pacer.Took(0);
        pacer.Took(1000);

        Assert.False(pacer.Due(1001));
        Assert.True(pacer.Due(1033));
    }

    [Fact]
    public void AnEncoderThatGivesNothingForThreeSecondsIsHung()
    {
        var stall = new Stall(TimeSpan.FromSeconds(3));
        stall.Waited(TimeSpan.FromSeconds(2));
        stall.Progressed();
        stall.Waited(TimeSpan.FromSeconds(2));

        Assert.Throws<TimeoutException>(() => stall.Waited(TimeSpan.FromSeconds(1)));
    }

    [Fact]
    public async Task AMediaSocketAttachesStreamsAFrameAndEndsWhenTheSessionDoes()
    {
        var dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
        var (phone, laptop) = Duplex.Create();
        var window = new SendWindow();
        var test = TestContext.Current.CancellationToken;

        // The laptop as the source: the handshake, then what a streamer says, with the window the streamer uses.
        var source = Task.Run(
            () =>
            {
                var frames = new FrameStream(laptop, laptop);
                var outcome = Handshake.Open(
                    frames,
                    "(AA:BB:CC:DD:EE:FF)",
                    new TrustStore(Path.Combine(dir, "trusted-phone.txt")),
                    new PinStore(dir, () => 0, 1),
                    (_, _) => throw new InvalidOperationException("asked about trust"),
                    () => throw new InvalidOperationException("admitted"),
                    _ => { },
                    _ => { },
                    () => { },
                    test,
                    linkKind: LinkKind.Network,
                    attachMedia: stream => stream == 1);
                Assert.Equal(HandshakeOutcome.Media, outcome);
                Assert.Equal(MediaType.Request, MediaWire.Read(laptop, fromSink: true).Type);

                frames.SendRaw(MediaWire.Encode(MediaType.Config, [0, 5, 0xD0, 2, 30]));
                var sequence = window.Sent(0);
                byte[] frame = [0, 0, 0, 0, 1, 0xFF, 0xFF, 0, 0, 0, 1, 0x65];
                BinaryPrimitives.WriteUInt32LittleEndian(frame, sequence);
                frames.SendRaw(MediaWire.Encode(MediaType.Frame, frame));

                var (type, payload) = MediaWire.Read(laptop, fromSink: true);
                Assert.Equal(MediaType.Ack, type);
                Assert.True(window.Ack(BinaryPrimitives.ReadUInt32LittleEndian(payload), 40, out var delay));
                Assert.Equal(40, delay);

                // The session is disposed: its media socket closes.
                laptop.Dispose();
            },
            test);

        var sink = new FrameStream(phone, phone);
        sink.Send(new MediaHello(ProtocolConstants.Version, 1));
        Assert.Equal(new HelloAck(ProtocolConstants.Version), sink.ReadFrame());
        sink.SendRaw(MediaWire.Encode(MediaType.Request, [0x80, 7, 0x38, 4]));

        Assert.Equal(MediaType.Config, MediaWire.Read(phone, fromSink: false).Type);
        var (got, unit) = MediaWire.Read(phone, fromSink: false);
        Assert.Equal(MediaType.Frame, got);
        sink.SendRaw(MediaWire.Encode(MediaType.Ack, unit.AsSpan(0, 4)));

        await source;
        Assert.Throws<EndOfStreamException>(() => MediaWire.Read(phone, fromSink: false));
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public async Task AStoppedViewerIsToldSoAfterItsRequest()
    {
        var (phone, laptop) = Duplex.Create();
        var refusing = Task.Run(
            () => MediaRefusal.Answer(new FrameStream(laptop, laptop), MediaCode.Stopped, TimeSpan.FromSeconds(5), laptop.Dispose),
            TestContext.Current.CancellationToken);

        new FrameStream(phone, phone).SendRaw(MediaWire.Encode(MediaType.Request, [0x80, 7, 0x38, 4]));
        var (type, payload) = MediaWire.Read(phone, fromSink: false);

        Assert.Equal(MediaType.State, type);
        Assert.Equal((byte)MediaCode.Stopped, payload[0]);
        await refusing;
    }

    [Fact]
    public void ARefusedViewerThatSaysNothingIsClosed()
    {
        var (_, laptop) = Duplex.Create();

        Assert.Throws<EndOfStreamException>(() =>
            MediaRefusal.Answer(new FrameStream(laptop, laptop), MediaCode.Stopped, TimeSpan.FromMilliseconds(100), laptop.Dispose));
    }

    private sealed class Picture : ISinkPicture
    {
        public List<string> Said { get; } = [];

        public void Configure(int width, int height) => Said.Add($"config {width}x{height}");

        public void Show(byte[] unit) => Said.Add($"show {unit.Length}");

        public void State(MediaCode code) => Said.Add($"state {code}");
    }

    private static readonly byte[] Config = MediaWire.Encode(MediaType.Config, [0xD0, 2, 0, 5, 30]);

    private static byte[] Frame(byte sequence, bool key) =>
        MediaWire.Encode(MediaType.Frame, [sequence, 0, 0, 0, key ? (byte)1 : (byte)0, 0xFF, 0xFF, 0, 0, 0, 1, 0x65]);

    // Everything the source says is written first; the sink then reads it until the socket runs out.
    private static (Picture Shown, List<MediaType> Answered, Exception End) Sink(params byte[][] said)
    {
        using var input = new MemoryStream([.. said.SelectMany(record => record)]);
        using var output = new MemoryStream();
        var picture = new Picture();
        var end = Record.Exception(() => MediaSink.Run(new FrameStream(input, output), picture, 1920, 1080, TimeSpan.FromMinutes(1), () => { }));

        using var sent = new MemoryStream(output.ToArray());
        var answered = new List<MediaType>();
        while (sent.Position < sent.Length)
        {
            answered.Add(MediaWire.Read(sent, fromSink: true).Type);
        }

        return (picture, answered, end!);
    }

    [Fact]
    public void ASinkAsksShowsFromAKeyFrameAndAcknowledgesEveryFrame()
    {
        var (shown, answered, end) = Sink(Config, Frame(1, key: false), Frame(2, key: true), MediaWire.Encode(MediaType.State, [2]), Frame(3, key: false));

        Assert.IsType<EndOfStreamException>(end);
        Assert.Equal(["config 720x1280", "show 5", "state Blocked"], shown.Said);
        Assert.Equal([MediaType.Request, MediaType.Keyframe, MediaType.Ack, MediaType.Ack, MediaType.Keyframe, MediaType.Ack], answered);
    }

    [Theory]
    [InlineData(159, 1280, 30)]
    [InlineData(721, 1280, 30)]
    [InlineData(720, 4098, 30)]
    [InlineData(720, 1280, 0)]
    [InlineData(720, 1280, 61)]
    public void ASinkRefusesAConfigOutOfRange(int width, int height, byte fps)
    {
        var (shown, _, end) = Sink(MediaWire.Encode(MediaType.Config, [(byte)width, (byte)(width >> 8), (byte)height, (byte)(height >> 8), fps]));

        Assert.IsType<InvalidDataException>(end);
        Assert.Empty(shown.Said);
    }

    [Fact]
    public void ASinkRefusesAFrameBeforeConfigAndASourceThatFloods()
    {
        Assert.IsType<InvalidDataException>(Sink(Frame(1, key: true)).End);

        var alive = MediaWire.Encode(MediaType.Alive, []);
        Assert.IsType<InvalidDataException>(Sink([.. Enumerable.Repeat(alive, MediaSink.MaxRecordsPerSecond + 1)]).End);
    }

    [Fact]
    public async Task ANewPictureReplacesTheOldAndWaitsForItsDecoder()
    {
        using var slot = new PictureSlot();
        var told = new TaskCompletionSource();
        var screen = slot.Take(told.SetResult);
        Assert.True(screen.Enter(TimeSpan.Zero));

        using var camera = slot.Take(() => { });
        await told.Task;
        Assert.True(screen.Replaced);
        Assert.False(camera.Replaced);
        Assert.False(camera.Enter(TimeSpan.Zero));

        screen.Dispose();
        Assert.True(camera.Enter(TimeSpan.Zero));
    }

    [Fact]
    public void ASinkMayTellItsSourceAState()
    {
        using var said = new MemoryStream(MediaWire.Encode(MediaType.State, [(byte)MediaCode.Busy]));

        var (type, payload) = MediaWire.Read(said, fromSink: true);

        Assert.Equal((MediaType.State, (byte)MediaCode.Busy), (type, payload[0]));
    }

    [Theory]
    [InlineData(1922, 1080)]
    [InlineData(1920, 1082)]
    [InlineData(1080, 2160)]
    public void ASinkRefusesAPictureLargerThanItAskedFor(int width, int height)
    {
        var (_, _, end) = Sink(MediaWire.Encode(MediaType.Config, [(byte)width, (byte)(width >> 8), (byte)height, (byte)(height >> 8), 30]));

        Assert.IsType<InvalidDataException>(end);
    }

    [Fact]
    public void ASinkRefusesASourceThatKeepsStartingOver()
    {
        var (shown, _, end) = Sink([.. Enumerable.Repeat(Config, MediaSink.MaxRestartsPerSecond + 1)]);

        Assert.IsType<InvalidDataException>(end);
        Assert.Equal(MediaSink.MaxRestartsPerSecond, shown.Said.Count);
    }

    [Fact]
    public void AClosedWindowKeepsThatPhoneOutForHalfAMinuteUnlessLifted()
    {
        var cooldown = new ShareCooldown();
        cooldown.Closed("phone", 1000);

        Assert.True(cooldown.Refused("PHONE", 30_999));
        Assert.False(cooldown.Refused("another", 2000));
        Assert.False(cooldown.Refused("phone", 31_000));

        cooldown.Closed("phone", 40_000);
        cooldown.Lift();
        Assert.False(cooldown.Refused("phone", 40_001));
    }

    [Fact]
    public void AwayBarsStackUpFromTheTaskbarAndStayOnASmallScaledScreen()
    {
        // 1366 by 768 at 125 %: the work area above a 60 pixel taskbar.
        var work = new System.Drawing.Rectangle(0, 0, 1366, 708);
        var bar = new System.Drawing.Size(600, 110);

        var placed = BarStack.Place(work, [bar, bar], 15);

        Assert.Equal(new System.Drawing.Rectangle(383, 583, 600, 110), placed[0]);
        Assert.Equal(new System.Drawing.Rectangle(383, 458, 600, 110), placed[1]);
        // The one left after the lower goes takes its place.
        Assert.Equal(placed[0], BarStack.Place(work, [bar], 15)[0]);
    }

    [Fact]
    public void AnAwayBarTooWideStartsAtTheScreensEdge() =>
        Assert.Equal(100, BarStack.Place(new System.Drawing.Rectangle(100, 0, 500, 400), [new System.Drawing.Size(900, 80)], 10)[0].X);

    [Theory]
    // A view started on a locked screen, whose first page is on the user's own desktop.
    [InlineData(0, 0, true, false, false, "Locked")]
    // Another user switched to: this session is disconnected.
    [InlineData(4, 1, true, false, false, "Locked")]
    // The sign-in screen after sleep.
    [InlineData(0, 0, false, false, false, "Locked")]
    // Windows does not answer, or says it does not know.
    [InlineData(null, null, true, false, false, "Locked")]
    [InlineData(0, -1, true, false, false, "Locked")]
    // A password screensaver.
    [InlineData(0, 1, true, true, false, "Locked")]
    // Another desktop with no prompt to show for it.
    [InlineData(0, 1, false, false, false, "Locked")]
    // A lock with a prompt waiting behind it is a lock.
    [InlineData(0, 0, false, false, true, "Locked")]
    [InlineData(0, 1, false, false, true, "Asking")]
    [InlineData(0, 1, true, false, false, "Open")]
    public void TheScreenIsOpenOnlyWhenWindowsSaysSo(int? state, int? flags, bool defaultDesktop, bool saver, bool prompt, string expected) =>
        Assert.Equal(expected, DesktopLock.Judge(state, flags, defaultDesktop, saver, () => prompt).ToString());

    [Fact]
    public void ACardTheTrayNoLongerSpeaksForComesBack()
    {
        var views = new HiddenViews();
        var back = 0;
        var view = new ViewNotice("phone", () => { }, () => back++);
        views.Began(view);
        Assert.Equal([view], views.Live);
        Assert.Empty(views.All);

        views.Changed += () =>
        {
            foreach (var hidden in views.All)
            {
                hidden.TrayShows = true;
            }
        };
        view.TrayShows = false;
        Assert.Equal(0, back);
        Assert.True(view.Hide(views));

        view.TrayShows = false;
        Assert.Equal(1, back);
        Assert.False(view.Hidden);

        views.Ended(view);
        Assert.Empty(views.Live);
        Assert.Empty(views.All);
    }

    [Fact]
    public void AHiddenCardIsSpokenForByTheTrayOrNothingIsSent()
    {
        var views = new HiddenViews();
        var view = new ViewNotice("phone", () => { });
        Assert.True(view.Told(cardShown: true));
        Assert.False(view.Told(cardShown: false));

        // No tray takes it: the card stays.
        Assert.False(view.Hide(views));
        Assert.False(view.Hidden);

        views.Changed += () =>
        {
            foreach (var hidden in views.All)
            {
                hidden.TrayShows = true;
            }
        };
        Assert.True(view.Hide(views));
        Assert.True(view.Told(cardShown: false));
        Assert.Equal([view], views.All);

        view.TrayShows = false;
        Assert.False(view.Told(cardShown: false));
        views.Remove(view);
        Assert.Empty(views.All);
    }

    [Theory]
    [InlineData(null, null, 1920, true, false)]
    [InlineData(null, null, 480, false, false)]
    [InlineData(2u, 1u, 1920, false, true)]
    [InlineData(1u, 2u, 480, true, false)]
    public void TheStreamsOwnColoursWinOverItsHeight(uint? matrix, uint? range, int height, bool bt709, bool full)
    {
        var colour = ColourMatrix.Of(matrix, range, height);

        Assert.Equal((bt709, full), (colour.Bt709, colour.FullRange));
    }
}
