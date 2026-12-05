using System.Globalization;

namespace Edgepad.Macros;

/// <summary>
/// A Shortcut macro's key combination, read from and written to one text form: <c>Ctrl+Alt+Shift+Win+Key</c>, modifiers
/// in that order and then exactly one other key. The chord is Windows virtual-key codes, the protocol's one key namespace
/// on every OS, so Win, Cmd and Super all read as the same key (0x5B) and are written as the name the caller asks for.
/// The Kotlin and Swift twins are held to the same table by <c>protocol/macro-vectors.txt</c>.
/// </summary>
public static class ShortcutKeys
{
    private const ushort Shift = 0x10;
    private const ushort Ctrl = 0x11;
    private const ushort Alt = 0x12;
    private const ushort Win = 0x5B;

    /// <summary>The modifiers in canonical order.</summary>
    private static readonly ushort[] Modifiers = [Ctrl, Alt, Shift, Win];

    /// <summary>Every non-modifier key by its one canonical name.</summary>
    private static readonly Dictionary<string, ushort> Keys = BuildKeys();

    private static readonly Dictionary<ushort, string> Names = Keys.ToDictionary(pair => pair.Value, pair => pair.Key);

    /// <summary>
    /// Reads <paramref name="text"/> (tokens joined by <c>+</c>, any case, spaces around a token ignored) into a chord in
    /// canonical order. False for an empty text, an unknown token, a modifier named twice, or anything but exactly one
    /// non-modifier key.
    /// </summary>
    public static bool TryParse(string text, out ushort[] chord)
    {
        chord = [];
        ushort? key = null;
        var held = new HashSet<ushort>();
        foreach (var raw in text.Split('+'))
        {
            var token = raw.Trim();
            if (ModifierFor(token) is { } modifier)
            {
                if (!held.Add(modifier))
                {
                    return false;
                }

                continue;
            }

            if (key is not null || !Keys.TryGetValue(token, out var code))
            {
                return false;
            }

            key = code;
        }

        if (key is not { } pressed)
        {
            return false;
        }

        chord = [.. Modifiers.Where(held.Contains), pressed];
        return true;
    }

    /// <summary>
    /// The canonical text for <paramref name="chord"/>: its modifiers in canonical order, then its other keys. Win is written
    /// as <paramref name="cmdName"/> ("Win", "Cmd" or "Super"). A code with no name here is left out.
    /// </summary>
    public static string Format(IReadOnlyList<ushort> chord, string cmdName)
    {
        var parts = new List<string>();
        foreach (var modifier in Modifiers)
        {
            if (chord.Any(code => Generic(code) == modifier))
            {
                parts.Add(modifier switch
                {
                    Ctrl => "Ctrl",
                    Alt => "Alt",
                    Shift => "Shift",
                    _ => cmdName,
                });
            }
        }

        foreach (var code in chord)
        {
            if (!IsModifier(code) && Names.TryGetValue(code, out var name))
            {
                parts.Add(name);
            }
        }

        return string.Join('+', parts);
    }

    /// <summary>Whether <paramref name="vk"/> is Ctrl, Alt, Shift or Win, either side.</summary>
    public static bool IsModifier(ushort vk) => Generic(vk) is Ctrl or Alt or Shift or Win;

    /// <summary>The left/right variants (VK_LSHIFT.., VK_RWIN) as the generic key.</summary>
    private static ushort Generic(ushort vk) => vk switch
    {
        0xA0 or 0xA1 => Shift,
        0xA2 or 0xA3 => Ctrl,
        0xA4 or 0xA5 => Alt,
        0x5C => Win,
        _ => vk,
    };

    private static ushort? ModifierFor(string token)
    {
        if (token.Equals("Ctrl", StringComparison.OrdinalIgnoreCase))
        {
            return Ctrl;
        }

        if (token.Equals("Alt", StringComparison.OrdinalIgnoreCase))
        {
            return Alt;
        }

        if (token.Equals("Shift", StringComparison.OrdinalIgnoreCase))
        {
            return Shift;
        }

        return token.Equals("Win", StringComparison.OrdinalIgnoreCase)
            || token.Equals("Cmd", StringComparison.OrdinalIgnoreCase)
            || token.Equals("Super", StringComparison.OrdinalIgnoreCase)
            ? Win
            : null;
    }

    private static Dictionary<string, ushort> BuildKeys()
    {
        // Ignoring case for reading; the keys as written here are the canonical names Format writes.
        var keys = new Dictionary<string, ushort>(StringComparer.OrdinalIgnoreCase)
        {
            ["Enter"] = 0x0D,
            ["Esc"] = 0x1B,
            ["Tab"] = 0x09,
            ["Space"] = 0x20,
            ["Backspace"] = 0x08,
            ["Delete"] = 0x2E,
            ["Insert"] = 0x2D,
            ["Home"] = 0x24,
            ["End"] = 0x23,
            ["PageUp"] = 0x21,
            ["PageDown"] = 0x22,
            ["Up"] = 0x26,
            ["Down"] = 0x28,
            ["Left"] = 0x25,
            ["Right"] = 0x27,
            ["PrintScreen"] = 0x2C,
        };
        for (var letter = 'A'; letter <= 'Z'; letter++)
        {
            keys[new string(letter, 1)] = letter;
        }

        for (var digit = '0'; digit <= '9'; digit++)
        {
            keys[new string(digit, 1)] = digit;
        }

        for (var f = 1; f <= 24; f++)
        {
            keys["F" + f.ToString(CultureInfo.InvariantCulture)] = (ushort)(0x70 + f - 1);
        }

        return keys;
    }
}
