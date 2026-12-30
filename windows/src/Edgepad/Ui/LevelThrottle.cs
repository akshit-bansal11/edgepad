namespace Edgepad.Ui;

/// <summary>
/// A slider's values on their way to the phone: at most one every <see cref="EveryMs"/>, always the newest, and the last
/// one always. Not thread-safe.
/// </summary>
internal sealed class LevelThrottle
{
    internal const int EveryMs = 50;

    private long sentAt = -EveryMs;
    private byte? waiting;

    /// <summary>Whether a value is held back, for <see cref="Due"/> to give out.</summary>
    public bool Waiting => waiting is not null;

    /// <summary>The value to send now, or null when it waits its turn.</summary>
    public byte? Set(byte value, long now)
    {
        waiting = value;
        return Due(now);
    }

    /// <summary>The held value once its turn has come.</summary>
    public byte? Due(long now)
    {
        if (waiting is not { } value || now - sentAt < EveryMs)
        {
            return null;
        }

        (waiting, sentAt) = (null, now);
        return value;
    }
}
