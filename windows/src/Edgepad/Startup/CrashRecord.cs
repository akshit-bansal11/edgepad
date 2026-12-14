using System.Globalization;
using Edgepad.Trust;

namespace Edgepad.Startup;

/// <summary>
/// Copies Windows' own record of a crash of Edgepad since the previous start (the Application event log: .NET Runtime
/// 1026, Application Error 1000) into the log. Reads it with wevtutil, which needs no package.
/// </summary>
internal static class CrashRecord
{
    private static readonly TimeSpan Timeout = TimeSpan.FromSeconds(15);

    /// <summary>Runs on the thread pool; never throws.</summary>
    public static void CopyNewAsync() => _ = Task.Run(CopyNew);

    private static void CopyNew()
    {
        try
        {
            var last = CrashEvidence.SwapLastStart(Path.Combine(UserFolder.Current, "last-start.txt"), DateTimeOffset.Now);
            if (last is null)
            {
                return;
            }

            var since = last.Value.UtcDateTime.ToString("yyyy-MM-dd'T'HH:mm:ss.fff'Z'", CultureInfo.InvariantCulture);
            var query = $"*[System[(EventID=1026 or EventID=1000) and TimeCreated[@SystemTime>='{since}']]]";
            // Full path: a bare name would also look beside the exe, where a planted wevtutil.exe would run.
            var wevtutil = Path.Combine(Environment.SystemDirectory, "wevtutil.exe");
            var xml = CrashEvidence.Run(wevtutil, ["qe", "Application", $"/q:{query}", "/c:200", "/rd:true", "/f:xml"], Timeout);
            if (string.IsNullOrWhiteSpace(xml))
            {
                return;
            }

            CrashEvidence.Copy("the Application event log", xml.Split("<Event ", StringSplitOptions.RemoveEmptyEntries), "Edgepad");
        }
        catch (Exception e)
        {
            Log.Write($"Crash records not copied: {e.Message}");
        }
    }
}
