using System.Globalization;
using System.Runtime.InteropServices;
using System.Text;
using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad;

// What the tray says for a view whose card the owner hid: a mark on the icon, the tooltip and a Stop row per phone.
internal sealed partial class TrayContext
{
    private static readonly CompositeFormat ViewingText = CompositeFormat.Parse(Strings.Viewing_Now);
    private static readonly CompositeFormat StopText = CompositeFormat.Parse(Strings.Viewing_StopName);

    private readonly List<ToolStripItem> stopRows = [];

    private bool HiddenView => stopRows.Count > 0;

    // The tooltip's words: the hidden view comes before the status.
    private static string TooltipFor(string status) => TrayStatus.Tooltip(
        HiddenViews.Shared.All is [var first, ..] ? string.Format(CultureInfo.CurrentCulture, ViewingText, first.Phone) : status,
        MaxTooltipLength);

    // Straight away on the tray's thread, so the card knows before it hides whether the tray took over.
    private void OnHiddenViews()
    {
        if (SynchronizationContext.Current == ui)
        {
            ApplyHiddenViews();
        }
        else
        {
            ui.Post(_ => ApplyHiddenViews(), null);
        }
    }

    private void ApplyHiddenViews()
    {
        foreach (var row in stopRows)
        {
            menu.Items.Remove(row);
            row.Dispose();
        }

        stopRows.Clear();
        var views = HiddenViews.Shared.All;
        foreach (var view in views)
        {
            var row = Row(string.Format(CultureInfo.CurrentCulture, StopText, view.Phone).Replace("&", "&&", StringComparison.Ordinal), Icons.Close, view.Stop);
            menu.Items.Insert(stopRows.Count, row);
            stopRows.Add(row);
        }

        ApplyTrayIcon();
        icon.Text = TooltipFor(shownNow?.Text ?? "Edgepad");

        // With no taskbar there is no icon to see.
        var there = icon.Visible && FindWindowW("Shell_TrayWnd", null) != 0;
        foreach (var view in views)
        {
            view.TrayShows = there;
        }
    }

    // The app's tray speaks for a view only while it has said so (DesktopMark). Raised on any thread.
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

    private void ApplyMark() => mark.Apply(FindWindowW("Shell_TrayWnd", null) != 0);

    [LibraryImport("user32.dll", StringMarshalling = StringMarshalling.Utf16)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint FindWindowW(string className, string? windowName);
}
