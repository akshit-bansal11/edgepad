using Edgepad.Streaming;

namespace Edgepad.DesktopApp;

/// <summary>
/// Whether the app's tray speaks for the views of this screen, which alone lets their cards be hidden. It does only while
/// the app has said that its tray shows the stop row for the viewer it was last told of; a view whose card the tray stops
/// speaking for gets the card back. UI thread only.
/// </summary>
internal sealed class DesktopMark(HiddenViews views)
{
    private string? published;
    private string? marked;

    /// <summary>The name the app is told of: that of the oldest view going on, or none.</summary>
    public string? Viewer => views.Live is [var first, ..] ? DesktopLimit.Cut(first.Phone, DesktopLimit.Name) : null;

    /// <summary>The app is being told of <paramref name="viewer"/>: what it confirmed before is of no use for another.</summary>
    public void Published(string? viewer)
    {
        if (viewer != published)
        {
            published = viewer;
            marked = null;
        }
    }

    /// <summary>The app's tray shows the stop row for <paramref name="viewer"/>; null, it shows none.</summary>
    public void Marked(string? viewer) => marked = viewer;

    /// <summary>Tells every view whether the tray speaks for it. With no taskbar there is no mark to see.</summary>
    public void Apply(bool taskbar)
    {
        var shows = taskbar && marked is not null && marked == published;
        foreach (var view in views.Live)
        {
            view.TrayShows = shows;
        }
    }

    /// <summary>The app is gone without being asked to go: nobody may watch on, so every view stops at once.</summary>
    public void Died()
    {
        foreach (var view in views.Live)
        {
            view.Stop();
        }

        Gone();
    }

    /// <summary>There is no app: every card that was hidden returns.</summary>
    public void Gone()
    {
        marked = null;
        Apply(taskbar: false);
    }
}
