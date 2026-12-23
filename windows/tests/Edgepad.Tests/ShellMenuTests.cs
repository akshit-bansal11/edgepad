using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The context menu item's command, what counts as our old shortcut, and the gathering of a selection.</summary>
public sealed class ShellMenuTests
{
    private static readonly DateTimeOffset Start = DateTimeOffset.UnixEpoch;

    [Fact]
    public void TheExeAndThePathAreBothQuoted() =>
        Assert.Equal("\"C:\\a b\\Edgepad-5.5.1.exe\" --send \"%1\"", ShellMenu.Command("C:\\a b\\Edgepad-5.5.1.exe"));

    [Theory]
    [InlineData("C:\\x\\Edgepad-5.5.0.exe", "--send", true)]
    [InlineData("C:\\x\\edgepad.exe", "--send", true)]
    [InlineData("C:\\x\\Other.exe", "--send", false)]
    [InlineData("C:\\x\\Edgepad.exe", "--send \"C:\\y\"", false)]
    [InlineData(null, null, false)]
    public void OnlyOurShortcutIsRemoved(string? target, string? arguments, bool ours) =>
        Assert.Equal(ours, ShellMenu.IsOurShortcut(target, arguments));

    [Fact]
    public void RequestsCloseTogetherAreOneBatch()
    {
        var gather = new SendGather();
        Assert.Null(gather.Due(Start));
        gather.Add(["a"], 0, Start);
        gather.Add(["b", "A"], 1, Start.AddMilliseconds(300));
        Assert.Equal(SendGather.Quiet, gather.Due(Start.AddMilliseconds(300)));
        Assert.Equal(TimeSpan.Zero, gather.Due(Start.AddMilliseconds(700)));
        var (paths, skipped, over) = gather.Take();
        Assert.Equal(["a", "b"], paths);
        Assert.Equal(1, skipped);
        Assert.True(gather.Empty);
    }

    [Fact]
    public void ASteadyStreamIsStillHandedOnAndTheQueueIsBounded()
    {
        var gather = new SendGather();
        for (var i = 0; i < SendPipe.MaxFiles + 5; i++)
        {
            gather.Add([$"f{i}"], 0, Start.AddMilliseconds(i * 100));
        }

        Assert.Equal(TimeSpan.Zero, gather.Due(Start + SendGather.Longest));
        var (paths, skipped, over) = gather.Take();
        Assert.Equal(SendPipe.MaxFiles, paths.Count);
        Assert.Equal(5, skipped);
    }
}
