namespace Edgepad.Controls;

/// <summary>
/// VLC 3 reports nothing to Windows, so its cover is found in VLC's own cache: it writes each track's cover into
/// <c>%APPDATA%\vlc\art\</c> (under <c>artistalbum\</c> and <c>arturl\</c>) when it first loads it. The title alone does not
/// name the file, so the rule is: the newest picture written at or after the moment the title was first seen. Best effort:
/// a replay of a track whose cover VLC already cached writes no new file, so the card keeps VLC's icon.
/// </summary>
internal static class VlcArt
{
    /// <summary>How far before the title was first seen a cover may have been written (VLC loads it as the track starts).</summary>
    internal static readonly TimeSpan Slack = TimeSpan.FromSeconds(2);

    private const int Tries = 3;
    private const int GapMs = 1500;

    // HW: verify on device (the cache folder and its subfolders are from memory, not checked on a machine with VLC)
    private static readonly string[] Extensions = [".jpg", ".jpeg", ".png"];

    /// <summary>Whether the process name (no ".exe") is VLC's.</summary>
    internal static bool IsVlc(string processName) => processName.Equals("vlc", StringComparison.OrdinalIgnoreCase);

    /// <summary>
    /// The newest picture written at or after <paramref name="since"/>; null when none is, or none has a picture's extension.
    /// </summary>
    internal static string? Pick(IEnumerable<(string Path, DateTime Written)> files, DateTime since) =>
        files
            .Where(f => f.Written >= since && Extensions.Contains(Path.GetExtension(f.Path), StringComparer.OrdinalIgnoreCase))
            .OrderByDescending(f => f.Written)
            .Select(f => f.Path)
            .FirstOrDefault();

    /// <summary>The cover's bytes: tried up to three times, 1.5 s apart, since VLC writes it a moment after the title changes.</summary>
    internal static async Task<byte[]?> FindAsync(DateTime since, CancellationToken ended)
    {
        var root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "vlc", "art");
        for (var attempt = 0; attempt < Tries; attempt++)
        {
            if (attempt > 0)
            {
                await Task.Delay(GapMs, ended);
            }

            if (Directory.Exists(root) && Pick(Files(root), since) is { } path)
            {
                return await File.ReadAllBytesAsync(path, ended);
            }
        }

        return null;
    }

    private static IEnumerable<(string Path, DateTime Written)> Files(string root) =>
        Directory.EnumerateFiles(root, "*", SearchOption.AllDirectories).Select(p => (p, File.GetLastWriteTime(p)));
}
