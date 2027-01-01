using Edgepad.Dispatch;
using Tmds.DBus.Protocol;

namespace Edgepad.Platform;

/// <summary>
/// Whether the focused element is an editable text box, asked of AT-SPI once. Only the answer leaves here: no name, text,
/// app or window is read at all. AT-SPI has no call for "what has the focus", so the active window's shown elements are
/// walked until the focused one, and no further. An app that has not turned its accessibility on answers nothing.
/// </summary>
internal static class LinuxTextBox
{
    private const string Accessible = "org.a11y.atspi.Accessible";
    private const string Root = "/org/a11y/atspi/accessible/root";
    private const int Active = 1;
    private const int Showing = 25;

    // ponytail: a plain walk with a ceiling; a focused field past it reads as none. Collection.GetMatches would ask in
    // one call, but not every toolkit answers it.
    private const int MostElements = 600;

    private static readonly Bus SessionBus = Bus.OnSession();
    private static readonly Lazy<string?> Address = new(AskAddress);
    private static readonly Bus Accessibility = new(() => Address.Value, "accessibility");

    /// <summary>Whether this session has an accessibility bus; without one textbox is not named.</summary>
    public static bool Available => Address.Value is not null;

    public static bool Editable()
    {
        foreach (var app in Children(("org.a11y.atspi.Registry", Root)))
        {
            foreach (var window in Children(app))
            {
                if (TextBoxRules.Has(States(window), Active))
                {
                    return FocusedIn(window);
                }
            }
        }

        return false;
    }

    private static bool FocusedIn((string Name, string Path) window)
    {
        var left = new Stack<(string Name, string Path)>([window]);
        for (var seen = 0; seen < MostElements && left.TryPop(out var element); seen++)
        {
            var states = States(element);
            if (TextBoxRules.AtSpiHasFocus(states))
            {
                return TextBoxRules.AtSpi(states);
            }

            // What is not on the screen cannot hold the focus a click just gave.
            if (seen == 0 || TextBoxRules.Has(states, Showing))
            {
                foreach (var child in Children(element))
                {
                    left.Push(child);
                }
            }
        }

        return false;
    }

    private static string? AskAddress()
    {
        var read = SessionBus.Call(
            c =>
            {
                using var writer = c.GetMessageWriter();
                writer.WriteMethodCallHeader(destination: "org.a11y.Bus", path: "/org/a11y/bus", @interface: "org.a11y.Bus", member: "GetAddress");
                return writer.CreateMessage();
            },
            (Message reply, object? _) => reply.GetBodyReader().ReadString(),
            out var address);
        return read && !string.IsNullOrEmpty(address) ? address : null;
    }

    private static MessageBuffer Ask(DBusConnection connection, (string Name, string Path) of, string member)
    {
        using var writer = connection.GetMessageWriter();
        writer.WriteMethodCallHeader(destination: of.Name, path: of.Path, @interface: Accessible, member: member);
        return writer.CreateMessage();
    }

    private static List<(string Name, string Path)> Children((string Name, string Path) of)
    {
        var read = Accessibility.Call(
            c => Ask(c, of, "GetChildren"),
            (Message reply, object? _) =>
            {
                var r = reply.GetBodyReader();
                var children = new List<(string Name, string Path)>();
                var end = r.ReadArrayStart(DBusType.Struct);
                while (r.HasNext(end))
                {
                    r.AlignStruct();
                    var name = r.ReadString();
                    children.Add((name, r.ReadObjectPathAsString()));
                }

                return children;
            },
            out var found);
        return read && found is not null ? found : [];
    }

    private static List<uint> States((string Name, string Path) of)
    {
        var read = Accessibility.Call(
            c => Ask(c, of, "GetState"),
            (Message reply, object? _) =>
            {
                var r = reply.GetBodyReader();
                var words = new List<uint>();
                var end = r.ReadArrayStart(DBusType.UInt32);
                while (r.HasNext(end))
                {
                    words.Add(r.ReadUInt32());
                }

                return words;
            },
            out var states);
        return read && states is not null ? states : [];
    }
}
