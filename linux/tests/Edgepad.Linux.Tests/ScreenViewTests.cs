using System.Diagnostics;
using System.Drawing;
using Avalonia.Controls;
using Edgepad.Bluetooth;
using Edgepad.Native;
using Edgepad.Platform;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class ScreenViewTests
{
    [Fact]
    public void APeekIsWrittenOnlyToAnExistingRuntimeFolder()
    {
        Assert.Null(LinuxScreenPeek.PrivateFolder(null));
        Assert.Null(LinuxScreenPeek.PrivateFolder(""));
        Assert.Null(LinuxScreenPeek.PrivateFolder("relative"));
        var folder = Path.GetTempPath();
        Assert.Equal(folder, LinuxScreenPeek.PrivateFolder(folder));
    }

    [Fact]
    public void APeekIsWrittenOnlyToAnExistingRuntimeFolder()
    {
        Assert.Null(LinuxScreenPeek.PrivateFolder(null));
        Assert.Null(LinuxScreenPeek.PrivateFolder(""));
        Assert.Null(LinuxScreenPeek.PrivateFolder("relative"));
        var folder = Path.GetTempPath();
        Assert.Equal(folder, LinuxScreenPeek.PrivateFolder(folder));
    }

    // AUD, SPS, PPS, IDR with a four byte and a three byte start code; then AUD and a P slice twice.
    private static readonly byte[] Key = [0, 0, 0, 1, 0x09, 0x10, 0, 0, 0, 1, 0x67, 0x42, 0xC0, 0, 0, 0, 1, 0x68, 0xCE, 0, 0, 1, 0x65, 0x88, 0x84];
    private static readonly byte[] Delta = [0, 0, 0, 1, 0x09, 0x30, 0, 0, 1, 0x41, 0x9A, 0x00, 0x00, 0x03, 0x01, 0x22];
    private static readonly byte[] Short = [0, 0, 1, 0x09, 0x30, 0, 0, 1, 0x41, 0x9B];
    private static readonly byte[] Stream = [.. Key, .. Delta, .. Short, .. Delta];

    [Fact]
    public void AccessUnitsAreTheSameWhereverTheStreamIsCut()
    {
        for (var cut = 0; cut <= Stream.Length; cut++)
        {
            var units = new AccessUnits(1024);
            byte[][] got = [.. units.Push(Stream.AsSpan(0, cut)), .. units.Push(Stream.AsSpan(cut))];

            // The last is complete only once another delimiter follows.
            Assert.Equal([Key, Delta, Short], got);
        }
    }

    [Fact]
    public void AccessUnitsAreTheSameOneByteAtATime()
    {
        var units = new AccessUnits(1024);
        List<byte[]> got = [];
        foreach (var value in Stream)
        {
            got.AddRange(units.Push([value]));
        }

        Assert.Equal([Key, Delta, Short], got);
    }

    [Fact]
    public void OnlyAnIdrSliceMakesAKeyframe()
    {
        Assert.True(AccessUnits.IsKeyframe(Key));
        Assert.False(AccessUnits.IsKeyframe(Delta));
    }

    [Fact]
    public void AStreamWithNoDelimiterIsRefused() =>
        Assert.Throws<InvalidDataException>(() => new AccessUnits(8).Push(new byte[9]));

    [Theory]
    [InlineData(":0", null, "x11", true)]
    [InlineData(":0", null, null, true)]
    [InlineData(":0", "wayland-0", null, false)]
    [InlineData(":0", null, "wayland", false)]
    [InlineData(null, null, "x11", false)]
    public void OnlyAnX11SessionIsCaptured(string? display, string? wayland, string? type, bool expected) =>
        Assert.Equal(expected, FfmpegTool.OnX11(Env(display, wayland, type)));

    [Fact]
    public void FfmpegIsNeverTakenFromARelativePathEntry()
    {
        Assert.Equal("/usr/bin/ffmpeg", FfmpegTool.OnPath(".::bin:/opt/none:/usr/bin/", "ffmpeg", p => p is "./ffmpeg" or "bin/ffmpeg" or "/usr/bin/ffmpeg"));
        Assert.Null(FfmpegTool.OnPath(null, "ffmpeg", _ => true));
    }

    [Fact]
    public void WaylandIsUnsupportedWithoutRunningAnything() => Assert.Equal(
        ScreenOffer.Unsupported,
        FfmpegTool.Probe(Env(":0", "wayland-0", null), _ => throw new InvalidOperationException(), (_, _) => throw new InvalidOperationException(), [], () => true));

    [Fact]
    public void NoFfmpegNoCaptureDeviceAndNoWorkingEncoderAreAllNoTool()
    {
        var x11 = Env(":0", null, "x11");
        Assert.Equal(ScreenOffer.NoTool, FfmpegTool.Probe(x11, _ => null, (_, _) => null, [], () => true));
        Assert.Equal(ScreenOffer.NoTool, FfmpegTool.Probe(x11, n => "/bin/" + n, (_, _) => new ProcResult(0, " D lavfi"), [], () => true));
        Assert.Equal(
            ScreenOffer.NoTool,
            FfmpegTool.Probe(x11, n => "/bin/" + n, (_, a) => new ProcResult(a.Contains("-devices") ? 0 : 1, " D x11grab"), ["/dev/dri/renderD128"], () => true));
    }

    [Theory]
    [InlineData("/dev/dri/renderD129", "h264_vaapi", "/dev/dri/renderD129")]
    [InlineData(null, "h264_nvenc", null)]
    public void TheFirstEncoderThatEncodesIsUsed(string? working, string name, string? device)
    {
        var offer = FfmpegTool.Probe(
            Env(":0", null, null),
            n => "/bin/" + n,
            (_, a) => new ProcResult(
                a.Contains("-devices") || a.Contains("-version") || a.Contains(working ?? "h264_nvenc") ? 0 : 1,
                " D x11grab"),
            ["/dev/dri/renderD128", "/dev/dri/renderD129"],
            () => true);

        Assert.Equal(new ScreenOffer(null, "/bin/ffmpeg", "/bin/setpriv", new FfmpegEncoder(name, device)), offer);
    }

    [Fact]
    public void TheCaptureArgumentsHoldTheCheckedNumbersAndADelimiterPerUnit()
    {
        var args = string.Join(' ', FfmpegTool.CaptureArguments(
            new FfmpegEncoder("h264_vaapi", "/dev/dri/renderD128"), ":0", new Rectangle(1920, 0, 2560, 1440), (1920, 1080), 6_000_000, 30));

        Assert.Equal(
            "-hide_banner -nostdin -loglevel error -vaapi_device /dev/dri/renderD128 -f x11grab -framerate 30 -video_size 2560x1440 -i :0+1920,0 "
            + "-vf scale=w=1920:h=1080:out_color_matrix=bt709:out_range=tv,format=nv12,hwupload -c:v h264_vaapi -profile:v constrained_baseline -bf 0 -g 300 "
            + "-b:v 6000000 -maxrate 6000000 -bufsize 3000000 -bsf:v h264_metadata=aud=insert -colorspace bt709 -color_range tv -flush_packets 1 -f h264 pipe:1",
            args);
    }

    [Fact]
    public void NvencHoldsNoPictureBackAndUploadsNothing()
    {
        var args = string.Join(' ', FfmpegTool.CaptureArguments(
            new FfmpegEncoder("h264_nvenc", null), ":1", new Rectangle(0, 0, 1280, 700), (1280, 700), 1_500_000, 30));

        Assert.Contains("-rc cbr -delay 0 -zerolatency 1", args, StringComparison.Ordinal);
        Assert.Contains("-profile:v baseline ", args, StringComparison.Ordinal);
        Assert.DoesNotContain("-aud", args, StringComparison.Ordinal);
        Assert.Contains("out_color_matrix=bt601", args, StringComparison.Ordinal);
        Assert.DoesNotContain("hwupload", args, StringComparison.Ordinal);
        Assert.DoesNotContain("vaapi", args, StringComparison.Ordinal);
    }

    [Fact]
    public void AWindowOverStopOrMostOfTheBarHidesIt()
    {
        var box = new Rectangle(800, 36, 300, 50);
        var stop = new Rectangle(1020, 45, 70, 32);
        var bar = new StackedWindow(2, true, box);

        bool Hidden(Rectangle above, bool viewable = true) =>
            X11.Covered([bar, new StackedWindow(3, viewable, above)], 2, box, stop, 0);

        Assert.True(Hidden(new Rectangle(0, 0, 1920, 1080)));
        Assert.False(Hidden(new Rectangle(0, 0, 1920, 1080), viewable: false));
        Assert.True(Hidden(new Rectangle(1089, 76, 10, 10)));
        Assert.False(Hidden(new Rectangle(1090, 77, 100, 100)));
        Assert.True(Hidden(new Rectangle(800, 36, 151, 50)));
        Assert.False(Hidden(new Rectangle(800, 36, 150, 50)));
        Assert.False(Hidden(new Rectangle(0, 0, 900, 400)));
    }

    [Fact]
    public void WindowsBelowTheBarAndTheAnnotationLayerHideNothing()
    {
        var screen = new Rectangle(0, 0, 1920, 1080);
        var box = new Rectangle(800, 36, 300, 50);
        var stop = new Rectangle(1020, 45, 70, 32);
        var bar = new StackedWindow(2, true, box);
        var other = new StackedWindow(5, true, screen);

        Assert.False(X11.Covered([other, bar], 2, box, stop, 0));
        Assert.False(X11.Covered([bar, other], 2, box, stop, 5));
        Assert.True(X11.Covered([bar, other], 2, box, stop, 0));
        Assert.True(X11.Covered([other], 2, box, stop, 0));
    }

    [Fact]
    public void ASecondStartForLagWithinTwentySecondsTakesOneStepOff()
    {
        var lag = new LagLimit();
        lag.RestartedForLag(1_000, 60);
        Assert.Equal(120, lag.Fps);
        lag.RestartedForLag(22_000, 60);
        Assert.Equal(120, lag.Fps);
        lag.RestartedForLag(42_000, 60);
        Assert.Equal(45, lag.Fps);
        lag.RestartedForLag(43_000, 24);
        Assert.Equal(15, lag.Fps);
    }

    [Fact]
    public void FfmpegTakesANewRateOnlyOnceItHoldsAndNotWithinTenSeconds()
    {
        var running = new RunningRate();
        Assert.Equal(60, running.Start(60, 100_000));
        Assert.False(running.Due(90, 101_000));
        Assert.False(running.Due(90, 109_000));
        Assert.True(running.Due(90, 110_000));
        Assert.Equal(90, running.Start(90, 110_000));
        Assert.False(running.Due(45, 121_000));
        Assert.False(running.Due(45, 123_000));
        Assert.True(running.Due(45, 124_000));
        running.Forget();
        Assert.Equal(30, running.Start(30, 124_500));
    }

    [Fact]
    public void PicturesHeldBackAreTimedByTheirCount()
    {
        var clock = new CaptureClock(30);

        Assert.Equal(1000, clock.Captured(1000));
        Assert.Equal(1033, clock.Captured(1200));
        Assert.Equal(1066, clock.Captured(1600));
    }

    [Fact]
    public void AnEarlyPictureMovesTheCountBack()
    {
        var clock = new CaptureClock(30);

        Assert.Equal(1300, clock.Captured(1300));
        Assert.Equal(1310, clock.Captured(1310));
        Assert.Equal(1343, clock.Captured(1400));
    }

    [Theory]
    [InlineData(WindowCloseReason.WindowClosing, true)]
    [InlineData(WindowCloseReason.Undefined, true)]
    [InlineData(WindowCloseReason.ApplicationShutdown, false)]
    [InlineData(WindowCloseReason.OSShutdown, false)]
    public void ALogoutIsNotHeldUpByTheBar(WindowCloseReason reason, bool stop) =>
        Assert.Equal(stop, ViewingBar.CloseIsStop(reason));

    [Fact]
    public void WithoutLogindsAnswerThereIsNoView() => Assert.Equal(
        ScreenOffer.Unsupported,
        FfmpegTool.Probe(Env(":0", null, null), _ => throw new InvalidOperationException(), (_, _) => throw new InvalidOperationException(), [], () => false));

    [Fact]
    public void ASecondDelimiterDoesNotMakeAUnitOfItsOwn()
    {
        byte[] doubled = [0, 0, 0, 1, 0x09, 0x10, .. Key, .. Delta, .. Short];
        var units = new AccessUnits(1024);

        byte[][] got = [.. units.Push(doubled)];

        Assert.Equal([[0, 0, 0, 1, 0x09, 0x10, .. Key], Delta], got);
    }

    [Fact]
    public void TouchStaysInsideTheViewedScreen()
    {
        var screen = new Rectangle(1920, 100, 1280, 720);

        Assert.Equal(new Point(1920, 100), LinuxPlatform.Pixel(screen, 0, 0));
        Assert.Equal(new Point(3199, 819), LinuxPlatform.Pixel(screen, ushort.MaxValue, ushort.MaxValue));
    }

    [Fact]
    public void TheScreenOrWhyNotIsNamed()
    {
        var features = new Text((byte)TextKind.Features, "capture");
        var none = new Text((byte)TextKind.Unavailable, "");
        var works = new ScreenOffer(null);

        Assert.Equal("capture/screen", ((Text)LinuxSession.Named(features, works)).Value);
        Assert.Equal("", ((Text)LinuxSession.Named(none, works)).Value);
        Assert.Equal("capture", ((Text)LinuxSession.Named(features, ScreenOffer.NoTool)).Value);
        Assert.Equal("screen:no-tool", ((Text)LinuxSession.Named(none, ScreenOffer.NoTool)).Value);
        Assert.Equal("screen:unsupported", ((Text)LinuxSession.Named(none, ScreenOffer.Unsupported)).Value);
        Assert.Equal(features, LinuxSession.Named(features, null));
    }

    // Harmless stand-ins for ffmpeg.
    [Fact]
    public void AChildIsGoneWhenItsStreamIsDisposed()
    {
        var child = ChildStream.Start("/bin/sleep", ["60"]);
        Assert.NotNull(child);
        var id = child.Id;
        Assert.True(child.Read(TimeSpan.FromMilliseconds(50)).IsEmpty);
        Assert.False(child.Ended);
        var clock = Stopwatch.StartNew();

        child.Dispose();

        Assert.True(clock.Elapsed < TimeSpan.FromSeconds(1.5));
        Assert.Throws<ArgumentException>(() => Process.GetProcessById(id));
    }

    [Fact]
    public void AChildsOutputIsReadToItsEnd()
    {
        using var child = ChildStream.Start("/bin/echo", ["picture"]);
        Assert.NotNull(child);
        List<byte> got = [];
        var clock = Stopwatch.StartNew();
        while (!child.Ended && clock.Elapsed < TimeSpan.FromSeconds(10))
        {
            got.AddRange(child.Read(TimeSpan.FromMilliseconds(50)));
        }

        Assert.Equal("picture\n"u8.ToArray(), got);
    }

    [Fact]
    public void AMissingProgramIsNoChild() => Assert.Null(ChildStream.Start("/nonexistent/ffmpeg", []));

    private static Func<string, string?> Env(string? display, string? wayland, string? type) => name => name switch
    {
        "DISPLAY" => display,
        "WAYLAND_DISPLAY" => wayland,
        "XDG_SESSION_TYPE" => type,
        _ => null,
    };
}
