using Edgepad.Dispatch;
using Xunit;

namespace Edgepad.Tests;

public sealed class LaptopSwitchesTests
{
    [Theory]
    [InlineData("clipboard")]
    [InlineData("notify")]
    [InlineData("phonenotify")]
    [InlineData("lapcam")]
    [InlineData("screen")]
    [InlineData("display")]
    [InlineData("screenpeek")]
    public void EachSwitchIsSaidOnlyWhileItIsOff(string feature)
    {
        string Said(bool on) => string.Join('/', LaptopSwitches.Off(
            clipboard: feature != "clipboard" || on,
            notify: feature != "notify" || on,
            phoneNotify: feature != "phonenotify" || on,
            camera: feature != "lapcam" || on,
            screen: feature != "screen" || on,
            secondScreen: feature != "display" || on,
            screenPeek: feature != "screenpeek" || on));

        Assert.Equal($"{feature}:off", Said(false));
        Assert.Equal(string.Empty, Said(true));
        Assert.Equal($"{feature}:off", Said(false));
    }

    [Fact]
    public void WhatALaptopDoesNotHaveIsNotSaid() =>
        Assert.Empty(LaptopSwitches.Off(clipboard: true, notify: null, phoneNotify: null));
}
