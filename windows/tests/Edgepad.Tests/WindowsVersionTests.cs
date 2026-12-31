using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>What differs on Windows older than 11. CI runs this on a newer and an older Windows.</summary>
public sealed class WindowsVersionTests
{
    [Fact]
    public void RoundedCornersAreOfferedFromWindows11Only()
    {
        using var window = new Form();
        Assert.Equal(OperatingSystem.IsWindowsVersionAtLeast(10, 0, 22000), Theme.RoundCorners(window.Handle, Color.Black));
    }
}
