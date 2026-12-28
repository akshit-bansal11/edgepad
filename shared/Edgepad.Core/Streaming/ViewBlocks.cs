namespace Edgepad.Streaming;

/// <summary>
/// The phones the person at this computer pressed Stop on. Kept by address and past a session, so that reconnecting does not
/// undo a stop; only <see cref="Allow"/>, or a restart of the app, does. Any thread.
/// </summary>
internal sealed class ViewBlocks
{
    private readonly Lock gate = new();
    private readonly Dictionary<string, string> blocked = new(StringComparer.OrdinalIgnoreCase);

    public static ViewBlocks Shared { get; } = new();

    /// <summary>Raised on the thread that changed the list.</summary>
    public event Action? Changed;

    public IReadOnlyList<(string Address, string Name)> All
    {
        get
        {
            lock (gate)
            {
                return [.. blocked.Select(pair => (pair.Key, pair.Value))];
            }
        }
    }

    public bool Blocked(string address)
    {
        lock (gate)
        {
            return blocked.ContainsKey(address);
        }
    }

    public void Block(string address, string name)
    {
        lock (gate)
        {
            blocked[address] = name;
        }

        Changed?.Invoke();
    }

    public void Allow(string address)
    {
        bool removed;
        lock (gate)
        {
            removed = blocked.Remove(address);
        }

        if (removed)
        {
            Changed?.Invoke();
        }
    }
}
