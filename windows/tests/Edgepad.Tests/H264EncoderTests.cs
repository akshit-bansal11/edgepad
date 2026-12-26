using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>A round trip through the hand-written Media Foundation interop, on Microsoft's software encoder.</summary>
public sealed class H264EncoderTests
{
    private const int Width = 320;
    private const int Height = 240;

    [Fact]
    public void SoftwareEncoderWritesAnnexBWithParameterSetsOnEveryKeyFrame()
    {
        using var encoder = H264Encoder.TryCreate(Width, Height, 30, 1_000_000, software: true);
        Assert.SkipWhen(encoder is null, "This machine has no Microsoft software H.264 encoder (Media Foundation).");

        var picture = new byte[Width * Height * 3 / 2];
        var units = new List<byte[]>();
        for (var i = 0; i < 30; i++)
        {
            Array.Fill(picture, (byte)(16 + (i * 7)), 0, Width * Height);
            Array.Fill(picture, (byte)128, Width * Height, Width * Height / 2);
            if (encoder!.Encode(picture, i * 333_333L, keyframe: i == 15) is { } unit)
            {
                units.Add(unit);
            }
        }

        Assert.True(units.Count >= 20, $"only {units.Count} access units");
        Assert.All(units, unit => Assert.Equal(new byte[] { 0, 0, 0, 1 }, unit[..4]));
        Assert.True(H264Encoder.HasNal(units[0], 7) && H264Encoder.HasNal(units[0], 8) && H264Encoder.HasNal(units[0], 5));
        Assert.True(H264Encoder.HasNal(units[1], 1));

        var keys = units.Skip(1).Where(unit => H264Encoder.HasNal(unit, 5)).ToList();
        Assert.NotEmpty(keys);
        Assert.All(keys, unit => Assert.True(H264Encoder.HasNal(unit, 7) && H264Encoder.HasNal(unit, 8)));
    }

    [Fact]
    public void ParameterSetsKeepsOnlySpsAndPps()
    {
        byte[] unit = [0, 0, 0, 1, 0x09, 0x10, 0, 0, 0, 1, 0x67, 0x42, 0, 0, 1, 0x68, 0xCE, 0, 0, 1, 0x65, 0x88];

        var expected = new byte[] { 0, 0, 0, 1, 0x67, 0x42, 0, 0, 0, 1, 0x68, 0xCE };

        Assert.Equal(expected, H264Encoder.ParameterSets(unit));
    }
}
