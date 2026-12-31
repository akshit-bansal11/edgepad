using Edgepad.Streaming;

namespace Edgepad.SecondScreen;

/// <summary>
/// The one second screen of this laptop, kept beyond a media socket: a phone that is lost for a moment finds its monitor
/// and the windows on it again, and a turned one gets it in the other shape. Without a sign of life for 5 seconds it goes by
/// itself. Any thread.
/// </summary>
internal sealed class SecondScreenHost : IDisposable
{
    private readonly Lock gate = new();
    private SecondScreenSession? session;
    private string? phone;

    public static SecondScreenHost Shared { get; } = new();

    /// <summary>
    /// The second screen for a phone's new view, in Extend unless it is already there. No session when the driver is
    /// missing: then nothing is shown. The task ends when Windows has done it. Each start is one line in the log.
    /// </summary>
    public (SecondScreenSession? View, Task Started) Open(string address, int width, int height, int refresh)
    {
        lock (gate)
        {
            // One that has ended is opened anew: its handle is dead once the driver was removed or set up again.
            if (session is not null && (phone != address || session.State.Phase == SecondScreenPhase.Off))
            {
                session.Dispose();
                session = null;
            }

            var (w, h) = SecondScreenShape.Size(width, height);
            var rate = SecondScreenShape.Rate(refresh);
            var state = DriverState.Ready;
            session ??= SecondScreenSession.Open(out state);
            if (session is null)
            {
                Log.Write($"second screen: driver {(state == DriverState.WrongVersion ? "of another version" : "missing")}, "
                    + $"{w}x{h} at {rate} Hz, not started");
                return (null, Task.CompletedTask);
            }

            phone = address;
            var used = session;
            var started = used.Start(SecondScreenMode.Extend, w, h, rate);
            _ = started.ContinueWith(
                _ => Log.Write($"second screen: driver found, mode {used.State.Mode}, {w}x{h} at {rate} Hz"
                    + (used.Failure is { } why ? $", not started: {why}" : "")),
                TaskScheduler.Default);
            return (used, started);
        }
    }

    /// <summary>Takes the monitor away at once, this phone's or, with no address, any.</summary>
    public void End(string? address = null)
    {
        lock (gate)
        {
            if (session is not null && (address is null || address == phone))
            {
                _ = session.End();
            }
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            session?.Dispose();
            session = null;
        }
    }
}
