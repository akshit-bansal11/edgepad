namespace Edgepad.Streaming;

/// <summary>
/// Who is told about one view: the card on the screen, or, once the owner hid it, the tray. Nothing is sent unless one of
/// the two says it. Knows nothing of how either is drawn. <paramref name="recall"/> puts a hidden card back up.
/// </summary>
internal sealed class ViewNotice(string phone, Action stop, Action? recall = null)
{
    private volatile bool hidden;
    private volatile bool trayShows;

    public string Phone => phone;

    public Action Stop => stop;

    public bool Hidden => hidden;

    /// <summary>
    /// Set once the tray's mark and Stop row are up, and taken back when they are not: the card then returns, even one
    /// the owner had hidden.
    /// </summary>
    public bool TrayShows
    {
        get => trayShows;
        set
        {
            trayShows = value;
            if (!value && hidden)
            {
                hidden = false;
                recall?.Invoke();
            }
        }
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

/// <summary>Every view going on, and among them those whose card is hidden, which the tray speaks for.</summary>
internal sealed class HiddenViews
{
    private readonly Lock gate = new();
    private readonly List<ViewNotice> live = [];
    private readonly List<ViewNotice> views = [];

    public static HiddenViews Shared { get; } = new();

    /// <summary>Raised on the thread that changed either list.</summary>
    public event Action? Changed;

    /// <summary>The views whose card is hidden.</summary>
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

    /// <summary>The views going on, card or no card, oldest first.</summary>
    public IReadOnlyList<ViewNotice> Live
    {
        get
        {
            lock (gate)
            {
                return [.. live];
            }
        }
    }

    public void Began(ViewNotice view)
    {
        lock (gate)
        {
            live.Add(view);
        }

        Changed?.Invoke();
    }

    public void Ended(ViewNotice view)
    {
        lock (gate)
        {
            live.Remove(view);
            views.Remove(view);
        }

        Changed?.Invoke();
    }

    public void Add(ViewNotice view)
    {
        lock (gate)
        {
            if (!views.Contains(view))
            {
                views.Add(view);
            }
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
