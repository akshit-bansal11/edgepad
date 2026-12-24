namespace Edgepad.Streaming;

/// <summary>
/// When each picture out of one ffmpeg was taken. Its pipe says only when it was read, which hides everything held back
/// on the way, so the pictures are counted against the capture rate from the first one. One that arrives earlier than
/// that count allows moves the count's start back to it.
/// </summary>
internal sealed class CaptureClock(int fps)
{
    private long start;
    private long count;

    public long Captured(long arrivedMs)
    {
        var due = count * 1000 / fps;
        if (count++ == 0 || arrivedMs < start + due)
        {
            start = arrivedMs - due;
        }

        return start + due;
    }
}
