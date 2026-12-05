using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class PairPhoneWindowTests
{
    [Theory]
    [InlineData(120, "2:00")]
    [InlineData(112, "1:52")]
    [InlineData(59, "0:59")]
    [InlineData(5, "0:05")]
    [InlineData(0, "0:00")]
    public void ClockReadsMinutesAndSeconds(int seconds, string expected) =>
        Assert.Equal(expected, PairPhoneWindow.Clock(seconds));
}
