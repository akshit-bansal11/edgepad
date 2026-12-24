using Edgepad.Injection;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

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

    // Blue, green, red in; limited-range Y, U, V out, BT.601 below 720 lines.
    [Theory]
    [InlineData(0, 0, 0, 16, 128, 128)]
    [InlineData(255, 255, 255, 235, 128, 128)]
    [InlineData(0, 0, 255, 82, 90, 240)]
    public void Nv12HoldsTheColour(byte b, byte g, byte r, int y, int u, int v)
    {
        var bgra = new byte[8 * 8 * 4];
        for (var i = 0; i < bgra.Length; i += 4)
        {
            (bgra[i], bgra[i + 1], bgra[i + 2], bgra[i + 3]) = (b, g, r, 255);
        }

        var nv12 = new byte[4 * 4 * 3 / 2];
        Nv12.FromBgra(bgra, 8 * 4, 8, 8, nv12, 4, 4);

        Assert.All(nv12[..16], sample => Assert.InRange(sample, y - 1, y + 1));
        Assert.InRange(nv12[16], u - 1, u + 1);
        Assert.InRange(nv12[17], v - 1, v + 1);
    }

    // A second monitor left of the primary one makes the desktop start at a negative x.
    [Theory]
    [InlineData(-1920, 0, 0, 0)]
    [InlineData(1919, 1079, 65535, 65535)]
    [InlineData(0, 0, 32776, 0)]
    public void APixelMapsAcrossTheWholeDesktop(int x, int y, int dx, int dy)
    {
        var mouse = InputBuilder.MoveTo(x, y, new Rectangle(-1920, 0, 3840, 1080)).Data.Mouse;

        Assert.Equal((dx, dy), (mouse.Dx, mouse.Dy));
    }

    [Fact]
    public void ARequestOfAllowedSizesIsRead() =>
        Assert.Equal((160, 4096), ScreenStreamer.ParseRequest([160, 0, 0, 16]));

    [Theory]
    [InlineData(159, 1080)]
    [InlineData(1920, 4097)]
    [InlineData(0, 0)]
    public void ARequestOutsideTheAllowedSizesIsRefused(int width, int height)
    {
        byte[] payload = [(byte)width, (byte)(width >> 8), (byte)height, (byte)(height >> 8)];

        Assert.Throws<InvalidDataException>(() => ScreenStreamer.ParseRequest(payload));
    }

    private static readonly CapturedScreen Primary = new(@"\\.\DISPLAY1", new Rectangle(0, 0, 1920, 1080));
    private static readonly BarState Seen = new(Created: true, Visible: true, Iconic: false, Cloaked: false, OnShownScreen: true);

    [Fact]
    public void AFrameLeavesOnlyWithTheBarOnTheScreenAndNothingAgainstIt()
    {
        Assert.True(ViewGate.MayLeave(stopped: false, replaced: false, locked: false, Primary, Seen));
        Assert.False(ViewGate.MayLeave(stopped: true, replaced: false, locked: false, Primary, Seen));
        Assert.False(ViewGate.MayLeave(stopped: false, replaced: true, locked: false, Primary, Seen));
        Assert.False(ViewGate.MayLeave(stopped: false, replaced: false, locked: true, Primary, Seen));
        Assert.False(ViewGate.MayLeave(stopped: false, replaced: false, locked: false, null, Seen));
    }

    [Theory]
    [InlineData(false, true, false, false, true)]
    [InlineData(true, false, false, false, true)]
    [InlineData(true, true, true, false, true)]
    [InlineData(true, true, false, true, true)]
    [InlineData(true, true, false, false, false)]
    public void ABarThatIsNotReallyThereStopsTheFrames(bool created, bool visible, bool iconic, bool cloaked, bool onScreen) =>
        Assert.False(ViewGate.MayLeave(false, false, false, Primary, new BarState(created, visible, iconic, cloaked, onScreen)));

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
}
