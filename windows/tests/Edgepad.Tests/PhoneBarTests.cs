using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class PhoneBarTests
{
    [Fact]
    public void TheScreensBarAndTheCamerasHoldTheirOwnButtons()
    {
        Assert.Equal(
            [BarItem.Back, BarItem.Home, BarItem.Recents, BarItem.Notifications, BarItem.Volume, BarItem.Brightness, BarItem.Screenshot, BarItem.FullScreen],
            BarRules.Groups(camera: false).SelectMany(group => group));
        Assert.Equal(
            [BarItem.Photo, BarItem.Record, BarItem.SwitchCamera, BarItem.FullScreen], BarRules.Groups(camera: true).SelectMany(group => group));
    }

    [Theory]
    [InlineData((int)BarItem.Back, true)]
    [InlineData((int)BarItem.Notifications, true)]
    [InlineData((int)BarItem.Brightness, true)]
    [InlineData((int)BarItem.Screenshot, false)]
    [InlineData((int)BarItem.SwitchCamera, false)]
    [InlineData((int)BarItem.FullScreen, false)]
    [InlineData((int)BarItem.Sound, false)]
    public void OnlyWhatTouchesThePhoneNeedsControl(int item, bool needs) => Assert.Equal(needs, BarRules.NeedsControl((BarItem)item));

    [Theory]
    [InlineData(360, 40, 9)]
    [InlineData(450, 50, 11)]
    [InlineData(720, 80, 18)]
    [InlineData(1200, 40, 9)]
    public void EverythingFitsFrom360PixelsAtEveryScale(int width, int side, int separator)
    {
        var placed = BarRules.Place(camera: false, sound: true, width, side, separator);

        Assert.Equal(9, placed.Count);
        Assert.All(placed, spot => Assert.InRange(spot.Width, 24, side));
        for (var i = 1; i < placed.Count; i++)
        {
            Assert.True(placed[i].X >= placed[i - 1].X + placed[i - 1].Width, $"{placed[i].Item} overlaps");
        }

        Assert.Equal(width, placed[^1].X + placed[^1].Width);
    }

    [Theory]
    [InlineData(false, 0, false, false, true)]
    [InlineData(false, 0, true, false, false)]
    [InlineData(false, 20, false, false, false)]
    [InlineData(false, -1, false, false, false)]
    [InlineData(true, 39, true, false, true)]
    [InlineData(true, 40, false, false, false)]
    [InlineData(true, 500, false, true, true)]
    public void InFullScreenTheBarComesAtTheTopEdgeAndStaysWhileUsed(bool shown, int y, bool pressed, bool inUse, bool expected) =>
        Assert.Equal(expected, BarRules.Reveal(shown, y, edge: 2, bar: 40, pressed, inUse));

    [Theory]
    [InlineData(true, true, (int)EscapeDoes.PhoneBack)]
    [InlineData(true, false, (int)EscapeDoes.PhoneBack)]
    [InlineData(false, true, (int)EscapeDoes.LeaveFullScreen)]
    [InlineData(false, false, (int)EscapeDoes.Close)]
    public void EscapeIsBackWithControlElseLeavesFullScreenBeforeItCloses(bool control, bool full, int does) =>
        Assert.Equal((EscapeDoes)does, BarRules.Escape(control, full));

    [Fact]
    public void BrightnessThePhoneMayNotSetAsksWithControlAndSlidesOnceItHasAValue()
    {
        Assert.Equal(LevelUse.Ask, BarRules.Use(BarItem.Brightness, allowed: true, known: false));
        Assert.Equal(LevelUse.NoControl, BarRules.Use(BarItem.Brightness, allowed: false, known: false));
        Assert.Equal(LevelUse.Slide, BarRules.Use(BarItem.Brightness, allowed: true, known: true));
        Assert.Equal(LevelUse.Shut, BarRules.Use(BarItem.Volume, allowed: true, known: false));
    }

    [Fact]
    public void ALevelLeavesAtMostEveryFiftyMillisecondsAndTheLastAlways()
    {
        var throttle = new LevelThrottle();

        Assert.Equal((byte)10, throttle.Set(10, 1000));
        Assert.Null(throttle.Set(11, 1010));
        Assert.Null(throttle.Set(12, 1020));
        Assert.Null(throttle.Due(1049));
        Assert.True(throttle.Waiting);
        Assert.Equal((byte)12, throttle.Due(1050));
        Assert.False(throttle.Waiting);
        Assert.Null(throttle.Due(2000));
    }
}
