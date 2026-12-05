using Edgepad.Media;
using Xunit;

namespace Edgepad.Tests;

public sealed class MediaPickTests
{
    private static MediaPlayer Playing(string id, bool inFront = false) => new(id, true, inFront);

    private static MediaPlayer Paused(string id, bool inFront = false) => new(id, false, inFront);

    private static string? Rule(MediaPlayer[] players, string? previous = null, Dictionary<string, long>? since = null) =>
        MediaPick.Rule(players, since ?? new Dictionary<string, long>(), previous);

    [Fact]
    public void TheOnePlayerPlayingIsShownWhereverItIs()
    {
        Assert.Equal("vlc", Rule([Playing("vlc"), Paused("spotify", inFront: true)]));
        Assert.Equal("vlc", Rule([Paused("spotify"), Playing("vlc")], previous: "spotify"));
    }

    [Fact]
    public void OfSeveralPlayingTheOneInFrontIsShown()
    {
        Assert.Equal("spotify", Rule([Playing("vlc"), Playing("spotify", inFront: true)], previous: "vlc"));
    }

    [Fact]
    public void OfSeveralPlayingWithNoneInFrontTheLastToStartIsShown()
    {
        var since = new Dictionary<string, long> { ["vlc"] = 100, ["spotify"] = 200 };
        Assert.Equal("spotify", Rule([Playing("vlc"), Playing("spotify")], previous: "vlc", since: since));
    }

    [Fact]
    public void SeveralPlayingInFrontOnTwoDisplaysGoByWhichStartedLast()
    {
        var since = new Dictionary<string, long> { ["vlc"] = 300, ["spotify"] = 200, ["chrome"] = 400 };
        var players = new[] { Playing("vlc", inFront: true), Playing("spotify", inFront: true), Playing("chrome") };
        Assert.Equal("vlc", Rule(players, since: since));
    }

    [Fact]
    public void ATieKeepsThePreviousChoice()
    {
        var since = new Dictionary<string, long> { ["vlc"] = 100, ["spotify"] = 100 };
        Assert.Equal("vlc", Rule([Playing("spotify"), Playing("vlc")], previous: "vlc", since: since));
        Assert.Equal("spotify", Rule([Playing("vlc"), Playing("spotify")], previous: "spotify", since: since));
    }

    [Fact]
    public void WithNothingPlayingTheOnePlayerInFrontIsShown()
    {
        // Spotify topmost on the laptop's screen, VLC behind another window on the monitor.
        Assert.Equal("spotify", Rule([Paused("spotify", inFront: true), Paused("vlc")]));
    }

    [Fact]
    public void WithNothingPlayingAndNoPlayerInFrontThePreviousStaysWhileItIsOpen()
    {
        // Paused from the phone, behind another window (or on Wayland, where nothing is ever in front): Play still reaches it.
        Assert.Equal("vlc", Rule([Paused("spotify"), Paused("vlc")], previous: "vlc"));
        Assert.Equal("spotify", Rule([Paused("spotify")], previous: "spotify"));
        Assert.Null(Rule([Paused("spotify"), Paused("vlc")]));
        Assert.Null(Rule([]));
    }

    [Fact]
    public void APlayerPausedFromThePhoneKeepsTheCardOverOneInFront()
    {
        // 2026-12-04: VLC paused from the phone behind another window, a paused Spotify on top of the other display.
        // The card went to Spotify ("Media card: Spotify.exe (2 players, 0 playing, 1 in front)") and Play missed VLC.
        Assert.Equal("vlc", Rule([Paused("spotify", inFront: true), Paused("vlc")], previous: "vlc"));
    }

    [Fact]
    public void WithNothingPlayingALoneOpenPlayerIsShownEvenNotInFront()
    {
        Assert.Equal("spotify", Rule([Paused("spotify")]));
        Assert.Equal("spotify", Rule([Paused("spotify")], previous: "vlc"));
    }

    [Fact]
    public void WithNothingPlayingAndTwoPlayersInFrontThePreviousStays()
    {
        // VLC full screen on one display, Spotify on the other: both on top. Pausing VLC, or opening it before it
        // sounds, emptied the card (2026-12-04, "Media card: nothing (2 players, 0 playing, 2 in front)").
        var bothInFront = new[] { Paused("spotify", inFront: true), Paused("vlc", inFront: true) };
        Assert.Equal("vlc", Rule(bothInFront, previous: "vlc"));
        Assert.Equal("spotify", Rule(bothInFront, previous: "spotify"));
        Assert.Null(Rule(bothInFront));
    }

    [Fact]
    public void APausedPlayerThatFlickersDoesNotTakeTheCardFromOneThatPlays()
    {
        // The 5.2.9 bug: VLC paused behind the terminal, Spotify playing. The card stays on Spotify every second.
        var pick = new MediaPick();
        for (var second = 0; second < 5; second++)
        {
            Assert.Equal("spotify", pick.Choose([Paused("vlc"), Playing("spotify")], second));
        }
    }

    [Fact]
    public void ThePlayerThatStartsLaterTakesTheCard()
    {
        var pick = new MediaPick();
        Assert.Equal("vlc", pick.Choose([Playing("vlc"), Paused("spotify")], 1));
        Assert.Equal("spotify", pick.Choose([Playing("vlc"), Playing("spotify")], 2));
        Assert.Equal("spotify", pick.Choose([Playing("vlc"), Playing("spotify")], 3));

        // VLC stops and starts again: now it is the later one.
        Assert.Equal("spotify", pick.Choose([Paused("vlc"), Playing("spotify")], 4));
        Assert.Equal("vlc", pick.Choose([Playing("vlc"), Playing("spotify")], 5));
        Assert.Equal("vlc", pick.Chosen);
    }

    [Fact]
    public void APinHoldsThroughAPause()
    {
        var pick = new MediaPick();
        pick.Choose([Playing("vlc"), Paused("spotify")], 1);
        Assert.True(pick.Switch(+1, 2));
        Assert.Equal("spotify", pick.Choose([Playing("vlc"), Paused("spotify")], 3));
        Assert.Equal("spotify", pick.Choose([Paused("vlc"), Paused("spotify")], 4));
        Assert.Equal(1, pick.Index);
        Assert.Equal(2, pick.Count);
    }

    [Fact]
    public void AnotherPlayerStartingClearsThePin()
    {
        var pick = new MediaPick();
        pick.Choose([Playing("vlc"), Paused("spotify"), Paused("chrome")], 1);
        pick.Switch(+1, 2);
        Assert.Equal("spotify", pick.Choose([Playing("vlc"), Paused("spotify"), Paused("chrome")], 3));
        Assert.Equal("chrome", pick.Choose([Playing("vlc"), Paused("spotify"), Playing("chrome")], 4));
    }

    [Fact]
    public void ThePinnedPlayerStartingKeepsThePin()
    {
        // Swiped to paused Spotify, then Play on the card: VLC in front must not take the card back.
        var pick = new MediaPick();
        pick.Choose([Playing("vlc", inFront: true), Paused("spotify")], 1);
        pick.Switch(+1, 2);
        Assert.Equal("spotify", pick.Choose([Playing("vlc", inFront: true), Playing("spotify")], 3));
    }

    [Fact]
    public void ClosingThePinnedPlayerClearsThePin()
    {
        var pick = new MediaPick();
        pick.Choose([Playing("vlc"), Paused("spotify")], 1);
        pick.Switch(+1, 2);
        Assert.Equal("vlc", pick.Choose([Playing("vlc")], 3));
    }

    [Fact]
    public void SwitchWrapsBothWays()
    {
        var pick = new MediaPick();
        MediaPlayer[] players = [Paused("a"), Paused("b"), Paused("c")];
        pick.Choose(players, 1);
        pick.Pin("c", 2);
        Assert.True(pick.Switch(+1, 3));
        Assert.Equal("a", pick.Chosen);
        Assert.True(pick.Switch(-1, 4));
        Assert.Equal("c", pick.Chosen);
    }

    [Fact]
    public void WithOnePlayerSwitchDoesNothing()
    {
        var pick = new MediaPick();
        pick.Choose([Playing("vlc")], 1);
        Assert.False(pick.Switch(+1, 2));
        Assert.Equal("vlc", pick.Chosen);
    }
}
