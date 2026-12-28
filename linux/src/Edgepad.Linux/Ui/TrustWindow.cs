using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Media;
using Avalonia.Threading;
using Edgepad.Injection;
using Edgepad.Platform;

namespace Edgepad.Ui;

/// <summary>
/// The trust question, as a window: "Don't trust" is the default and Escape or closing it answers the same, and
/// "Trust" stays disabled for <see cref="TrustPrompt.TrustDelay"/> so a click already in flight cannot land on it.
/// It closes itself, as a No, when the session stops waiting. Nothing here relies on the window being on top (it
/// asks for that and may not get it, notably on Wayland): the status line and the log name the phone too.
/// </summary>
internal static class TrustWindow
{
    /// <summary>Opens the question. Call on the UI thread; the task completes when the window closes.</summary>
    public static Task<bool> Open(string address, string access, CancellationToken stillWaiting)
    {
        var answer = new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);

        // A question whose answer nobody would read must not be put on screen at all.
        if (stillWaiting.IsCancellationRequested)
        {
            answer.TrySetResult(false);
            return answer.Task;
        }

        var look = Look.Current;
        var trust = look.Button(LinuxStrings.Dialog_Trust, primary: true);
        trust.IsEnabled = false;
        var dont = look.Button(LinuxStrings.Dialog_DontTrust);
        dont.IsDefault = true;

        var body = new StackPanel { Margin = new Thickness(24), Spacing = 14 };
        // The name comes from the cache the session filled before asking; this runs on the UI thread, which must not wait on D-Bus.
        var name = PhoneName.Cached(address);
        body.Children.Add(look.Text(Say.Format(LinuxStrings.Dialog_TrustHeading, name ?? address), 18, FontWeight.Bold));
        if (name is not null)
        {
            body.Children.Add(look.Text(address, 14, dim: true));
        }

        body.Children.Add(look.Text(access, 14));
        body.Children.Add(look.Text(
            Say.Format(LinuxStrings.Dialog_TrustText, (int)TrustPrompt.DefaultTimeout.TotalSeconds),
            14,
            dim: true));
        body.Children.Add(Look.Footer(dont, trust));
        var window = look.Dialog(LinuxStrings.App_Name, 440, body);
        window.Topmost = true;

        var enable = new DispatcherTimer { Interval = TrustPrompt.TrustDelay };
        enable.Tick += (_, _) =>
        {
            enable.Stop();
            trust.IsEnabled = true;
        };
        trust.Click += (_, _) => Finish(window, answer, true);
        dont.Click += (_, _) => Finish(window, answer, false);
        window.KeyDown += (_, e) =>
        {
            if (e.Key == Key.Escape)
            {
                Finish(window, answer, false);
            }
        };
        window.Opened += (_, _) =>
        {
            window.Activate();
            dont.Focus();
            enable.Start();
        };
        // A connected phone may not press Trust itself: its input is held while the question is up.
        IDisposable? held = null;
        window.Opened += (_, _) => held = PromptGate.Shared.Open();
        window.Closed += (_, _) =>
        {
            held?.Dispose();
            enable.Stop();
            answer.TrySetResult(false);
        };
        stillWaiting.Register(() => Dispatcher.UIThread.Post(() => Finish(window, answer, false)));

        window.Show();
        return answer.Task;
    }

    private static void Finish(Window window, TaskCompletionSource<bool> answer, bool trusted)
    {
        answer.TrySetResult(trusted);
        try
        {
            window.Close();
        }
        catch (InvalidOperationException e)
        {
            // Already closed; the answer is set, and nothing may throw out of a handler.
            Log.Write($"The trust window was already closed: {e.Message}");
        }
    }
}
