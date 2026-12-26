using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Runs protocol/stream-vectors.txt, which the Android suite runs too.</summary>
public sealed class StreamMessagesTests
{
    private static IEnumerable<string[]> Lines(string which) =>
        Fixtures.Lines("stream-vectors.txt")
            .Where(line => line.Length > 0 && line[0] != '#')
            .Select(line => line.Split(' '))
            .Where(parts => parts[1] == which);

    [Fact]
    public void StatesParseAsTheSharedTableSays()
    {
        foreach (var parts in Lines("state"))
        {
            Assert.Equal(parts[0] == "ok", StreamMessages.TryParseState(parts[2], out _, out _));
        }
    }

    [Fact]
    public void EveryAskWrittenIsOneTheSharedTableAllows()
    {
        var allowed = Lines("ask").Where(parts => parts[0] == "ok").Select(parts => parts[2]).Order();
        var written = new[]
        {
            StreamMessages.Ask(StreamKind.Screen, true),
            StreamMessages.Ask(StreamKind.Screen, false),
            StreamMessages.Ask(StreamKind.Camera, true, front: true),
            StreamMessages.Ask(StreamKind.Camera, true),
            StreamMessages.Ask(StreamKind.Camera, false),
        };
        Assert.Equal(allowed, written.Order());
    }
}
