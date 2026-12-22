using Edgepad.Updates;
using Xunit;

namespace Edgepad.Tests;

public sealed class ReplacedExeTests
{
    private static readonly DateTimeOffset Boot = DateTimeOffset.FromUnixTimeSeconds(1_700_000_000);

    [Fact]
    public void TheExeJustReplacedIsKeptForThisWindowsSession()
    {
        var (delete, keep) = ReplacedExe.Plan(null, Exe(0), Boot);
        Assert.Empty(delete);
        Assert.Equal([Exe(0)], keep?.Paths);
        var later = ReplacedExe.Plan(keep, null, Boot.AddSeconds(5));
        Assert.Empty(later.Delete);
        Assert.Same(keep, later.Keep);
    }

    [Fact]
    public void ASecondUpdateInTheSameSessionKeepsBoth()
    {
        var (delete, keep) = ReplacedExe.Plan(new ReplacedExe([Exe(0)], Boot), Exe(1), Boot);
        Assert.Empty(delete);
        Assert.Equal([Exe(0), Exe(1)], keep?.Paths);
    }

    [Fact]
    public void AllGoOnTheFirstStartAfterARestart()
    {
        var (delete, keep) = ReplacedExe.Plan(new ReplacedExe([Exe(0), Exe(1)], Boot), null, Boot.AddHours(2));
        Assert.Equal([Exe(0), Exe(1)], delete);
        Assert.Null(keep);
    }

    [Fact]
    public void OnlyTheLastFiveAreKept()
    {
        var remembered = new ReplacedExe([Exe(0), Exe(1), Exe(2), Exe(3), Exe(4)], Boot);
        var (delete, keep) = ReplacedExe.Plan(remembered, Exe(5), Boot);
        Assert.Equal([Exe(0)], delete);
        Assert.Equal([Exe(1), Exe(2), Exe(3), Exe(4), Exe(5)], keep?.Paths);
    }

    [Fact]
    public void TheRecordReadsBackAndRubbishDoesNot()
    {
        var record = new ReplacedExe(["C:\\a b\\Edgepad-5.4.0.exe", "C:\\a b\\Edgepad-5.5.0.exe"], Boot);
        var read = ReplacedExe.Parse(record.Format());
        Assert.Equal(record.Paths, read?.Paths);
        Assert.Equal(record.Boot, read?.Boot);
        Assert.Equal(["C:\\a.exe"], ReplacedExe.Parse("1700000000\nC:\\a.exe")?.Paths);
        Assert.Null(ReplacedExe.Parse("not a record"));
        Assert.Null(ReplacedExe.Parse("x\nC:\\a.exe"));
    }

    private static string Exe(int n) => $"C:\\a\\Edgepad-5.{n}.0.exe";
}
