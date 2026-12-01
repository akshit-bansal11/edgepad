using Edgepad.Controls;
using Xunit;

namespace Edgepad.Tests;

public sealed class MediaChoiceTests
{
    private static MediaSource Pick(
        int sessions = 0,
        bool playing = false,
        bool vlcOpen = false,
        bool vlcPlaying = false,
        bool inFront = false,
        bool vlcInFront = false,
        MediaSource previous = MediaSource.None) =>
        MediaChoice.Choose(sessions, playing, vlcOpen, vlcPlaying, inFront, vlcInFront, previous);

    [Fact]
    public void WhateverIsPlayingWins()
    {
        Assert.Equal(MediaSource.System, Pick(sessions: 1, playing: true, vlcOpen: true));
        Assert.Equal(MediaSource.Vlc, Pick(sessions: 1, vlcOpen: true, vlcPlaying: true));
    }

    [Fact]
    public void TwoPlayersPlayingKeepTheOneAlreadyShown()
    {
        Assert.Equal(MediaSource.Vlc, Pick(1, true, true, true, previous: MediaSource.Vlc));
        Assert.Equal(MediaSource.System, Pick(1, true, true, true, previous: MediaSource.System));
    }

    [Fact]
    public void ALonePlayerStaysOnTheCardWhetherOrNotItPlays()
    {
        Assert.Equal(MediaSource.System, Pick(sessions: 1));
        Assert.Equal(MediaSource.Vlc, Pick(vlcOpen: true));
    }

    [Fact]
    public void SeveralSystemSessionsCountAsOnePlayer()
    {
        Assert.Equal(MediaSource.System, Pick(sessions: 2));
    }

    [Fact]
    public void TwoIdlePlayersNeverFlip()
    {
        // The reported case: Spotify and VLC both open, neither playing. Whatever the tick order, the answer is the one in front.
        for (var i = 0; i < 5; i++)
        {
            Assert.Equal(MediaSource.Vlc, Pick(sessions: 1, vlcOpen: true, vlcInFront: true));
            Assert.Equal(MediaSource.System, Pick(sessions: 1, vlcOpen: true, inFront: true));
        }
    }

    [Fact]
    public void SeveralIdlePlayersWithNoneInFrontShowNothing() =>
        Assert.Equal(MediaSource.None, Pick(sessions: 1, vlcOpen: true));

    [Fact]
    public void NothingOpenShowsNothing() => Assert.Equal(MediaSource.None, Pick());
}
