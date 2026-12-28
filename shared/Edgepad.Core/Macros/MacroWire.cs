using System.Globalization;
using System.Text;
using Edgepad.Protocol;

namespace Edgepad.Macros;

/// <summary>
/// The macro folder payloads, held to <c>protocol/macro-vectors.txt</c>, and the paged list (TEXT 53 to 56), held to
/// <c>protocol/macro-list-vectors.txt</c>, with the Kotlin and Swift twins. None of them ever carries a target, a key
/// combination or typed text: the phone learns a name, a kind and a folder per button, and names a macro by its index and
/// a scene by its number.
/// </summary>
internal static class MacroWire
{
    /// <summary>The most characters (code points) a TEXT 53 query holds.</summary>
    public const int MaxQuery = 40;

    /// <summary>The most indexes one TEXT 56 asks icons for; the rest of a longer ask is ignored.</summary>
    public const int MaxIconsAsked = 40;

    /// <summary>Folder value meaning every macro not in a plain folder (no folder, or a scene folder); <c>h</c> on the wire.</summary>
    public const int HomeFolder = -1;

    /// <summary>The most macro indexes one folder carries in TEXT 67 <see cref="TextKind.MacroPreview"/>.</summary>
    public const int PreviewPerFolder = 4;

    /// <summary>The most states one TEXT 57 carries, after its "start/".</summary>
    private const int OpenMore = 250;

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
            entries.Add(KindAndFolder(macros[index], folders));
        }

        return string.Join('/', entries);
    }

    /// <summary>
    /// TEXT 54 <see cref="TextKind.MacroPage"/>: the macros in folder <paramref name="folder"/> (its number as TEXT 45 lists
    /// it; 0 for all; <see cref="HomeFolder"/> for every macro not in a plain folder) whose name holds <paramref name="query"/> (ignoring case; empty matches all), from the
    /// <paramref name="start"/>-th match on, as <c>start/total/</c> then entries
    /// <c>&lt;k&gt;&lt;f&gt;/&lt;i&gt;TAB&lt;name&gt;</c> joined by line feeds, whole entries only, as many as fit one TEXT payload.
    /// total is the count of matches, i the macro's index in the whole list. A name never holds a tab, a line feed or
    /// <c>/</c> (<see cref="MacroStore"/> turns them away), so an entry reads back unambiguously.
    /// </summary>
    public static string Page(IReadOnlyList<Macro> macros, IReadOnlyList<MacroFolder> folders, int start, int folder, string query)
    {
        var shown = new List<int>();
        for (var index = 0; index < macros.Count; index++)
        {
            var number = Number(folders, macros[index].Folder);
            if (folder == 0 || (folder == HomeFolder ? number == 0 || folders[number - 1].Scene : number == folder))
            {
                shown.Add(index);
            }
        }

        // Near names only when no name holds the query as typed.
        var matches = shown.FindAll(index => macros[index].Name.Contains(query, StringComparison.OrdinalIgnoreCase));
        if (matches.Count == 0)
        {
            matches = shown.FindAll(index => NearName.Holds(macros[index].Name, query));
        }

        var page = new StringBuilder(string.Create(CultureInfo.InvariantCulture, $"{start}/{matches.Count}/"));
        var bytes = page.Length;
        for (var at = start; at < matches.Count; at++)
        {
            var index = matches[at];
            var entry = string.Create(CultureInfo.InvariantCulture, $"{KindAndFolder(macros[index], folders)}/{index}\t{Printable(macros[index].Name)}");
            var size = Encoding.UTF8.GetByteCount(entry) + (at == start ? 0 : 1);
            if (bytes + size > FrameCodec.MaxTextBytes)
            {
                break;
            }

            page.Append(at == start ? entry : "\n" + entry);
            bytes += size;
        }

        return page.ToString();
    }

    /// <summary>
    /// TEXT 53 <see cref="TextKind.MacroListAsk"/>: <c>start/folder/query</c>, start a plain decimal under
    /// <see cref="IMacroRunner.MaxMacros"/>, folder empty or a plain decimal 0..<see cref="IMacroRunner.MaxFolders"/> (empty and
    /// 0 mean all) or <c>h</c> (<see cref="HomeFolder"/>, every macro not in a plain folder), query everything after the second <c>/</c>, at most <see cref="MaxQuery"/> code points.
    /// </summary>
    public static bool TryParseAsk(string value, out int start, out int folder, out string query)
    {
        start = 0;
        folder = 0;
        query = string.Empty;
        var parts = value.Split('/', 3);
        if (parts.Length < 3 || !TryIndex(parts[0], out var first) || parts[2].EnumerateRunes().Count() > MaxQuery)
        {
            return false;
        }

        var number = 0;
        if (parts[1] == "h")
        {
            number = HomeFolder;
        }
        else if (parts[1].Length > 0)
        {
            if (parts[1].Length > 2 || !Plain(parts[1]))
            {
                return false;
            }

            number = int.Parse(parts[1], NumberStyles.None, CultureInfo.InvariantCulture);
            if (number > IMacroRunner.MaxFolders)
            {
                return false;
            }
        }

        start = first;
        folder = number;
        query = parts[2];
        return true;
    }

    /// <summary>TEXT 55 <see cref="TextKind.MacroRun"/>: <c>i</c> runs macro i, <c>xi</c> closes it; i as <see cref="TryParseAsk"/>'s start.</summary>
    public static bool TryParseRun(string value, out bool close, out int index)
    {
        close = value.StartsWith('x');
        return TryIndex(close ? value[1..] : value, out index);
    }

    /// <summary>
    /// TEXT 56 <see cref="TextKind.MacroIconsAsk"/>: <c>side/i,i,...</c>, side a plain decimal of at most four digits, each i as
    /// <see cref="TryParseAsk"/>'s start. Only the first <see cref="MaxIconsAsked"/> indexes are kept; one bad index refuses the frame.
    /// </summary>
    public static bool TryParseIconsAsk(string value, out int side, out IReadOnlyList<int> indexes)
    {
        side = 0;
        indexes = [];
        var slash = value.IndexOf('/', StringComparison.Ordinal);
        if (slash is < 1 or > 4 || !Plain(value[..slash]))
        {
            return false;
        }

        var asked = new List<int>();
        foreach (var part in value[(slash + 1)..].Split(','))
        {
            if (!TryIndex(part, out var index))
            {
                return false;
            }

            if (asked.Count < MaxIconsAsked)
            {
                asked.Add(index);
            }
        }

        side = int.Parse(value[..slash], NumberStyles.None, CultureInfo.InvariantCulture);
        indexes = asked;
        return true;
    }

    /// <summary>
    /// The frames that tell the phone which macro apps are open: <paramref name="states"/> is one character per macro, the
    /// first 255 in TEXT 16 <see cref="TextKind.MacroOpen"/> and the rest in TEXT 57 <see cref="TextKind.MacroOpenMore"/>, each
    /// only where it differs from <paramref name="previous"/>, what the phone was last told (null for nothing yet).
    /// </summary>
    public static IReadOnlyList<Text> OpenFrames(string states, string? previous)
    {
        var frames = new List<Text>();
        var first = Cut(states, 0, FrameCodec.MaxTextBytes);
        if (previous is null || first != Cut(previous, 0, FrameCodec.MaxTextBytes))
        {
            frames.Add(new Text((byte)TextKind.MacroOpen, first));
        }

        for (var start = FrameCodec.MaxTextBytes; start < states.Length; start += OpenMore)
        {
            var part = Cut(states, start, OpenMore);
            if (previous is null || part != Cut(previous, start, OpenMore))
            {
                frames.Add(new Text((byte)TextKind.MacroOpenMore, string.Create(CultureInfo.InvariantCulture, $"{start}/{part}")));
            }
        }

        // A list that now ends exactly where a part would start: no part is left to say so, and an empty one tells the phone
        // the rest is gone (a shorter part is the last), so a mark past the end cannot come back when the list grows.
        if (previous is not null && states.Length >= FrameCodec.MaxTextBytes && previous.Length > states.Length
            && (states.Length - FrameCodec.MaxTextBytes) % OpenMore == 0)
        {
            frames.Add(new Text((byte)TextKind.MacroOpenMore, string.Create(CultureInfo.InvariantCulture, $"{states.Length}/")));
        }

        return frames;
    }

    /// <summary>A name as the wire carries it: every control character (a line feed, a tab) a space, so a name never adds an entry or a field.</summary>
    private static string Printable(string name) =>
        name.Any(char.IsControl) ? string.Concat(name.Select(c => char.IsControl(c) ? ' ' : c)) : name;

    private static string Cut(string states, int start, int length) =>
        start >= states.Length ? string.Empty : states.Substring(start, Math.Min(length, states.Length - start));

    /// <summary>A macro's index on the wire: a plain decimal under <see cref="IMacroRunner.MaxMacros"/>.</summary>
    private static bool TryIndex(string text, out int index)
    {
        index = 0;
        if (text.Length is < 1 or > 3 || !Plain(text))
        {
            return false;
        }

        index = int.Parse(text, NumberStyles.None, CultureInfo.InvariantCulture);
        return index < IMacroRunner.MaxMacros;
    }

    /// <summary>ASCII digits with no sign, space or leading zero ("0" itself is plain).</summary>
    private static bool Plain(string text) =>
        text.Length > 0 && text.All(char.IsAsciiDigit) && (text[0] != '0' || text.Length == 1);

    /// <summary>The kind letter (<c>a</c> open, <c>k</c> shortcut, <c>t</c> text, <c>c</c> command) and the folder number.</summary>
    private static string KindAndFolder(Macro macro, IReadOnlyList<MacroFolder> folders)
    {
        var kind = macro.Kind switch
        {
            MacroKind.Shortcut => 'k',
            MacroKind.Text => 't',
            MacroKind.Command => 'c',
            _ => 'a',
        };
        return kind + Number(folders, macro.Folder).ToString(CultureInfo.InvariantCulture);
    }

    /// <summary>
    /// TEXT 45 <see cref="TextKind.MacroFolders"/>: one line per folder, <c>f</c> or <c>s</c> (scene) and its name, joined
    /// by line feeds. Empty when there are none. Twelve names of 16 bytes are 215 bytes, inside one frame.
    /// </summary>
    public static string Folders(IReadOnlyList<MacroFolder> folders) =>
        string.Join('\n', folders.Select(folder => (folder.Scene ? "s" : "f") + Printable(folder.Name)));

    /// <summary>
    /// TEXT 67 <see cref="TextKind.MacroPreview"/>: for each folder in <see cref="Folders"/> order, the first
    /// <see cref="PreviewPerFolder"/> whole-list macro indexes in that folder joined by <c>,</c>, folders joined by
    /// <c>/</c>. An empty folder is an empty field; no folders gives an empty string.
    /// </summary>
    public static string Preview(IReadOnlyList<Macro> macros, IReadOnlyList<MacroFolder> folders)
    {
        if (folders.Count == 0)
        {
            return string.Empty;
        }

        var lists = new List<string>[folders.Count];
        for (var f = 0; f < lists.Length; f++)
        {
            lists[f] = [];
        }

        for (var index = 0; index < macros.Count; index++)
        {
            var number = Number(folders, macros[index].Folder);
            if (number >= 1 && lists[number - 1].Count < PreviewPerFolder)
            {
                lists[number - 1].Add(index.ToString(CultureInfo.InvariantCulture));
            }
        }

        return string.Join('/', lists.Select(list => string.Join(',', list)));
    }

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
