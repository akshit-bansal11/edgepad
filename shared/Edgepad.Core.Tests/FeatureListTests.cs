using System.Reflection;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

public sealed class FeatureListTests
{
    // Every token a laptop may name: xferstop is the phone's alone.
    private static readonly string[] All =
        [.. typeof(Feature).GetFields(BindingFlags.Public | BindingFlags.Static).Select(field => (string)field.GetRawConstantValue()!).Where(token => token != Feature.XferStop)];

    [Fact]
    public void AListThatFitsIsLeftAsItIs() => Assert.Equal("qrpair/capture", FeatureList.Fit("qrpair/capture"));

    [Fact]
    public void EveryFeatureAtOnceIsCutAtWholeTokensLeastNeededFirst()
    {
        var full = string.Join('/', All);
        Assert.True(full.Length > FrameCodec.MaxTextBytes);

        var fitted = FeatureList.Fit(full);

        Assert.True(fitted.Length <= FrameCodec.MaxTextBytes);
        Assert.Equal(
            [Feature.Hibernate, Feature.MediaSwitch, Feature.QrPair, Feature.Running, Feature.ScreenPeek],
            All.Except(fitted.Split('/')).Order(StringComparer.Ordinal));
        Assert.All(fitted.Split('/'), token => Assert.Contains(token, All));
    }
}
