using Avalonia;
using Avalonia.Controls;
using Avalonia.Threading;
using Edgepad.Native;
using Edgepad.Platform;
using Edgepad.Security;

namespace Edgepad.Ui;

/// <summary>
/// The 30 s before auto-lock, shown topmost without taking focus. Cancel, a click or a key on the window, or closing it
/// cancels, and so does using a connected phone; on X11 so does any key or pointer input anywhere (XScreenSaver's idle time,
/// else the pointer and modifiers), polled at 4 Hz only while it counts.
/// Wayland shows no pointer outside this app's own windows, so there only the window itself and the phone cancel. Nothing runs
/// outside the countdown.
/// </summary>
internal static class AutoLockOverlay
{
    private static readonly TimeSpan Tick = TimeSpan.FromMilliseconds(250);

    // 1 from an accepted Show until its window has closed, so a second Show is refused at once, from any thread.
    private static int claimed;

    /// <summary>Puts the countdown up for <paramref name="machine"/>, once. From any thread.</summary>
    public static void Show(AutoLockMachine machine)
    {
        if (Interlocked.CompareExchange(ref claimed, 1, 0) == 0)
        {
            try
            {
                Dispatcher.UIThread.Post(() => Open(machine));
            }
            catch (InvalidOperationException e)
            {
                // No display (the process keeps serving without one): a countdown nobody can see cannot be cancelled, so the laptop locks now.
                Log.Write($"Could not open the auto-lock countdown, so the laptop locks now: {e.Message}");
                machine.OnMouseMoved();
                Volatile.Write(ref claimed, 0);
                _ = Task.Run(LinuxAutoLock.LockNow);
            }
        }
    }

    internal static string Message(int seconds) => Say.Format(LinuxStrings.AutoLock_Text, seconds);

    /// <summary>
    /// Whether someone used this laptop since the countdown opened <paramref name="countingMs"/> ago: any key or pointer
    /// input, by XScreenSaver's idle time; without it (<paramref name="idleMs"/> null), a moved pointer or a held button or modifier.
    /// </summary>
    internal static bool Touched(ulong? idleMs, long countingMs, bool pointerMoved) =>
        idleMs is { } idle ? idle < (ulong)Math.Max(0, countingMs) : pointerMoved;

    /// <summary>Whether a countdown would see input anywhere on this laptop: X11 only.</summary>
    internal static bool SeesInput()
    {
        var display = InputDisplay();
        if (display == 0)
        {
            return false;
        }

        X11.CloseDisplay(display);
        return true;
    }

    // The display input is read from; 0 on Wayland, or with none.
    private static nint InputDisplay() =>
        string.IsNullOrEmpty(Environment.GetEnvironmentVariable("WAYLAND_DISPLAY")) ? X11.OpenDisplay() : 0;

    private static void Open(AutoLockMachine machine)
    {
        var look = Look.Current;
        var text = look.Text(Message(machine.SecondsLeft(Environment.TickCount64)), 14);
        var cancel = look.Button(LinuxStrings.Power_Cancel, primary: true);
        cancel.IsDefault = true;
        var window = look.Dialog(LinuxStrings.AutoLock_Title, 400, new StackPanel
        {
            Margin = new Thickness(24),
            Spacing = 18,
            Children = { text, Look.Footer(cancel) },
        });
        window.Topmost = true;
        window.ShowActivated = false;

        var display = InputDisplay();
        var pointer = display != 0 ? X11.Pointer(display) : default;
        var idleSource = display != 0 && X11.IdleMs(display) is not null;
        var opened = Environment.TickCount64;

        // True once the countdown ended on its own (locked, or the phone came back); any other close is a cancel.
        var over = false;
        var timer = new DispatcherTimer { Interval = Tick };
        timer.Tick += (_, _) =>
        {
            var now = Environment.TickCount64;
            if (LinuxAutoLock.Shared.PhoneUsedSince(opened)
                || (display != 0
                    && Touched(idleSource ? X11.IdleMs(display) : null, now - opened, !idleSource && X11.Pointer(display) != pointer)))
            {
                machine.OnMouseMoved();
            }

            if (machine.Poll(now) == AutoLockVerdict.Lock)
            {
                _ = Task.Run(LinuxAutoLock.LockNow);
            }

            if (machine.State != AutoLockState.Counting)
            {
                over = true;
                window.Close();
                return;
            }

            text.Text = Message(machine.SecondsLeft(now));
        };
        cancel.Click += (_, _) => window.Close();
        window.PointerPressed += (_, _) => window.Close();
        window.KeyDown += (_, _) => window.Close();
        window.Closed += (_, _) =>
        {
            timer.Stop();
            if (display != 0)
            {
                X11.CloseDisplay(display);
            }

            Volatile.Write(ref claimed, 0);
            if (!over)
            {
                machine.OnMouseMoved();
            }
            else if (machine.State == AutoLockState.Counting)
            {
                // Another phone's link was lost while this window closed, and its Show was refused: it gets its own.
                Show(machine);
            }
        };

        try
        {
            window.Show();
        }
        catch (Exception e)
        {
            // A countdown nobody can see cannot be cancelled either, so the laptop locks now rather than never.
            Log.Write($"Could not open the auto-lock countdown, so the laptop locks now: {e.Message}");
            timer.Stop();
            if (display != 0)
            {
                X11.CloseDisplay(display);
            }

            machine.OnMouseMoved();
            Volatile.Write(ref claimed, 0);
            _ = Task.Run(LinuxAutoLock.LockNow);
            return;
        }

        timer.Start();
    }
}
