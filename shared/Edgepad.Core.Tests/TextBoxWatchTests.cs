using Edgepad.Dispatch;
using Xunit;

namespace Edgepad.Tests;

public sealed class TextBoxWatchTests
{
    [Theory]
    [InlineData(50004, true, false, false, 0, true)]
    [InlineData(50004, true, true, true, 0, false)]
    [InlineData(50030, false, false, true, 0, true)]
    [InlineData(50030, false, false, true, 0x40, false)]
    [InlineData(50030, false, false, false, 0, false)]
    [InlineData(50000, true, false, true, 0, false)]
    public void UiAutomationTakesOnlyAnEditableEditOrDocument(int type, bool value, bool readOnly, bool text, int legacy, bool expected) =>
        Assert.Equal(expected, TextBoxRules.Uia(type, value, readOnly, text, legacy));

    [Theory]
    [InlineData((1u << 7) | (1u << 12), 0u, true)]
    [InlineData(1u << 12, 0u, false)]
    [InlineData(1u << 7, 0u, false)]
    [InlineData((1u << 7) | (1u << 12), 1u << 11, false)]
    public void AtSpiTakesOnlyAFocusedEditableThatIsNotReadOnly(uint low, uint high, bool expected) =>
        Assert.Equal(expected, TextBoxRules.AtSpi([low, high]));

    [Theory]
    [InlineData(true, 1)]
    [InlineData(false, 0)]
    public async Task SaysYesOnlyForATextBox(bool editable, int expected)
    {
        var said = 0;
        var watch = new TextBoxWatch(() => editable, () => said++, Wait);
        await watch.CheckAsync();
        Assert.Equal(expected, said);
        Assert.Equal(0, watch.Failures);
    }

    [Fact]
    public async Task AProbeThatThrowsIsOnlyCounted()
    {
        var said = 0;
        var watch = new TextBoxWatch(() => throw new InvalidOperationException(), () => said++, Wait);
        await watch.CheckAsync();
        Assert.Equal(0, said);
        Assert.Equal(1, watch.Failures);
    }

    [Fact]
    public async Task AHungProbeIsGivenUpOnAndNotJoined()
    {
        var hung = new TaskCompletionSource<bool>();
        var watch = new TextBoxWatch(
            () => hung.Task.GetAwaiter().GetResult(),
            () => Assert.Fail("no answer may be sent"),
            _ => Task.CompletedTask);
        await watch.CheckAsync();
        await watch.CheckAsync();
        Assert.Equal(2, watch.Failures);
        hung.SetResult(false);
    }

    // The settle passes at once; the limit is far enough off never to win.
    private static Task Wait(TimeSpan span) =>
        span == TextBoxWatch.Settle ? Task.CompletedTask : Task.Delay(TimeSpan.FromSeconds(30), TestContext.Current.CancellationToken);
}
