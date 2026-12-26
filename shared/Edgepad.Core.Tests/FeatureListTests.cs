using System.Reflection;
using System.Text;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

public sealed class FeatureListTests
{
    // Every token there is, the phone's own xferstop left out.
    private static readonly string[] All =
        [.. typeof(Feature).GetFields(BindingFlags.Public | BindingFlags.Static).Select(field => (string)field.GetRawConstantValue()!).Where(token => token != Feature.XferStop)];

    [Fact]
    public void AListThatFitsOneFrameLeavesTheSecondEmpty() =>
        Assert.Equal(
            [new Text((byte)TextKind.FeaturesMore, ""), new Text((byte)TextKind.Features, "qrpair/capture")],
            FeatureList.Frames("qrpair/capture"));

    // Fails when the tokens outgrow two frames: then the wire needs a third, never a dropped token.
    [Fact]
    public void EveryFeatureAtOnceArrivesWholeInTheTwoFrames()
    {
        var frames = FeatureList.Frames(string.Join('/', All));

        Assert.All(frames, frame => Assert.True(Encoding.UTF8.GetByteCount(frame.Value) <= FrameCodec.MaxTextBytes));
        Assert.NotEqual("", frames[0].Value);
        var arrived = frames.SelectMany(frame => frame.Value.Split('/', StringSplitOptions.RemoveEmptyEntries));
        Assert.Equal(All.Order(StringComparer.Ordinal), arrived.Order(StringComparer.Ordinal));
    }

    [Theory]
    [InlineData(255, 0)]
    [InlineData(256, 1)]
    public void TheFirstFrameIsFilledToItsLastByte(int length, int spilled)
    {
        var tail = new string('b', length - 101);
        var frames = FeatureList.Frames($"{new string('a', 100)}/{tail}");

        Assert.Equal(spilled == 0 ? "" : tail, frames[0].Value);
    }
}
