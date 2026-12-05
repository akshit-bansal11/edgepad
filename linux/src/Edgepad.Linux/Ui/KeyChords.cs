using Avalonia.Input;

namespace Edgepad.Ui;

/// <summary>
/// Turns a key press in the macro editor's shortcut box into the Windows virtual-key codes the shortcut is stored as.
/// Pure, so a test needs no window. A key outside the table, and a modifier on its own, make no chord: the box shows what
/// was recorded last until a whole combination arrives.
/// </summary>
internal static class KeyChords
{
    private const ushort Shift = 0x10;
    private const ushort Control = 0x11;
    private const ushort Alt = 0x12;
    private const ushort Windows = 0x5B;

    /// <summary>The chord for <paramref name="key"/> with <paramref name="modifiers"/> held, in the order Ctrl, Alt, Shift, Win, key; or null.</summary>
    public static ushort[]? From(Key key, KeyModifiers modifiers)
    {
        if (!TryVirtualKey(key, out var code))
        {
            return null;
        }

        var chord = new List<ushort>(5);
        if (modifiers.HasFlag(KeyModifiers.Control))
        {
            chord.Add(Control);
        }

        if (modifiers.HasFlag(KeyModifiers.Alt))
        {
            chord.Add(Alt);
        }

        if (modifiers.HasFlag(KeyModifiers.Shift))
        {
            chord.Add(Shift);
        }

        if (modifiers.HasFlag(KeyModifiers.Meta))
        {
            chord.Add(Windows);
        }

        chord.Add(code);
        return [.. chord];
    }

    /// <summary>The virtual-key code of a letter, digit, function key, or one of the named keys the shortcut format knows.</summary>
    public static bool TryVirtualKey(Key key, out ushort code)
    {
        var value = key switch
        {
            >= Key.A and <= Key.Z => 0x41 + (key - Key.A),
            >= Key.D0 and <= Key.D9 => 0x30 + (key - Key.D0),
            >= Key.F1 and <= Key.F24 => 0x70 + (key - Key.F1),
            Key.Enter => 0x0D,
            Key.Escape => 0x1B,
            Key.Tab => 0x09,
            Key.Space => 0x20,
            Key.Back => 0x08,
            Key.Delete => 0x2E,
            Key.Insert => 0x2D,
            Key.Home => 0x24,
            Key.End => 0x23,
            Key.PageUp => 0x21,
            Key.PageDown => 0x22,
            Key.Left => 0x25,
            Key.Up => 0x26,
            Key.Right => 0x27,
            Key.Down => 0x28,
            _ => 0,
        };
        code = (ushort)value;
        return value != 0;
    }
}
