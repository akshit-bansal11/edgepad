using Xunit;

namespace Edgepad.Tests;

/// <summary>The part of the startup crash-record copy that needs no operating system: which records, how many, how much.</summary>
public sealed class CrashEvidenceTests
{
    [Fact]
    public void PickKeepsOnlyRecordsNamingTheAppAndStopsAtTheCount()
    {
        string[] records = ["a Edgepad-5.4.1.exe 1", "other app", "b EDGEPAD 2", "c edgepad 3", "d edgepad 4"];

        var picked = CrashEvidence.Pick(records, "Edgepad", maxRecords: 3);

        Assert.Equal(["a Edgepad-5.4.1.exe 1", "b EDGEPAD 2", "c edgepad 3"], picked);
    }

    [Fact]
    public void PickCutsTheTotalToTheCharacterCap()
    {
        string[] records = [new string('x', 50) + "Edgepad", new string('y', 50) + "Edgepad"];

        var picked = CrashEvidence.Pick(records, "Edgepad", maxRecords: 3, maxChars: 80);

        Assert.Equal(80, picked.Sum(p => p.Length));
        Assert.Equal(2, picked.Count);
    }

    [Fact]
    public void SwapLastStartReturnsNothingFirstThenThePreviousTime()
    {
        var file = Path.Combine(Path.GetTempPath(), $"edgepad-last-start-{Guid.NewGuid():N}.txt");
        try
        {
            var first = new DateTimeOffset(2026, 12, 10, 8, 0, 0, TimeSpan.Zero);
            var second = first.AddHours(3);

            Assert.Null(CrashEvidence.SwapLastStart(file, first));
            Assert.Equal(first, CrashEvidence.SwapLastStart(file, second));
            Assert.Equal(second, CrashEvidence.SwapLastStart(file, second.AddHours(1)));
        }
        finally
        {
            File.Delete(file);
        }
    }
}
