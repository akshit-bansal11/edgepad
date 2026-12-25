using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Dashboard;
using Edgepad.Net;
using Edgepad.Transfer;
using Edgepad.Ui;
using Edgepad.Updates;
using Microsoft.Win32;

namespace Edgepad;

internal sealed partial class TrayContext
{
    private static MenuRow Row(string text, string glyph, Action run, string? hint = null)
    {
        var row = new MenuRow(text, glyph) { Hint = hint };
        row.Click += (_, _) => run();
        return row;
    }

    /// <summary>
    /// Opens the menu exactly as a right-click does. The shell only dismisses a tray menu cleanly when its
    /// owner took the foreground first, and NotifyIcon does that in a private method rather than a public one;
    /// showing the strip directly works, but can leave it open after a click elsewhere. So the private method is
    /// asked for by name, with the plain Show as the fallback should a WinForms release rename it.
    /// </summary>
    private void ShowMenu()
    {
        var show = typeof(NotifyIcon).GetMethod(
            "ShowContextMenu", System.Reflection.BindingFlags.Instance | System.Reflection.BindingFlags.NonPublic);
        if (show is not null)
        {
            show.Invoke(icon, null);
        }
        else
        {
            menu.Show(Cursor.Position);
        }
    }

    private void OpenLog()
    {
        if (File.Exists(Log.FilePath))
        {
            Open(Log.FilePath, Strings.What_Log);
        }
    }

    /// <summary>Hands a file or a link to whatever Windows opens it with, as a double-click would.</summary>
    private void Open(string target, string what)
    {
        try
        {
            using var _ = Process.Start(new ProcessStartInfo(target) { UseShellExecute = true });
        }
        catch (Exception e) when (e is Win32Exception or InvalidOperationException or FileNotFoundException)
        {
            // No default browser or editor, or the shell refused the handler. A menu item must never
            // take the tray app down with it: an unhandled exception here ends the process.
            Log.Write($"Could not open {what}: {e.Message}");
            Balloon(Strings.Open_Failed.Fill(what), ToolTipIcon.Warning);
        }
    }

    private void OnPreferenceChanged(object sender, UserPreferenceChangedEventArgs e)
    {
        if (e.Category == UserPreferenceCategory.General)
        {
            ui.Post(_ => ApplyTrayIcon(), null);
        }
    }

    /// <summary>
    /// Shows the tile that suits the taskbar, with a dot in the corner while a phone is connected, since across the room
    /// the icon is all the owner sees. Anything missing or failing leaves the icon as it is.
    /// </summary>
    private void ApplyTrayIcon()
    {
        Icon? next = null;
        try
        {
            var name = Palette.TaskbarIsDark ? "Edgepad.Assets.tray-dark.ico" : "Edgepad.Assets.tray-light.ico";
            using var stream = typeof(TrayContext).Assembly.GetManifestResourceStream(name);
            if (stream is null)
            {
                return;
            }

            // The size the tray draws at, so the shell does not scale a large icon down and soften the dot.
            next = new Icon(stream, SystemInformation.SmallIconSize);
            Icon shown = next;
            Icon? dot = null;
            nint handle = 0;
            if (wasConnected || updateReady || HiddenView)
            {
                using var bitmap = next.ToBitmap();
                using (var graphics = Graphics.FromImage(bitmap))
                {
                    graphics.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias;
                    var size = Math.Max(4, bitmap.Width * 0.42f);
                    using var ring = new SolidBrush(Palette.TaskbarIsDark ? Color.Black : Color.White);
                    if (wasConnected)
                    {
                        var spot = new RectangleF(bitmap.Width - size, bitmap.Height - size, size - 1, size - 1);
                        using var fill = new SolidBrush(Theme.Connected);
                        graphics.FillEllipse(ring, RectangleF.Inflate(spot, 1.2f, 1.2f));
                        graphics.FillEllipse(fill, spot);
                    }

                    if (HiddenView)
                    {
                        // Top left and larger than the others: someone is looking at this screen.
                        var spot = new RectangleF(0, 0, size * 1.35f, size * 1.35f);
                        using var fill = new SolidBrush(Palette.Current.Danger);
                        graphics.FillEllipse(ring, RectangleF.Inflate(spot, 1.2f, 1.2f));
                        graphics.FillEllipse(fill, spot);
                    }

                    if (updateReady)
                    {
                        // Top right, opposite the connected dot, so both can show at once.
                        var spot = new RectangleF(bitmap.Width - size, 0, size - 1, size - 1);
                        using var fill = new SolidBrush(Palette.Current.Accent);
                        graphics.FillEllipse(ring, RectangleF.Inflate(spot, 1.2f, 1.2f));
                        graphics.FillEllipse(fill, spot);
                    }
                }

                handle = bitmap.GetHicon();
                dot = Icon.FromHandle(handle);
                shown = dot;
            }

            // Only now are the previous icons let go: a failure above leaves them in place and in use.
            icon.Icon = shown;
            var oldDot = dotted;
            var oldHandle = dottedHandle;
            dotted = dot;
            dottedHandle = handle;
            themed?.Dispose();
            themed = next;
            next = null;
            oldDot?.Dispose();
            if (oldHandle != 0)
            {
                Theme.DestroyIcon(oldHandle);
            }
        }
        catch (Exception e) when (e is ArgumentException or IOException or Win32Exception or ExternalException)
        {
            // GetHicon reports a GDI+ failure as a plain ExternalException.
            next?.Dispose();
            Log.Write($"The tray icon could not follow the taskbar theme: {e.Message}");
        }
    }

    /// <summary>The exe's own icon (ApplicationIcon in the project), or the stock one when it cannot be read.</summary>
    private static Icon? ExeIcon()
    {
        try
        {
            return Environment.ProcessPath is { } exe ? Icon.ExtractAssociatedIcon(exe) : null;
        }
        catch (Exception e) when (e is ArgumentException or IOException or Win32Exception or UnauthorizedAccessException)
        {
            Log.Write($"The exe icon could not be read: {e.Message}");
            return null;
        }
    }
}
