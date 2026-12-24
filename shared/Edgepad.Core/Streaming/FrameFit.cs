namespace Edgepad.Streaming;

/// <summary>The picture size sent for a screen: inside what the viewer asked for and 1080p, never larger than the screen.</summary>
internal static class FrameFit
{
    private const int MaxWidth = 1920;
    private const int MaxHeight = 1080;
    private const int MinSide = 160; // The smallest side a CONFIG record may carry.

    public static (int W, int H) Fit(int sw, int sh, int maxW, int maxH)
    {
        var scale = Math.Min(1.0, Math.Min((double)Math.Min(maxW, MaxWidth) / sw, (double)Math.Min(maxH, MaxHeight) / sh));
        return (Even(sw * scale), Even(sh * scale));

        // NV12 has one chroma sample per two pixels each way.
        static int Even(double side) => Math.Max(MinSide, (int)Math.Round(side) & ~1);
    }
}
