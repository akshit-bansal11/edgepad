using System.Text;
using Edgepad.Foreground;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

public sealed class OpenAppsTests
{
    [Fact]
    public void OpenAppsComeFirstThenMacroAppsNotAlreadyListed()
    {
        var body = OpenApps.Build(
            [ForegroundApp.Clean("code.exe", "Code"), ForegroundApp.Clean("spotify.exe", "Spotify")],
            [ForegroundApp.Clean("spotify.exe", "Spotify again"), ForegroundApp.Clean("notepad.exe", "Notepad")]);

        Assert.Equal("code.exe\tCode\nspotify.exe\tSpotify\nnotepad.exe\tNotepad", body);
    }

    [Fact]
    public void AnAppWithSpacesInItsProgramNameIsListed() =>
        Assert.Equal("my_app.exe\tMy App", OpenApps.Build([ForegroundApp.Clean("my app.exe", "My App")], []));

    [Fact]
    public void ABadTokenIsSkippedAndANameNeverCarriesATabOrLineBreak()
    {
        var body = OpenApps.Build([ForegroundApp.Clean("bad/token", "x"), ForegroundApp.Clean("a.exe", "A\tB\nC")], []);

        Assert.Equal("a.exe\tA B C", body);
    }

    [Fact]
    public void TheListStopsAtFortyLinesAndNothingIsEmptyText()
    {
        var many = Enumerable.Range(0, 60).Select(i => ForegroundApp.Clean($"app{i}.exe", $"App {i}")).ToList();

        Assert.Equal(OpenApps.MaxLines, OpenApps.Build(many, []).Split('\n').Length);
        Assert.Equal("", OpenApps.Build([], []));
    }

    [Fact]
    public void ALongListSplitsIntoWholeLineChunksThatFitAndJoinBackToTheBody()
    {
        var body = OpenApps.Build(Enumerable.Range(0, 40).Select(i => ForegroundApp.Clean($"application{i}.exe", $"Application {i}")), []);

        var chunks = OpenApps.Chunks(body);

        Assert.True(chunks.Count > 1);
        Assert.All(chunks, chunk => Assert.InRange(Encoding.UTF8.GetByteCount(chunk), 1, FrameCodec.MaxTextBytes));
        Assert.All(chunks.SelectMany(chunk => chunk.Split('\n')), line => Assert.Contains('\t', line));
        Assert.Equal(body, string.Join('\n', chunks));
    }

    [Fact]
    public void ALineTooLongForOneFrameLosesTheEndOfItsNameAndKeepsItsToken()
    {
        var name = string.Concat(Enumerable.Repeat("Café 日本語 ", 40));

        var chunk = Assert.Single(OpenApps.Chunks("long.exe\t" + name));

        Assert.StartsWith("long.exe\t", chunk, StringComparison.Ordinal);
        Assert.InRange(Encoding.UTF8.GetByteCount(chunk), 200, FrameCodec.MaxTextBytes);
        Assert.StartsWith(chunk["long.exe\t".Length..], name, StringComparison.Ordinal);
        Assert.DoesNotContain(Rune.ReplacementChar.ToString(), chunk, StringComparison.Ordinal);
    }

    [Fact]
    public void NothingIsOneEmptyChunk() => Assert.Equal("", Assert.Single(OpenApps.Chunks("")));
}
