namespace Edgepad.Platform;

/// <summary>
/// Copies systemd's record of a crash of Edgepad since the previous start (coredumpctl) into the log. Does nothing where
/// coredumpctl is not installed.
/// </summary>
internal static class CrashRecord
{
    private static readonly TimeSpan Timeout = TimeSpan.FromSeconds(10);

    /// <summary>Runs on the thread pool; never throws.</summary>
    public static void CopyNewAsync() => _ = Task.Run(CopyNew);

    private static void CopyNew()
    {
        try
        {
            var last = CrashEvidence.SwapLastStart(Path.Combine(Xdg.CacheFolder, "last-start"), DateTimeOffset.Now);
            if (last is null)
            {
                return;
            }

            var since = last.Value.LocalDateTime.ToString("yyyy-MM-dd HH:mm:ss", System.Globalization.CultureInfo.InvariantCulture);
            var text = CrashEvidence.Run("coredumpctl", ["info", "--no-pager", "--since", since], Timeout);
            if (string.IsNullOrWhiteSpace(text))
            {
                return;
            }

            // Each entry starts at its "PID:" line; the newest is last, so reverse to copy the newest first.
            var records = text.Split("           PID:", StringSplitOptions.RemoveEmptyEntries).Reverse();
            CrashEvidence.Copy("coredumpctl", records, "edgepad");
        }
        catch (Exception e)
        {
            Log.Write($"Crash records not copied: {e.Message}");
        }
    }
}
