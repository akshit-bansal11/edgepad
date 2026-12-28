using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad;

// Who looks at this laptop, and whether a phone's camera is in use here: rows on top that stop it, a red mark on the
// icon and the tooltip.
internal sealed partial class TrayContext
{
    private readonly List<ToolStripItem> stopRows = [];
    private readonly List<ToolStripItem> allowRows = [];
    private string? viewer;
    private bool cameraOnly;

    private bool HiddenView => stopRows.Count > 0;

    private string TooltipFor(string status) => TrayStatus.Tooltip(
        viewer is null ? status : (cameraOnly ? Strings.Viewing_Camera : Strings.Viewing_Now).Fill(viewer),
        MaxTooltipLength);

    // Raised on any thread.
    private void OnViews() => PostToUi(ApplyViews);

    private void ApplyViews()
    {
        if (disposed)
        {
            return;
        }

        foreach (var row in stopRows)
        {
            menu.Items.Remove(row);
            row.Dispose();
        }

        stopRows.Clear();
        foreach (var row in allowRows)
        {
            menu.Items.Remove(row);
            row.Dispose();
        }

        allowRows.Clear();
        var names = TrayRows.Viewers(LiveViews.Shared.All.Select(view => view.Phone), LaptopCamera.In(pin.Folder).Status.Phone);
        foreach (var name in names)
        {
            var label = Strings.Viewing_StopName.Fill(name);
            stopRows.Add(Row(label.Replace("&", "&&", StringComparison.Ordinal), Icons.Close, () => StopViewing(name)));
        }

        if (phoneCamera.State == CameraHostState.Live)
        {
            stopRows.Add(Row(Strings.Tray_StopCamera, Icons.Close, phoneCamera.Stop));
        }

        // On top of the attention group, after the header and its separator.
        for (var i = 0; i < stopRows.Count; i++)
        {
            menu.Items.Insert(i + 2, stopRows[i]);
        }

        // Under them, the way back for each phone that was stopped.
        foreach (var (address, name) in ViewBlocks.Shared.All)
        {
            var label = Strings.Viewing_AllowName.Fill(name);
            var row = Row(label.Replace("&", "&&", StringComparison.Ordinal), Icons.Eye, () => ViewBlocks.Shared.Allow(address));
            menu.Items.Insert(stopRows.Count + 2 + allowRows.Count, row);
            allowRows.Add(row);
        }

        viewer = names.Count > 0 ? names[0] : null;
        cameraOnly = viewer is not null && LiveViews.Shared.All.All(view => view.Phone != viewer);
        ApplyTrayIcon();
        icon.Text = TooltipFor(shownNow?.Text ?? "Edgepad");
        RestyleIfOpen();
    }

    private static void StopViewingScreen(string name)
    {
        foreach (var view in LiveViews.Shared.All.Where(view => view.Phone == name))
        {
            view.Stop();
        }
    }

    private void StopViewing(string name)
    {
        StopViewingScreen(name);
        var lens = LaptopCamera.In(pin.Folder);
        if (lens.Status.Phone == name)
        {
            lens.StopHolder();
        }
    }
}
