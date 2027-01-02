namespace Edgepad.Streaming;

/// <summary>
/// At most <see cref="Limit"/> frames on the way to the viewer, and the bit rate that follows from how often that limit
/// is hit. The sending thread and the reading thread both use it.
/// </summary>
internal sealed class SendWindow
{
    public const int Size = 3;
    public const int StartBitrate = 12_000_000;
    public const int MinBitrate = 1_500_000;
    public const int MaxBitrate = 20_000_000;

    private const long Period = 2000;
    private const long FullLimit = Period / 4;
    private const long CalmBeforeRaise = 4000;

    private readonly Lock gate = new();
    private readonly Dictionary<uint, (long Captured, long Sent)> unacked = [];
    private int limit = Size;
    private uint sequence;
    private int bitrate = StartBitrate;
    private long periodStart = -1;
    private long calmSince;
    private long fullSince = -1;
    private long fullFor;

    /// <summary><see cref="Size"/> unless a <see cref="RateControl"/> says more.</summary>
    public int Limit
    {
        set
        {
            lock (gate)
            {
                limit = value;
            }
        }
    }

    public bool CanSend
    {
        get
        {
            lock (gate)
            {
                return unacked.Count < limit;
            }
        }
    }

    /// <summary>Takes a place in the window for a frame captured at <paramref name="nowMs"/>; its sequence number.</summary>
    public uint Sent(long nowMs) => Sent(nowMs, nowMs);

    /// <summary>The same for a picture that leaves later than it was captured, so the round trip is timed from the leaving.</summary>
    public uint Sent(long capturedMs, long nowMs)
    {
        lock (gate)
        {
            unacked[++sequence] = (capturedMs, nowMs);
            if (unacked.Count >= limit)
            {
                fullSince = nowMs;
            }

            return sequence;
        }
    }

    /// <summary>Frees the frame's place; false for a number that is not waiting.</summary>
    public bool Ack(uint seq, long nowMs, out int delayMs) => Ack(seq, nowMs, out delayMs, out _);

    /// <summary><paramref name="delayMs"/> runs from the capture, <paramref name="roundTripMs"/> from the sending.</summary>
    public bool Ack(uint seq, long nowMs, out int delayMs, out int roundTripMs)
    {
        lock (gate)
        {
            (delayMs, roundTripMs) = (0, 0);
            if (!unacked.Remove(seq, out var times))
            {
                return false;
            }

            delayMs = (int)Math.Clamp(nowMs - times.Captured, 0, int.MaxValue);
            roundTripMs = (int)Math.Clamp(nowMs - times.Sent, 0, int.MaxValue);
            if (fullSince >= 0)
            {
                fullFor += Math.Max(0, nowMs - fullSince);
                fullSince = -1;
            }

            return true;
        }
    }

    public int NextBitrate(long nowMs)
    {
        lock (gate)
        {
            if (periodStart < 0)
            {
                periodStart = calmSince = nowMs;
            }

            if (nowMs - periodStart < Period)
            {
                return bitrate;
            }

            var full = fullFor;
            if (fullSince >= 0)
            {
                full += Math.Max(0, nowMs - fullSince);
                fullSince = nowMs;
            }

            if (full > 0)
            {
                calmSince = nowMs;
            }

            if (full > FullLimit)
            {
                bitrate = Math.Max(MinBitrate, bitrate / 4 * 3);
            }
            else if (nowMs - calmSince >= CalmBeforeRaise)
            {
                bitrate = Math.Min(MaxBitrate, bitrate / 10 * 11);
                calmSince = nowMs;
            }

            periodStart = nowMs;
            fullFor = 0;
            return bitrate;
        }
    }
}
