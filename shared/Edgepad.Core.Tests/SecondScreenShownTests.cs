using System.Drawing;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class SecondScreenShownTests
{
    private static readonly Rectangle Corner = new(0, 0, 1920, 1080);
    private static readonly CapturedScreen Ours = new(@"\\.\DISPLAY3", Corner);
    private static readonly CapturedScreen Laptop = new(@"\\.\DISPLAY1", Corner);

    private static bool Shows(SecondScreenMode mode, bool hasMonitor, CapturedScreen? live, CapturedScreen screen) =>
        ViewGate.SecondScreenShows(mode, hasMonitor, live is { } at ? (at.Device, at.Bounds) : null, screen);

    [Fact]
    public void PhoneOnlyNeverSendsTheLaptopsScreen()
    {
        // In Phone only our monitor lies where the laptop's screen did.
        Assert.True(Shows(SecondScreenMode.PhoneOnly, true, Ours, Ours));
        Assert.False(Shows(SecondScreenMode.PhoneOnly, true, Ours, Laptop));
        Assert.False(Shows(SecondScreenMode.PhoneOnly, true, null, Ours));
        Assert.False(Shows(SecondScreenMode.PhoneOnly, false, null, Laptop));
    }

    [Fact]
    public void OnlyDuplicateShowsWithoutAMonitor()
    {
        Assert.True(Shows(SecondScreenMode.Duplicate, false, null, Laptop));
        Assert.False(Shows(SecondScreenMode.Extend, false, null, Laptop));
        Assert.False(Shows(SecondScreenMode.LaptopOnly, true, Ours, Ours));
    }

    [Fact]
    public void TheOldScreensAreNotPutBackOverOneThatCameSince()
    {
        ShownScreen panel = new(new(1, 100), new(1, 0), 0, 0, 1920, 1080, BuiltIn: true);
        ShownScreen plugged = new(new(1, 200), new(1, 1), 1920, 0, 2560, 1440);

        Assert.True(SecondScreenLayout.MayRestore([panel], [panel]));
        Assert.True(SecondScreenLayout.MayRestore([panel, plugged], [panel]));
        Assert.False(SecondScreenLayout.MayRestore([panel], [plugged]));
        Assert.False(SecondScreenLayout.MayRestore([panel], [panel, plugged]));
        Assert.False(SecondScreenLayout.MayRestore([], [panel]));
    }
}
