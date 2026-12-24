using System.Drawing;
using Edgepad.Blob;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Where the clipboard panel opens. Its painting and keys need a desktop and are not tested here.</summary>
public sealed class ClipPanelPlacementTests
{
    private static readonly Rectangle Work = new(0, 0, 1920, 1080);
    private static readonly Size Panel = new(620, 440);

    [Fact]
    public void OpensBelowAndRightOfTheCursor() =>
        Assert.Equal(new Point(108, 108), ClipPanelPlacement.Place(new Point(100, 100), Panel, Work, 8));

    [Fact]
    public void FlipsLeftNearTheRightEdge() =>
        Assert.Equal(new Point(1172, 108), ClipPanelPlacement.Place(new Point(1800, 100), Panel, Work, 8));

    [Fact]
    public void FlipsUpNearTheBottom() =>
        Assert.Equal(new Point(108, 452), ClipPanelPlacement.Place(new Point(100, 900), Panel, Work, 8));

    [Fact]
    public void ATooBigPanelSitsAtTheOriginPlusMargin() =>
        Assert.Equal(new Point(8, 8), ClipPanelPlacement.Place(new Point(500, 500), new Size(3000, 2000), Work, 8));

    [Fact]
    public void WorksOnASecondMonitorLeftOfThePrimary() =>
        Assert.Equal(
            new Point(-728, 108),
            ClipPanelPlacement.Place(new Point(-100, 100), Panel, new Rectangle(-1920, 0, 1920, 1080), 8));

    [Fact]
    public void SplitsTheHistoryByEndKeepingNewestFirst()
    {
        var at = DateTimeOffset.UnixEpoch;
        var newest = new ClipEntry("c", ClipSide.Phone, at.AddMinutes(3));
        var middle = new ClipEntry("b", ClipSide.Laptop, at.AddMinutes(2));
        var oldest = new ClipEntry("a", ClipSide.Phone, at.AddMinutes(1));

        var (laptop, phone) = ClipColumns.Split([newest, middle, oldest]);

        Assert.Equal(new[] { middle }, laptop);
        Assert.Equal(new[] { newest, oldest }, phone);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(1)]
    public void FindsTheSameTextInTheColumnItWasSelectedIn(int from) =>
        Assert.Equal((from, 0), ClipColumns.Find<string>([["x"], ["x"]], from, text => text == "x"));

    [Theory]
    [InlineData(8)]
    [InlineData(20)]
    public void KeepsTheMarginFromTheEdges(int margin) =>
        Assert.Equal(new Point(margin, margin), ClipPanelPlacement.Place(new Point(-50, -50), Panel, Work, margin));
}
