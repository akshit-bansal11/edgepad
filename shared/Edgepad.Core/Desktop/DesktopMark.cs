using Edgepad.Streaming;

namespace Edgepad.DesktopApp;

/// <summary>
/// The views of this screen as far as the app is concerned: it names the viewer beside its tray icon, which is a
/// convenience and not the sign that a view is running, and its death ends every view. UI thread only.
/// </summary>
internal sealed class DesktopMark(HiddenViews views)
{
    /// <summary>The name the app is told of: that of the oldest view going on, or none.</summary>
    public string? Viewer => views.Live is [var first, ..] ? DesktopLimit.Cut(first.Phone, DesktopLimit.Name) : null;

    /// <summary>The app is gone without being asked to go: nobody may watch on, so every view stops at once.</summary>
    public void Died()
    {
        foreach (var view in views.Live)
        {
            view.Stop();
        }
    }
}
