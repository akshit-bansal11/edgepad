using Edgepad.Injection;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class StreamingTests
{
    // Blue, green, red in; limited-range Y, U, V out, BT.601 below 720 lines.
    [Theory]
    [InlineData(0, 0, 0, 16, 128, 128)]
    [InlineData(255, 255, 255, 235, 128, 128)]
    [InlineData(0, 0, 255, 82, 90, 240)]
    public void Nv12HoldsTheColour(byte b, byte g, byte r, int y, int u, int v)
    {
        var bgra = new byte[8 * 8 * 4];
        for (var i = 0; i < bgra.Length; i += 4)
        {
            (bgra[i], bgra[i + 1], bgra[i + 2], bgra[i + 3]) = (b, g, r, 255);
        }

        var nv12 = new byte[4 * 4 * 3 / 2];
        Nv12.FromBgra(bgra, 8 * 4, 8, 8, nv12, 4, 4);

        Assert.All(nv12[..16], sample => Assert.InRange(sample, y - 1, y + 1));
        Assert.InRange(nv12[16], u - 1, u + 1);
        Assert.InRange(nv12[17], v - 1, v + 1);
    }

    // A second monitor left of the primary one makes the desktop start at a negative x.
    [Theory]
    [InlineData(-1920, 0, 0, 0)]
    [InlineData(1919, 1079, 65535, 65535)]
    [InlineData(0, 0, 32776, 0)]
    public void APixelMapsAcrossTheWholeDesktop(int x, int y, int dx, int dy)
    {
        var mouse = InputBuilder.MoveTo(x, y, new Rectangle(-1920, 0, 3840, 1080)).Data.Mouse;

        Assert.Equal((dx, dy), (mouse.Dx, mouse.Dy));
    }

    [Fact]
    public void ARequestOfAllowedSizesIsRead() =>
        Assert.Equal((160, 4096), ScreenStreamer.ParseRequest([160, 0, 0, 16]));

    [Theory]
    [InlineData(159, 1080)]
    [InlineData(1920, 4097)]
    [InlineData(0, 0)]
    public void ARequestOutsideTheAllowedSizesIsRefused(int width, int height)
    {
        byte[] payload = [(byte)width, (byte)(width >> 8), (byte)height, (byte)(height >> 8)];

        Assert.Throws<InvalidDataException>(() => ScreenStreamer.ParseRequest(payload));
    }
}
