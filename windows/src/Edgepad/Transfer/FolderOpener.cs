using System.Diagnostics;

namespace Edgepad.Transfer;

/// <summary>
/// Shows an <see cref="OpenTarget"/> in Explorer. Explorer is started itself, with no shell in between; a Windows path cannot
/// hold a quote, so quoting it is enough to keep a name from reading as anything else.
/// </summary>
internal static class FolderOpener
{
    /// <summary>Explorer's command line for <paramref name="target"/>. Its <c>/select,</c> takes the quotes around the path alone.</summary>
    internal static string Arguments(OpenTarget target) => target.Select ? $"/select,\"{target.Path}\"" : $"\"{target.Path}\"";

    public static void Open(OpenTarget target)
    {
        // Gone since: moved or deleted by the owner, and there is nothing to show.
        if (target.Path.Contains('"') || (!Directory.Exists(target.Path) && !File.Exists(target.Path)))
        {
            return;
        }

        var explorer = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Windows), "explorer.exe");
        try
        {
            using var _ = Process.Start(new ProcessStartInfo(explorer, Arguments(target)) { UseShellExecute = false });
        }
        catch (Exception e) when (e is System.ComponentModel.Win32Exception or InvalidOperationException)
        {
            Log.Write($"A folder could not be opened: {e.GetType().Name}");
        }
    }
}
