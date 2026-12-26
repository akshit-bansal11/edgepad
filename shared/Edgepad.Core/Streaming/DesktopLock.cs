namespace Edgepad.Streaming;

/// <summary>Whether this session's desktop may be shown to a phone and pressed by it.</summary>
internal enum LockState
{
    Open,
    Locked,

    /// <summary>Windows is asking for permission: the session is not locked, and the prompt will go by itself.</summary>
    Asking,
}

/// <summary>Judges what Windows answers when asked, never from having heard it change. Closed on doubt.</summary>
internal static class DesktopLock
{
    // wtsapi32.h: WTSActive, WTS_SESSIONSTATE_UNLOCK.
    private const int Active = 0;
    private const int Unlocked = 1;

    /// <param name="connectState">The session's connect state; null when Windows did not answer.</param>
    /// <param name="sessionFlags">The session's lock flag; null when Windows did not answer.</param>
    /// <param name="defaultDesktop">The input desktop is the user's own.</param>
    /// <param name="secureSaver">A password screensaver runs; true when Windows did not answer.</param>
    /// <param name="prompt">A permission prompt is up in this session, on its own desktop or, undimmed, on the user's.</param>
    public static LockState Judge(int? connectState, int? sessionFlags, bool defaultDesktop, bool secureSaver, Func<bool> prompt)
    {
        // A locked screen's first page is drawn on the user's own desktop, so the desktop alone proves nothing.
        if (connectState != Active || sessionFlags != Unlocked || secureSaver)
        {
            return LockState.Locked;
        }

        if (prompt())
        {
            return LockState.Asking;
        }

        return defaultDesktop ? LockState.Open : LockState.Locked;
    }
}
