using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using Edgepad.Capture;
using Edgepad.Streaming;

namespace Edgepad.Annotation;

/// <summary>
/// One still picture of the screen the annotation layer covers, for the phone's screen peek: the screen as it is, with the
/// annotation ink in it (the overlay stays capturable; the phone draws over it), scaled so the
/// long side is at most <see cref="ScreenPeekSize.MaxLongSide"/>, as a JPEG.
/// </summary>
internal static class ScreenPeek
{
    /// <summary>
    /// The picture, or empty while the screen is locked or Windows is asking: asked before it is taken and again after,
    /// here, so that no caller can leave it out.
    /// </summary>
    internal static byte[] Capture(Rectangle screen, Func<LockState>? state = null)
    {
        state ??= DesktopGate.Now;
        return StillGate.Take(() => state() == LockState.Open, () => Grab(screen)) ?? [];
    }

    private static byte[] Grab(Rectangle screen)
    {
        using var full = new Bitmap(screen.Width, screen.Height, PixelFormat.Format24bppRgb);
        using (var g = Graphics.FromImage(full))
        {
            g.CopyFromScreen(screen.Location, Point.Empty, screen.Size);
        }

        var (width, height) = ScreenPeekSize.Fit(screen.Width, screen.Height);
        using var small = new Bitmap(width, height, PixelFormat.Format24bppRgb);
        using (var g = Graphics.FromImage(small))
        {
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.DrawImage(full, 0, 0, width, height);
        }

        var jpeg = ImageCodecInfo.GetImageEncoders().First(codec => codec.FormatID == ImageFormat.Jpeg.Guid);
        using var parameters = new EncoderParameters(1);
        parameters.Param[0] = new EncoderParameter(System.Drawing.Imaging.Encoder.Quality, (long)ScreenPeekSize.JpegQuality);
        using var memory = new MemoryStream();
        small.Save(memory, jpeg, parameters);
        return memory.ToArray();
    }
}
