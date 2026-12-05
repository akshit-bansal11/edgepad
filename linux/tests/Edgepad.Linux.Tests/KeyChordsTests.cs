using Avalonia.Input;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class KeyChordsTests
{
    [Fact]
    public void ModifiersComeFirstInTheOrderCtrlAltShiftWin() =>
        Assert.Equal(
            new ushort[] { 0x11, 0x12, 0x10, 0x5B, 0x53 },
            KeyChords.From(Key.S, KeyModifiers.Control | KeyModifiers.Alt | KeyModifiers.Shift | KeyModifiers.Meta));

    [Theory]
    [InlineData(Key.A, 0x41)]
    [InlineData(Key.Z, 0x5A)]
    [InlineData(Key.D0, 0x30)]
    [InlineData(Key.D9, 0x39)]
    [InlineData(Key.F1, 0x70)]
    [InlineData(Key.F12, 0x7B)]
    [InlineData(Key.F24, 0x87)]
    [InlineData(Key.Enter, 0x0D)]
    [InlineData(Key.Left, 0x25)]
    [InlineData(Key.PageDown, 0x22)]
    public void KeysMapToWindowsVirtualKeyCodes(Key key, int expected)
    {
        Assert.True(KeyChords.TryVirtualKey(key, out var code));
        Assert.Equal(expected, code);
    }

    [Theory]
    [InlineData(Key.LeftCtrl)]
    [InlineData(Key.RightShift)]
    [InlineData(Key.LWin)]
    [InlineData(Key.None)]
    public void AModifierAloneMakesNoChord(Key key) => Assert.Null(KeyChords.From(key, KeyModifiers.Control));
}
