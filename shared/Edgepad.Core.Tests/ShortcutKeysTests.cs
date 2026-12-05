using Edgepad.Dispatch;
using Edgepad.Macros;
using Edgepad.Protocol;
using Xunit;
using static System.FormattableString;

namespace Edgepad.Tests;

/// <summary>
/// The table half of the shortcut form (the canonical texts are in protocol/macro-vectors.txt), and the pressing: keys go
/// down in order, come up in reverse, and are always released, even when the keyboard throws halfway.
/// </summary>
public sealed class ShortcutKeysTests
{
    private static readonly ushort[] CtrlShiftS = [0x11, 0x10, 0x53];
    private static readonly ushort[] WinA = [0x5B, 0x41];

    [Fact]
    public void AChordIsVirtualKeysInCanonicalOrder()
    {
        Assert.True(ShortcutKeys.TryParse("s+shift+ctrl", out var chord));

        Assert.Equal(CtrlShiftS, chord);
    }

    [Theory]
    [InlineData("Win+A")]
    [InlineData("Cmd+A")]
    [InlineData("Super+A")]
    public void WinCmdAndSuperAreOneKey(string text)
    {
        Assert.True(ShortcutKeys.TryParse(text, out var chord));

        Assert.Equal(WinA, chord);
    }

    [Theory]
    [InlineData("F1", 0x70)]
    [InlineData("F24", 0x87)]
    [InlineData("Enter", 0x0D)]
    [InlineData("PrintScreen", 0x2C)]
    [InlineData("PageUp", 0x21)]
    [InlineData("0", 0x30)]
    [InlineData("Z", 0x5A)]
    public void EveryKeyNameReadsToItsVirtualKey(string name, int vk)
    {
        Assert.True(ShortcutKeys.TryParse("Ctrl+" + name, out var chord));

        Assert.Equal((ushort)vk, chord[^1]);
        Assert.Equal("Ctrl+" + name, ShortcutKeys.Format(chord, "Win"));
    }

    [Theory]
    [InlineData(0x10, true)]
    [InlineData(0xA1, true)]
    [InlineData(0x5C, true)]
    [InlineData(0x41, false)]
    [InlineData(0x0D, false)]
    public void ModifiersAreKnownOnEitherSide(int vk, bool modifier)
    {
        Assert.Equal(modifier, ShortcutKeys.IsModifier((ushort)vk));
    }

    [Fact]
    public void AChordPressesModifiersInOrderAndReleasesThemInReverse()
    {
        var keyboard = new FakeKeyboard();

        new PlatformMacroInput(keyboard).Chord(CtrlShiftS);

        Assert.Equal(["17 down", "16 down", "83 down", "83 up", "16 up", "17 up"], keyboard.Calls);
    }

    [Fact]
    public void EveryKeyThatWentDownComesUpEvenWhenAPressThrows()
    {
        var keyboard = new FakeKeyboard { ThrowOn = "83 down" };

        Assert.Throws<InvalidOperationException>(() => new PlatformMacroInput(keyboard).Chord(CtrlShiftS));

        Assert.Equal(["17 down", "16 down", "16 up", "17 up"], keyboard.Calls);
    }

    [Fact]
    public void AReleaseThatThrowsStillReleasesTheRest()
    {
        var keyboard = new FakeKeyboard { ThrowOn = "16 up" };

        new PlatformMacroInput(keyboard).Chord(CtrlShiftS);

        Assert.Equal(["17 down", "16 down", "83 down", "83 up", "17 up"], keyboard.Calls);
    }

    [Fact]
    public void TextIsTypedAsItIs()
    {
        var keyboard = new FakeKeyboard();

        new PlatformMacroInput(keyboard).Type("  hello");

        Assert.Equal(["type   hello"], keyboard.Calls);
    }

    /// <summary>A keyboard that records keys and text, and can throw on one call. Every other frame is refused.</summary>
    private sealed class FakeKeyboard : IPlatform
    {
        public List<string> Calls { get; } = [];

        public string? ThrowOn { get; init; }

        public void Key(ushort code, bool down)
        {
            var call = Invariant($"{code} {(down ? "down" : "up")}");
            if (call == ThrowOn)
            {
                throw new InvalidOperationException("keyboard gone");
            }

            Calls.Add(call);
        }

        public void Type(string text) => Calls.Add("type " + text);

        public void Move(int dx, int dy)
        {
        }

        public void Button(byte id, bool down)
        {
        }

        public void Scroll(int dx, int dy)
        {
        }

        public void Zoom(int delta)
        {
        }

        public bool Run(ActionId id) => false;

        public bool Set(ControlId control, byte percent) => false;

        public bool Pad(PadState state) => false;

        public bool Pen(Pen pen) => false;

        public bool PenRgb(int rgb) => false;

        public string AttachPad() => PadStatus.NoDriver;

        public string DetachPad() => PadStatus.NoDriver;
    }
}
