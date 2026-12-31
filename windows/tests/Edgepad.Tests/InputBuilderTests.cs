using System.Runtime.InteropServices;
using Edgepad.Injection;
using Xunit;

namespace Edgepad.Tests;

public sealed class InputBuilderTests
{
    [Fact]
    public void NativeInputHasTheWin32Size() =>
        Assert.Equal(Environment.Is64BitProcess ? 40 : 28, Marshal.SizeOf<NativeInput>());

    [Fact]
    public void AChordPressesInOrderAndReleasesInReverse()
    {
        var batch = InputBuilder.Chord(Keys.LWin, Keys.D);

        var expected = new (Keys Key, bool Up)[] { (Keys.LWin, false), (Keys.D, false), (Keys.D, true), (Keys.LWin, true) };
        Assert.Equal(expected, batch.Select(i => ((Keys)i.Data.Keyboard.VirtualKey, (i.Data.Keyboard.Flags & NativeMethods.KeyUp) != 0)));
    }

    [Fact]
    public void TheWindowsKeyIsAnExtendedKeyAndALetterIsNot()
    {
        Assert.NotEqual(0u, InputBuilder.Key(Keys.LWin, up: false).Data.Keyboard.Flags & NativeMethods.KeyExtended);
        Assert.Equal(0u, InputBuilder.Key(Keys.D, up: false).Data.Keyboard.Flags & NativeMethods.KeyExtended);
    }

    [Fact]
    public void ZoomWrapsOneWheelEventInControl()
    {
        var batch = InputBuilder.Zoom(120);

        Assert.Equal(3, batch.Length);
        Assert.Equal((ushort)Keys.ControlKey, batch[0].Data.Keyboard.VirtualKey);
        Assert.Equal(NativeMethods.MouseWheel, batch[1].Data.Mouse.Flags);
        Assert.Equal(120, batch[1].Data.Mouse.MouseData);
        Assert.Equal((ushort)Keys.ControlKey, batch[2].Data.Keyboard.VirtualKey);
        Assert.NotEqual(0u, batch[2].Data.Keyboard.Flags & NativeMethods.KeyUp);
    }

    [Theory]
    [InlineData(true, 1)]
    [InlineData(false, 2)]
    public void ASideClickIsXButton1ForBackAndXButton2ForForward(bool back, int button)
    {
        var batch = InputBuilder.SideClick(back);

        Assert.Equal(2, batch.Length);
        Assert.Equal(NativeMethods.MouseXDown, batch[0].Data.Mouse.Flags);
        Assert.Equal(button, batch[0].Data.Mouse.MouseData);
        Assert.Equal(NativeMethods.MouseXUp, batch[1].Data.Mouse.Flags);
        Assert.Equal(button, batch[1].Data.Mouse.MouseData);
    }

    [Fact]
    public void ScrollSendsOnlyTheAxesThatMoved()
    {
        Assert.Empty(InputBuilder.Scroll(0, 0));
        Assert.Equal(NativeMethods.MouseWheel, Assert.Single(InputBuilder.Scroll(0, -120)).Data.Mouse.Flags);
        Assert.Equal(NativeMethods.MouseHorizontalWheel, Assert.Single(InputBuilder.Scroll(40, 0)).Data.Mouse.Flags);
        Assert.Equal(2, InputBuilder.Scroll(40, -120).Length);
    }

    [Fact]
    public void ACharacterIsAUnicodeKeyDownThenUp()
    {
        var batch = InputBuilder.Unicode('é');

        Assert.Equal(2, batch.Length);
        Assert.Equal((ushort)'é', batch[0].Data.Keyboard.ScanCode);
        Assert.Equal(NativeMethods.KeyUnicode, batch[0].Data.Keyboard.Flags);
        Assert.Equal(NativeMethods.KeyUnicode | NativeMethods.KeyUp, batch[1].Data.Keyboard.Flags);
    }

    [Fact]
    public void AnUnknownMouseButtonIsRejected() =>
        Assert.Throws<InvalidDataException>(() => InputBuilder.ButtonFlags(3));

    [Fact]
    public void VirtualKeyCarriesTheRawCodeAndAScanCode()
    {
        var down = InputBuilder.VirtualKey(0x41, up: false);

        Assert.Equal(0x41, down.Data.Keyboard.VirtualKey);
        Assert.NotEqual(0, down.Data.Keyboard.ScanCode);
        Assert.Equal(0u, down.Data.Keyboard.Flags & NativeMethods.KeyExtended);
        Assert.NotEqual(0u, InputBuilder.VirtualKey(0x41, up: true).Data.Keyboard.Flags & NativeMethods.KeyUp);
    }

    [Fact]
    public void LeftArrowByRawCodeIsExtended() =>
        Assert.NotEqual(0u, InputBuilder.VirtualKey(0x25, up: false).Data.Keyboard.Flags & NativeMethods.KeyExtended);

    // The phone-screen window drops input with this mark, so none of it goes back to the phone.
    [Fact]
    public void EveryInjectedEventCarriesEdgepadsMark()
    {
        Assert.Equal(NativeMethods.OwnInput, InputBuilder.Mouse(NativeMethods.MouseMove).Data.Mouse.ExtraInfo);
        NativeInput[] keys = [InputBuilder.Key(Keys.A, up: false), InputBuilder.VirtualKey(0x41, up: true), .. InputBuilder.Unicode((char)0x61)];
        Assert.All(keys, key => Assert.Equal(NativeMethods.OwnInput, key.Data.Keyboard.ExtraInfo));
    }

    [Theory]
    [InlineData(120, false, 0, 120)]
    [InlineData(120, true, -120, 0)]
    [InlineData(-120, true, 120, 0)]
    public void ShiftTurnsTheWheelSideways(int delta, bool shift, int dx, int dy) =>
        Assert.Equal((dx, dy), Edgepad.Ui.DesktopWindow.WheelScroll(delta, shift));
}
