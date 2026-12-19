using System.Drawing;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class DropCircleTests
{
    [Theory]
    [InlineData(nameof(DropPhase.Hidden), nameof(DropEvent.DragStart), nameof(DropPhase.Up))]
    [InlineData(nameof(DropPhase.Up), nameof(DropEvent.FilesEnter), nameof(DropPhase.Over))]
    [InlineData(nameof(DropPhase.Over), nameof(DropEvent.Leave), nameof(DropPhase.Up))]
    [InlineData(nameof(DropPhase.Up), nameof(DropEvent.End), nameof(DropPhase.Hidden))]
    [InlineData(nameof(DropPhase.Over), nameof(DropEvent.End), nameof(DropPhase.Hidden))]
    public void ADragShowsTheCircleAndItsEndHidesIt(string now, string happened, string next) =>
        Assert.Equal<DropPhase?>(Enum.Parse<DropPhase>(next), DropRules.Next(Enum.Parse<DropPhase>(now), Enum.Parse<DropEvent>(happened)));

    [Theory]
    [InlineData(nameof(DropPhase.Hidden), nameof(DropEvent.FilesEnter))]
    [InlineData(nameof(DropPhase.Hidden), nameof(DropEvent.Leave))]
    [InlineData(nameof(DropPhase.Hidden), nameof(DropEvent.End))]
    [InlineData(nameof(DropPhase.Up), nameof(DropEvent.DragStart))]
    [InlineData(nameof(DropPhase.Up), nameof(DropEvent.Leave))]
    [InlineData(nameof(DropPhase.Over), nameof(DropEvent.DragStart))]
    [InlineData(nameof(DropPhase.Over), nameof(DropEvent.FilesEnter))]
    public void AnEventThatCannotHappenThereIsRejected(string now, string happened) =>
        Assert.Null(DropRules.Next(Enum.Parse<DropPhase>(now), Enum.Parse<DropEvent>(happened)));

    [Fact]
    public void TheCircleSitsAtTheMiddleOfTheLeftEdge()
    {
        var work = new Rectangle(0, 40, 1920, 1000);

        Assert.Equal(new Rectangle(12, 40 + ((1000 - 73) / 2), 73, 73), DropRules.Frame(work, 73, 12));
    }

    [Fact]
    public void TheCircleFollowsAMonitorToTheLeftOfThePrimary()
    {
        var work = new Rectangle(-1280, -200, 1280, 1024);

        Assert.Equal(new Rectangle(-1268, -200 + ((1024 - 73) / 2), 73, 73), DropRules.Frame(work, 73, 12));
    }

    [Fact]
    public void AWorkAreaSmallerThanTheCircleKeepsItInside()
    {
        var work = new Rectangle(100, 100, 50, 30);

        Assert.Equal(new Rectangle(100, 100, 73, 73), DropRules.Frame(work, 73, 12));
    }

    [Theory]
    [InlineData(0, 56)]
    [InlineData(1, 73)]
    [InlineData(0.5, 64)]
    [InlineData(-1, 56)]
    [InlineData(2, 73)]
    public void TheCircleGrowsByAThirdAtMost(double grow, int diameter) =>
        Assert.Equal(diameter, DropRules.Diameter(56, grow));
}
