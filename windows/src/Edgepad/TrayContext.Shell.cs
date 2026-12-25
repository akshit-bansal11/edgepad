using System.ComponentModel;
using System.Diagnostics;
using Edgepad.Ui;

namespace Edgepad;

internal sealed partial class TrayContext
{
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
            // No default browser or editor, or the shell refused the handler. A click must never
            // take the engine down with it: an unhandled exception here ends the process.
            Log.Write($"Could not open {what}: {e.Message}");
            Balloon(Strings.Open_Failed.Fill(what), ToolTipIcon.Warning);
        }
    }
}
