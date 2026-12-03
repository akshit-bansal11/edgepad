using Edgepad.Dispatch;
using Xunit;

namespace Edgepad.Tests;

public sealed class MediaKeyFallbackTests
{
    [Theory]
    [InlineData(true, false, false)]
    [InlineData(false, true, false)]
    [InlineData(false, false, true)]
    public void TheMediaKeyIsPressedOnlyWhenNothingWasSentAndNoPlayerIsShown(bool sent, bool hasPlayer, bool expected) =>
        Assert.Equal(expected, WindowsPlatform.PressesMediaKey(sent, hasPlayer));
}
