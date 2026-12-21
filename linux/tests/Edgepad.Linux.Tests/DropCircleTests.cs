using Avalonia;
using Edgepad.Platform;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class DropCircleTests
{
    private static DropDrag Up(long now)
    {
        var drag = new DropDrag();
        drag.Claimed(owned: true, held: true);
        drag.Answered(files: true, held: true, now);
        Assert.Equal(DragPhase.Up, drag.Phase);
        return drag;
    }

    [Fact]
    public void AFileDragShowsTheCircleOnceItsSourceAnswers()
    {
        var drag = new DropDrag();

        drag.Claimed(owned: true, held: true);
        Assert.Equal(DragPhase.Asked, drag.Phase);
        Assert.False(drag.Shown);

        drag.Answered(files: true, held: true, 0);
        Assert.True(drag.Shown);
    }

    [Theory]
    [InlineData(false, true)]
    [InlineData(true, false)]
    public void ATextDragOrALateAnswerShowsNothing(bool files, bool held)
    {
        var drag = new DropDrag();
        drag.Claimed(owned: true, held: true);

        drag.Answered(files, held, 0);

        Assert.Equal(DragPhase.Idle, drag.Phase);
    }

    [Fact]
    public void AClaimWithNoButtonHeldIsNotADrag()
    {
        var drag = new DropDrag();

        drag.Claimed(owned: true, held: false);
        drag.Answered(files: true, held: true, 0);

        Assert.Equal(DragPhase.Idle, drag.Phase);
    }

    [Fact]
    public void TheCircleOutlivesTheButtonByTheGrace()
    {
        var drag = Up(0);

        drag.Tick(held: false, 1000);
        Assert.True(drag.Shown);
        drag.Tick(held: false, 1000 + DropDrag.GraceMs - 1);
        Assert.True(drag.Shown);
        drag.Tick(held: false, 1000 + DropDrag.GraceMs);
        Assert.False(drag.Shown);
    }

    [Fact]
    public void ALongDragKeepsTheCircleUntilTheButtonIsLetGo()
    {
        var drag = Up(0);

        drag.Tick(held: true, 600_000);
        Assert.True(drag.Shown);
        drag.Tick(held: false, 600_001);
        drag.Tick(held: false, 600_001 + DropDrag.GraceMs);
        Assert.False(drag.Shown);
    }

    [Fact]
    public void ASelectionLetGoHidesTheCircle()
    {
        var drag = Up(0);

        drag.Claimed(owned: false, held: true);

        Assert.False(drag.Shown);
    }

    [Theory]
    [InlineData("file:///home/ada/notes.txt\r\n")]
    [InlineData("file:///home/ada/My%20notes%20%C3%A9.txt")]
    [InlineData("# a comment\r\nhttps://example.com/a\r\nfile:///home/ada/folder/\r\n")]
    [InlineData("file:///home/ada/a\nfile:///home/ada/b\n\0")]
    [InlineData("file://localhost/home/ada/notes.txt\r\n")]
    [InlineData("file://LocalHost/home/ada/notes.txt")]
    public void AListWithALocalFileIsAFileDrag(string list) => Assert.True(UriList.HasLocalFile(list));

    [Theory]
    [InlineData("")]
    [InlineData("https://example.com/a.txt\r\n")]
    [InlineData("# file:///home/ada/notes.txt\r\n")]
    [InlineData("trash:///notes.txt\r\n")]
    [InlineData("file://server/share/notes.txt\r\n")]
    [InlineData("notes.txt")]
    public void AListWithoutOneIsNot(string list) => Assert.False(UriList.HasLocalFile(list));

    [Fact]
    public void TheCircleSitsAtTheMiddleOfTheLeftEdge() =>
        Assert.Equal(new PixelPoint(12, 40 + ((1000 - 73) / 2)), DropCircle.Place(new PixelRect(0, 40, 1920, 1000), 73, 12));

    [Fact]
    public void TheCircleFollowsAMonitorToTheLeftOfThePrimary() =>
        Assert.Equal(new PixelPoint(-1268, -200 + ((1024 - 73) / 2)), DropCircle.Place(new PixelRect(-1280, -200, 1280, 1024), 73, 12));

    [Fact]
    public void AWorkAreaSmallerThanTheCircleKeepsItInside() =>
        Assert.Equal(new PixelPoint(100, 100), DropCircle.Place(new PixelRect(100, 100, 50, 30), 73, 12));

    [Fact]
    public void OnWhenUnsetAndRemembersAFlip()
    {
        var path = Path.Combine(Path.GetTempPath(), $"edgepad-drop-{Guid.NewGuid():N}.txt");
        try
        {
            var setting = new DropCircleSetting(path);
            Assert.True(setting.Enabled);
            Assert.True(setting.Flip());
            Assert.False(new DropCircleSetting(path).Enabled);
        }
        finally
        {
            File.Delete(path);
        }
    }
}
