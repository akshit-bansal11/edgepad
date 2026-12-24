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

/// <summary>
/// The rate one view captures at: 30 pictures a second, and 15 for the rest of the view once a second start for lag
/// follows the first within 20 s, as a laptop that cannot keep up would otherwise start again every few seconds.
/// </summary>
internal sealed class CaptureRate
{
    private const long Window = 20_000;
    private long? lastLag;

    public int Fps { get; private set; } = FfmpegTool.Fps;

    public void RestartedForLag(long nowMs)
    {
        if (nowMs - lastLag <= Window)
        {
            Fps = FfmpegTool.Fps / 2;
        }

        lastLag = nowMs;
    }
}
