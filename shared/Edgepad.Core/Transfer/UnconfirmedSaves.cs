namespace Edgepad.Transfer;

/// <summary>
/// The last few files saved whose SAVED may never have reached its sender, in memory only, so that the same file sent again
/// on a later link is not saved a second time. A save stays unconfirmed until its own link hears from the peer
/// <see cref="Grace"/> or more after SAVED was said, or takes another BEGIN: the peer went on. What a dead link was still
/// carrying arrives at once or never, so it confirms nothing. One for the app, as a link has a receiver of its own. Any
/// thread; no timer.
/// </summary>
internal sealed class UnconfirmedSaves
{
    public const int Kept = 8;
    public static readonly TimeSpan Grace = TimeSpan.FromSeconds(2);
    public static readonly TimeSpan Expiry = TimeSpan.FromMinutes(10);

    public static UnconfirmedSaves Shared { get; } = new();

    private readonly Lock gate = new();
    private readonly List<Save> saves = [];

    /// <summary>One file saved: who sent it and as what, where it is and how it was left there, when, and the link that said SAVED.</summary>
    public sealed record Save(string Peer, string Key, ulong Size, string Path, DateTime Written, DateTimeOffset At, object Link)
    {
        /// <summary>Whether the file is still there as it was saved.</summary>
        public bool Unchanged
        {
            get
            {
                var file = new FileInfo(Path);
                return file.Exists && (ulong)file.Length == Size && file.LastWriteTimeUtc == Written;
            }
        }

        public bool Same(Save other) => Peer == other.Peer && Key == other.Key && Size == other.Size;
    }

    public void Add(Save save)
    {
        lock (gate)
        {
            saves.RemoveAll(save.Same);
            saves.Add(save);
            if (saves.Count > Kept)
            {
                saves.RemoveAt(0);
            }
        }
    }

    /// <summary>Something came from the peer on <paramref name="link"/> at <paramref name="now"/>.</summary>
    public void Heard(object link, DateTimeOffset now)
    {
        lock (gate)
        {
            saves.RemoveAll(s => ReferenceEquals(s.Link, link) && now - s.At >= Grace);
        }
    }

    /// <summary>The peer began another file on <paramref name="link"/>: it has had every answer said there.</summary>
    public void WentOn(object link)
    {
        lock (gate)
        {
            saves.RemoveAll(s => ReferenceEquals(s.Link, link));
        }
    }

    /// <summary>The unconfirmed save this file, begun on <paramref name="link"/>, may be again; null when there is none.</summary>
    public Save? Find(string peer, string key, ulong size, object link, DateTimeOffset now)
    {
        lock (gate)
        {
            saves.RemoveAll(s => now - s.At > Expiry);
            return saves.Find(s => s.Peer == peer && s.Key == key && s.Size == size && !ReferenceEquals(s.Link, link));
        }
    }

    public void Forget(Save save)
    {
        lock (gate)
        {
            saves.Remove(save);
        }
    }
}
