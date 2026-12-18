using Edgepad.Protocol;

namespace Edgepad.Macros;

/// <summary>
/// Tells the phone which macro apps are running while its grid is open: one survey every <paramref name="every"/>,
/// and one character per slot, sent only when the string changes. It runs on a timer thread, where an escape ends
/// the process, so <see cref="Poll"/> never throws.
/// </summary>
internal sealed class MacroOpenWatcher(
    Func<IReadOnlyList<Macro>> macros, IMacroWindows windows, Action<string> send, TimeSpan every) : IDisposable
{
    private readonly Lock gate = new();
    private readonly Lock polling = new();

    // One tick at a time, send included; only Poll takes it, so a blocked send holds up nothing else.
    private readonly Lock ticking = new();
    private System.Threading.Timer? timer;
    private volatile bool stopped;
    private bool disposed;
    private string? last;

    /// <summary>Polls now and then on the interval. The phone hears the state afresh, whatever it was last told.</summary>
    public void Start()
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            stopped = false;

            // Under the polling lock, so a tick in flight cannot write its answer over the reset.
            lock (polling)
            {
                last = null;
            }

            if (timer is null)
            {
                timer = new System.Threading.Timer(_ => Poll(), null, TimeSpan.Zero, every);
            }
            else
            {
                _ = timer.Change(TimeSpan.Zero, every);
            }
        }
    }

    public void Stop()
    {
        lock (gate)
        {
            stopped = true;
            timer?.Dispose();
            timer = null;
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            disposed = true;
        }

        Stop();
    }

    /// <summary>One survey, and one send if it changed anything. A tick that finds the last one still running skips.</summary>
    public void Poll()
    {
        if (stopped || !ticking.TryEnter())
        {
            return;
        }

        try
        {
            string text;
            lock (polling)
            {
                text = Survey();
                if (text == last)
                {
                    return;
                }

                // Noted before the send: a dead link would otherwise be retried, and logged, on every tick.
                last = text;
            }

            // Outside the polling lock, which Start takes under gate: a send blocked on a dead peer must not hold
            // up Start, Stop or teardown.
            send(text);
        }
        catch (Exception e)
        {
            Log.Write($"The macro window state could not be sent: {e.Message}");
        }
        finally
        {
            ticking.Exit();
        }
    }

    private string Survey()
    {
        // ponytail: one character per macro, so only the first 255 fill a TEXT payload; a macro past them reads as not
        // tracked (no cross, closing it does nothing). Lift with a paged MACRO_OPEN if the owner keeps that many apps.
        var current = macros();
        if (current.Count > FrameCodec.MaxTextBytes)
        {
            current = [.. current.Take(FrameCodec.MaxTextBytes)];
        }

        try
        {
            // A Shortcut or Text macro has no app: it reads as closed, whatever its target happens to match.
            return string.Concat(windows.Survey(current)
                .Select((state, index) => current[index].Kind == MacroKind.Open ? state : OpenState.Closed)
                .Select(Wire));
        }
        catch (Exception e)
        {
            var nothing = new string(Wire(OpenState.Untracked), current.Count);
            if (nothing != last)
            {
                Log.Write($"The macro windows could not be surveyed: {e.Message}");
            }

            return nothing;
        }
    }

    private static char Wire(OpenState state) => state switch
    {
        OpenState.Closed => '0',
        OpenState.Open => '1',
        OpenState.Front => '2',
        _ => '-',
    };
}
