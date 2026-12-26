using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public class RestartBudgetTests
{
    [Fact]
    public void ThreeRestartsInFiveMinutesThenNone()
    {
        var budget = new RestartBudget(3, TimeSpan.FromMinutes(5));
        var start = DateTimeOffset.UnixEpoch;

        bool[] takes = [budget.TryTake(start), budget.TryTake(start), budget.TryTake(start), budget.TryTake(start.AddMinutes(4))];

        Assert.Equal([true, true, true, false], takes);
        Assert.True(budget.TryTake(start.AddMinutes(5)));
    }
}
