using Edgepad.Controls;
using Xunit;

namespace Edgepad.Tests;

public sealed class MediaIconTests
{
    [Theory]
    [InlineData(true, true, true, (int)MediaIcon.Pick.Thumbnail)]
    [InlineData(true, true, false, (int)MediaIcon.Pick.Thumbnail)]
    [InlineData(true, false, true, (int)MediaIcon.Pick.None)]
    [InlineData(false, true, true, (int)MediaIcon.Pick.AppIcon)]
    [InlineData(false, true, false, (int)MediaIcon.Pick.None)]
    [InlineData(false, false, false, (int)MediaIcon.Pick.None)]
    public void ChoosePrefersBrowserArtworkThenTheExe(bool browser, bool thumbnail, bool exe, int expected) =>
        Assert.Equal((MediaIcon.Pick)expected, MediaIcon.Choose(browser, thumbnail, exe));

    [Fact]
    public void ArtworkIsLabelledArtworkAndAnAppByTheTextTheCardShows()
    {
        Assert.Equal("artwork", MediaIcon.Label(MediaIcon.Pick.Thumbnail, "Chrome"));
        Assert.Equal("Spotify", MediaIcon.Label(MediaIcon.Pick.AppIcon, "Spotify"));
        // The app text the phone shows for VLC read from its window title, not the process name "VLC".
        Assert.Equal("VLC media player", MediaIcon.Label(MediaIcon.Pick.AppIcon, "VLC media player"));
    }

    [Fact]
    public void TheKeyFollowsTheTrackInABrowserAndTheAppElsewhere()
    {
        var browser = new MediaState("a", "Chrome", true, 0, 0, 0, "A - B", "chrome.exe");
        Assert.NotEqual(MediaIcon.Key(browser), MediaIcon.Key(browser with { NowPlayingFull = "C - D" }));
        var player = new MediaState("a", "Spotify", true, 0, 0, 0, "A - B", "Spotify.exe");
        Assert.Equal(MediaIcon.Key(player), MediaIcon.Key(player with { NowPlayingFull = "C - D" }));
        Assert.NotEqual(MediaIcon.Key(player), MediaIcon.Key(player with { App = "Spotify Premium" }));
        Assert.Equal("", MediaIcon.Key(MediaSessions.Nothing));
    }
}
