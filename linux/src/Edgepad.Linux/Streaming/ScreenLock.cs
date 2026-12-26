using Edgepad.Platform;
using Tmds.DBus.Protocol;

namespace Edgepad.Streaming;

/// <summary>
/// Whether this session's screen may not be shown or pressed, asked afresh each time: logind's LockedHint and State, and
/// the screen saver's GetActive where the desktop offers it (some desktops never set LockedHint). Any one saying locked,
/// or a session that is not the active one, is locked; so is no answer about the lock at all. A locker none of them knows
/// of is caught by the viewing bar's probe, which sees its full-screen window over the bar.
/// </summary>
// ponytail: three calls on every ask and no cache; a service that hangs costs its 2 s deadline each time. Cache the
// picture path (at most 250 ms) if a desktop shows it.
internal sealed class ScreenLock : IDisposable
{
    private readonly Bus system = Bus.OnSystem();
    private readonly Bus user = Bus.OnSession();
    private readonly Func<Dictionary<string, VariantValue>?> session;
    private readonly Func<bool?>[] savers;

    public ScreenLock()
    {
        session = () => SessionWatch.Read(system);
        savers =
        [
            () => Saver("org.freedesktop.ScreenSaver", "/org/freedesktop/ScreenSaver"),
            () => Saver("org.gnome.ScreenSaver", "/org/gnome/ScreenSaver"),
        ];
    }

    internal ScreenLock(Func<Dictionary<string, VariantValue>?> session, params Func<bool?>[] savers)
    {
        this.session = session;
        this.savers = savers;
    }

    public bool Locked() => Ask() != false;

    public bool Known() => Ask() is not null;

    public void Dispose()
    {
        system.Dispose();
        user.Dispose();
    }

    /// <summary>True when locked, false when something says it is not and nothing says it is, null when nothing answers.</summary>
    private bool? Ask()
    {
        var properties = session();
        bool?[] answers = [SessionWatch.LockedOf(properties), .. savers.Select(saver => saver())];
        if (SessionWatch.ActiveOf(properties) == false || answers.Contains(true))
        {
            return true;
        }

        return answers.Contains(false) ? false : null;
    }

    // NoAutoStart: a question must not start a screen saver that is not running.
    private bool? Saver(string name, string path)
    {
        var read = user.Call(
            c =>
            {
                using var writer = c.GetMessageWriter();
                writer.WriteMethodCallHeader(destination: name, path: path, @interface: name, member: "GetActive", flags: MessageFlags.NoAutoStart);
                return writer.CreateMessage();
            },
            (Message reply, object? _) => reply.GetBodyReader().ReadBool(),
            out var active);
        return read ? active : null;
    }
}
