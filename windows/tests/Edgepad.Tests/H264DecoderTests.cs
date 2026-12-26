using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>What the software encoder writes, the decoder reads back: the interop, without a video card.</summary>
public sealed class H264DecoderTests
{
    private const int Width = 320;
    private const int Height = 240;

    [Fact]
    public void ADecodedPictureHasTheColourThatWasEncoded()
    {
        using var encoder = H264Encoder.TryCreate(Width, Height, 30, 1_000_000, software: true);
        Assert.SkipWhen(encoder is null, "This machine has no Microsoft software H.264 encoder (Media Foundation).");
        using var decoder = H264Decoder.TryCreate(Width, Height, software: true);
        Assert.SkipWhen(decoder is null, "This machine has no H.264 decoder (Media Foundation).");

        // Mid grey.
        var picture = new byte[Width * Height * 3 / 2];
        Array.Fill(picture, (byte)126, 0, Width * Height);
        Array.Fill(picture, (byte)128, Width * Height, Width * Height / 2);

        var bgra = new byte[Width * Height * 4];
        var pictures = 0;
        for (var i = 0; i < 30; i++)
        {
            if (encoder!.Encode(picture, i * 333_333L, keyframe: false) is { } unit && decoder!.Decode(unit, i * 333_333L, Width, Height, bgra))
            {
                pictures++;
            }
        }

        Assert.True(pictures >= 20, $"only {pictures} pictures");
        var middle = ((Height / 2 * Width) + (Width / 2)) * 4;
        Assert.All(bgra[middle..(middle + 3)], channel => Assert.InRange(channel, 120, 136));
    }

    [Fact]
    public void Nv12ComesBackAsTheColourItWas()
    {
        byte[] red = [82, 82, 82, 82, 90, 240];
        var bgra = new byte[2 * 2 * 4];

        Nv12.ToBgra(red, 2, 2, bgra, 2, 2, ColourMatrix.Of(null, null, 2));

        Assert.InRange(bgra[0], 0, 3);
        Assert.InRange(bgra[1], 0, 3);
        Assert.InRange(bgra[2], 252, 255);
    }
}
