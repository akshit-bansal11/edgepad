namespace Edgepad;

// The app names the viewer beside its tray icon.
internal sealed partial class TrayContext
{
    // Raised on the sending thread.
    private void OnViews() => PostToUi(Publish);
}
