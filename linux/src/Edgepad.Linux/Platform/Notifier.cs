using System.Collections.Concurrent;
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

    private static readonly Bus Session = Bus.OnSession();

    // Clicks to act on, by notification id, until the notification is clicked or closed.
    private static readonly ConcurrentDictionary<uint, Action> Clicks = new();
    private static int watching;

    public static void Send(string summary, string body) =>
        ThreadPool.QueueUserWorkItem(_ => Session.Call(c => Build(c, summary, body, false)));

    /// <summary>The same, waiting for the call: for a process about to exit, whose pool threads would die with it.</summary>
    public static void SendNow(string summary, string body) => Session.Call(c => Build(c, summary, body, false));

    /// <summary>
    /// A notification whose click (the default action) runs <paramref name="onClick"/> once, on a thread the bus
    /// connection owns. A desktop that shows no actions just never calls it.
    /// </summary>
    public static void SendClickable(string summary, string body, Action onClick) =>
        ThreadPool.QueueUserWorkItem(work =>
        {
            WatchClicks();
            if (Session.Call(c => Build(c, summary, body, true), (Message reply, object? _) => reply.GetBodyReader().ReadUInt32(), out var id))
            {
                Clicks[id] = onClick;
            }
        });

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
                        if (invoked.HasValue && invoked.Value.Key == DefaultAction && Clicks.TryRemove(invoked.Value.Id, out var click))
                        {
                            Run(click);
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

    private static MessageBuffer Build(DBusConnection c, string summary, string body, bool clickable)
    {
        using var writer = c.GetMessageWriter();
        writer.WriteMethodCallHeader(
            destination: Service,
            path: "/org/freedesktop/Notifications",
            @interface: Service,
            member: "Notify",
            signature: "susssasa{sv}i");
        writer.WriteString("Edgepad");
        writer.WriteUInt32(0);
        writer.WriteString("edgepad");
        writer.WriteString(Markup(summary));
        writer.WriteString(Markup(body));
        var actions = writer.WriteArrayStart(DBusType.String);
        if (clickable)
        {
            writer.WriteString(DefaultAction);
            writer.WriteString("Open");
        }

        writer.WriteArrayEnd(actions);
        var hints = writer.WriteDictionaryStart();
        writer.WriteDictionaryEnd(hints);
        writer.WriteInt32(-1);
        return writer.CreateMessage();
    }
}
