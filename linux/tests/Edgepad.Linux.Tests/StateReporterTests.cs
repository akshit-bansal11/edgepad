using Edgepad.Platform;
using Xunit;

namespace Edgepad.Tests;

public sealed class StateReporterTests
{
    [Theory]
    [InlineData(0, 500)]
    [InlineData(9_999, 500)]
    [InlineData(10_000, 3_000)]
    [InlineData(600_000, 3_000)]
    public void TheLevelsAreReadSlowlyOnceThePhoneIsIdle(long idleMs, int expectedMs) =>
        Assert.Equal(TimeSpan.FromMilliseconds(expectedMs), StateReporter.IntervalFor(idleMs));

    [Fact]
    public void ArtworkIsSentAgainWhenThePlayerOrItsFileChanges()
    {
        const string Vlc = "org.mpris.MediaPlayer2.vlc";
        Assert.Equal(StateReporter.ArtKey(Vlc, "file:///a.jpg"), StateReporter.ArtKey(Vlc, "file:///a.jpg"));
        Assert.NotEqual(StateReporter.ArtKey(Vlc, "file:///a.jpg"), StateReporter.ArtKey(Vlc, "file:///b.jpg"));
        Assert.NotEqual(StateReporter.ArtKey(Vlc, "file:///a.jpg"), StateReporter.ArtKey("org.mpris.MediaPlayer2.mpv", "file:///a.jpg"));
    }

    [Fact]
    public void AWebCoverIsNeverAPicturePath()
    {
        // Spotify on Linux names an https cover: the laptop never fetches it, so no artwork and the app icon stays.
        Assert.Null(MprisMap.ArtworkPath("https://i.scdn.co/image/abc", _ => 1000));
        Assert.Equal("/tmp/a.jpg", MprisMap.ArtworkPath("file:///tmp/a.jpg", _ => 1000));
    }

    [Theory]
    [InlineData(1920, 1080, "0.6667")]
    [InlineData(1280, 720, "1")]
    [InlineData(800, 600, "1")]
    public void GrimScalesTheLongSideUnderTheLimit(int width, int height, string scale)
    {
        var arguments = LinuxScreenPeek.Arguments("grim", "/tmp/p.jpg", width, height);
        Assert.Equal(string.Join(' ', "-t jpeg -q 70 -s", scale, "/tmp/p.jpg"), string.Join(' ', arguments));
    }

    [Fact]
    public void ImportShrinksOnlyAndPassesNoShell()
    {
        var arguments = LinuxScreenPeek.Arguments("import", "/tmp/p.jpg", 3840, 2160);
        Assert.Equal("-window root -resize 1280x1280> -quality 70 /tmp/p.jpg", string.Join(' ', arguments));
    }
}
