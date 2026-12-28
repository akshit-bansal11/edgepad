using Edgepad.Blob;
using Edgepad.Injection;
using Xunit;

namespace Edgepad.Tests;

// Registration itself needs a desktop, so it is not tested here.
public sealed class ClipboardHotkeyTests
{
    private static readonly ushort[] CtrlVKeys = [0x11, 0x56, 0x56, 0x11];
    private static readonly bool[] CtrlVUps = [false, false, true, true];

    [Fact]
    public void DefaultIsWinAltV()
    {
        Assert.True(HotkeyKeys.TryFlags(ClipboardHotkeySetting.Default, out var modifiers, out var key));
        Assert.Equal(NativeMethods.ModWin | NativeMethods.ModAlt, modifiers);
        Assert.Equal(0x56u, key);
    }

    [Theory]
    [InlineData(new ushort[] { 0x11, 0x10, 0x53 }, 0x2u | 0x4u, 0x53u)]
    [InlineData(new ushort[] { 0xA2, 0xA4, 0x70 }, 0x2u | 0x1u, 0x70u)]
    [InlineData(new ushort[] { 0x5C, 0x20 }, 0x8u, 0x20u)]
    public void ChordMapsToModifierFlagsAndKey(ushort[] chord, uint modifiers, uint key)
    {
        Assert.True(HotkeyKeys.TryFlags(chord, out var flags, out var code));
        Assert.Equal(modifiers, flags);
        Assert.Equal(key, code);
    }

    [Theory]
    [InlineData(new ushort[] { 0x56 })]
    [InlineData(new ushort[] { 0x11, 0x10 })]
    [InlineData(new ushort[] { 0x11, 0x41, 0x42 })]
    [InlineData(new ushort[] { })]
    [InlineData(new ushort[] { 0x10, 0x41 })]
    [InlineData(new ushort[] { 0x11, 0x43 })]
    [InlineData(new ushort[] { 0x11, 0x56 })]
    public void ChordWithoutOneKeyAndAModifierIsRefused(ushort[] chord) => Assert.False(HotkeyKeys.TryFlags(chord, out _, out _));

    [Fact]
    public void SettingFallsBackToTheDefaultWhenThereIsNoFile()
    {
        var setting = ClipboardHotkeySetting.ForCurrentUser(Path.Combine(Path.GetTempPath(), "edgepad-no-such-" + Guid.NewGuid().ToString("N")));
        Assert.True(setting.Chord.SequenceEqual(ClipboardHotkeySetting.Default));
    }

    [Fact]
    public void PasteIsCtrlDownVDownVUpCtrlUp()
    {
        var batch = PasteKeys.CtrlV();

        Assert.Equal(CtrlVKeys, batch.Select(i => i.Data.Keyboard.VirtualKey));
        Assert.Equal(CtrlVUps, batch.Select(i => (i.Data.Keyboard.Flags & NativeMethods.KeyUp) != 0));
    }
}
