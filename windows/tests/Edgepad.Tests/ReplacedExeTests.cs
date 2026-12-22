using Edgepad.Updates;
using Xunit;

namespace Edgepad.Tests;

public sealed class ReplacedExeTests
{
    private static readonly DateTimeOffset Boot = DateTimeOffset.FromUnixTimeSeconds(1_700_000_000);

    [Fact]
    public void TheExeJustReplacedIsKeptForThisWindowsSession()
    {
        var (delete, keep) = ReplacedExe.Plan(null, "C:\\a\\Edgepad-5.5.0.exe", Boot);
        Assert.Null(delete);
        Assert.Equal(new ReplacedExe("C:\\a\\Edgepad-5.5.0.exe", Boot), keep);
        Assert.Equal((null, keep), ReplacedExe.Plan(keep, null, Boot.AddSeconds(5)));
    }

    [Fact]
    public void ItGoesOnTheFirstStartAfterARestart()
    {
        var remembered = new ReplacedExe("C:\\a\\Edgepad-5.5.0.exe", Boot);
        Assert.Equal((remembered.Path, null), ReplacedExe.Plan(remembered, null, Boot.AddHours(2)));
    }

    [Fact]
    public void OnlyTheOneJustReplacedIsKept()
    {
        var remembered = new ReplacedExe("C:\\a\\Edgepad-5.4.0.exe", Boot);
        var (delete, keep) = ReplacedExe.Plan(remembered, "C:\\a\\Edgepad-5.5.0.exe", Boot);
        Assert.Equal(remembered.Path, delete);
        Assert.Equal("C:\\a\\Edgepad-5.5.0.exe", keep?.Path);
    }

    [Fact]
    public void TheRecordReadsBackAndRubbishDoesNot()
    {
        var record = new ReplacedExe("C:\\a b\\Edgepad-5.5.0.exe", Boot);
        Assert.Equal(record, ReplacedExe.Parse(record.Format()));
        Assert.Null(ReplacedExe.Parse("not a record"));
        Assert.Null(ReplacedExe.Parse("x\nC:\\a.exe"));
    }
}
