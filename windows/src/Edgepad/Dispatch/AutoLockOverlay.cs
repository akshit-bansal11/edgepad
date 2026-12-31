using System.Globalization;
using System.Runtime.InteropServices;
using System.Text;
using Edgepad.Injection;
using Edgepad.Security;
using Edgepad.Ui;
using Microsoft.Win32;

namespace Edgepad.Dispatch;

/// <summary>
/// Locks this laptop when the phone's link is lost without a GOODBYE, if the phone switched it on (CONTROL 15). One for the
/// app, owned by the session host: a session ends before its countdown does. The countdown shows in
/// <see cref="AutoLockOverlay"/>, whose 4 Hz tick is the only thing that runs, and only while counting.
/// </summary>
internal sealed class AutoLock : IDisposable
{
    private readonly AutoLockMachine machine = new(ShutdownCountdown.AsleepMs);
    private readonly Lock gate = new();

    // Under gate: an overlay thread is up.
    private bool showing;

    // Windows' own lock screen is up, so a lost link starts nothing.
    private volatile bool screenLocked;

    public AutoLock()
    {
        machine.WaitOver = OnWaitOver;
        SystemEvents.PowerModeChanged += OnPower;
        SystemEvents.SessionSwitch += OnSwitch;
    }

    private static long Now => Environment.TickCount64;

    /// <summary>The connected phone's CONTROL 15.</summary>
    public void SetEnabled(bool on) => machine.SetEnabled(on);

    /// <summary>A phone was admitted: see <see cref="AutoLockMachine.Admitted"/>.</summary>
    public void Admitted(string address) => machine.Admitted(address);

    /// <summary>The connected phone's address on a network link: see <see cref="AutoLockMachine.Named"/>.</summary>
    public void Named(string address) => machine.Named(address);

    /// <summary>See <see cref="AutoLockMachine.AroundSleep"/>.</summary>
    public bool AroundSleep() => machine.AroundSleep(Now);

    /// <summary>A session ended; only a lost or silent one with the switch on starts anything.</summary>
    public void Ended(string address, SessionEnd cause)
    {
        if (screenLocked || !machine.OnSessionEnded(cause, Now, address))
        {
            return;
        }

        if (machine.State == AutoLockState.Counting)
        {
            Log.Write("Auto-lock: the phone's link was lost, locking in 30 s unless cancelled");
            ShowIfCounting();
        }
        else if (machine.State == AutoLockState.Waiting)
        {
            Log.Write("Auto-lock: the phone went quiet, or its link dropped around a sleep; the countdown starts in 60 s unless it is heard again");
        }
    }

    // The wait over a silent phone ran out and the countdown has started.
    private void OnWaitOver()
    {
        if (screenLocked)
        {
            machine.Cancel();
            return;
        }

        ShowIfCounting();
    }

    /// <summary>
    /// The overlay's tick: <paramref name="input"/> is mouse or keyboard input on this laptop (or Cancel), <paramref name="slept"/>
    /// a sleep the tick noticed before the power event arrived. The seconds left to show, or null to close.
    /// </summary>
    internal int? Tick(bool input, bool slept)
    {
        var now = Now;
        if (slept)
        {
            machine.OnSuspend(now);
        }

        if (input)
        {
            machine.OnMouseMoved();
        }

        if (machine.Poll(now) == AutoLockVerdict.Lock)
        {
            Log.Write(NativeMethods.LockWorkStation() ? "Auto-lock: locked this laptop" : $"Auto-lock: Windows did not lock (error {Marshal.GetLastPInvokeError()})");
            return null;
        }

        return machine.State == AutoLockState.Counting ? machine.SecondsLeft(now) : null;
    }

    public void Dispose()
    {
        SystemEvents.PowerModeChanged -= OnPower;
        SystemEvents.SessionSwitch -= OnSwitch;
        machine.Enabled = false;
        machine.Cancel();
    }

    // On its own STA thread, as the power countdown is, because the caller is a session's thread.
    private void ShowIfCounting()
    {
        lock (gate)
        {
            if (showing || machine.State != AutoLockState.Counting)
            {
                return;
            }

            showing = true;
        }

        var thread = new Thread(RunOverlay) { IsBackground = true, Name = "Edgepad auto-lock" };
        thread.SetApartmentState(ApartmentState.STA);
        thread.Start();
    }

    private void RunOverlay()
    {
        try
        {
            AutoLockOverlay.Run(this);
        }
        finally
        {
            lock (gate)
            {
                showing = false;
            }

            // A countdown that started while this overlay was closing gets one of its own.
            ShowIfCounting();
        }
    }

    // A sleep or a wake takes a countdown back to a full wait, and a link lost just after one starts nothing.
    private void OnPower(object? sender, PowerModeChangedEventArgs e)
    {
        if (e.Mode is PowerModes.Suspend or PowerModes.Resume)
        {
            machine.OnSuspend(Now);
        }
    }

    private void OnSwitch(object? sender, SessionSwitchEventArgs e)
    {
        if (e.Reason == SessionSwitchReason.SessionLock)
        {
            screenLocked = true;
            machine.Cancel();
        }
        else if (e.Reason == SessionSwitchReason.SessionUnlock)
        {
            // The owner is here: a wait started while this laptop slept ends.
            screenLocked = false;
            machine.Cancel();
        }
    }
}

/// <summary>
/// The seconds before an auto-lock, with Cancel. Topmost in the bottom-right corner, shown without taking the foreground
/// or the keyboard from what the owner is doing, and with no animation. Any mouse or keyboard input on this laptop cancels
/// it, as Cancel does.
/// </summary>
internal sealed partial class AutoLockOverlay : TopmostForm
{
    private const int WsExToolWindow = 0x00000080;
    private const int WsExNoActivate = 0x08000000;
    private static readonly CompositeFormat Format = CompositeFormat.Parse(Strings.AutoLock_Text);

    private readonly AutoLock owner;
    private readonly Palette palette = Palette.Current;
    private readonly Label text = new() { AutoSize = true };
    private readonly FlatButton cancel;
    private readonly System.Windows.Forms.Timer clock = new() { Interval = 250 };
    private readonly uint firstInput = LastInput();
    private long lastTick = Environment.TickCount64;
    private long lastAwake = ShutdownCountdown.AwakeMs();
    private bool cancelled;

    private AutoLockOverlay(AutoLock owner)
    {
        this.owner = owner;
        BackColor = palette.Card;
        cancel = new FlatButton(Strings.Power_Cancel, ButtonKind.Outline, palette);
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedToolWindow;
        ControlBox = false;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.Manual;
        AutoSize = true;
        AutoSizeMode = AutoSizeMode.GrowAndShrink;
        AccessibleRole = AccessibleRole.Alert;
        Controls.Add(text);
        Controls.Add(cancel);
        cancel.Click += (_, _) =>
        {
            cancelled = true;
            Step();
        };
        ShowSeconds((int)(AutoLockMachine.CountdownMs / 1000));
        Relayout();
        clock.Tick += (_, _) => Step();
        clock.Start();
    }

    protected override CreateParams CreateParams
    {
        get
        {
            var parameters = base.CreateParams;
            parameters.ExStyle |= WsExNoActivate | WsExToolWindow;
            return parameters;
        }
    }

    public static void Run(AutoLock owner)
    {
        using var form = new AutoLockOverlay(owner);
        Application.Run(form);
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        Theme.DarkTitleBar(Handle, palette.IsDark);
        Relayout();
    }

    protected override void OnLoad(EventArgs e)
    {
        base.OnLoad(e);

        // The primary screen's work area: above the taskbar, in the bottom-right corner, as the transfer card.
        var work = Screen.PrimaryScreen?.WorkingArea ?? SystemInformation.WorkingArea;
        Location = new Point(work.Right - Width - S(16), work.Bottom - Height - S(16));
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        clock.Dispose();
        base.OnFormClosed(e);
    }

    [LibraryImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool GetLastInputInfo(ref LastInputInfo info);

    /// <summary>When this laptop last had mouse or keyboard input, in ticks; zero when Windows cannot say.</summary>
    private static uint LastInput()
    {
        var info = new LastInputInfo { Size = (uint)Marshal.SizeOf<LastInputInfo>() };
        return GetLastInputInfo(ref info) ? info.Time : 0;
    }

    private void ShowSeconds(int seconds) =>
        text.Text = string.Format(CultureInfo.CurrentCulture, Format, seconds);

    private void Relayout()
    {
        text.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        text.ForeColor = palette.Ink;
        text.BackColor = palette.Card;
        cancel.Size = new Size(cancel.FitWidth(DeviceDpi), S(36));
        text.MaximumSize = new Size(S(320), 0);
        text.Location = new Point(S(16), S(16));
        cancel.Location = new Point(S(16), text.Bottom + S(12));
        Padding = new Padding(0, 0, S(16), S(16));
    }

    private int S(int value) => Theme.Scale(value, DeviceDpi);

    private void Step()
    {
        // The tick clock counts through sleep and the awake clock does not: a gap between them since the last tick was a sleep.
        var nowTick = Environment.TickCount64;
        var nowAwake = ShutdownCountdown.AwakeMs();
        var slept = ShutdownCountdown.Slept(nowTick - lastTick, nowAwake - lastAwake);
        lastTick = nowTick;
        lastAwake = nowAwake;

        if (owner.Tick(cancelled || LastInput() != firstInput, slept) is { } left)
        {
            ShowSeconds(left);
            return;
        }

        clock.Stop();
        Close();
    }

    /// <summary>LASTINPUTINFO.</summary>
    [StructLayout(LayoutKind.Sequential)]
    private struct LastInputInfo
    {
        public uint Size;
        public uint Time;
    }
}
