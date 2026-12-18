using System.Globalization;
using System.Text;
using Edgepad.Macros;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Holds the macro folder payloads and the shortcut text form to protocol/macro-vectors.txt, which the Kotlin and Swift
/// suites read too. The file's header says what each CODEC line means; this class is the C# half of that definition.
/// </summary>
public sealed class MacroWireTests
{
    public static TheoryData<string> Vectors
    {
        get
        {
            var data = new TheoryData<string>();
            foreach (var line in Fixtures.Lines("macro-vectors.txt"))
            {
                data.Add(line);
            }

            return data;
        }
    }

    [Theory]
    [MemberData(nameof(Vectors))]
    public void EveryVectorEncodesToItsWireText(string line)
    {
        var arrow = line.IndexOf(" => ", StringComparison.Ordinal);
        var head = line[..arrow];
        var split = head.IndexOf(' ', StringComparison.Ordinal);
        var codec = head[..split];
        var args = Field(head[(split + 1)..]);
        var expected = line[(arrow + 4)..];

        var actual = codec switch
        {
            "MACROINFO" => Info(args),
            "MACROFOLDERS" => MacroWire.Folders(Folders(args)),
            "SCENERUN" => MacroWire.TryParseScene(args, out var folder) ? folder.ToString(CultureInfo.InvariantCulture) : null,
            "SHORTCUT" => Shortcut(args, "Win"),
            "SHORTCUTCMD" => Shortcut(args, "Cmd"),
            "SHORTCUTSUPER" => Shortcut(args, "Super"),
            _ => throw new InvalidOperationException($"unknown codec {codec} in protocol/macro-vectors.txt"),
        };

        Assert.Equal(expected == "<none>" ? null : Field(expected), actual);
    }

    [Fact]
    public void InfoCoversOnlyTheMacrosTheNamesFrameNamed()
    {
        List<Macro> macros = [new("A", "a.exe", null), new("B", "Ctrl+C", null, Kind: MacroKind.Shortcut), new("C", "hi", null, Kind: MacroKind.Text)];

        Assert.Equal("a0/k0", MacroWire.Info(macros, [], 2));
        Assert.Equal("c0", MacroWire.Info([new Macro("D", "pwsh", null, Kind: MacroKind.Command)], [], 1));
        Assert.Equal(string.Empty, MacroWire.Info(macros, [], 0));
    }

    [Fact]
    public void AFolderTheListDoesNotHaveIsNoFolder()
    {
        List<Macro> macros = [new("A", "a.exe", null, Folder: "gone"), new("B", "b.exe", null, Folder: "WORK")];

        Assert.Equal("a0/a1", MacroWire.Info(macros, [new MacroFolder("Work", false, false)], 2));
    }

    [Fact]
    public void TwelveFoldersOfTheLongestNamesFitOneFrame()
    {
        var folders = Enumerable.Range(0, IMacroRunner.MaxFolders)
            .Select(index => new MacroFolder(new string((char)('a' + index), 16), true, false))
            .ToList();

        Assert.True(Encoding.UTF8.GetByteCount(MacroWire.Folders(folders)) <= 255);
    }

    private static string? Shortcut(string text, string cmdName) =>
        ShortcutKeys.TryParse(text, out var chord) ? ShortcutKeys.Format(chord, cmdName) : null;

    private static string Info(string args)
    {
        var folders = Enumerable.Range(1, IMacroRunner.MaxFolders)
            .Select(number => new MacroFolder("F" + number.ToString(CultureInfo.InvariantCulture), false, false))
            .ToList();
        var macros = new List<Macro>();
        foreach (var entry in Entries(args))
        {
            var parts = entry.Split(' ');
            var kind = parts[0] switch
            {
                "shortcut" => MacroKind.Shortcut,
                "text" => MacroKind.Text,
                "command" => MacroKind.Command,
                _ => MacroKind.Open,
            };
            var number = int.Parse(parts[1], CultureInfo.InvariantCulture);
            macros.Add(new Macro("M", "t", null, Kind: kind, Folder: number == 0 ? null : folders[number - 1].Name));
        }

        return MacroWire.Info(macros, folders, macros.Count);
    }

    private static List<MacroFolder> Folders(string args) =>
        [.. Entries(args).Select(entry =>
        {
            var at = entry.LastIndexOf(" @ ", StringComparison.Ordinal);
            return new MacroFolder(entry[..at], entry[(at + 3)..] == "1", false);
        })];

    private static string[] Entries(string args) =>
        args.Length == 0 ? [] : args.Split(" ;; ");

    /// <summary>A field of a vector line: "&lt;empty&gt;" or the text with its escapes read. Shared with <see cref="MacroListVectorTests"/>.</summary>
    internal static string Field(string field) => field == "<empty>" ? string.Empty : Unescape(field);

    private static string Unescape(string text)
    {
        var result = new StringBuilder(text.Length);
        for (var index = 0; index < text.Length; index++)
        {
            if (text[index] != '\\')
            {
                result.Append(text[index]);
                continue;
            }

            var next = text[++index];
            switch (next)
            {
                case 'n':
                    result.Append('\n');
                    break;
                case 't':
                    result.Append('\t');
                    break;
                case '\\':
                    result.Append('\\');
                    break;
                case 'u':
                    var close = text.IndexOf('}', index);
                    var code = int.Parse(text[(index + 2)..close], NumberStyles.HexNumber, CultureInfo.InvariantCulture);
                    result.Append(char.ConvertFromUtf32(code));
                    index = close;
                    break;
                default:
                    throw new FormatException($"unknown escape in protocol/macro-vectors.txt: {text}");
            }
        }

        return result.ToString();
    }
}
