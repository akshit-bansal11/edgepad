using NAudio.Wave;

namespace Edgepad.Streaming;

/// <summary>The one format sound crosses in: 48000 Hz, stereo, signed 16-bit.</summary>
internal static class Pcm
{
    public const int Rate = 48000;
    public const int Channels = 2;
    public const int BytesPerMs = Rate * Channels * 2 / 1000;

    /// <summary>Ten milliseconds, what one AUDIO record holds at most from this laptop.</summary>
    public const int Piece = 10 * BytesPerMs;

    public static WaveFormat Format => new(Rate, 16, Channels);
}

/// <summary>
/// AUDIO records waiting for the socket: about 200 ms at most, and the oldest go first. Any thread.
/// </summary>
internal sealed class AudioBacklog
{
    internal const int Limit = 200 * Pcm.BytesPerMs;

    private readonly Lock gate = new();
    private readonly Queue<(byte[] Record, Func<bool> MayLeave)> waiting = new();
    private int bytes;

    public void Add(byte[] record, Func<bool> mayLeave)
    {
        lock (gate)
        {
            waiting.Enqueue((record, mayLeave));
            bytes += record.Length;
            while (bytes > Limit && waiting.Count > 1)
            {
                bytes -= waiting.Dequeue().Record.Length;
            }
        }
    }

    /// <summary>All that waits, oldest first, leaving nothing.</summary>
    public (byte[] Record, Func<bool> MayLeave)[] Take()
    {
        lock (gate)
        {
            var all = waiting.ToArray();
            waiting.Clear();
            bytes = 0;
            return all;
        }
    }

    public void Clear() => _ = Take();
}

/// <summary>
/// What plays of the sound that arrives. It waits for <see cref="Target"/> before it starts and again after running dry,
/// so a late piece makes one short gap rather than clicks; with more than <see cref="Limit"/> queued the oldest is
/// dropped down to the target, so the delay cannot grow. Filled by the socket's thread, read by the player's; neither
/// waits on the other for longer than a copy.
/// </summary>
internal sealed class JitterBuffer : IWaveProvider
{
    internal const int Target = 60 * Pcm.BytesPerMs;
    internal const int Limit = 200 * Pcm.BytesPerMs;

    private readonly Lock gate = new();
    private readonly byte[] ring = new byte[Limit];
    private int head;
    private int count;
    private bool filling = true;

    public WaveFormat WaveFormat { get; } = Pcm.Format;

    internal int Queued
    {
        get
        {
            lock (gate)
            {
                return count;
            }
        }
    }

    /// <summary>A record's payload, shorter than the target.</summary>
    public void Add(ReadOnlySpan<byte> pcm)
    {
        lock (gate)
        {
            if (pcm.Length > Limit)
            {
                pcm = pcm[^Target..];
            }

            if (count + pcm.Length > Limit)
            {
                var keep = Math.Max(0, Target - pcm.Length);
                Drop(count - Math.Min(count, keep));
            }

            var tail = (head + count) % Limit;
            var first = Math.Min(pcm.Length, Limit - tail);
            pcm[..first].CopyTo(ring.AsSpan(tail));
            pcm[first..].CopyTo(ring);
            count += pcm.Length;
        }
    }

    public int Read(Span<byte> buffer)
    {
        lock (gate)
        {
            if (filling && count < Target)
            {
                buffer.Clear();
                return buffer.Length;
            }

            var taken = Math.Min(count, buffer.Length);
            var first = Math.Min(taken, Limit - head);
            ring.AsSpan(head, first).CopyTo(buffer);
            ring.AsSpan(0, taken - first).CopyTo(buffer[first..]);
            Drop(taken);
            buffer[taken..].Clear();
            filling = taken < buffer.Length;
            return buffer.Length;
        }
    }

    public void Clear()
    {
        lock (gate)
        {
            (head, count, filling) = (0, 0, true);
        }
    }

    // Under gate.
    private void Drop(int bytes)
    {
        head = (head + bytes) % Limit;
        count -= bytes;
    }
}
