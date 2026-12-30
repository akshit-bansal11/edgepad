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
    /// missing: then only the laptop's own screen can be shown. The task ends when Windows has done it.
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

            session ??= SecondScreenSession.Open(out _);
            if (session is null)
            {
                return (null, Task.CompletedTask);
            }

            phone = address;
            var (w, h) = SecondScreenShape.Size(width, height);
            return (session, session.Start(SecondScreenMode.Extend, w, h, SecondScreenShape.Rate(refresh)));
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
