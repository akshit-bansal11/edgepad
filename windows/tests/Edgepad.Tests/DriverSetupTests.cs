using Edgepad.SecondScreen;
using Xunit;

namespace Edgepad.Tests;

public sealed class DriverSetupTests
{
    [Fact]
    public void SetupIsOfferedOnlyWithANamedSignerAndAPackage()
    {
        var folder = Directory.CreateTempSubdirectory("edgepad-driver-").FullName;
        Assert.False(DriverSetup.Offerable("Somebody", folder));

        File.WriteAllText(Path.Combine(folder, "EdgepadDisplay.inf"), "");

        Assert.True(DriverSetup.Offerable("Somebody", folder));
        Assert.False(DriverSetup.Offerable("", folder));
        // Nobody signs the driver yet.
        Assert.False(DriverSetup.CanInstall);
        Assert.Contains("$Publisher = ''\n", DriverSetup.Script("install", folder), StringComparison.Ordinal);
    }
}
