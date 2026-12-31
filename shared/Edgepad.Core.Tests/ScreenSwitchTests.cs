using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class ScreenSwitchTests
{
    [Fact]
    public void AFileItCannotUnderstandMeansOff()
    {
        var folder = Directory.CreateTempSubdirectory("edgepad-tests-").FullName;
        File.WriteAllText(Path.Combine(folder, "show-screen.txt"), "yes please");

        Assert.False(ScreenSwitch.In(folder).Enabled);
        Directory.Delete(folder, recursive: true);
    }

    [Fact]
    public void ItIsOnUntilTheOwnerTurnsItOffAndThatIsRemembered()
    {
        var folder = Directory.CreateTempSubdirectory("edgepad-tests-").FullName;
        var screen = ScreenSwitch.In(folder);
        Assert.True(screen.Enabled);

        Assert.True(screen.Set(false));

        Assert.False(ScreenSwitch.In(folder).Enabled);
        Assert.Equal("enabled=0", File.ReadAllText(Path.Combine(folder, "show-screen.txt")).Trim());
        Directory.Delete(folder, recursive: true);
    }
}
