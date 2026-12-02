using System.Globalization;

namespace Edgepad.Dispatch;

/// <summary>The phone's TEXT MEDIA_SEEK: a signed number of seconds, "+10" or "-15", and where that lands in a track.</summary>
internal static class MediaSeek
{
    public const int MaxSeconds = 600;

    /// <summary>
    /// Reads "+10" or "-15": the sign always written, then 1..600 plain digits. Nothing else is accepted, so a stray
    /// "10", "+0", "+1e2", " +10" or "+601" is a frame the laptop drops and counts.
    /// </summary>
    public static bool TryParse(string text, out int seconds)
    {
        seconds = 0;
        if (text.Length is < 2 or > 4 || text[0] is not ('+' or '-'))
        {
            return false;
        }

        foreach (var c in text.AsSpan(1))
        {
            if (c is < '0' or > '9')
            {
                return false;
            }
        }

        var magnitude = int.Parse(text.AsSpan(1), NumberStyles.None, CultureInfo.InvariantCulture);
        if (magnitude is < 1 or > MaxSeconds)
        {
            return false;
        }

        seconds = text[0] == '-' ? -magnitude : magnitude;
        return true;
    }

    /// <summary>
    /// Where a seek of <paramref name="delta"/> from <paramref name="position"/> lands, kept inside 0..<paramref name="length"/>,
    /// all in the one unit the caller uses (ticks, microseconds). Null when the track has no length to seek in.
    /// </summary>
    public static long? Target(long position, long length, long delta) =>
        length > 0 ? Math.Clamp(position + delta, 0, length) : null;
}
