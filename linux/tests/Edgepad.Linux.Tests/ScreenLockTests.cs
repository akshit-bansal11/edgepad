using Edgepad.Dispatch;
using Edgepad.Injection;
using Edgepad.Input;
using Edgepad.Macros;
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
    public void AHungScreenSaverIsNotAskedForEveryInput()
    {
        long now = 0;
        var asked = 0;
        var sessions = 0;
        using var screen = new ScreenLock(
            250,
            () => now,
            () =>
            {
                sessions++;
                return Properties("active", false);
            },
            () =>
            {
                asked++;
                now += 2000;
                return null;
            });

        Assert.False(screen.Locked());
        Assert.False(screen.Locked());
        Assert.Equal(1, sessions);

        now += 250;
        Assert.False(screen.Locked());
        Assert.Equal(2, sessions);
        Assert.Equal(1, asked);

        now += 10_000;
        Assert.False(screen.Locked());
        Assert.Equal(2, asked);
    }

    [Fact]
    public void ASlowLockedAnswerStillCountsWhileTheScreenSaverIsLeftOut()
    {
        long now = 0;
        var asked = 0;
        using var screen = new ScreenLock(
            250,
            () => now,
            () => Properties("active", false),
            () =>
            {
                asked++;
                now += 2000;
                return asked == 1 ? true : null;
            });

        Assert.True(screen.Locked());

        now += 250;
        Assert.True(screen.Locked());
        Assert.Equal(1, asked);

        now += 10_000;
        Assert.True(screen.Locked());
        Assert.Equal(2, asked);
    }

    [Fact]
    public void AOneOffQuestionNeverLeavesASlowScreenSaverOut()
    {
        long now = 0;
        var asked = 0;
        using var screen = new ScreenLock(
            0,
            () => now,
            () => Properties("active", false),
            () =>
            {
                now += 2000;
                return ++asked > 1;
            });

        Assert.False(screen.Locked());
        Assert.True(screen.Locked());
        Assert.Equal(2, asked);
    }

    [Fact]
    public void InputIsHeldOnlyWhileAViewIsOpenOnALockedScreen()
    {
        var locked = true;
        using var platform = new LinuxPlatform(() => locked);
        Assert.False(platform.InputHeld);

        platform.BeginScreenView();
        Assert.True(platform.InputHeld);
        locked = false;
        Assert.False(platform.InputHeld);

        locked = true;
        platform.EndScreenView();
        Assert.False(platform.InputHeld);
    }

    [Fact]
    public void AMacroIsNotRunFromAViewOfALockedScreen()
    {
        var locked = true;
        var macros = new OneMacro();
        using var platform = new LinuxPlatform(() => locked);
        var dispatcher = new Dispatcher(platform, macros);
        platform.BeginScreenView();

        dispatcher.Handle(new RunAction((byte)ActionId.MacroBase));
        dispatcher.Handle(new Text((byte)TextKind.SceneRun, "1"));
        Assert.Equal(0, macros.Ran);

        locked = false;
        dispatcher.Handle(new RunAction((byte)ActionId.MacroBase));
        dispatcher.Handle(new Text((byte)TextKind.SceneRun, "1"));
        Assert.Equal(2, macros.Ran);
    }

    [Fact]
    public void AQuestionOnScreenHoldsInputWithNoViewOpen()
    {
        var gate = new PromptGate();
        var macros = new OneMacro();
        using var platform = new LinuxPlatform(() => false, gate);
        var dispatcher = new Dispatcher(platform, macros);

        var question = gate.Open();
        dispatcher.Handle(new RunAction((byte)ActionId.MacroBase));
        Assert.True(platform.InputHeld);
        Assert.Equal(0, macros.Ran);

        question.Dispose();
        dispatcher.Handle(new RunAction((byte)ActionId.MacroBase));
        Assert.Equal(1, macros.Ran);
    }

    [Fact]
    public void AQuestionLetsGoOfWhatIsDownAndTakesNoNewPress()
    {
        var gate = new PromptGate();
        using var input = new LinuxInput(gate);
        input.Key(0x41, true);
        input.Button(0, true);
        Assert.Equal(2, input.HeldCount);

        using var question = gate.Open();
        Assert.Equal(0, input.HeldCount);

        input.Key(0x41, true);
        Assert.Equal(0, input.HeldCount);
    }

    [Theory]
    [InlineData((int)ActionId.CaptureRegion)]
    [InlineData((int)ActionId.CaptureScreen)]
    [InlineData((int)ActionId.CaptureRecord)]
    public void ALockedScreenIsNeverCaptured(int id)
    {
        var asked = 0;
        using var platform = new LinuxPlatform(() => ++asked > 0);
        Assert.False(platform.Run((ActionId)id));

        // Without the gate nothing asks: a CI runner's desktop has no capture chord, so the false alone proves nothing.
        Assert.Equal(1, asked);
    }

    [Fact]
    public void AStillOfALockedScreenIsEmpty()
    {
        var asked = 0;
        Assert.Empty(LinuxScreenPeek.Capture((0, 0, 800, 600), () => ++asked > 0));
        Assert.Equal(1, asked);
    }

    private sealed class OneMacro : IMacroRunner
    {
        public int Ran { get; private set; }

        public bool Run(int index) => ++Ran > 0;

        public bool Close(int index) => ++Ran > 0;

        public bool LaunchScene(int folder) => ++Ran > 0;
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
