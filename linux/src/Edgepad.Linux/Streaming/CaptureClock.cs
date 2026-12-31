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
/// The most one view captures at, from what this laptop keeps up with: a start for lag that follows another within 20 s
/// takes it one step under the running rate, as a laptop that cannot keep up would otherwise start again every few
/// seconds. ffmpeg says nothing of the time a picture takes it, so lag is the only sign.
/// </summary>
internal sealed class LagLimit
{
    private const long Window = 20_000;
    private const int Lowest = 15;
    private static readonly int[] Below = [90, 60, 45, 30, 24];
    private long? lastLag;

    public int Fps { get; private set; } = RateControl.MaxFps;

    public void RestartedForLag(long nowMs, int running)
    {
        if (nowMs - lastLag <= Window)
        {
            Fps = Below.FirstOrDefault(step => step < running, Lowest);
        }

        lastLag = nowMs;
    }
}

/// <summary>
/// The rate ffmpeg runs at. It can only be changed by starting ffmpeg again, so it follows the wanted rate only once
/// that has held for 3 s, and at most once in 10 s.
/// </summary>
internal sealed class RunningRate
{
    private const long HoldMs = 3000;
    private const long ApartMs = 10_000;
    private int wanted;
    private long since;
    private long changed;

    /// <summary>0 before the first start.</summary>
    public int Fps { get; private set; }

    /// <summary>Whether ffmpeg should start again for <paramref name="rate"/>; asked every time round.</summary>
    public bool Due(int rate, long nowMs)
    {
        if (rate != wanted)
        {
            (wanted, since) = (rate, nowMs);
        }

        return rate != Fps && nowMs - since >= HoldMs && nowMs - changed >= ApartMs;
    }

    /// <summary>The rate for a start that happens now.</summary>
    public int Start(int rate, long nowMs)
    {
        if (Fps == 0 || Due(rate, nowMs))
        {
            (Fps, changed) = (rate, nowMs);
        }

        return Fps;
    }

    /// <summary>The next start takes the wanted rate at once: it is happening anyway, for lag.</summary>
    public void Forget() => Fps = 0;
}
