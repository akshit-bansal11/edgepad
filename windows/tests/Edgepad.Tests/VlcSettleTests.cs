using Edgepad.Controls;
using Xunit;

namespace Edgepad.Tests;

public sealed class VlcSettleTests
{
    [Theory]
    [InlineData(true, 1, false, false, true)]
    [InlineData(true, 2, false, false, false)]
    [InlineData(true, 1, false, true, false)]
    [InlineData(false, 1, true, true, true)]
    [InlineData(false, 3, false, true, false)]
    public void AChangeNeedsTwoLooksUnlessThePhoneJustToggled(bool audible, int same, bool reading, bool toggled, bool expected) =>
        Assert.Equal(expected, MediaSessions.Settle(audible, same, reading, toggled));
}
