using System.Text.RegularExpressions;

namespace Edgepad.Macros;

/// <summary>Splits a Command macro's line the way the Windows Run box reads it.</summary>
internal static partial class CommandLine
{
    /// <summary>
    /// The program and the arguments of <paramref name="line"/>. A line that is as a whole an existing path
    /// (<paramref name="exists"/>) or a URL or protocol such as <c>ms-settings:</c> is the program with no arguments.
    /// Otherwise a leading quoted string is the program, or else everything up to the first space; the rest is the arguments.
    /// </summary>
    public static (string File, string Arguments) Split(string line, Func<string, bool> exists)
    {
        var text = line.Trim();
        if (text.Length == 0 || exists(text) || Protocol().IsMatch(text))
        {
            return (text, string.Empty);
        }

        var end = text[0] == '"' ? text.IndexOf('"', 1) : -1;
        if (end > 0)
        {
            return (text[1..end], text[(end + 1)..].TrimStart());
        }

        var space = text.IndexOf(' ', StringComparison.Ordinal);
        return space < 0 ? (text, string.Empty) : (text[..space], text[(space + 1)..].TrimStart());
    }

    // Two or more scheme characters, so a drive letter such as C: is not one; no space, so "notepad a:b" is not one.
    [GeneratedRegex(@"^[A-Za-z][A-Za-z0-9+.\-]+:\S*$", RegexOptions.CultureInvariant)]
    private static partial Regex Protocol();
}
