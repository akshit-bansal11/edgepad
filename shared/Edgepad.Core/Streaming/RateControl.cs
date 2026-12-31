namespace Edgepad.Streaming;

/// <summary>
/// How many pictures a second a screen source sends, at what bit rate and with how many on the way: judged once a second
/// from what the ACKs say. Pure: the caller gives the times. The reading and the sending thread both use it.
/// </summary>
internal sealed class RateControl
{
    public const int MinFps = 24;
    public const int MaxFps = 120;
    public const int StartFps = 60;
    public const int MinInFlight = 3;
    public const int MaxInFlight = 12;

    private const long Second = 1000;
    private const int LateMs = 40;
    private const double LateShare = 0.10;
    private const double BusyShare = 0.85;
    private const int LowSecondsBeforeDown = 2;
    private const int CalmSecondsBeforeRaise = 4;
    private const int FirstUpWait = 5;
    private const int LongestUpWait = 60;
    private const long UpOnTrialMs = 5000;
    private const int RoundTripsKept = 10;

    // Fewer sent and none missed: the gaps between them slow the round trips, which then say nothing of the connection.
    private const int SparsePictures = 10;
    private static readonly int[] Steps = [MinFps, 30, 45, StartFps, 90, MaxFps];

    private readonly Lock gate = new();
    private readonly Queue<int> lowest = new();
    private int asked = StartFps;
    private bool isFixed;
    private int screen = MaxFps;
    private int limit = MaxFps;
    private int fps = StartFps;
    private int bitrate = SendWindow.StartBitrate;
    private long judged = -1;
    private long steppedUp = long.MinValue / 2;
    private int upWait = FirstUpWait;
    private int calm;
    private int quiet;
    private int low;
    private int shrink;

    // This second's.
    private int sent;
    private int missed;
    private int acks;
    private long roundTrips;
    private int best = int.MaxValue;
    private double work;
    private int worked;

    // The last whole second's.
    private int roundTrip;

    public int Fps
    {
        get
        {
            lock (gate)
            {
                return fps;
            }
        }
    }

    public int Bitrate
    {
        get
        {
            lock (gate)
            {
                return bitrate;
            }
        }
    }

    /// <summary>The average round trip of the last second that had one; 0 before any.</summary>
    public int RoundTripMs
    {
        get
        {
            lock (gate)
            {
                return roundTrip;
            }
        }
    }

    /// <summary>Pictures that may be on the way: the rate times the round trip, and one.</summary>
    public int InFlight
    {
        get
        {
            lock (gate)
            {
                var floor = Lowest();
                if (floor == int.MaxValue)
                {
                    return MinInFlight;
                }

                // A round trip far over the lowest is a queue, and a queue earns no room.
                var trip = shrink > 0 || roundTrip == 0 ? floor : Math.Min(roundTrip, floor + LateMs);
                var fits = (int)Math.Ceiling(fps * trip / 1000.0) + 1;
                return Math.Clamp(Math.Min(fits, MaxInFlight) - shrink, MinInFlight, MaxInFlight);
            }
        }
    }

    public static int Ceiling(int fps) => fps <= 30 ? 12_000_000 : fps <= StartFps ? 20_000_000 : 30_000_000;

    /// <summary>The viewer's RATE.</summary>
    public void Ask(int maxFps, bool fixedRate)
    {
        lock (gate)
        {
            asked = Math.Clamp(maxFps, MinFps, MaxFps);
            isFixed = fixedRate;
            fps = isFixed ? Cap() : Math.Min(fps, Cap());
            Settle();
        }
    }

    /// <summary>The source's own screen, and what its way of making pictures can hold; it never goes above either.</summary>
    public void Bound(int screenFps, int pathFps)
    {
        lock (gate)
        {
            if (screen == screenFps && limit == pathFps)
            {
                return;
            }

            var before = Cap();
            (screen, limit) = (screenFps > 0 ? screenFps : MaxFps, pathFps > 0 ? pathFps : MaxFps);
            var after = Cap();
            if (isFixed)
            {
                fps = after;
            }
            else if (fps > after)
            {
                fps = after;
            }
            else if (before < StartFps && fps == before)
            {
                // The rate was held by the old bound, not by the connection.
                fps = Math.Min(StartFps, after);
            }

            Settle();
        }
    }

    public void Sent()
    {
        lock (gate)
        {
            sent++;
        }
    }

    /// <summary>A picture was due and the window had no room for it.</summary>
    public void Missed()
    {
        lock (gate)
        {
            missed++;
        }
    }

    public void Acked(int roundTripMs)
    {
        lock (gate)
        {
            acks++;
            roundTrips += roundTripMs;
            best = Math.Min(best, roundTripMs);
            // The first ones widen the window without waiting for the second to end.
            if (roundTrip == 0)
            {
                roundTrip = roundTripMs;
            }
        }
    }

    /// <summary>The time one picture took to make, all stages together.</summary>
    public void Worked(double milliseconds)
    {
        lock (gate)
        {
            work += milliseconds;
            worked++;
        }
    }

    /// <summary>Judges the second that has passed, if one has.</summary>
    public void Tick(long nowMs)
    {
        lock (gate)
        {
            if (judged < 0)
            {
                judged = nowMs;
            }

            if (nowMs - judged < Second)
            {
                return;
            }

            judged = nowMs;
            Judge(nowMs);
            (sent, missed, acks, roundTrips, best, work, worked) = (0, 0, 0, 0, int.MaxValue, 0, 0);
        }
    }

    private int Cap() => Math.Max(1, Math.Min(asked, Math.Min(screen, limit)));

    private int Lowest() => Math.Min(best, lowest.Count > 0 ? lowest.Min() : int.MaxValue);

    private void Judge(long now)
    {
        var floor = Lowest();
        var sparse = sent < SparsePictures && missed == 0;
        lowest.Enqueue(sparse ? int.MaxValue : best);
        while (lowest.Count > RoundTripsKept)
        {
            lowest.Dequeue();
        }

        // A still screen says nothing about the connection, either way.
        if (sent == 0 && missed == 0 && acks == 0)
        {
            return;
        }

        var average = acks > 0 ? (int)(roundTrips / acks) : 0;
        if (acks > 0)
        {
            roundTrip = average;
        }

        var late = !sparse && acks > 0 && average - floor > LateMs;
        var full = missed > (sent + missed) * LateShare;
        var busy = worked > 0 && work / worked > BusyShare * 1000 / fps;
        if (!late && !full && !busy)
        {
            if (!sparse)
            {
                Calm(now);
            }

            return;
        }

        calm = 0;
        quiet = 0;
        if (late)
        {
            shrink = Math.Min(shrink + 1, MaxInFlight - MinInFlight);
        }

        if (busy)
        {
            Down(now);
        }

        if (!late && !full)
        {
            return;
        }

        // Counted on the bit rate this second ran at, before it is lowered for the next.
        low = bitrate <= Ceiling(fps) / 4 ? low + 1 : 0;
        bitrate = Math.Max(SendWindow.MinBitrate, bitrate / 4 * 3);
        if (low >= LowSecondsBeforeDown)
        {
            Down(now);
        }
    }

    private void Calm(long now)
    {
        low = 0;
        shrink = 0;
        if (now - steppedUp >= UpOnTrialMs && steppedUp >= 0)
        {
            (upWait, steppedUp) = (FirstUpWait, long.MinValue / 2);
        }

        if (++quiet >= CalmSecondsBeforeRaise)
        {
            quiet = 0;
            bitrate = Math.Min(Ceiling(fps), bitrate / 10 * 11);
        }

        if (++calm < upWait || isFixed || fps >= Cap())
        {
            return;
        }

        calm = 0;
        var cap = Cap();
        fps = Math.Min(cap, Steps.FirstOrDefault(step => step > fps, cap));
        steppedUp = now;
        Settle();
    }

    private void Down(long now)
    {
        low = 0;
        if (isFixed)
        {
            return;
        }

        var below = Steps.LastOrDefault(step => step < fps);
        if (below == 0)
        {
            return;
        }

        if (now - steppedUp < UpOnTrialMs)
        {
            upWait = Math.Min(LongestUpWait, upWait * 2);
        }

        steppedUp = long.MinValue / 2;
        fps = below;
        Settle();
    }

    private void Settle() => bitrate = Math.Min(bitrate, Ceiling(fps));
}
