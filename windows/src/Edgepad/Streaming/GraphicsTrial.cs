using Edgepad.Trust;
using Microsoft.Win32;

namespace Edgepad.Streaming;

/// <summary>
/// A mark on disk around a graphics path, for the crash inside a driver that no catch sees and that would come again at
/// every try. It goes down before the path starts and is taken away once the path has run a few seconds, or has ended or
/// fallen back in order. Found still there, it keeps that path off until Edgepad or a graphics driver has another
/// version. One per path and view, used from one thread.
/// </summary>
/// <remarks>
/// ponytail: two views of one name that overlap share the file, so the later one may go by the processor, or lose its
/// mark to the earlier one's end; a mark for each view if that ever shows.
/// </remarks>
internal sealed class GraphicsTrial(string file, Func<string> versions, Func<long> clock)
{
    private const long ProvenMs = 5000;
    private const string DisplayCards = @"SYSTEM\CurrentControlSet\Control\Class\{4d36e968-e325-11ce-bfc1-08002be10318}";

    private bool marked;
    private long madeAt;

    /// <summary>The trial of the path called <paramref name="name"/>, its mark beside the settings.</summary>
    public static GraphicsTrial For(string name) => new(
        Path.Combine(UserFolder.Current, $"{name}.mark"),
        () => $"Edgepad {Program.Version}, drivers {DriverVersions()}",
        () => Environment.TickCount64);

    /// <summary>Puts the mark down; false, saying why, when the path is not to be tried.</summary>
    public bool Begin(out string why)
    {
        why = "";
        try
        {
            var now = versions();
            if (File.Exists(file) && File.ReadAllText(file) == now)
            {
                why = $"the graphics path did not come back from its last start ({now})";
                return false;
            }

            Directory.CreateDirectory(Path.GetDirectoryName(file)!);
            using (var mark = new FileStream(file, FileMode.Create, FileAccess.Write, FileShare.None))
            {
                mark.Write(System.Text.Encoding.UTF8.GetBytes(now));
                // A driver can take the whole machine with it.
                mark.Flush(flushToDisk: true);
            }

            (marked, madeAt) = (true, -1);
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or System.Security.SecurityException)
        {
            why = $"the graphics path cannot be marked: {e.Message}";
            return false;
        }
    }

    /// <summary>A picture went through the path; the few seconds count from the first.</summary>
    public void Made()
    {
        if (madeAt < 0)
        {
            madeAt = clock();
        }
    }

    /// <summary>Takes the mark away once the path has run long enough.</summary>
    public void Check()
    {
        if (marked && madeAt >= 0 && clock() - madeAt >= ProvenMs)
        {
            End();
        }
    }

    /// <summary>The path ended or fell back in order.</summary>
    public void End()
    {
        if (!marked)
        {
            return;
        }

        marked = false;
        try
        {
            File.Delete(file);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The graphics path's mark stayed: {e.Message}");
        }
    }

    // From the registry, so that nothing of a driver runs before the mark is down.
    private static string DriverVersions()
    {
        using var cards = Registry.LocalMachine.OpenSubKey(DisplayCards);
        var found = new SortedSet<string>(StringComparer.Ordinal);
        // The numbered keys are the cards; the others are not for an ordinary account to read.
        foreach (var name in cards?.GetSubKeyNames().Where(name => name.All(char.IsAsciiDigit)) ?? [])
        {
            using var card = cards!.OpenSubKey(name);
            if (card?.GetValue("DriverVersion") is string version)
            {
                found.Add(version);
            }
        }

        return string.Join(' ', found);
    }
}
