using Edgepad.Network;
using Edgepad.Startup;
using Edgepad.Updates;
using Xunit;

namespace Edgepad.Tests;

public sealed class InstalledCopyTests
{
    private const string Folder = @"C:\Users\a\AppData\Local\Programs\Edgepad\";

    [Theory]
    [InlineData(Folder + "Edgepad.exe", Folder, true)]
    [InlineData(@"c:\users\a\appdata\local\programs\edgepad\EDGEPAD.EXE", Folder, true)]
    [InlineData(Folder + "Edgepad-6.0.0.exe", Folder, false)]
    [InlineData(@"C:\Users\a\Downloads\Edgepad.exe", Folder, false)]
    [InlineData(Folder + "Edgepad.exe", null, false)]
    [InlineData(Folder + "Edgepad.exe", "", false)]
    public void OnlyTheExeInTheRecordedFolderIsInstalled(string exe, string? folder, bool expected) =>
        Assert.Equal(expected, InstalledCopy.Matches(exe, folder));

    [Fact]
    public void TheTwoDownloadsHaveTheirOwnNames()
    {
        var version = new Version(6, 0, 0);
        Assert.Equal("Edgepad-6.0.0.exe", UpdateCheck.ExeName(version));
        Assert.Equal("Edgepad-6.0.0-setup.exe", UpdateCheck.SetupName(version));
    }

    [Fact]
    public void AFirewallRuleIsMatchedByItsWholePath()
    {
        const string exe = Folder + "Edgepad.exe";
        Assert.True(Firewall.Names($"v2.31|Action=Allow|App={exe}|Name=Edgepad|", exe));
        Assert.False(Firewall.Names($"v2.31|Action=Allow|App={exe}.old|Name=Edgepad|", exe));
        Assert.False(Firewall.Names(@"v2.31|App=C:\Apps\Edgepad.exe|Name=Edgepad|", exe));
    }

    [Fact]
    public void OnePromptRunsOnlyWhatThereIsToRemove()
    {
        Assert.Null(Uninstall.CmdArguments(null, null));
        var both = Uninstall.CmdArguments(@"C:\a\edgepad-camera-setup.exe", @"C:\a\Edgepad.exe");
        Assert.NotNull(both);
        Assert.Contains(@"""C:\a\edgepad-camera-setup.exe"" remove & ", both, StringComparison.Ordinal);
        Assert.Contains(@"firewall delete rule name=all dir=in program=""C:\a\Edgepad.exe""", both, StringComparison.Ordinal);
        Assert.DoesNotContain("netsh", Uninstall.CmdArguments(@"C:\a\s.exe", null), StringComparison.Ordinal);
    }
}
