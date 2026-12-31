using System.Drawing;

namespace Edgepad.Streaming;

/// <summary>Whether the bar saying who is watching is really in front of the owner.</summary>
internal readonly record struct BarState(bool Created, bool Visible, bool Iconic, bool Cloaked, bool OnShownScreen)
{
    public bool Shown => Created && Visible && !Iconic && !Cloaked && OnShownScreen;
}

/// <summary>The monitor a capture was made for: another name or other bounds is another picture.</summary>
internal readonly record struct CapturedScreen(string Device, Rectangle Bounds);

internal static class ViewGate
{
    /// <summary>Whether a picture of the screen may leave this laptop now. Asked before every frame.</summary>
    public static bool MayLeave(bool stopped, bool replaced, LockState state, CapturedScreen? screen, bool told) =>
        !stopped && !replaced && state == LockState.Open && screen is not null && told;

    /// <summary>
    /// For the second screen besides: whether <paramref name="screen"/> is still what the phone is to see. With a monitor
    /// of ours it is that monitor by its device name, where it lies now, and nothing once it is gone: in Phone only it
    /// takes the place the laptop's screen had. Without one only Duplicate has a picture, the laptop's own.
    /// </summary>
    public static bool SecondScreenShows(SecondScreenMode mode, bool hasMonitor, (string Device, Rectangle Bounds)? live, CapturedScreen screen) =>
        mode != SecondScreenMode.LaptopOnly
        && (hasMonitor ? live == (screen.Device, screen.Bounds) : mode == SecondScreenMode.Duplicate);

    /// <summary>The same for a laptop that only tells locked from not, and has no card to hide.</summary>
    public static bool MayLeave(bool stopped, bool replaced, bool locked, CapturedScreen? screen, BarState bar) =>
        MayLeave(stopped, replaced, locked ? LockState.Locked : LockState.Open, screen, bar.Shown);
}

/// <summary>
/// An accumulating deadline: a loop woken on coarse timer ticks still averages one picture a period, and a pause does not
/// earn a burst. The system timer's resolution is left alone.
/// </summary>
internal sealed class FramePacer(double periodMs)
{
    private double next;

    public bool Due(double nowMs) => nowMs >= next;

    public void Took(double nowMs) => next = nowMs - next > periodMs ? nowMs + periodMs : next + periodMs;
}

/// <summary>The time spent waiting on an encoder that gives nothing; past the limit it is taken as hung.</summary>
internal sealed class Stall(TimeSpan limit)
{
    private TimeSpan waited;

    public void Progressed() => waited = TimeSpan.Zero;

    public void Waited(TimeSpan time)
    {
        waited += time;
        if (waited >= limit)
        {
            throw new TimeoutException($"The video encoder gave nothing for {limit.TotalSeconds:F0} s");
        }
    }
}
