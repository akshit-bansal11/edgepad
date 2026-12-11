using System.Diagnostics;
using System.Globalization;

namespace Edgepad;

/// <summary>
/// At startup, copies the operating system's own record of a crash of Edgepad into <see cref="Log"/>, so a crash the
/// process could not log itself (a runtime failure in a finalizer, a native fault) leaves evidence. The OS-specific part
/// is a command's output split into records; this keeps the last-start time, picks the records and caps what is copied.
/// </summary>
internal static class CrashEvidence
{
    private const int MaxRecords = 3;
    private const int MaxChars = 64 * 1024;

    /// <summary>
    /// Returns the start time stored in <paramref name="file"/>, or null when there is none (a first run, or an unreadable
    /// file), and stores <paramref name="now"/> in its place. Never throws.
    /// </summary>
    public static DateTimeOffset? SwapLastStart(string file, DateTimeOffset now)
    {
        DateTimeOffset? last = null;
        try
        {
            if (File.Exists(file)
                && DateTimeOffset.TryParse(File.ReadAllText(file), CultureInfo.InvariantCulture, DateTimeStyles.RoundtripKind, out var read))
            {
                last = read;
            }

            Directory.CreateDirectory(Path.GetDirectoryName(file) ?? ".");
            File.WriteAllText(file, now.ToString("O", CultureInfo.InvariantCulture));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or NotSupportedException)
        {
            Log.Write($"Last start time not kept: {e.Message}");
        }

        return last;
    }

    /// <summary>
    /// The first <paramref name="maxRecords"/> of <paramref name="records"/> that mention <paramref name="needle"/>, cut so
    /// that together they stay within <paramref name="maxChars"/>.
    /// </summary>
    public static List<string> Pick(IEnumerable<string> records, string needle, int maxRecords = MaxRecords, int maxChars = MaxChars)
    {
        var picked = new List<string>();
        var left = maxChars;
        foreach (var record in records)
        {
            if (picked.Count >= maxRecords || left <= 0)
            {
                break;
            }

            if (record.Contains(needle, StringComparison.OrdinalIgnoreCase))
            {
                var text = record.Length > left ? record[..left] : record;
                picked.Add(text);
                left -= text.Length;
            }
        }

        return picked;
    }

    /// <summary>Writes each picked record to the log, headed by where it came from.</summary>
    public static void Copy(string source, IEnumerable<string> records, string needle)
    {
        foreach (var record in Pick(records, needle))
        {
            Log.Write($"Crash record from {source}:{Environment.NewLine}{record.Trim()}");
        }
    }

    /// <summary>
    /// Standard output of <paramref name="file"/> run with <paramref name="args"/>, or null when it is missing, fails to
    /// start or does not finish within <paramref name="timeout"/> (then killed). A non-zero exit still returns its output:
    /// coredumpctl exits 1 when there is nothing to show.
    /// </summary>
    public static string? Run(string file, IEnumerable<string> args, TimeSpan timeout)
    {
        try
        {
            var info = new ProcessStartInfo(file)
            {
                RedirectStandardOutput = true,
                RedirectStandardError = true,
                UseShellExecute = false,
                CreateNoWindow = true,
            };
            foreach (var arg in args)
            {
                info.ArgumentList.Add(arg);
            }

            using var process = Process.Start(info);
            if (process is null)
            {
                return null;
            }

            var output = process.StandardOutput.ReadToEndAsync();
            _ = process.StandardError.ReadToEndAsync();
            if (!process.WaitForExit(timeout))
            {
                process.Kill(entireProcessTree: true);
                return null;
            }

            return output.GetAwaiter().GetResult();
        }
        catch (Exception e) when (e is System.ComponentModel.Win32Exception or InvalidOperationException or IOException)
        {
            Log.Write($"{file} could not be run: {e.Message}");
            return null;
        }
    }
}
