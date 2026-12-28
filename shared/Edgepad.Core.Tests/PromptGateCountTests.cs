using Edgepad.Injection;
using Xunit;

namespace Edgepad.Tests;

public sealed class PromptGateCountTests
{
    [Fact]
    public void QuestionsAreCountedAndOneClosedTwiceUncountsOnce()
    {
        var gate = new PromptGate();
        var opened = 0;
        gate.Opened += () => opened++;

        var first = gate.Open();
        var second = gate.Open();
        first.Dispose();
        first.Dispose();
        Assert.True(gate.Held);

        second.Dispose();
        Assert.False(gate.Held);
        Assert.Equal(2, opened);
    }
}
