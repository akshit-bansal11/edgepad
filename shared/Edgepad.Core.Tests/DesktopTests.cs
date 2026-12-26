using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using Edgepad.DesktopApp;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The contract with the desktop app: the files under desktop/protocol/, which the Rust suite reads too.</summary>
public sealed class DesktopTests
{
    public static TheoryData<string> Fixtures => [.. Directory.GetFiles(Folder(), "*.json").Select(path => Path.GetFileName(path))];

    private static string Folder()
    {
        for (var dir = new DirectoryInfo(AppContext.BaseDirectory); dir is not null; dir = dir.Parent)
        {
            var candidate = Path.Combine(dir.FullName, "desktop", "protocol");
            if (Directory.Exists(candidate))
            {
                return candidate;
            }
        }

        throw new DirectoryNotFoundException("desktop/protocol was not found above the test output directory");
    }

    private static MemoryStream Frame(byte kind, uint length, int bytes) =>
        new([kind, (byte)length, (byte)(length >> 8), (byte)(length >> 16), (byte)(length >> 24), .. new byte[bytes]]);

    private static byte[] Command(string body) => Encoding.UTF8.GetBytes($$"""{"m":"command","id":7,"command":{{body}}}""");

    [Theory]
    [MemberData(nameof(Fixtures))]
    public void EveryFixtureRoundTrips(string name)
    {
        var json = File.ReadAllBytes(Path.Combine(Folder(), name));

        var message = JsonSerializer.Deserialize(json, DesktopJson.Default.DesktopMessage);

        Assert.NotNull(message);
        Assert.True(JsonNode.DeepEquals(JsonNode.Parse(json), JsonNode.Parse(message.Encode())), Encoding.UTF8.GetString(message.Encode()));
    }

    [Theory]
    [MemberData(nameof(Fixtures))]
    public void EveryCommandFixtureIsAccepted(string name)
    {
        var json = File.ReadAllBytes(Path.Combine(Folder(), name));

        var accepted = DesktopCommand.TryParse(json, out _, out _);

        Assert.Equal(name.StartsWith("command-", StringComparison.Ordinal), accepted);
    }

    [Theory]
    [InlineData(200, 64, 20, 80)]
    [InlineData(201, 65, 21, 81)]
    public void TextsAreCutAtTheirLimits(int status, int name, int version, int label)
    {
        static string Long(int length) => new('a', length);

        var update = new DesktopUpdate(Long(version), Long(label), false);

        Assert.Equal(200, new DesktopStatusLine(Long(status), false, false).Text.Length);
        Assert.Equal(64, new DesktopPhone(Long(name), DesktopLink.Network, null, null, null).Name.Length);
        Assert.Equal(64, new DesktopScreen(false, Long(name), DesktopMediaStatus.Off).Viewer?.Length);
        Assert.Equal(64, new DesktopDevice("id", Long(name), "Wi-Fi", null, false).Name.Length);
        Assert.Equal(20, update.Version.Length);
        Assert.Equal(80, update.Label.Length);
    }

    [Fact]
    public void ACharacterOfTwoUnitsIsNotSplit()
    {
        var name = new string('a', 63) + "\U0001F600";

        var device = new DesktopDevice("id", name, "Wi-Fi", null, false);

        Assert.Equal(new string('a', 63), device.Name);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(1)]
    public void ListsAreCappedAtTheirLimits(int over)
    {
        var state = (StateMessage)JsonSerializer.Deserialize(
            File.ReadAllBytes(Path.Combine(Folder(), "state.json")), DesktopJson.Default.DesktopMessage)!;
        var transfer = state.State.Files.Transfers[0];
        var finished = state.State.Files.History[0];

        var files = new DesktopFiles(
            [.. Enumerable.Repeat(transfer, 1 + over)], [.. Enumerable.Repeat(finished, 50 + over)], false);
        var failed = new DesktopTransfer(
            1, "a", 1, 1, DesktopDirection.Send, false, 1, 1, 100 + over, 0, false, false, false,
            [.. Enumerable.Repeat(new DesktopFailedFile("a", "busy"), 100 + over)]);
        var snapshot = new DesktopSnapshot(
            state.State.Health, state.State.Status, null, state.State.Alerts, state.State.Screen, state.State.Camera, files, DesktopMacroList.Empty,
            [.. Enumerable.Repeat(state.State.Devices[0], 100 + over)], state.State.Security, state.State.Pairing, state.State.Settings);

        Assert.Single(files.Transfers);
        Assert.Equal(50, files.History.Count);
        Assert.Equal(100, failed.Failed.Count);
        Assert.Equal(100, failed.Percent);
        Assert.Equal(100, snapshot.Devices.Count);
    }

    [Fact]
    public void AFrameReadsBackAsWritten()
    {
        var pipe = new MemoryStream();
        DesktopWire.Write(pipe, DesktopWire.Json, "{}"u8);
        pipe.Position = 0;

        var (kind, payload) = DesktopWire.Read(pipe, DesktopWire.ToEngineCap);

        Assert.Equal(DesktopWire.Json, kind);
        Assert.Equal("{}"u8.ToArray(), payload);
    }

    [Theory]
    [InlineData(0, 2u)]
    [InlineData(3, 2u)]
    [InlineData(1, 0u)]
    [InlineData(1, 1025u)]
    [InlineData(1, uint.MaxValue)]
    public void AWrongKindOrLengthIsRefused(byte kind, uint length) =>
        Assert.Throws<InvalidDataException>(() => DesktopWire.Read(Frame(kind, length, 2), 1024));

    [Theory]
    [InlineData(new byte[] { })]
    [InlineData(new byte[] { 1, 2, 0 })]
    [InlineData(new byte[] { 1, 2, 0, 0, 0, 123 })]
    public void ATruncatedFrameEndsTheStream(byte[] bytes) =>
        Assert.Throws<EndOfStreamException>(() => DesktopWire.Read(new MemoryStream(bytes), 1024));

    [Theory]
    [InlineData("""{"type":"nothing"}""")]
    [InlineData("""{"on":true}""")]
    [InlineData("""{"type":"mirror"}""")]
    [InlineData("""{"type":"mirror","on":"yes"}""")]
    [InlineData("""{"type":"setSwitch","key":"remoteAccess","on":true}""")]
    [InlineData("""{"type":"setSwitch","key":1,"on":true}""")]
    [InlineData("""{"type":"setLanguage","language":""}""")]
    [InlineData("""{"type":"setLanguage","language":null}""")]
    [InlineData("""{"type":"setLanguage","language":"\uD800"}""")]
    [InlineData("""{"type":"openLink","what":"https://example.com"}""")]
    [InlineData("""{"type":"sendFiles","paths":[null]}""")]
    [InlineData("""{"type":"saveSecurity","level":4}""")]
    [InlineData("""{"type":"cameraLive","on":true}""")]
    [InlineData("""[]""")]
    public void ABadCommandKeepsItsIdAndIsRefused(string body)
    {
        var accepted = DesktopCommand.TryParse(Command(body), out var id, out var command);

        Assert.False(accepted);
        Assert.Null(command);
        Assert.Equal(7u, id);
    }

    [Theory]
    [InlineData(100, true)]
    [InlineData(101, false)]
    public void AtMostAHundredPaths(int count, bool expected)
    {
        var paths = JsonSerializer.Serialize(Enumerable.Repeat("a", count));

        Assert.Equal(expected, DesktopCommand.TryParse(Command($$"""{"type":"sendFiles","paths":{{paths}}}"""), out _, out _));
    }

    [Theory]
    [InlineData(4096, true)]
    [InlineData(4097, false)]
    public void APathHasALimit(int length, bool expected)
    {
        var body = $$"""{"type":"sendFiles","paths":["{{new string('a', length)}}"]}""";

        Assert.Equal(expected, DesktopCommand.TryParse(Command(body), out _, out _));
    }

    [Theory]
    [InlineData("")]
    [InlineData("not json")]
    [InlineData("""{"m":"hello","id":1}""")]
    [InlineData("""{"m":"command","id":-1,"command":{"type":"quit"}}""")]
    [InlineData("""{"m":"command","id":"1","command":{"type":"quit"}}""")]
    [InlineData("""{"m":"command","id":1,"command":{"type":"quit"}} {}""")]
    [InlineData("""{"m":"command","id":1,"command":{"type":"quit","x":[[[[[[[[[[[[[[[[[[1]]]]]]]]]]]]]]]]]]}}""")]
    public void WhatIsNotACommandHasNoId(string json)
    {
        var accepted = DesktopCommand.TryParse(Encoding.UTF8.GetBytes(json), out var id, out _);

        Assert.False(accepted);
        Assert.Null(id);
    }

    [Fact]
    public void InvalidUtf8IsNotACommand()
    {
        byte[] json = [.. """{"m":"command","id":1,"command":{"type":"quit","x":" """u8, 0xC3, 0x28, .. "\"}}"u8];

        var accepted = DesktopCommand.TryParse(json, out var id, out _);

        Assert.False(accepted);
        Assert.Null(id);
    }

    [Fact]
    public void ThreeRestartsInFiveMinutesThenNone()
    {
        var budget = new RestartBudget(3, TimeSpan.FromMinutes(5));
        var start = DateTimeOffset.UnixEpoch;

        bool[] takes = [budget.TryTake(start), budget.TryTake(start), budget.TryTake(start), budget.TryTake(start.AddMinutes(4))];

        Assert.Equal([true, true, true, false], takes);
        Assert.True(budget.TryTake(start.AddMinutes(5)));
    }

    [Fact]
    public void TheFiftyFirstFileEvictsTheOldest()
    {
        var recent = new RecentFiles();
        var ids = Enumerable.Range(0, RecentFiles.Max + 1)
            .Select(i => recent.Add($"{i}", 1, true, false, new OpenTarget($"{i}", true), DateTimeOffset.UnixEpoch))
            .ToList();

        Assert.Equal(RecentFiles.Max, recent.All.Count);
        Assert.Equal(ids[^1], recent.All[0].Id);
        Assert.Null(recent.Target(ids[0]));
        Assert.Equal("1", recent.Target(ids[1])?.Path);
    }
}
