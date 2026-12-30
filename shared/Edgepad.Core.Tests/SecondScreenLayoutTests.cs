using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class SecondScreenLayoutTests
{
    // Path sets as Windows lists them: the panel and a monitor on one graphics adapter, ours on its own.
    private static readonly ShownScreen Panel = new(new(1, 100), new(1, 0), 0, 0, 1920, 1080, BuiltIn: true);
    private static readonly ShownScreen Monitor = new(new(1, 200), new(1, 1), 1920, 0, 2560, 1440);
    private static readonly ScreenId Ours = new(2, 256);
    private static readonly ScreenId Free = new(2, 0);

    // A desktop computer: two monitors, no built-in panel, the second one primary.
    private static readonly ShownScreen Left = new(new(1, 100), new(1, 1), -1280, 0, 1280, 1024);
    private static readonly ShownScreen Primary = new(new(1, 200), new(1, 0), 0, 0, 1920, 1080);

    private static List<ShownScreen> Plan(SecondScreenMode mode, ShownScreen[] before, params ShownScreen[] now) =>
        SecondScreenLayout.Plan(mode, before, now, Ours, Free, 1600, 900);

    private static ShownScreen At(int x, int y) => new(Ours, Free, x, y, 1600, 900);

    [Fact]
    public void OnePanel()
    {
        ShownScreen[] panel = [Panel];

        Assert.Equal([Panel], Plan(SecondScreenMode.LaptopOnly, panel, Panel, At(1920, 0)));
        Assert.Equal([Panel, At(1920, 0)], Plan(SecondScreenMode.Extend, panel, Panel));
        Assert.Equal([Panel, Panel with { Target = Ours, BuiltIn = false }], Plan(SecondScreenMode.Duplicate, panel, Panel));
        Assert.Equal([At(0, 0)], Plan(SecondScreenMode.PhoneOnly, panel, Panel, At(1920, 0)));
    }

    [Fact]
    public void APanelAndAMonitorWhichStaysAsItIs()
    {
        ShownScreen[] both = [Panel, Monitor];

        Assert.Equal([Panel, Monitor], Plan(SecondScreenMode.LaptopOnly, both, Panel, Monitor, At(4480, 0)));
        Assert.Equal([Panel, Monitor, At(4480, 0)], Plan(SecondScreenMode.Extend, both, Panel, Monitor));
        Assert.Equal([Panel, Monitor, Panel with { Target = Ours, BuiltIn = false }], Plan(SecondScreenMode.Duplicate, both, Panel, Monitor));
        Assert.Equal([Monitor, At(0, 0)], Plan(SecondScreenMode.PhoneOnly, both, Panel, Monitor));
    }

    [Fact]
    public void ThePanelComesBackFromPhoneOnlyAsItWas()
    {
        ShownScreen[] both = [Panel, Monitor];

        Assert.Equal([Panel, Monitor, At(4480, 0)], Plan(SecondScreenMode.Extend, both, Monitor, At(0, 0)));
        Assert.Equal([Panel, Monitor], Plan(SecondScreenMode.LaptopOnly, both, Monitor, At(0, 0)));
    }

    [Fact]
    public void ThePanelShrunkByADuplicateGetsItsOwnSizeBack()
    {
        var shared = Panel with { Width = 1600, Height = 900 };

        Assert.Equal(
            [Panel, At(1920, 0)],
            Plan(SecondScreenMode.Extend, [Panel], shared, shared with { Target = Ours, BuiltIn = false }));
    }

    [Fact]
    public void ADesktopComputerUsesItsPrimaryMonitor()
    {
        ShownScreen[] desk = [Left, Primary];

        Assert.Equal(Primary, SecondScreenLayout.Laptop(desk));
        Assert.Equal([Primary, Left, At(1920, 0)], Plan(SecondScreenMode.Extend, desk, Left, Primary));
        Assert.Equal([Left, At(0, 0)], Plan(SecondScreenMode.PhoneOnly, desk, Left, Primary));
    }

    [Fact]
    public void TheModeIsReadBackFromThePaths()
    {
        ShownScreen[] panel = [Panel, Monitor];

        Assert.Null(SecondScreenLayout.Classify(panel, [], Ours));
        Assert.Equal(SecondScreenMode.LaptopOnly, SecondScreenLayout.Classify(panel, [Panel, Monitor], Ours));
        Assert.Equal(SecondScreenMode.Extend, SecondScreenLayout.Classify(panel, [Panel, Monitor, At(4480, 0)], Ours));
        Assert.Equal(SecondScreenMode.Duplicate, SecondScreenLayout.Classify(panel, [Panel, Panel with { Target = Ours }], Ours));
        Assert.Equal(SecondScreenMode.PhoneOnly, SecondScreenLayout.Classify(panel, [Monitor, At(0, 0)], Ours));
    }
}
