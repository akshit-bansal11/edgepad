using System.Runtime.InteropServices;

namespace Edgepad;

// The app's tray speaks for a view whose card the owner closed, and only while it has said that it does (DesktopMark).
internal sealed partial class TrayContext
{
    // Raised on any thread. Straight away on the UI's, so the card knows before it hides whether the tray took over.
    private void OnViews()
    {
        if (SynchronizationContext.Current == ui)
        {
            ViewsChanged();
        }
        else
        {
            PostToUi(ViewsChanged);
        }
    }

    private void ViewsChanged()
    {
        Publish();
        ApplyMark();
    }

    // With no taskbar there is no icon to see.
    private void ApplyMark() => mark.Apply(FindWindowW("Shell_TrayWnd", null) != 0);

    [LibraryImport("user32.dll", StringMarshalling = StringMarshalling.Utf16)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint FindWindowW(string className, string? windowName);
}
