using Edgepad.Net;
using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>
/// The answer to a viewer this laptop will not serve: its REQUEST is read, one STATE says why, and the socket is done.
/// Nothing is captured or shown for it. A viewer that says nothing is closed after <c>patience</c>.
/// </summary>
internal static class MediaRefusal
{
    public static void Answer(FrameStream frames, MediaCode code, TimeSpan patience, Action close)
    {
        using var deadline = new Timer(_ => close(), null, patience, Timeout.InfiniteTimeSpan);
        if (MediaWire.Read(frames.Input, fromSink: true).Type == MediaType.Request)
        {
            frames.SendRaw(MediaWire.Encode(MediaType.State, [(byte)code]));
        }
    }
}
