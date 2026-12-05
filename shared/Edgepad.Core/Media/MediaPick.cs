namespace Edgepad.Media;

/// <summary>
/// One media player as a laptop sees it at one moment. <paramref name="Id"/> stays the same while the player runs (an app
/// id, a bus name) and is never a title. <paramref name="InFront"/>: one of its windows is the topmost app window on some
/// display (not minimized, not hidden).
/// </summary>
internal readonly record struct MediaPlayer(string Id, bool Playing, bool InFront);

/// <summary>
/// Which player the phone's media card shows, and so which one every media control goes to. The same rules on Windows,
/// Linux and (in Swift, MediaPick.swift) the Mac:
/// 1. exactly one player playing: that one;
/// 2. several playing: the playing one in front; with none of them in front, the one that started playing last; a tie
///    keeps the previous choice;
/// 3. nothing playing: the one player open, in front or not (a lone paused player stays on the card, and on Wayland,
///    where nothing is ever in front, it is still shown); with several open, the previous choice while it is still
///    open, so a player paused from the phone stays on the card and Play reaches it, whichever window is on top;
///    with no previous choice, the one in front; else nothing.
/// Not thread-safe: each laptop calls it from one place at a time.
/// </summary>
internal sealed class MediaPick
{
    // When each playing player started playing, on the caller's clock; a player leaves when it stops.
    private readonly Dictionary<string, long> since = new(StringComparer.Ordinal);

    // Open players in the order they were first seen; the order the phone's swipe cycles through.
    private readonly List<string> order = [];

    private string? pinned;
    private long pinnedAt;

    /// <summary>The id of the player the last <see cref="Choose"/> picked; null for nothing.</summary>
    public string? Chosen { get; private set; }

    /// <summary>Number of open players, in the stable first-seen order.</summary>
    public int Count => order.Count;

    /// <summary>0-based place of the chosen player among the open ones; 0 when nothing is chosen.</summary>
    public int Index => Chosen is null ? 0 : Math.Max(0, order.IndexOf(Chosen));

    /// <summary>
    /// A manual choice at <paramref name="now"/>. It holds until another player starts playing after it or the pinned
    /// player closes; then the usual rules take over again.
    /// </summary>
    public void Pin(string id, long now)
    {
        pinned = id;
        pinnedAt = now;
        Chosen = id;
    }

    /// <summary>
    /// Pins the next (+1) or previous (-1) open player, wrapping. False and nothing changed with fewer than two players.
    /// </summary>
    public bool Switch(int delta, long now)
    {
        if (order.Count < 2)
        {
            return false;
        }

        var next = order[(((Index + delta) % order.Count) + order.Count) % order.Count];
        Pin(next, now);
        return true;
    }

    /// <summary>
    /// True while a pin at <paramref name="at"/> on <paramref name="id"/> still stands: the player is open and no other
    /// one started playing since. The pinned player starting itself, from Play on the card, keeps it.
    /// </summary>
    internal static bool PinHolds(
        IReadOnlyList<MediaPlayer> players,
        IReadOnlyDictionary<string, long> since,
        string? id,
        long at) =>
        id is not null && players.Any(p => p.Id == id) && !since.Any(entry => entry.Key != id && entry.Value > at);

    /// <summary>
    /// Picks from <paramref name="players"/> at <paramref name="now"/>, any clock that only goes forward, and remembers the
    /// answer. Logs one line when the answer changes: counts and the player's id, never a title.
    /// </summary>
    public string? Choose(IReadOnlyList<MediaPlayer> players, long now)
    {
        foreach (var id in since.Keys.Where(id => !players.Any(p => p.Playing && p.Id == id)).ToList())
        {
            since.Remove(id);
        }

        foreach (var player in players)
        {
            if (player.Playing)
            {
                since.TryAdd(player.Id, now);
            }
        }

        order.RemoveAll(id => !players.Any(p => p.Id == id));
        foreach (var player in players)
        {
            if (!order.Contains(player.Id))
            {
                order.Add(player.Id);
            }
        }

        if (!PinHolds(players, since, pinned, pinnedAt))
        {
            pinned = null;
        }

        var next = pinned ?? Rule(players, since, Chosen);
        if (next != Chosen)
        {
            Log.Write(
                $"Media card: {next ?? "nothing"} ({players.Count} players, {players.Count(p => p.Playing)} playing, " +
                $"{players.Count(p => p.InFront)} in front)");
        }

        Chosen = next;
        return next;
    }

    /// <summary>The rules themselves, from the players, when each playing one started, and the previous choice.</summary>
    internal static string? Rule(IReadOnlyList<MediaPlayer> players, IReadOnlyDictionary<string, long> since, string? previous)
    {
        var playing = players.Where(p => p.Playing).ToList();
        if (playing.Count == 0)
        {
            if (players.Count == 1)
            {
                return players[0].Id;
            }

            if (previous is not null && players.Any(p => p.Id == previous))
            {
                return previous;
            }

            var front = players.Where(p => p.InFront).ToList();
            return front.Count == 1 ? front[0].Id : null;
        }

        if (playing.Count == 1)
        {
            return playing[0].Id;
        }

        var inFront = playing.Where(p => p.InFront).ToList();
        var pool = inFront.Count > 0 ? inFront : playing;
        var latest = pool.Max(Since);
        var tied = pool.Where(p => Since(p) == latest).ToList();
        if (tied.Count > 1 && previous is not null && tied.Any(p => p.Id == previous))
        {
            return previous;
        }

        return tied[0].Id;

        long Since(MediaPlayer player) => since.TryGetValue(player.Id, out var at) ? at : 0;
    }
}
