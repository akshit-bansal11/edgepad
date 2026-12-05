using System.Globalization;
using Edgepad.Protocol;

namespace Edgepad.Macros;

/// <summary>
/// The macro folder payloads, held to <c>protocol/macro-vectors.txt</c> with the Kotlin and Swift twins. None of them ever
/// carries a target, a key combination or typed text: the phone learns a kind and a folder per button, and names a scene
/// by its number.
/// </summary>
internal static class MacroWire
{
    /// <summary>
    /// TEXT 44 <see cref="TextKind.MacroInfo"/> for the first <paramref name="count"/> macros (the ones TEXT 5 names): per
    /// macro the kind letter (<c>a</c> open, <c>k</c> shortcut, <c>t</c> text, <c>c</c> command) and the folder number (0 for none, else
    /// 1..12), joined by <c>/</c>. Fifteen of the longest, <c>t12</c>, are 59 bytes.
    /// </summary>
    public static string Info(IReadOnlyList<Macro> macros, IReadOnlyList<MacroFolder> folders, int count)
    {
        var entries = new List<string>(count);
        for (var index = 0; index < Math.Min(count, macros.Count); index++)
        {
            var macro = macros[index];
            var kind = macro.Kind switch
            {
                MacroKind.Shortcut => 'k',
                MacroKind.Text => 't',
                MacroKind.Command => 'c',
                _ => 'a',
            };
            entries.Add(kind + Number(folders, macro.Folder).ToString(CultureInfo.InvariantCulture));
        }

        return string.Join('/', entries);
    }

    /// <summary>
    /// TEXT 45 <see cref="TextKind.MacroFolders"/>: one line per folder, <c>f</c> or <c>s</c> (scene) and its name, joined
    /// by line feeds. Empty when there are none. Twelve names of 16 bytes are 215 bytes, inside one frame.
    /// </summary>
    public static string Folders(IReadOnlyList<MacroFolder> folders) =>
        string.Join('\n', folders.Select(folder => (folder.Scene ? "s" : "f") + folder.Name));

    /// <summary>TEXT 46 <see cref="TextKind.SceneRun"/>: exactly a decimal 1..12 with no sign, space or leading zero.</summary>
    public static bool TryParseScene(string value, out int folder)
    {
        folder = 0;
        if (value.Length is < 1 or > 2 || value[0] == '0' || !value.All(char.IsAsciiDigit))
        {
            return false;
        }

        var number = int.Parse(value, NumberStyles.None, CultureInfo.InvariantCulture);
        if (number > IMacroRunner.MaxFolders)
        {
            return false;
        }

        folder = number;
        return true;
    }

    /// <summary>The 1-based number of the folder called <paramref name="name"/>, or 0.</summary>
    private static int Number(IReadOnlyList<MacroFolder> folders, string? name)
    {
        if (name is null)
        {
            return 0;
        }

        for (var index = 0; index < folders.Count; index++)
        {
            if (string.Equals(folders[index].Name, name, StringComparison.OrdinalIgnoreCase))
            {
                return index + 1;
            }
        }

        return 0;
    }
}
