namespace Edgepad.Transfer;

/// <summary>
/// Puts the send requests that arrive close together back into one: Explorer starts one process for each selected item, and
/// thirty files are one transfer with one bar. A request is handed on after <see cref="Quiet"/> with nothing new, or
/// <see cref="Longest"/> after the first. At most <see cref="SendPipe.MaxFiles"/> paths are held; the rest count as skipped.
/// Pure; not thread-safe.
/// </summary>
internal sealed class SendGather
{
    internal static readonly TimeSpan Quiet = TimeSpan.FromMilliseconds(400);
    internal static readonly TimeSpan Longest = TimeSpan.FromSeconds(5);

    private readonly List<string> paths = [];
    private readonly HashSet<string> seen = new(StringComparer.OrdinalIgnoreCase);
    private int skipped;
    private int over;
    private DateTimeOffset first;
    private DateTimeOffset last;

    public bool Empty => paths.Count == 0 && skipped == 0 && over == 0;

    public void Add(IReadOnlyList<string> more, int alsoSkipped, DateTimeOffset now, int alsoOver = 0)
    {
        if (Empty)
        {
            first = now;
        }

        last = now;
        skipped += alsoSkipped;
        over += alsoOver;
        foreach (var path in more)
        {
            if (paths.Count >= SendPipe.MaxFiles)
            {
                over++;
            }
            else if (seen.Add(path))
            {
                paths.Add(path);
            }
        }
    }

    /// <summary>How long until what is held is due; zero when it is, null when nothing is held.</summary>
    public TimeSpan? Due(DateTimeOffset now)
    {
        if (Empty)
        {
            return null;
        }

        var quiet = last + Quiet - now;
        var longest = first + Longest - now;
        var wait = quiet < longest ? quiet : longest;
        return wait > TimeSpan.Zero ? wait : TimeSpan.Zero;
    }

    /// <summary>What is held, leaving nothing.</summary>
    public (IReadOnlyList<string> Paths, int Skipped, int Over) Take()
    {
        var taken = (paths.ToArray(), skipped, over);
        paths.Clear();
        seen.Clear();
        skipped = 0;
        over = 0;
        return taken;
    }
}
