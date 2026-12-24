using Edgepad.Native;
using Edgepad.Security;
using Edgepad.Ui;

namespace Edgepad.Platform;

/// <summary>
/// The laptop's one auto-lock (FEATURE autolock): the core machine, told how each admitted phone's session ended and
/// when a phone is admitted, with <paramref name="showCountdown"/> called once a lost link starts the countdown. It
/// outlives every session, since a session ends before its countdown does. <paramref name="seesInput"/> says whether
/// this laptop's input can be seen during a countdown.
/// </summary>
internal sealed class LinuxAutoLock(AutoLockMachine machine, Action showCountdown, Func<bool>? seesInput = null)
{
    // logind's LockedHint, which the desktop's locker sets: nothing counts on a screen already locked.
    private volatile bool screenLocked;

    private static readonly AutoLockMachine SharedMachine = new(Libc.AsleepMs);

    // Locking is logind's: without loginctl nothing can lock, and autolock is not offered.
    private static readonly Lazy<bool> CanLock = new(() => Proc.Run("loginctl", ["--version"]) is { ExitCode: 0 });

    // When the admitted phone was last used, on Environment.TickCount64.
    private volatile Func<long>? phoneUsed;

    /// <summary>The app's own, with <see cref="AutoLockOverlay"/> as the countdown.</summary>
    public static LinuxAutoLock Shared { get; } = new(SharedMachine, () => AutoLockOverlay.Show(SharedMachine), AutoLockOverlay.SeesInput);

    /// <summary>Whether this laptop can lock itself, which is when TEXT 9 names autolock.</summary>
    public static bool Available => CanLock.Value;

    /// <summary>The phone's CONTROL 15.</summary>
    public void SetEnabled(bool on) => machine.SetEnabled(on);

    /// <summary>A suspend is starting: a countdown goes back to a wait, and a link it drops starts nothing.</summary>
    public void Suspending() => machine.OnSuspend(Environment.TickCount64);

    /// <summary>See <see cref="AutoLockMachine.AroundSleep"/>.</summary>
    public bool AroundSleep() => machine.AroundSleep(Environment.TickCount64);

    /// <summary>
    /// A phone was admitted: see <see cref="AutoLockMachine.Admitted"/>. Using it cancels a countdown, by
    /// <paramref name="lastUsedMs"/>: see <see cref="PhoneUsedSince"/>.
    /// </summary>
    public void Admitted(string address, Func<long>? lastUsedMs = null)
    {
        phoneUsed = lastUsedMs;
        machine.Admitted(address);
    }

    /// <summary>The connected phone's address on a network link: see <see cref="AutoLockMachine.Named"/>.</summary>
    public void Named(string address) => machine.Named(address);

    /// <summary>
    /// Whether the admitted phone was used after <paramref name="ms"/>. Someone is at the controls then, as with the laptop's own
    /// mouse.
    /// </summary>
    public bool PhoneUsedSince(long ms) => phoneUsed?.Invoke() > ms;

    /// <summary>The admitted phone's session ended as <paramref name="cause"/>. Never called for a refused, replaced or never-admitted one.</summary>
    public void Ended(SessionEnd cause, string address)
    {
        // The countdown of a silent phone is shown when its wait, which the machine keeps, runs out.
        machine.WaitOver = OnWaitOver;
        machine.SeesInput = seesInput?.Invoke() ?? true;
        if (!screenLocked && machine.OnSessionEnded(cause, Environment.TickCount64, address) && machine.State == AutoLockState.Counting)
        {
            showCountdown();
        }
    }

    /// <summary>The screen was locked or unlocked: either ends a wait or a countdown.</summary>
    public void ScreenLocked(bool locked)
    {
        screenLocked = locked;
        machine.Cancel();
    }

    private void OnWaitOver()
    {
        if (screenLocked)
        {
            machine.Cancel();
            return;
        }

        showCountdown();
    }

    /// <summary>Locks this session's screen through logind; the desktop's own locker answers. Off the UI thread.</summary>
    public static void LockNow()
    {
        if (Proc.Run("loginctl", ["lock-session"]) is not { ExitCode: 0 })
        {
            Log.Write("Auto-lock could not lock this laptop: loginctl lock-session failed");
        }
    }
}
