using System.Globalization;
using System.Runtime.InteropServices;
using Windows.Foundation.Metadata;
using Windows.UI.Notifications;
using Windows.UI.Notifications.Management;

namespace Edgepad.Notify;

/// <summary>
/// Forwards this laptop's toasts to one connected phone as BLOB 5, through Windows' <see cref="UserNotificationListener"/>.
/// It reads only while the tray switch is on and the phone has sent SET NOTIFY 1; otherwise nothing runs. The listener's
/// change event needs package identity, which a portable exe has not, so the notification centre is read every
/// <see cref="PollMs"/> and only toasts that were not there the time before are sent; what was there when it started is
/// never sent. Content is held only on its way to the phone, never stored and never logged. Windows may refuse an
/// unpackaged exe altogether: that is logged once without content, and the tray then hides the switch (plan D5).
/// </summary>
internal sealed class WindowsNotificationMonitor : IDisposable
{
    private const int PollMs = 2000;
    private const string ListenerType = "Windows.UI.Notifications.Management.UserNotificationListener";

    private static int refused;

    private readonly Action<string, byte[]> send;
    private readonly Func<bool> setting;
    private readonly NotifyLimiter limiter;
    private readonly Lock gate = new();
    private CancellationTokenSource? running;
    private volatile bool phoneOn;
    private volatile bool disposed;
    private int serial;

    /// <param name="send">Sends one BLOB 5: the label, then the bytes.</param>
    /// <param name="setting">The tray switch, read before every look at the notification centre.</param>
    public WindowsNotificationMonitor(Action<string, byte[]> send, Func<bool> setting, Func<long>? clockMs = null)
    {
        this.send = send;
        this.setting = setting;
        limiter = new NotifyLimiter(clockMs ?? (() => Environment.TickCount64));
    }

    /// <summary>True once Windows refused this exe the listener. The switch is then hidden and FEATURE notify not named.</summary>
    public static bool Refused => Volatile.Read(ref refused) != 0;

    /// <summary>This Windows has the listener and has not refused it to this exe.</summary>
    public static bool Offered => !Refused && ApiInformation.IsTypePresent(ListenerType);

    /// <summary>
    /// Asks Windows for access to notifications; it prompts only the first time. UI thread. False, logged once without
    /// content, when the answer is not Allowed or this exe cannot ask at all.
    /// </summary>
    public static async Task<bool> AskAsync()
    {
        try
        {
            if (await UserNotificationListener.Current.RequestAccessAsync() == UserNotificationListenerAccessStatus.Allowed)
            {
                return true;
            }

            Refuse("Windows did not allow Edgepad to read notifications, so they are not sent to the phone");
        }
        catch (Exception e)
        {
            Refuse($"Windows would not let Edgepad read notifications, so they are not sent to the phone: {e.GetType().Name}");
        }

        return false;
    }

    /// <summary>The phone's SET NOTIFY.</summary>
    public void SetPhone(bool on)
    {
        phoneOn = on;
        Update();
    }

    public void Dispose()
    {
        disposed = true;
        phoneOn = false;
        Update();
    }

    /// <summary>Sends one notification if switch and phone both allow it and it passes the encoder and the limiter.</summary>
    internal void Deliver(string app, string title, string body)
    {
        if (disposed || !phoneOn || !setting() || NotifyMessage.Encode(app, title, body) is not { } data)
        {
            return;
        }

        bool accepted;
        lock (limiter)
        {
            accepted = limiter.TryAccept(app, title, body);
        }

        if (accepted)
        {
            send(Interlocked.Increment(ref serial).ToString(CultureInfo.InvariantCulture), data);
        }
    }

    private static void Refuse(string why)
    {
        if (Interlocked.Exchange(ref refused, 1) == 0)
        {
            Log.Write(why);
        }
    }

    private static string AppName(UserNotification notification)
    {
        try
        {
            return notification.AppInfo.DisplayInfo.DisplayName;
        }
        catch (Exception e) when (e is COMException or InvalidCastException or ArgumentException)
        {
            // Some senders have no display name Windows can give; the phone shows the title and body without one.
            return "";
        }
    }

    private void Update()
    {
        lock (gate)
        {
            var want = !disposed && phoneOn && !Refused;
            if (want && running is null)
            {
                var start = new CancellationTokenSource();
                running = start;
                _ = Task.Run(() => PollAsync(start));
            }
            else if (!want && running is { } stop)
            {
                running = null;
                stop.Cancel();
            }
        }
    }

    private async Task PollAsync(CancellationTokenSource own)
    {
        using (own)
        {
            var stop = own.Token;
            HashSet<uint>? seen = null;
            try
            {
                var listener = UserNotificationListener.Current;
                string? failed = null;
                while (true)
                {
                    try
                    {
                        // Switched off: nothing is read, and switching on again starts from what is there then.
                        if (!setting())
                        {
                            seen = null;
                        }
                        else
                        {
                            var shown = await listener.GetNotificationsAsync(NotificationKinds.Toast);
                            var now = new HashSet<uint>(shown.Count);
                            foreach (var notification in shown)
                            {
                                now.Add(notification.Id);
                                if (seen is not null && !seen.Contains(notification.Id))
                                {
                                    Forward(notification);
                                }
                            }

                            seen = now;
                        }
                    }
                    catch (Exception e) when (e is not OperationCanceledException)
                    {
                        // One bad read or toast does not end forwarding; said once while it stays the same.
                        if (failed != e.GetType().Name)
                        {
                            failed = e.GetType().Name;
                            Log.Write($"Notification forwarding failed and goes on: {failed}");
                        }
                    }

                    await Task.Delay(PollMs, stop);
                }
            }
            catch (OperationCanceledException)
            {
                // Switched off by the phone, or the session ended.
            }
            catch (Exception e)
            {
                Log.Write($"Notification forwarding stopped: {e.GetType().Name}");
            }
            finally
            {
                lock (gate)
                {
                    // A run that ended on its own leaves the next SET NOTIFY free to start a new one.
                    if (running == own)
                    {
                        running = null;
                    }
                }
            }
        }
    }

    /// <summary>The first text of the toast is its title and the rest its body, as Windows lays a generic toast out.</summary>
    private void Forward(UserNotification notification)
    {
        var texts = notification.Notification?.Visual?.GetBinding(KnownNotificationBindings.ToastGeneric)?.GetTextElements();
        if (texts is null || texts.Count == 0)
        {
            return;
        }

        Deliver(AppName(notification), texts[0].Text, string.Join(' ', texts.Skip(1).Select(text => text.Text)));
    }
}
