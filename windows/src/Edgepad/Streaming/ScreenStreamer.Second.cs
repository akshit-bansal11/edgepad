using Edgepad.Protocol;
using Edgepad.SecondScreen;
using Edgepad.Ui;

namespace Edgepad.Streaming;

/// <summary>
/// What a view of the second screen (stream 5) does beside one of the laptop's own: <see cref="Second"/> makes it one.
/// Which monitor is shown follows the mode, the phone is told the mode, and the bar may stand on any screen that is on.
/// </summary>
internal sealed partial class ScreenStreamer
{
    private const int RateWaitMs = 500;

    private readonly TaskCompletionSource rated = new();
    private volatile SecondScreenSession? view;
    private volatile int askedRate;

    // The sending thread's.
    private Task started = Task.CompletedTask;
    private (byte Mode, byte Flags)? toldMode;

    /// <summary>
    /// For stream 5: opens the second screen at the phone's size and rate; no session while the driver is missing, and
    /// the laptop's own screen is shown. Null for stream 1.
    /// </summary>
    public Func<int, int, int, (SecondScreenSession? View, Task Started)>? Second { get; init; }

    private void StartSecond(CancellationToken cancel)
    {
        if (Second is null)
        {
            return;
        }

        // RATE follows REQUEST at once; a phone that sends none gets the default.
        rated.Task.Wait(RateWaitMs, cancel);
        (var session, started) = Second(maxWidth, maxHeight, askedRate);
        view = session;
    }

    // Over once the rules have ended it: silence, sleep, sign-out or a refusal of the driver.
    private bool SecondOver => view is { } session && started.IsCompleted && session.State.Phase == SecondScreenPhase.Off;

    private bool LaptopOnly => view?.State.Mode == SecondScreenMode.LaptopOnly;

    // The monitor whose picture the phone is to get now; null while there is none.
    private Screen? Shown()
    {
        if (Second is null || view is not { } session)
        {
            return Screen.PrimaryScreen;
        }

        var mode = session.State.Mode;
        if (mode == SecondScreenMode.LaptopOnly)
        {
            return null;
        }

        if (session.Bounds is { } bounds)
        {
            return Screen.AllScreens.FirstOrDefault(screen => screen.Bounds == bounds);
        }

        return mode == SecondScreenMode.Duplicate ? Screen.PrimaryScreen : null;
    }

    private void TellMode(bool configured)
    {
        if (Second is null || (!configured && !LaptopOnly))
        {
            return;
        }

        (byte Mode, byte Flags) now = view is { } session
            ? ((byte)session.State.Mode, session.State.Phase == SecondScreenPhase.Trial ? MediaWire.ModeAwaitingKeep : (byte)0)
            : ((byte)SecondScreenMode.Duplicate, MediaWire.ModeNoDriver);
        if (now != toldMode)
        {
            toldMode = now;
            SendRecord(MediaType.Mode, [now.Mode, now.Flags]);
        }
    }

    // The view's end: a monitor the phone switched off, or the owner stopped, is not kept waiting.
    private void EndSecond(bool replacedByAnother, bool stoppedByOwner)
    {
        if (view is { } session && !replacedByAnother && (stoppedByOwner || session.State.Mode == SecondScreenMode.LaptopOnly))
        {
            _ = session.End();
        }
    }

    // On the captured screen; for the second screen on any screen that is on, as the captured one may be the phone's alone.
    private bool BarShown(ViewingBar bar, CapturedScreen screen) => Second is null
        ? ViewingBar.Probe(bar.Window, screen.Bounds).Shown
        : Screen.AllScreens.Any(each => ViewingBar.Probe(bar.Window, each.Bounds).Shown);
}
