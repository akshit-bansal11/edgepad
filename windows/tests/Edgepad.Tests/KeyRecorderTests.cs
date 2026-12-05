using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class KeyRecorderTests
{
    [Fact]
    public void ModifiersComeFirstInTheOrderCtrlAltShiftWin()
    {
        var chord = KeyRecorder.Chorded(Keys.S, Keys.Control | Keys.Alt | Keys.Shift, win: true);

        Assert.Equal(new ushort[] { 0x11, 0x12, 0x10, 0x5B, 0x53 }, chord);
    }

    [Fact]
    public void ABareKeyIsAChordOfOne() => Assert.Equal(new ushort[] { 0x70 }, KeyRecorder.Chorded(Keys.F1, Keys.None, win: false));

    [Theory]
    [InlineData(Keys.ControlKey)]
    [InlineData(Keys.Menu)]
    [InlineData(Keys.ShiftKey)]
    [InlineData(Keys.LWin)]
    [InlineData(Keys.None)]
    public void AModifierAloneRecordsNothing(Keys key) => Assert.Null(KeyRecorder.Chorded(key, Keys.Control, win: false));
}
