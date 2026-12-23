using Edgepad.Security;
using Edgepad.Ui;

namespace Edgepad.Platform;

/// <summary>
/// The laptop's one auto-lock (FEATURE autolock): the core machine, told how each admitted phone's session ended and
/// when a phone is admitted, with <paramref name="showCountdown"/> called once a lost link starts the countdown. It
/// outlives every session, since a session ends before its countdown does.
/// </summary>
internal sealed class LinuxAutoLock(AutoLockMachine machine, Action showCountdown)
{
    private static readonly AutoLockMachine SharedMachine = new();

    // Locking is logind's: without loginctl nothing can lock, and autolock is not offered.
    private static readonly Lazy<bool> CanLock = new(() => Proc.Run("loginctl", ["--version"]) is { ExitCode: 0 });

    private readonly Lock gate = new();

    // The phone whose lost link started the countdown: only that phone, admitted again, cancels it. Under gate.
    private string? lost;

    // The address the connected phone has on a network link, by its TEXT 58, and that of the lost one. Under gate.
    private string? named;
    private string? lostNamed;

    // When the admitted phone was last used, on Environment.TickCount64.
    private volatile Func<long>? phoneUsed;

    /// <summary>The app's own, with <see cref="AutoLockOverlay"/> as the countdown.</summary>
    public static LinuxAutoLock Shared { get; } = new(SharedMachine, () => AutoLockOverlay.Show(SharedMachine));

    /// <summary>Whether this laptop can lock itself, which is when TEXT 9 names autolock.</summary>
    public static bool Available => CanLock.Value;

    /// <summary>The phone's CONTROL 15.</summary>
    public void SetEnabled(bool on) => machine.Enabled = on;

    /// <summary>A suspend is starting: the lock screen is already coming, so a link it drops starts nothing.</summary>
    public void Suspending() => machine.OnSuspend(Environment.TickCount64);

    /// <summary>
    /// A phone was admitted. The phone whose link was lost cancels its countdown. Any other phone starts with auto-lock
    /// off until its own CONTROL 15, and never cancels a countdown it did not cause; after a lock it lets the next lost
    /// link count again. Using it does cancel, by <paramref name="lastUsedMs"/>: see <see cref="PhoneUsedSince"/>.
    /// </summary>
    public void Admitted(string address, Func<long>? lastUsedMs = null)
    {
        phoneUsed = lastUsedMs;
        lock (gate)
        {
            named = null;
            if (IsLost(address) || machine.State == AutoLockState.Locked)
            {
                lost = null;
                lostNamed = null;
                machine.OnLinkBack();
            }
            else
            {
                machine.Enabled = false;
            }
        }
    }

    /// <summary>
    /// The connected phone, on Bluetooth, says what its address is on a network link. The lost phone back over another kind of
    /// link cancels its countdown; the switch stays as this phone set it.
    /// </summary>
    public void Named(string address)
    {
        lock (gate)
        {
            named = address;
            if (machine.State is AutoLockState.Counting or AutoLockState.Waiting && IsLost(address))
            {
                machine.OnMouseMoved();
            }
        }
    }

    private bool IsLost(string address) =>
        string.Equals(address, lost, StringComparison.OrdinalIgnoreCase) || string.Equals(address, lostNamed, StringComparison.OrdinalIgnoreCase);

    /// <summary>
    /// Whether the admitted phone was used after <paramref name="ms"/>. Someone is at the controls then, as with the laptop's own
    /// mouse.
    /// </summary>
    public bool PhoneUsedSince(long ms) => phoneUsed?.Invoke() > ms;

    /// <summary>The admitted phone's session ended as <paramref name="cause"/>. Never called for a refused, replaced or never-admitted one.</summary>
    public void Ended(SessionEnd cause, string address)
    {
        lock (gate)
        {
            machine.OnSessionEnded(cause, Environment.TickCount64);
            if (cause is not (SessionEnd.Lost or SessionEnd.Silent)
                || machine.State is not (AutoLockState.Counting or AutoLockState.Waiting))
            {
                return;
            }

            lost = address;
            lostNamed = named;
        }

        if (machine.State == AutoLockState.Counting)
        {
            showCountdown();
            return;
        }

        // A silent phone: the countdown waits. A timer left from an earlier wait finds a later deadline and does nothing.
        _ = Task.Delay(TimeSpan.FromMilliseconds(AutoLockMachine.SilentWaitMs + 100)).ContinueWith(
            _ =>
            {
                _ = machine.Poll(Environment.TickCount64);
                if (machine.State == AutoLockState.Counting)
                {
                    showCountdown();
                }
            },
            TaskScheduler.Default);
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
