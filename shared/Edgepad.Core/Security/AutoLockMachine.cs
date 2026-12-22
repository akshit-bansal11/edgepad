namespace Edgepad.Security;

/// <summary>How an admitted phone's session ended, as the session saw it.</summary>
internal enum SessionEnd
{
    /// <summary>The phone sent GOODBYE first: the user disconnected or the app is exiting.</summary>
    Goodbye,

    /// <summary>The link dropped with no GOODBYE: out of range, cable pulled, phone killed.</summary>
    Lost,

    /// <summary>Trust or the PIN was refused.</summary>
    Refused,

    /// <summary>A second phone took the link over.</summary>
    Replaced,

    /// <summary>The handshake never completed.</summary>
    NoHandshake,
}

internal enum AutoLockState
{
    Idle,
    Counting,
    Locked,
}

internal enum AutoLockVerdict
{
    None,
    Lock,
}

/// <summary>
/// Whether to lock the laptop after its phone's link is lost. Laptop-level, never per session: a session ends before the
/// countdown does. Pure: every call is handed the time, in milliseconds on one monotonic clock, so a test drives it by hand.
/// Safe to call from the session thread and the overlay's thread at once.
/// </summary>
internal sealed class AutoLockMachine
{
    public const long CountdownMs = 30_000;

    /// <summary>A suspend this recent means the OS lock screen is already coming, so a lost link starts nothing.</summary>
    public const long SuspendWindowMs = 60_000;

    private readonly Lock gate = new();
    private long deadline;
    private long? suspendedAt;

    private enum Trigger
    {
        Lost,
        Cancel,
        Admitted,
        Tick,
    }

    public AutoLockState State { get; private set; }

    /// <summary>The phone's CONTROL 15. Cleared on every admitted session, so a phone that never sends it never inherits another's.</summary>
    public bool Enabled { get; set; }

    /// <summary>Only <see cref="SessionEnd.Lost"/>, with <see cref="Enabled"/> on and no suspend in the last minute, starts the countdown.</summary>
    public void OnSessionEnded(SessionEnd cause, long nowMs)
    {
        lock (gate)
        {
            var suspended = suspendedAt is { } at && nowMs - at < SuspendWindowMs;
            if (cause == SessionEnd.Lost && Enabled && !suspended)
            {
                Step(Trigger.Lost, nowMs);
            }
        }
    }

    /// <summary>A phone's session was admitted: the caller checks it is the same phone. Cancels a countdown, and ends Locked.</summary>
    public void OnLinkBack()
    {
        lock (gate)
        {
            Enabled = false;
            Step(Trigger.Admitted, 0);
        }
    }

    public void OnMouseMoved()
    {
        lock (gate)
        {
            Step(Trigger.Cancel, 0);
        }
    }

    public void OnSuspend(long nowMs)
    {
        lock (gate)
        {
            suspendedAt = nowMs;
        }
    }

    /// <summary><see cref="AutoLockVerdict.Lock"/> exactly once, when the countdown reaches zero.</summary>
    public AutoLockVerdict Poll(long nowMs)
    {
        lock (gate)
        {
            return Step(Trigger.Tick, nowMs);
        }
    }

    /// <summary>Whole seconds left, rounded up; zero unless counting.</summary>
    public int SecondsLeft(long nowMs)
    {
        lock (gate)
        {
            return State == AutoLockState.Counting ? (int)Math.Max(0, (deadline - nowMs + 999) / 1000) : 0;
        }
    }

    /// <summary>Every transition. A trigger not listed for the current state is rejected and changes nothing.</summary>
    private AutoLockVerdict Step(Trigger trigger, long nowMs)
    {
        switch (State, trigger)
        {
            case (AutoLockState.Idle, Trigger.Lost):
                deadline = nowMs + CountdownMs;
                State = AutoLockState.Counting;
                return AutoLockVerdict.None;
            case (AutoLockState.Counting, Trigger.Cancel or Trigger.Admitted):
            case (AutoLockState.Locked, Trigger.Admitted):
                State = AutoLockState.Idle;
                return AutoLockVerdict.None;
            case (AutoLockState.Counting, Trigger.Tick) when nowMs >= deadline:
                State = AutoLockState.Locked;
                return AutoLockVerdict.Lock;
            default:
                return AutoLockVerdict.None;
        }
    }
}
