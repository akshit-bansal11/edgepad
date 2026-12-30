using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class SecondScreenShapeTests
{
    [Theory]
    [InlineData(2400, 1080, 1920, 864)]
    [InlineData(1080, 2400, 864, 1920)]
    [InlineData(2560, 1600, 1728, 1080)]
    [InlineData(1280, 721, 1280, 720)]
    [InlineData(320, 200, 640, 360)]
    [InlineData(200, 320, 640, 640)]
    public void TheMonitorHasThePagesShapeWithinTheLimits(int width, int height, int expectedWidth, int expectedHeight) =>
        Assert.Equal((expectedWidth, expectedHeight), SecondScreenShape.Size(width, height));

    [Theory]
    [InlineData(0, 60)]
    [InlineData(24, 30)]
    [InlineData(90, 90)]
    [InlineData(144, 120)]
    public void TheRateIsTheHighestAtOrUnderTheAsk(int asked, int rate) => Assert.Equal(rate, SecondScreenShape.Rate(asked));

    [Theory]
    [InlineData(true, false, false, true)]
    [InlineData(false, false, false, false)] // Bluetooth
    [InlineData(true, true, false, false)] // remote access
    [InlineData(true, false, true, false)] // the guest
    public void OnlyTheConnectedPhoneOverWifiOrUsbMayAsk(bool network, bool remote, bool guest, bool offered) =>
        Assert.Equal(offered, SecondScreenShape.Offered(network, remote, guest));
}
