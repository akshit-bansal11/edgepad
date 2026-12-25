namespace Edgepad.Streaming;

/// <summary>
/// Who is told about one view: the card on the screen, or, once the owner hid it, the tray. Nothing is sent unless one of
/// the two says it. Knows nothing of how either is drawn.
/// </summary>
internal sealed class ViewNotice(string phone, Action stop)
{
    private volatile bool hidden;
    private volatile bool trayShows;

    public string Phone => phone;

    public Action Stop => stop;

    public bool Hidden => hidden;

    /// <summary>Set by the tray once its mark, tooltip and Stop row are up.</summary>
    public bool TrayShows
    {
        get => trayShows;
        set => trayShows = value;
    }

    public bool Told(bool cardShown) => cardShown || (hidden && trayShows);

    /// <summary>Hands the telling to the tray; false, and the card stays, when the tray did not take it.</summary>
    public bool Hide(HiddenViews views)
    {
        views.Add(this);
        if (!trayShows)
        {
            views.Remove(this);
            return false;
        }

        hidden = true;
        return true;
    }
}

/// <summary>The views whose card is hidden, which the tray speaks for.</summary>
internal sealed class HiddenViews
{
    private readonly Lock gate = new();
    private readonly List<ViewNotice> views = [];

    public static HiddenViews Shared { get; } = new();

    /// <summary>Raised on the thread that changed the list.</summary>
    public event Action? Changed;

    public IReadOnlyList<ViewNotice> All
    {
        get
        {
            lock (gate)
            {
                return [.. views];
            }
        }
    }

    public void Add(ViewNotice view)
    {
        lock (gate)
        {
            views.Add(view);
        }

        Changed?.Invoke();
    }

    public void Remove(ViewNotice view)
    {
        bool removed;
        lock (gate)
        {
            removed = views.Remove(view);
        }

        if (removed)
        {
            Changed?.Invoke();
        }
    }
}
