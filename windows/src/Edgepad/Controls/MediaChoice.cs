namespace Edgepad.Controls;

/// <summary>Where the media card reads from.</summary>
internal enum MediaSource
{
    None,
    System,
    Vlc,
}

/// <summary>
/// Which player the media card follows. Pure, so the rule that stops the card flipping between two players that are both
/// idle can be tested without a player: whatever plays wins; with nothing playing, a lone open player stays on the card;
/// with several open, the one in front; otherwise nothing, because there is no telling which one is meant.
/// </summary>
internal static class MediaChoice
{
    /// <param name="systemSessions">How many players report to Windows; 0 when none does.</param>
    /// <param name="systemPlaying">The system's current session is playing.</param>
    /// <param name="vlcOpen">VLC has a window with media in its title.</param>
    /// <param name="vlcPlaying">VLC is open and busy.</param>
    /// <param name="systemInFront">The window in front belongs to the system's current session.</param>
    /// <param name="vlcInFront">The window in front is VLC.</param>
    /// <param name="previous">The last choice, which breaks a tie between two players that both play.</param>
    public static MediaSource Choose(
        int systemSessions,
        bool systemPlaying,
        bool vlcOpen,
        bool vlcPlaying,
        bool systemInFront,
        bool vlcInFront,
        MediaSource previous)
    {
        var system = systemSessions > 0;
        if (system && systemPlaying && vlcOpen && vlcPlaying)
        {
            return previous == MediaSource.Vlc ? MediaSource.Vlc : MediaSource.System;
        }

        if (system && systemPlaying)
        {
            return MediaSource.System;
        }

        if (vlcOpen && vlcPlaying)
        {
            return MediaSource.Vlc;
        }

        // Windows already picks one current session, so the system side is one player however many it holds.
        var open = (system ? 1 : 0) + (vlcOpen ? 1 : 0);
        if (open == 0)
        {
            return MediaSource.None;
        }

        if (open == 1)
        {
            return system ? MediaSource.System : MediaSource.Vlc;
        }

        if (vlcOpen && vlcInFront)
        {
            return MediaSource.Vlc;
        }

        return system && systemInFront ? MediaSource.System : MediaSource.None;
    }
}
