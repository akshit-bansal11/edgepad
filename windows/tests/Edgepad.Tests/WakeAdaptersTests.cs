using Edgepad.Power;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The PowerShell the wake switch runs. Running it needs an administrator's yes, which no CI runner gives.</summary>
public sealed class WakeAdaptersTests
{
    private const string Saved = @"C:\Users\Owner\AppData\Local\Edgepad\wake-before.txt";
    private static readonly string[] Names = ["Wi-Fi", "x'; Restart-Computer; '"];

    [Theory]
    [InlineData("Wi-Fi", "'Wi-Fi'")]
    [InlineData("Ethernet 2", "'Ethernet 2'")]
    [InlineData("it's", "'it''s'")]
    [InlineData("$(Remove-Item C:\\)", "'$(Remove-Item C:\\)'")]
    [InlineData("a\u2019; calc; \u2018", "'a\u2019\u2019; calc; \u2018\u2018'")]
    [InlineData("", "''")]
    public void QuoteMakesALiteralNoQuoteCanEnd(string name, string quoted) =>
        Assert.Equal(quoted, WakeAdapters.Quote(name));

    [Fact]
    public void TheEnableScriptNamesEachAdapterQuotedAndSavesTheOldValues()
    {
        var script = WakeAdapters.EnableScript(Names, Saved);

        Assert.Contains("$saved = '" + Saved + "'", script, StringComparison.Ordinal);
        Assert.Contains("$names = @('Wi-Fi', 'x''; Restart-Computer; ''')", script, StringComparison.Ordinal);
        Assert.Contains("Where-Object Name -eq $name", script, StringComparison.Ordinal);
        Assert.Contains("-WakeOnMagicPacket Enabled", script, StringComparison.Ordinal);
        Assert.Contains("if (-not (Test-Path -LiteralPath $saved))", script, StringComparison.Ordinal);
    }

    [Fact]
    public void TheRestoreScriptPutsBackWhatWasSavedAndDeletesIt()
    {
        var script = WakeAdapters.RestoreScript(Saved);

        Assert.StartsWith("$saved = '" + Saved + "'", script, StringComparison.Ordinal);
        Assert.Contains("-WakeOnMagicPacket $f[1]", script, StringComparison.Ordinal);
        Assert.Contains("Remove-Item -LiteralPath $saved", script, StringComparison.Ordinal);
    }
}
