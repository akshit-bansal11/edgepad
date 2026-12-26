using Edgepad.Net;

namespace Edgepad.Streaming;

/// <summary>
/// A media socket's sends, timed: a phone that stops reading blocks a send without end, so a view looks from a thread of its own at
/// how long the one under way has taken and closes the socket under it.
/// </summary>
internal sealed class SendWatch
{
    /// <summary>How often a view looks, from its own thread.</summary>
    public static readonly TimeSpan Every = TimeSpan.FromMilliseconds(100);

    /// <summary>A send this long is a phone that no longer reads: the socket goes, whatever else holds.</summary>
    public const long LimitMs = 5000;

    private long since;

    /// <summary>How long the send under way has taken; 0 while none is.</summary>
    public long StalledMs => Interlocked.Read(ref since) is var began && began == 0 ? 0 : Environment.TickCount64 - began;

    public void Send(FrameStream frames, byte[] record)
    {
        Interlocked.Exchange(ref since, Environment.TickCount64);
        try
        {
            frames.SendRaw(record);
        }
        finally
        {
            Interlocked.Exchange(ref since, 0);
        }
    }
}

/// <summary>
/// A view's look at whether it may still be open, every <see cref="SendWatch.Every"/> on a thread of its own: a timer
/// would wait for a free thread of the pool, and a camera must not stay open for as long as the pool is busy.
/// </summary>
internal sealed class ViewWatch : IDisposable
{
    private readonly ManualResetEventSlim done = new();
    private readonly Thread thread;

    /// <param name="look">Closes what may no longer be open.</param>
    /// <param name="shut">Closes all of the view, for a look that failed: what it could not ask counts as no.</param>
    public ViewWatch(Action look, Action shut)
    {
        thread = new Thread(() =>
        {
            while (!done.Wait(SendWatch.Every))
            {
                try
                {
                    look();
                }
                catch (Exception e)
                {
                    // A thread of its own: anything that escaped would end the app.
                    Log.Write($"A view could not be checked and is closed: {e}");
                    try
                    {
                        shut();
                    }
                    catch (Exception again)
                    {
                        Log.Write($"Closing it failed: {again}");
                    }
                }
            }
        })
        { IsBackground = true, Name = "edgepad-view-watch" };
        thread.Start();
    }

    public void Dispose()
    {
        done.Set();

        // A look that hangs keeps its thread and the event, and the view ends without them.
        if (thread.Join(TimeSpan.FromSeconds(1)))
        {
            done.Dispose();
        }
    }
}
