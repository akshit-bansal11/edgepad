using Edgepad.Streaming;

namespace Edgepad.Ui;

/// <summary>The rows of the tray menu under its header.</summary>
internal enum TrayRow
{
    Viewer,
    StopCamera,
    Update,
    NetworkProblem,
    Firewall,
    Bluetooth,
    RestartAdmin,
    Driver,
    ShowScreen,
    ShowCamera,
    SendFile,
    Transfers,
    ClipboardHistory,
    Macros,
    Cameras,

    /// <summary>Set up and remove, for Act as display; only where a driver package is beside the program.</summary>
    ActAsDisplay,
    Clipboard,
    Notifications,
    PairPhone,
    Connections,
    Integrations,
    Settings,
    Quit,
}

/// <summary>The tray menu's order and the rules of its rows, apart from the tray so that they can be tested.</summary>
internal static class TrayRows
{
    /// <summary>Top to bottom, a separator between groups: attention, do, shared with the phone, phones, setup, quit.</summary>
    public static readonly IReadOnlyList<IReadOnlyList<TrayRow>> Groups =
    [
        [TrayRow.Viewer, TrayRow.StopCamera, TrayRow.Update, TrayRow.NetworkProblem, TrayRow.Firewall, TrayRow.Bluetooth, TrayRow.RestartAdmin, TrayRow.Driver],
        [TrayRow.ShowScreen, TrayRow.ShowCamera, TrayRow.SendFile, TrayRow.Transfers, TrayRow.ClipboardHistory, TrayRow.Macros],
        [TrayRow.Cameras, TrayRow.ActAsDisplay, TrayRow.Clipboard, TrayRow.Notifications],
        [TrayRow.PairPhone, TrayRow.Connections],
        [TrayRow.Integrations, TrayRow.Settings],
        [TrayRow.Quit],
    ];

    /// <summary>Shows a separator only between two rows that show: never two in a row, never one at an end.</summary>
    public static void Trim(ToolStripItemCollection items)
    {
        ToolStripSeparator? pending = null;
        var any = false;
        foreach (ToolStripItem item in items)
        {
            if (item is ToolStripSeparator separator)
            {
                separator.Available = false;
                pending = any ? separator : pending;
            }
            else if (item is not HeaderRow && item.Available)
            {
                if (pending is not null)
                {
                    pending.Available = true;
                    pending = null;
                }

                any = true;
            }
        }
    }

    /// <summary>"Show phone screen": stops while it shows, and is dimmed with the reason when it cannot be asked for.</summary>
    public static (string Text, bool Enabled, string? Hint) Screen(bool showing, StreamRefusal? refusal) =>
        showing ? (Strings.Menu_StopScreen, true, null) : (Strings.Tray_ShowScreen, refusal is null, Why(refusal));

    /// <summary>"Show phone camera", the same way.</summary>
    public static (string Text, bool Enabled, string? Hint) Camera(bool showing, StreamRefusal? refusal) =>
        showing ? (Strings.Menu_StopPhoneCamera, true, null) : (Strings.Tray_ShowCamera, refusal is null, Why(refusal));

    private static string? Why(StreamRefusal? refusal) => refusal switch
    {
        StreamRefusal.NoPhone => Strings.Window_NoPhone,
        StreamRefusal.NeedsNetwork => Strings.Window_NeedsNetwork,
        StreamRefusal.OldPhone => Strings.Menu_OldPhone,
        _ => null,
    };

    /// <summary>The phones looking at this laptop, its screen or its camera, each named once.</summary>
    public static IReadOnlyList<string> Viewers(IEnumerable<string> screen, string? camera) =>
        [.. screen.Concat(camera is null ? [] : [camera]).Distinct(StringComparer.Ordinal)];
}
