namespace Edgepad.DesktopApp;

/// <summary>
/// What is read from disk or the registry, kept until <see cref="Invalidate"/> says it may have changed or, with
/// <paramref name="maxAgeMs"/>, until it is that old. <see cref="Invalidate"/> from any thread; reads from one.
/// </summary>
internal sealed class Cached<T>(Func<T> read, Func<long> clock, long maxAgeMs = long.MaxValue)
{
    private volatile bool stale = true;
    private long readAt;
    private T value = default!;

    public T Value
    {
        get
        {
            if (stale || clock() - readAt >= maxAgeMs)
            {
                // Cleared first: a change that lands during the read asks for another.
                stale = false;
                readAt = clock();
                value = read();
            }

            return value;
        }
    }

    public void Invalidate() => stale = true;
}

/// <summary>What the state takes from the files about trust and remote access: never the PIN, the address or a key.</summary>
internal sealed record DesktopStored(int PinLevel, bool PinSet, bool RemoteAccess, bool Listening)
{
    public static DesktopStored Read(Edgepad.Trust.PinStore pin, string relayAddress, Edgepad.Net.NetworkSettings network) =>
        new(pin.Level, pin.HasPin, relayAddress.Length > 0, network.Load().Enabled);
}
