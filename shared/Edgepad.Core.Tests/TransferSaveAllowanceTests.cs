using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class TransferSaveAllowanceTests
{
    [Fact]
    public void TheWaitAfterEndGrowsWithTheFileAndStops()
    {
        Assert.Equal(TimeSpan.Zero, TransferLimits.SaveAllowance(0));
        Assert.Equal(TimeSpan.FromSeconds(400), TransferLimits.SaveAllowance(4_000_000_000));
        Assert.Equal(TimeSpan.FromMinutes(30), TransferLimits.SaveAllowance(ulong.MaxValue));
    }
}
