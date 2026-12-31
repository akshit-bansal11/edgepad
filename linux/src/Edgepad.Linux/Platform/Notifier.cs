using System.Collections.Concurrent;
using Edgepad.Notify;
using Edgepad.Ui;
using Tmds.DBus.Protocol;

namespace Edgepad.Platform;

/// <summary>
/// One desktop notification (<c>org.freedesktop.Notifications.Notify</c>), for the moments a window or a tray menu may
/// not be seen: a question waiting, input that cannot work, an update. Sent from the thread pool, because a D-Bus call
/// may wait for its deadline; a desktop with no notification service loses it, and the log still has the line.
/// </summary>
internal static class Notifier
{
    private const string Service = "org.freedesktop.Notifications";
    private const string DefaultAction = "default";
    private const string ReplyAction = "reply";
    private const string AppName = "Edgepad";

    /// <summary>The icon every notification Edgepad posts carries; the monitor knows its own by it.</summary>
    internal const string OwnIcon = "edgepad";

    private static readonly Bus Session = Bus.OnSession();

    // The one action to act on, by notification id, until it is invoked or the notification is closed.
    private static readonly ConcurrentDictionary<uint, (string Key, Action Run)> Clicks = new();
    private static int watching;

    public static void Send(string summary, string body) =>
        ThreadPool.QueueUserWorkItem(_ => Session.Call(c => Build(c, AppName, summary, body, null)));

    /// <summary>The same, waiting for the call: for a process about to exit, whose pool threads would die with it.</summary>
    public static void SendNow(string summary, string body) => Session.Call(c => Build(c, AppName, summary, body, null));

    /// <summary>
    /// A notification whose click (the default action) runs <paramref name="onClick"/> once, on a thread the bus
    /// connection owns. A desktop that shows no actions just never calls it.
    /// </summary>
    public static void SendClickable(string summary, string body, Action onClick) =>
        SendWithAction(AppName, summary, body, (DefaultAction, "Open"), onClick, CancellationToken.None);

    /// <summary>
    /// A notification from the phone, under the phone app's name. With <paramref name="onReply"/> it carries a Reply
    /// action, run like a click; a desktop that shows no actions offers no reply. It is closed, and its reply dropped,
    /// when <paramref name="sessionEnded"/> is cancelled: a reply could no longer reach the phone that sent it. Nothing
    /// of it is kept or logged.
    /// </summary>
    public static void ShowPhone(PhoneNotification notification, Action? onReply, CancellationToken sessionEnded)
    {
        var app = string.IsNullOrWhiteSpace(notification.App) ? AppName : notification.App;
        var summary = string.IsNullOrWhiteSpace(notification.Title) ? app : notification.Title;
        var action = onReply is null ? ((string Key, string Label)?)null : (ReplyAction, LinuxStrings.Notify_Reply);
        SendWithAction(app, summary, notification.Body, action, onReply, sessionEnded);
    }

    private static void SendWithAction(
        string app, string summary, string body, (string Key, string Label)? action, Action? run, CancellationToken gone) =>
        ThreadPool.QueueUserWorkItem(work =>
        {
            if (action is not null)
            {
                WatchClicks();
            }

            if (Session.Call(c => Build(c, app, summary, body, action), (Message reply, object? _) => reply.GetBodyReader().ReadUInt32(), out var id))
            {
                if (action is { } offered && run is not null)
                {
                    Clicks[id] = (offered.Key, run);
                }

                // Runs at once if it ended meanwhile. Lives as long as the session's token, one per notification it showed.
                _ = gone.Register(() => Close(id));
            }
        });

    /// <summary>Closes notification <paramref name="id"/> and forgets its action.</summary>
    private static void Close(uint id)
    {
        _ = Clicks.TryRemove(id, out _);
        ThreadPool.QueueUserWorkItem(_ => Session.Call(c => BuildClose(c, id)));
    }

    private static MessageBuffer BuildClose(DBusConnection c, uint id)
    {
        using var writer = c.GetMessageWriter();
        writer.WriteMethodCallHeader(
            destination: Service,
            path: "/org/freedesktop/Notifications",
            @interface: Service,
            member: "CloseNotification",
            signature: "u");
        writer.WriteUInt32(id);
        return writer.CreateMessage();
    }

    // One connection for the process, opened the first time a clickable notification goes out. A failure, or the
    // session bus going away (a restart), closes it, and the next clickable notification opens a new one.
    private static void WatchClicks()
    {
        if (Interlocked.CompareExchange(ref watching, 1, 0) != 0)
        {
            return;
        }

        _ = Task.Run(async () =>
        {
            DBusConnection? bus = null;
            try
            {
                bus = new DBusConnection(DBusAddress.Session ?? throw new IOException("The session bus address is unknown"));
                await bus.ConnectAsync();
                _ = await bus.AddMatchAsync(
                    Rule("ActionInvoked"),
                    static (Message m, object? _) =>
                    {
                        var reader = m.GetBodyReader();
                        return (Id: reader.ReadUInt32(), Key: reader.ReadString());
                    },
                    static (Notification<(uint Id, string Key)> invoked) =>
                    {
                        if (invoked.HasValue
                            && Clicks.TryGetValue(invoked.Value.Id, out var click)
                            && click.Key == invoked.Value.Key
                            && Clicks.TryRemove(invoked.Value.Id, out _))
                        {
                            Run(click.Run);
                        }
                    },
                    emitOnCapturedContext: false);
                _ = await bus.AddMatchAsync(
                    Rule("NotificationClosed"),
                    static (Message m, object? _) => m.GetBodyReader().ReadUInt32(),
                    static (Notification<uint> closed) =>
                    {
                        if (closed.HasValue)
                        {
                            _ = Clicks.TryRemove(closed.Value, out _);
                        }
                    },
                    emitOnCapturedContext: false);
                var lost = await bus.DisconnectedAsync();
                Log.Write($"Notification clicks are no longer heard: the session bus went away{(lost is null ? "" : $" ({lost.Message})")}");
            }
            catch (Exception e)
            {
                Log.Write($"Notification clicks cannot be heard: {e.Message}");
            }
            finally
            {
                bus?.Dispose();
                Volatile.Write(ref watching, 0);
            }
        });
    }

    private static MatchRule Rule(string member) =>
        new() { Type = MessageType.Signal, Sender = Service, Interface = Service, Member = member };

    private static void Run(Action click)
    {
        try
        {
            click();
        }
        catch (Exception e)
        {
            Log.Write($"A notification click failed: {e.Message}");
        }
    }

    /// <summary>Escapes <paramref name="text"/> for the body markup servers parse; a Bluetooth name is the phone's to choose.</summary>
    internal static string Markup(string text) => System.Security.SecurityElement.Escape(text) ?? "";

    /// <summary>The summary is plain text to every server, so it goes as it is; only the body is parsed for markup.</summary>
    internal static (string Summary, string Body) Texts(string summary, string body) => (summary, Markup(body));

    private static MessageBuffer Build(DBusConnection c, string app, string summary, string body, (string Key, string Label)? action)
    {
        using var writer = c.GetMessageWriter();
        writer.WriteMethodCallHeader(
            destination: Service,
            path: "/org/freedesktop/Notifications",
            @interface: Service,
            member: "Notify",
            signature: "susssasa{sv}i");
        writer.WriteString(app);
        writer.WriteUInt32(0);
        writer.WriteString(OwnIcon);
        var shown = Texts(summary, body);
        writer.WriteString(shown.Summary);
        writer.WriteString(shown.Body);
        var actions = writer.WriteArrayStart(DBusType.String);
        if (action is { } offered)
        {
            writer.WriteString(offered.Key);
            writer.WriteString(offered.Label);
        }

        writer.WriteArrayEnd(actions);
        var hints = writer.WriteDictionaryStart();
        writer.WriteDictionaryEnd(hints);
        writer.WriteInt32(-1);
        return writer.CreateMessage();
    }
}
