using Edgepad.Platform;
using Tmds.DBus.Protocol;

namespace Edgepad.Streaming;

/// <summary>
/// Whether this session's screen may not be shown or pressed, asked afresh each time: logind's LockedHint and State, and
/// the screen saver's GetActive where the desktop offers it (some desktops never set LockedHint). Any one saying locked,
/// or a session that is not the active one, is locked; so is no answer about the lock at all. A locker none of them knows
/// of is caught by the viewing bar's probe, which sees its full-screen window over the bar.
/// </summary>
// ponytail: the input path holds an answer for 250 ms, and leaves out for 10 s a screen saver that took 1 s or more, so
// one that hangs costs its 2 s deadline once in 10 s, not on every movement. Pictures pass no hold and ask every one, every time.
internal sealed class ScreenLock : IDisposable
{
    private readonly Bus system = Bus.OnSystem();
    private readonly Bus user = Bus.OnSession();
    private readonly Func<Dictionary<string, VariantValue>?> session;
    private readonly Func<bool?>[] savers;

    private const long SlowMs = 1000;
    private const long LeftOutMs = 10_000;

    private readonly long holdMs;
    private readonly Func<long> clock;
    private readonly long[] leftOutUntil;
    private readonly Lock gate = new();
    private (bool? Locked, long Until)? held;

    // Under gate: whether each screen saver's last real answer was locked. It counts until that saver says otherwise.
    private readonly bool[] saidLocked;

    public ScreenLock(long holdMs = 0)
    {
        this.holdMs = holdMs;
        clock = () => Environment.TickCount64;
        session = () => SessionWatch.Read(system);
        savers =
        [
            () => Saver("org.freedesktop.ScreenSaver", "/org/freedesktop/ScreenSaver"),
            () => Saver("org.gnome.ScreenSaver", "/org/gnome/ScreenSaver"),
        ];
        leftOutUntil = new long[savers.Length];
        saidLocked = new bool[savers.Length];
    }

    internal ScreenLock(Func<Dictionary<string, VariantValue>?> session, params Func<bool?>[] savers)
        : this(0, () => Environment.TickCount64, session, savers)
    {
    }

    internal ScreenLock(long holdMs, Func<long> clock, Func<Dictionary<string, VariantValue>?> session, params Func<bool?>[] savers)
    {
        this.holdMs = holdMs;
        this.clock = clock;
        this.session = session;
        this.savers = savers;
        leftOutUntil = new long[savers.Length];
        saidLocked = new bool[savers.Length];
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
        lock (gate)
        {
            if (held is { } last && clock() < last.Until)
            {
                return last.Locked;
            }

            var answer = AskNow();
            held = holdMs > 0 ? (answer, clock() + holdMs) : null;
            return answer;
        }
    }

    private bool? Timed(int saver)
    {
        var start = clock();
        bool? answer = null;
        if (start >= leftOutUntil[saver])
        {
            answer = savers[saver]();
            // Only the held asker leaves one out: a one-off question is about to show or capture the screen.
            if (holdMs > 0 && clock() - start >= SlowMs)
            {
                leftOutUntil[saver] = clock() + LeftOutMs;
            }
        }

        if (answer is { } said)
        {
            saidLocked[saver] = said;
        }

        // Skipped or unanswered never turns "locked" into "unlocked".
        return answer ?? (saidLocked[saver] ? true : null);
    }

    private bool? AskNow()
    {
        var properties = session();
        bool?[] answers = [SessionWatch.LockedOf(properties), .. Enumerable.Range(0, savers.Length).Select(Timed)];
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
