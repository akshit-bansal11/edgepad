using Edgepad.Net;

namespace Edgepad.Streaming;

/// <summary>
/// A media socket's sends, timed: a phone that stops reading blocks a send without end, so a view looks from a timer at
/// how long the one under way has taken and closes the socket under it.
/// </summary>
internal sealed class SendWatch
{
    /// <summary>How often a view looks, from its own timer.</summary>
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
