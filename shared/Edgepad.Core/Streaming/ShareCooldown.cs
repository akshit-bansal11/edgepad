namespace Edgepad.Streaming;

/// <summary>
/// The owner closed the window on a phone's picture: that phone is refused for half a minute, so it cannot put the window
/// straight back. The owner opening the window from the menu lifts it.
/// </summary>
internal sealed class ShareCooldown
{
    public const long Milliseconds = 30_000;

    private readonly Lock gate = new();
    private readonly Dictionary<string, long> until = new(StringComparer.OrdinalIgnoreCase);

    public void Closed(string phone, long nowMs)
    {
        lock (gate)
        {
            until[phone] = nowMs + Milliseconds;
        }
    }

    public bool Refused(string phone, long nowMs)
    {
        lock (gate)
        {
            return until.TryGetValue(phone, out var end) && nowMs < end;
        }
    }

    public void Lift(string phone)
    {
        lock (gate)
        {
            until.Remove(phone);
        }
    }

    public void Lift()
    {
        lock (gate)
        {
            until.Clear();
        }
    }
}
