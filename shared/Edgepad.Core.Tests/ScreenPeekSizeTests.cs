using Edgepad.Capture;
using Xunit;

namespace Edgepad.Tests;

public sealed class ScreenPeekSizeTests
{
    [Theory]
    [InlineData(1920, 1080, 1280, 720)]
    [InlineData(3840, 2160, 1280, 720)]
    [InlineData(1080, 1920, 720, 1280)]
    [InlineData(1280, 800, 1280, 800)]
    [InlineData(800, 600, 800, 600)]
    [InlineData(0, 0, 1, 1)]
    [InlineData(10000, 10, 1280, 1)]
    public void TheLongSideIsAtMost1280AndNeverScaledUp(int width, int height, int expectedWidth, int expectedHeight) =>
        Assert.Equal((expectedWidth, expectedHeight), ScreenPeekSize.Fit(width, height));
}
