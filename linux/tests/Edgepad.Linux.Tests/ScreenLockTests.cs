using Edgepad.Platform;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Tmds.DBus.Protocol;
using Xunit;

namespace Edgepad.Tests;

public sealed class ScreenLockTests
{
    [Theory]
    [InlineData("active", false, null, null, false)]
    [InlineData("active", null, false, null, false)]
    [InlineData("active", null, null, false, false)]
    [InlineData("active", true, false, false, true)]
    [InlineData("active", false, true, null, true)]
    [InlineData("active", false, null, true, true)]
    [InlineData("online", false, false, false, true)]
    [InlineData("closing", false, null, null, true)]
    [InlineData("active", null, null, null, true)]
    [InlineData(null, null, null, null, true)]
    [InlineData(null, null, false, null, false)]
    public void AnySourceSayingLockedOrNoneAnsweringIsLocked(string? state, bool? hint, bool? freedesktop, bool? gnome, bool locked)
    {
        using var screen = new ScreenLock(() => Properties(state, hint), () => freedesktop, () => gnome);
        Assert.Equal(locked, screen.Locked());
    }

    [Fact]
    public void ALockBetweenTwoAsksStopsTheNextPicture()
    {
        var saver = false;
        using var screen = new ScreenLock(() => Properties("active", false), () => saver);
        Assert.False(screen.Locked());
        saver = true;
        Assert.True(screen.Locked());
    }

    [Fact]
    public void InputIsHeldOnlyWhileAViewIsOpenOnALockedScreen()
    {
        var locked = true;
        using var platform = new LinuxPlatform(() => locked);
        Assert.False(platform.InputHeld);

        platform.BeginScreenView();
        Assert.True(platform.InputHeld);
        Assert.False(platform.Run(ActionId.TaskView));
        Assert.False(platform.Run(ActionId.AnnotateBegin));
        Assert.False(platform.Run(0));
        Assert.False(platform.Close(0));
        Assert.False(platform.LaunchScene(1));
        locked = false;
        Assert.False(platform.InputHeld);

        locked = true;
        platform.EndScreenView();
        Assert.False(platform.InputHeld);
    }

    [Theory]
    [InlineData((int)ActionId.CaptureRegion)]
    [InlineData((int)ActionId.CaptureScreen)]
    [InlineData((int)ActionId.CaptureRecord)]
    public void ALockedScreenIsNeverCaptured(int id)
    {
        using var platform = new LinuxPlatform(() => true);
        Assert.False(platform.Run((ActionId)id));
    }

    [Fact]
    public void OnlyLettingGoPassesALockedScreen()
    {
        Assert.True(LinuxPlatform.LetsGo(ActionId.AppSwitchEnd));
        Assert.True(LinuxPlatform.LetsGo(ActionId.CaptureCancel));
        Assert.True(LinuxPlatform.LetsGo(ActionId.AnnotateEnd));
        Assert.False(LinuxPlatform.LetsGo(ActionId.AppSwitchBegin));
        Assert.False(LinuxPlatform.LetsGo(ActionId.Lock));
    }

    private static Dictionary<string, VariantValue>? Properties(string? state, bool? hint)
    {
        if (state is null && hint is null)
        {
            return null;
        }

        var properties = new Dictionary<string, VariantValue>();
        if (state is not null)
        {
            properties["State"] = VariantValue.String(state);
        }

        if (hint is { } locked)
        {
            properties["LockedHint"] = VariantValue.Bool(locked);
        }

        return properties;
    }
}
