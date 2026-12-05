using Edgepad.Controls;
using Windows.Storage.Streams;
using Xunit;

namespace Edgepad.Tests;

public sealed class MediaIconTests
{
    [Theory]
    [InlineData(true, true, true, true, false)]
    [InlineData(true, true, false, true, false)]
    [InlineData(true, false, true, false, false)]
    [InlineData(false, true, true, true, true)]
    [InlineData(false, true, false, true, false)]
    [InlineData(false, false, true, false, true)]
    [InlineData(false, false, false, false, false)]
    public void ArtworkForAnyPlayerWithAThumbnailAndTheAppIconOnlyOutsideBrowsers(bool browser, bool thumbnail, bool exe, bool art, bool appIcon) =>
        Assert.Equal(new MediaIcon.Plan(art, appIcon), MediaIcon.Choose(browser, thumbnail, exe));

    [Fact]
    public void TheAppKeyIsTheAppAndTheArtKeyFollowsTheTrackForEveryPlayer()
    {
        var player = new MediaState("a", "Spotify", true, 0, 0, 0, "A - B", "Spotify.exe", RandomAccessStreamReference.CreateFromUri(new Uri("file:///cover.jpg")));
        Assert.Equal(MediaIcon.AppKey(player), MediaIcon.AppKey(player with { NowPlayingFull = "C - D" }));
        Assert.NotEqual(MediaIcon.AppKey(player), MediaIcon.AppKey(player with { App = "Spotify Premium" }));
        Assert.NotEqual(MediaIcon.ArtKey(player), MediaIcon.ArtKey(player with { NowPlayingFull = "C - D" }));
        Assert.Equal(MediaIcon.ArtKey(player), MediaIcon.ArtKey(player with { Playing = false }));
        Assert.Equal("", MediaIcon.AppKey(MediaSessions.Nothing));
        Assert.Equal("", MediaIcon.ArtKey(MediaSessions.Nothing));
    }

    [Fact]
    public void WithoutAThumbnailOnlyVlcHasAnArtKey()
    {
        var spotify = new MediaState("a", "Spotify", true, 0, 0, 0, "A - B", "Spotify.exe");
        var vlc = new MediaState("a", "VLC media player", true, 0, 0, 0, "A - B", "vlc.exe");
        Assert.Equal("", MediaIcon.ArtKey(spotify));
        Assert.NotEqual("", MediaIcon.ArtKey(vlc));
        Assert.NotEqual(MediaIcon.ArtKey(vlc), MediaIcon.ArtKey(vlc with { NowPlayingFull = "C - D" }));
    }
}
