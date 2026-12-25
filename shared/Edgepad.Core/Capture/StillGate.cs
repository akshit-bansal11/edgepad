namespace Edgepad.Capture;

/// <summary>One still of the screen, taken only while it may be seen.</summary>
internal static class StillGate
{
    /// <summary>
    /// Asks <paramref name="open"/> before <paramref name="grab"/> and again after it. Empty, which the phone reads as a
    /// locked laptop, when either says no; null when the grab itself failed.
    /// </summary>
    public static byte[]? Take(Func<bool> open, Func<byte[]?> grab)
    {
        if (!open())
        {
            return [];
        }

        var still = grab();
        return open() ? still : [];
    }
}
