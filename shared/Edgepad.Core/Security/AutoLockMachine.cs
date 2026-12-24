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

    /// <summary>
    /// The phone only went quiet and this laptop ended the session: maybe lost, maybe lying idle with its screen off, so the
    /// countdown waits <see cref="AutoLockMachine.SilentWaitMs"/> before it starts.
    /// </summary>
    Silent,
}

internal enum AutoLockState
{
    Idle,
    Counting,
    Locked,

    /// <summary>A silent phone, given time to be heard again before the countdown.</summary>
    Waiting,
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

    /// <summary>With the 30 s of silence before it and <see cref="CountdownMs"/> after it, 2 minutes from the last word to the lock.</summary>
    public const long SilentWaitMs = 60_000;

    /// <summary>A link lost this soon after a suspend or wake is given the wait first: the owner may be waking the laptop.</summary>
    public const long SuspendWindowMs = 60_000;

    private readonly Lock gate = new();
    private long deadline;
    private long? suspendedAt;

    // The connected phone and the address it has on a network link, by its TEXT 58; the phones that switched auto-lock on,
    // so one reconnecting keeps it until its CONTROL says otherwise; the two addresses one phone goes by; and the lost
    // phones a wait or a countdown is running for, all of which must come back to end it.
    private readonly HashSet<string> on = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, string> alias = new(StringComparer.OrdinalIgnoreCase);
    private readonly List<(string Address, string? Named)> lost = [];
    private string? current;
    private string? networkAddress;

    // The connected phone has sent its CONTROL 15 since it was admitted.
    private bool said;

    private readonly Func<long> clock;

    // The one timer of a wait: armed on entering Waiting and again after a sleep, cancelled on leaving it. It only starts the countdown, so it can
    // neither lock nor swallow the lock: that verdict is Poll's alone, which the countdown's own tick calls.
    private readonly Func<TimeSpan, Action, Action> after;
    private Action? cancelWait;

    // Milliseconds this laptop has spent asleep, from any starting point: what a monotonic clock that runs through a sleep
    // gains on one that stops, never the wall clock, which is set and synced. Null when the clocks cannot be read, which
    // counts as no sleep, so the lock still happens.
    private readonly Func<long?> asleep;
    private long? asleepAtWait;

    // How long this laptop had spent asleep when a suspend or wake was last taken in.
    private long? asleepSeen;

    public AutoLockMachine(Func<long?> asleep, Func<long>? clock = null, Func<TimeSpan, Action, Action>? after = null)
    {
        this.asleep = asleep;
        this.clock = clock ?? (() => Environment.TickCount64);
        this.after = after ?? OnTimer;
        asleepSeen = asleep();
    }

    /// <summary>A wait over a silent phone ran out and the countdown has started: show it. Raised on the timer's thread.</summary>
    public Action? WaitOver { get; set; }

    private static Action OnTimer(TimeSpan wait, Action run)
    {
        var timer = new Timer(
            _ =>
            {
                // An exception on a timer thread ends the process.
                try
                {
                    run();
                }
                catch (Exception e)
                {
                    Log.Write($"The wait before auto-lock failed: {e}");
                }
            },
            null,
            wait,
            Timeout.InfiniteTimeSpan);
        return timer.Dispose;
    }

    private void Arm(long waitMs)
    {
        cancelWait?.Invoke();
        cancelWait = after(TimeSpan.FromMilliseconds(waitMs), Elapsed);
    }

    private void Disarm()
    {
        cancelWait?.Invoke();
        cancelWait = null;
    }

    // Waiting to Counting, or a fresh wait after a sleep.
    private void Elapsed()
    {
        lock (gate)
        {
            if (State != AutoLockState.Waiting)
            {
                return;
            }

            // The laptop slept during the wait, so the time left over is stale: a full wait starts again from the wake.
            // Giving up instead would let the laptop wake unlocked, with the phone gone, and stay that way.
            var slept = asleep();
            if (slept - asleepAtWait >= 5_000)
            {
                asleepAtWait = slept;
                deadline = clock() + SilentWaitMs;
                Arm(SilentWaitMs);
                return;
            }

            // A timer can run a little ahead of the clock; giving up here would leave the laptop unlocked for good.
            var now = clock();
            if (now < deadline)
            {
                Arm(deadline - now);
                return;
            }

            Disarm();
            deadline = now + CountdownMs;
            State = AutoLockState.Counting;
        }

        WaitOver?.Invoke();
    }

    private enum Trigger
    {
        Silent,
        Lost,
        Cancel,
        Admitted,
        Tick,
    }

    public AutoLockState State { get; private set; }

    /// <summary>Whether the connected phone has auto-lock on.</summary>
    public bool Enabled { get; set; }

    /// <summary>The connected phone's CONTROL 15.</summary>
    public void SetEnabled(bool value)
    {
        lock (gate)
        {
            Enabled = value;
            said = true;
            foreach (var address in new[] { current, networkAddress, current is null ? null : alias.GetValueOrDefault(current) })
            {
                if (address is null)
                {
                    continue;
                }

                if (value)
                {
                    on.Add(address);
                }
                else
                {
                    on.Remove(address);
                }
            }
        }
    }

    /// <summary>
    /// Whether this laptop's own input can be seen during a countdown, to cancel it. Without that, a link lost just after a
    /// suspend or wake starts nothing.
    /// </summary>
    public bool SeesInput { get; set; } = true;

    /// <summary>
    /// Only <see cref="SessionEnd.Lost"/> and <see cref="SessionEnd.Silent"/>, with <see cref="Enabled"/> on, start anything:
    /// the countdown for a lost link, the wait before it for a silent one or for either just after a suspend or wake. True
    /// when <paramref name="address"/> is now one of the lost phones a wait or a countdown is running for.
    /// </summary>
    public bool OnSessionEnded(SessionEnd cause, long nowMs, string address = "")
    {
        lock (gate)
        {
            var suspended = suspendedAt is { } at && nowMs - at < SuspendWindowMs;
            if (cause is not (SessionEnd.Lost or SessionEnd.Silent) || !Enabled || (suspended && !SeesInput))
            {
                return false;
            }

            Step(cause == SessionEnd.Lost && !suspended ? Trigger.Lost : Trigger.Silent, nowMs);
            if (State is not (AutoLockState.Waiting or AutoLockState.Counting))
            {
                return false;
            }

            lost.Add((address, networkAddress ?? alias.GetValueOrDefault(address)));
            return true;
        }
    }

    /// <summary>
    /// A phone's session was admitted. A lost phone coming back ends its wait or countdown; another leaves it running.
    /// Either ends Locked. Auto-lock is on for it only if it had switched it on itself.
    /// </summary>
    public void Admitted(string address)
    {
        lock (gate)
        {
            current = address;
            networkAddress = null;
            said = false;
            Enabled = on.Contains(address);
            if (State == AutoLockState.Locked)
            {
                Step(Trigger.Admitted, 0);
            }
            else
            {
                Back(address);
            }
        }
    }

    /// <summary>
    /// The connected phone, on Bluetooth, says what its address is on a network link. A lost phone back over another kind of
    /// link ends its wait or countdown.
    /// </summary>
    public void Named(string address)
    {
        lock (gate)
        {
            networkAddress = address;
            if (current is not null)
            {
                alias[current] = address;
                alias[address] = current;
                if (!said && on.Contains(address))
                {
                    Enabled = true;
                }

                if (Enabled)
                {
                    on.Add(current);
                }
            }

            if (Enabled)
            {
                on.Add(address);
            }

            Back(address);
        }
    }

    // The phone at this address is here again. The wait or the countdown ends once no lost phone is left.
    private void Back(string address)
    {
        var found = lost.RemoveAll(phone =>
            string.Equals(address, phone.Address, StringComparison.OrdinalIgnoreCase)
            || string.Equals(address, phone.Named, StringComparison.OrdinalIgnoreCase));
        if (found > 0 && lost.Count == 0)
        {
            Step(Trigger.Cancel, 0);
        }
    }

    /// <summary>Input on this laptop: cancels only a countdown, which is on screen. A wait shows nothing, so input leaves it.</summary>
    public void OnMouseMoved()
    {
        lock (gate)
        {
            if (State == AutoLockState.Counting)
            {
                Step(Trigger.Cancel, 0);
            }
        }
    }

    /// <summary>Ends a wait or a countdown: the lost phone is back, this laptop is already locked, or the app is exiting.</summary>
    public void Cancel()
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
            // A wait goes on: its timer sees the sleep and starts it again. A countdown goes back to a full wait, so the
            // laptop never wakes unlocked with nothing left to lock it.
            suspendedAt = nowMs;
            asleepSeen = asleep();
            if (State == AutoLockState.Counting)
            {
                Wait(nowMs);
            }
        }
    }

    /// <summary>
    /// Whether a suspend or wake is at most <see cref="SuspendWindowMs"/> old: a network that goes down then is the sleep's
    /// doing, not the owner's. A sleep the clocks show but no event has told of yet counts as a wake now.
    /// </summary>
    public bool AroundSleep(long nowMs)
    {
        lock (gate)
        {
            var slept = asleep();
            if (slept - asleepSeen >= 5_000)
            {
                asleepSeen = slept;
                suspendedAt = nowMs;
            }

            return suspendedAt is { } at && nowMs - at < SuspendWindowMs;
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

    private void Wait(long nowMs)
    {
        deadline = nowMs + SilentWaitMs;
        State = AutoLockState.Waiting;
        asleepAtWait = asleep();
        Arm(SilentWaitMs);
    }

    /// <summary>Every transition. A trigger not listed for the current state is rejected and changes nothing.</summary>
    private AutoLockVerdict Step(Trigger trigger, long nowMs)
    {
        switch (State, trigger)
        {
            // From Locked too: the owner may have unlocked without the lost phone while another stayed connected.
            case (AutoLockState.Idle or AutoLockState.Locked, Trigger.Silent):
                Wait(nowMs);
                return AutoLockVerdict.None;
            case (AutoLockState.Idle or AutoLockState.Waiting or AutoLockState.Locked, Trigger.Lost):
                Disarm();
                deadline = nowMs + CountdownMs;
                State = AutoLockState.Counting;
                return AutoLockVerdict.None;
            case (AutoLockState.Counting or AutoLockState.Waiting, Trigger.Cancel or Trigger.Admitted):
            case (AutoLockState.Locked, Trigger.Admitted):
                Disarm();
                lost.Clear();
                State = AutoLockState.Idle;
                return AutoLockVerdict.None;
            case (AutoLockState.Counting, Trigger.Tick) when nowMs >= deadline:
                lost.Clear();
                State = AutoLockState.Locked;
                return AutoLockVerdict.Lock;
            default:
                return AutoLockVerdict.None;
        }
    }
}
