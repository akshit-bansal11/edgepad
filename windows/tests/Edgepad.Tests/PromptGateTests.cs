using Edgepad.Injection;
using Xunit;

namespace Edgepad.Tests;

public sealed class PromptGateTests
{
    [Fact]
    public void AnOpeningWindowLetsGoOfWhatThePhoneHolds()
    {
        var sent = 0;
        bool Send(NativeInput[] batch)
        {
            sent++;
            return true;
        }

        var gate = new PromptGate();
        using var injector = new InputInjector(Send, new OwedReleases(Send, timed: false), gate);
        injector.Key(0x41, true);
        injector.Button(0, true);
        injector.Hold(Keys.Menu);

        using var hold = gate.Open();

        Assert.Equal(6, sent);
        Assert.False(injector.IsHeld(Keys.Menu));
    }

    [Fact]
    public void InputComesBackOnceTheQuestionEndsThoughTheWindowStays()
    {
        var gate = new PromptGate();
        using var window = new Form();

        gate.While(window).Dispose();

        Assert.False(gate.Held);
    }

    [Fact]
    public void InputComesBackHoweverTheWindowCloses()
    {
        var gate = new PromptGate();
        var first = new Form();
        var second = new Form();
        gate.While(first);
        gate.While(second);

        first.Dispose();
        Assert.True(gate.Held);

        second.Dispose();
        second.Dispose();
        Assert.False(gate.Held);

        gate.Open().Dispose();
        Assert.False(gate.Held);
    }
}
