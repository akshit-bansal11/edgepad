namespace Edgepad.Streaming;

/// <summary>One view of this screen going on: who is viewing, and how to end it.</summary>
internal sealed class LiveView(LiveViews owner, string phone, Action stop) : IDisposable
{
    public string Phone => phone;

    public void Stop() => stop();

    public void Dispose() => owner.End(this);
}

/// <summary>
/// The views of this screen going on, for whoever names the viewer or offers to stop it. It has no say in whether a view
/// may go on. Begun and ended by the sending thread, so that the end cannot overtake the beginning. Any thread.
/// </summary>
internal sealed class LiveViews
{
    private readonly Lock gate = new();
    private readonly List<LiveView> live = [];

    public static LiveViews Shared { get; } = new();

    /// <summary>Raised on the thread that changed the list.</summary>
    public event Action? Changed;

    /// <summary>The views going on, oldest first.</summary>
    public IReadOnlyList<LiveView> All
    {
        get
        {
            lock (gate)
            {
                return [.. live];
            }
        }
    }

    public LiveView Begin(string phone, Action stop)
    {
        var view = new LiveView(this, phone, stop);
        lock (gate)
        {
            live.Add(view);
        }

        Changed?.Invoke();
        return view;
    }

    public void StopAll()
    {
        foreach (var view in All)
        {
            view.Stop();
        }
    }

    internal void End(LiveView view)
    {
        bool removed;
        lock (gate)
        {
            removed = live.Remove(view);
        }

        if (removed)
        {
            Changed?.Invoke();
        }
    }
}
