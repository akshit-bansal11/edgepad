using System.Runtime.InteropServices;

namespace Edgepad.Capture;

/// <summary>One still of the screen, taken only while it may be seen.</summary>
internal static class StillGate
{
    /// <summary>
    /// Asks <paramref name="open"/> before <paramref name="grab"/> and again after it. Empty, on which the phone drops the
    /// still it shows, when either says no or the picture could not be taken: an old one must not stay up.
    /// </summary>
    public static byte[] Take(Func<bool> open, Func<byte[]?> grab)
    {
        if (!open())
        {
            return [];
        }

        byte[]? still;
        try
        {
            still = grab();
        }
        catch (Exception e) when (e is ExternalException or IOException or UnauthorizedAccessException or ArgumentException or InvalidOperationException)
        {
            // Windows refuses a copy of the screen as it locks.
            Log.Write($"Screen peek failed: {e.Message}");
            return [];
        }

        return open() ? still ?? [] : [];
    }
}
