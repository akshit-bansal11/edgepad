using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class TrayTooltipTests
{
    [Fact]
    public void AShortTextIsKept() => Assert.Equal("Edgepad: ok", Tray.Clip("Edgepad: ok", 63));

    [Fact]
    public void ACutNeverSplitsASurrogatePair()
    {
        // The emoji is two UTF-16 units. A limit of 3 would end between them.
        var cut = Tray.Clip("ab\U0001F600cd", 3);
        Assert.Equal("ab", cut);
    }

    [Fact]
    public void ACutNeverSplitsACombinedCharacter()
    {
        // "e" + combining acute is one text element of two units.
        var cut = Tray.Clip("aéb", 2);
        Assert.Equal("a", cut);
    }

    [Fact]
    public void ALongTextFitsTheLimit() => Assert.Equal(63, Tray.Clip(new string('x', 100), 63).Length);
}
