using System.Globalization;
using Edgepad.Macros;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Holds the paged macro list (TEXT 53 to 56) to protocol/macro-list-vectors.txt, which the Kotlin and Swift suites read
/// too. The file's header says what each CODEC line means; this class is the C# half of that definition.
/// </summary>
public sealed class MacroListVectorTests
{
    public static TheoryData<string> Vectors
    {
        get
        {
            var data = new TheoryData<string>();
            foreach (var line in Fixtures.Lines("macro-list-vectors.txt"))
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
        var args = head[(split + 1)..];
        var expected = line[(arrow + 4)..];

        var actual = codec switch
        {
            "MACROPAGE" => Page(args),
            "MACROASK" => MacroWire.TryParseAsk(MacroWireTests.Field(args), out var start, out var folder, out var query)
                ? string.Create(CultureInfo.InvariantCulture, $"{start}|{folder}|{query}")
                : null,
            "MACRORUN" => MacroWire.TryParseRun(MacroWireTests.Field(args), out var close, out var index)
                ? string.Create(CultureInfo.InvariantCulture, $"{(close ? "close" : "run")} {index}")
                : null,
            "MACROICONS" => MacroWire.TryParseIconsAsk(MacroWireTests.Field(args), out var side, out var indexes)
                ? string.Create(CultureInfo.InvariantCulture, $"{side}|{string.Join(',', indexes)}")
                : null,
            _ => throw new InvalidOperationException($"unknown codec {codec} in protocol/macro-list-vectors.txt"),
        };

        Assert.Equal(expected == "<none>" ? null : MacroWireTests.Field(expected), actual);
    }

    private static string Page(string args)
    {
        var fields = args.Split(" :: ");
        var folders = Enumerable.Range(1, IMacroRunner.MaxFolders)
            .Select(number => new MacroFolder("F" + number.ToString(CultureInfo.InvariantCulture), false, false))
            .ToList();
        var list = MacroWireTests.Field(fields[3]);
        string[] entries = list.Length == 0 ? [] : list.Split(" ;; ");
        var macros = new List<Macro>();
        foreach (var entry in entries)
        {
            var parts = entry.Split(' ', 3);
            var kind = parts[0] switch
            {
                "shortcut" => MacroKind.Shortcut,
                "text" => MacroKind.Text,
                "command" => MacroKind.Command,
                _ => MacroKind.Open,
            };
            var number = int.Parse(parts[1], CultureInfo.InvariantCulture);
            macros.Add(new Macro(parts[2], "t", null, Kind: kind, Folder: number == 0 ? null : folders[number - 1].Name));
        }

        var start = int.Parse(fields[0], CultureInfo.InvariantCulture);
        var folder = int.Parse(fields[1], CultureInfo.InvariantCulture);
        return MacroWire.Page(macros, folders, start, folder, MacroWireTests.Field(fields[2]));
    }
}
