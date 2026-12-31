using System.Buffers.Binary;

namespace Edgepad.Streaming;

/// <summary>The picture size sent for a screen: inside what the viewer asked for and 1080p, never larger than the screen.</summary>
internal static class FrameFit
{
    private const int MaxWidth = 1920;
    private const int MaxHeight = 1080;
    private const int MinSide = 160; // The smallest side a CONFIG record may carry.

    private const int MinAsked = 160;
    private const int MaxAsked = 4096;

    /// <summary>The viewer's largest picture from its REQUEST; a side outside 160..4096 closes the socket.</summary>
    public static (int W, int H) ParseRequest(ReadOnlySpan<byte> payload)
    {
        var width = BinaryPrimitives.ReadUInt16LittleEndian(payload);
        var height = BinaryPrimitives.ReadUInt16LittleEndian(payload[2..]);
        if (width is < MinAsked or > MaxAsked || height is < MinAsked or > MaxAsked)
        {
            throw new InvalidDataException($"A viewer asked for {width}x{height}");
        }

        return (width, height);
    }

    /// <summary>The same for a screen that may stand upright: the 1080p limit turns with it.</summary>
    public static (int W, int H) FitEither(int sw, int sh, int maxW, int maxH)
    {
        if (sh <= sw)
        {
            return Fit(sw, sh, maxW, maxH);
        }

        var (w, h) = Fit(sh, sw, maxH, maxW);
        return (h, w);
    }

    public static (int W, int H) Fit(int sw, int sh, int maxW, int maxH)
    {
        var scale = Math.Min(1.0, Math.Min((double)Math.Min(maxW, MaxWidth) / sw, (double)Math.Min(maxH, MaxHeight) / sh));
        return (Even(sw * scale), Even(sh * scale));

        // NV12 has one chroma sample per two pixels each way.
        static int Even(double side) => Math.Max(MinSide, (int)Math.Round(side) & ~1);
    }
}
