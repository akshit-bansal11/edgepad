namespace Edgepad.Capture;

/// <summary>The size of the still picture SCREEN_PEEK answers with: the screen scaled down so its long side is at most 1280, never up.</summary>
internal static class ScreenPeekSize
{
    public const int MaxLongSide = 1280;

    /// <summary>JPEG quality of the picture.</summary>
    public const int JpegQuality = 70;

    /// <summary>
    /// <paramref name="width"/> by <paramref name="height"/> with the long side cut to <see cref="MaxLongSide"/>, the aspect kept
    /// and neither side below 1. A screen already that small is returned as it is. Sizes below 1 give 1 by 1.
    /// </summary>
    public static (int Width, int Height) Fit(int width, int height)
    {
        var (w, h) = (Math.Max(1, width), Math.Max(1, height));
        var longSide = Math.Max(w, h);
        if (longSide <= MaxLongSide)
        {
            return (w, h);
        }

        var scale = MaxLongSide / (double)longSide;
        return (Math.Max(1, (int)Math.Round(w * scale)), Math.Max(1, (int)Math.Round(h * scale)));
    }
}
