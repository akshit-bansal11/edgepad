using Edgepad.Streaming;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class TrayRowsTests
{
    private static readonly TrayRow[] Do = [TrayRow.ShowScreen, TrayRow.ShowCamera, TrayRow.SendFile, TrayRow.ClipboardHistory, TrayRow.Macros];
    private static readonly TrayRow[] Rest =
        [TrayRow.Cameras, TrayRow.Clipboard, TrayRow.Notifications, TrayRow.PairPhone, TrayRow.Connections, TrayRow.Integrations, TrayRow.Settings, TrayRow.Quit];

    // The attention rows of the usual states: no phone ever paired, on Wi-Fi, on Bluetooth, being viewed, update waiting.
    [Theory]
    [InlineData(new[] { (int)TrayRow.Bluetooth }, "Bluetooth|ShowScreen ShowCamera SendFile ClipboardHistory Macros")]
    [InlineData(new int[0], "ShowScreen ShowCamera SendFile ClipboardHistory Macros")]
    [InlineData(new[] { (int)TrayRow.Viewer }, "Viewer|ShowScreen ShowCamera SendFile ClipboardHistory Macros")]
    [InlineData(new[] { (int)TrayRow.Update }, "Update|ShowScreen ShowCamera SendFile ClipboardHistory Macros")]
    public void RowsKeepTheirOrderWithASeparatorBetweenGroups(int[] attention, string top)
    {
        using var menu = new ContextMenuStrip();
        var shown = attention.Select(row => (TrayRow)row).Concat(Do).Concat(Rest).ToHashSet();
        foreach (var group in TrayRows.Groups)
        {
            menu.Items.Add(new ToolStripSeparator());
            foreach (var row in group)
            {
                menu.Items.Add(new ToolStripMenuItem { Name = row.ToString(), Available = shown.Contains(row) });
            }
        }

        TrayRows.Trim(menu.Items);

        var text = string.Join(' ', menu.Items.Cast<ToolStripItem>().Where(item => item.Available)
            .Select(item => item is ToolStripSeparator ? "|" : item.Name)).Replace(" | ", "|", StringComparison.Ordinal);
        Assert.Equal(top + "|Cameras Clipboard Notifications|PairPhone Connections|Integrations Settings|Quit", text);
    }

    [Fact]
    public void HiddenRowsNeverLeaveADoubledOrDanglingSeparator()
    {
        using var menu = new ContextMenuStrip();
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(new ToolStripMenuItem("a"));
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(new ToolStripMenuItem("b") { Available = false });
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(new ToolStripMenuItem("c"));
        menu.Items.Add(new ToolStripSeparator());

        TrayRows.Trim(menu.Items);

        var separators = menu.Items.OfType<ToolStripSeparator>().Select(item => item.Available);
        Assert.Equal([false, false, true, false], separators);
    }

    [Fact]
    public void TheCameraRowStopsWhileShowingAndSaysWhyItCannotStart()
    {
        Assert.Equal((Strings.Menu_StopPhoneCamera, true, null), TrayRows.Camera(true, StreamRefusal.NoPhone));
        Assert.Equal((Strings.Tray_ShowCamera, true, null), TrayRows.Camera(false, null));
        Assert.Equal((Strings.Tray_ShowCamera, false, Strings.Window_NeedsNetwork), TrayRows.Camera(false, StreamRefusal.NeedsNetwork));
    }

    [Fact]
    public void TheScreenRowStopsWhileShowingAndSaysWhyItCannotStart()
    {
        Assert.Equal((Strings.Menu_StopScreen, true, null), TrayRows.Screen(true, StreamRefusal.NeedsNetwork));
        Assert.Equal((Strings.Tray_ShowScreen, true, null), TrayRows.Screen(false, null));
        Assert.Equal((Strings.Tray_ShowScreen, false, Strings.Window_NoPhone), TrayRows.Screen(false, StreamRefusal.NoPhone));
        Assert.Equal((Strings.Tray_ShowScreen, false, Strings.Window_NeedsNetwork), TrayRows.Screen(false, StreamRefusal.NeedsNetwork));
        Assert.Equal((Strings.Tray_ShowScreen, false, Strings.Menu_OldPhone), TrayRows.Screen(false, StreamRefusal.OldPhone));
    }

    [Fact]
    public void APhoneThatSeesScreenAndCameraIsNamedOnce() =>
        Assert.Equal(["Pixel", "Tab"], TrayRows.Viewers(["Pixel", "Tab", "Pixel"], "Tab"));
}
