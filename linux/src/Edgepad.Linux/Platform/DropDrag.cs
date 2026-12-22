using Edgepad.Trust;

namespace Edgepad.Platform;

/// <summary>
/// <c>drop-circle.txt</c>: the tray's Drop circle switch. On unless the owner turned it off: the circle sends nothing by
/// itself, only files dropped on it.
/// </summary>
internal sealed class DropCircleSetting(string path) : SwitchFile(path, "drop circle", whenUnset: true)
{
    public static DropCircleSetting Shared { get; } = new(Path.Combine(Xdg.ConfigFolder, "drop-circle.txt"));

    /// <summary>Turns the switch over. False means only that it will not survive a restart.</summary>
    public bool Flip() => Set(!Enabled);
}

/// <summary>Where one drag is: nothing, its source asked what it carries, the circle up, the button let go a moment ago.</summary>
internal enum DragPhase
{
    Idle,
    Asked,
    Up,
    Released,
}

/// <summary>
/// Whether the drop circle shows, from the XdndSelection's owner, what it carries and the mouse buttons. A source often
/// keeps the selection after its drag, so the buttons end the drag, not the owner. Pure: the watch feeds it.
/// </summary>
internal sealed class DropDrag
{
    /// <summary>How long the circle outlives the button, so a drop on it still lands.</summary>
    public const long GraceMs = 500;

    private long since;

    public DragPhase Phase { get; private set; }

    public bool Shown => Phase is DragPhase.Up or DragPhase.Released;

    /// <summary>The selection changed hands. With an owner and a button down a drag began; anything else ends the last one.</summary>
    public void Claimed(bool owned, bool held) => Phase = owned && held ? DragPhase.Asked : DragPhase.Idle;

    /// <summary>The source said whether it carries files. Too late when the button is up already.</summary>
    public void Answered(bool files, bool held, long now)
    {
        if (Phase == DragPhase.Asked)
        {
            Phase = files && held ? DragPhase.Up : DragPhase.Idle;
            since = now;
        }
    }

    /// <summary>The buttons as they are now, while the circle shows. It stays as long as one is down, however long the drag.</summary>
    public void Tick(bool held, long now)
    {
        if (Phase == DragPhase.Up && !held)
        {
            Phase = DragPhase.Released;
            since = now;
        }
        else if (Phase == DragPhase.Released && now - since >= GraceMs)
        {
            Phase = DragPhase.Idle;
        }
    }
}

/// <summary>A text/uri-list, as a drag source hands it over.</summary>
internal static class UriList
{
    /// <summary>
    /// Whether the list names a file of this laptop. A link dragged from a browser is a text/uri-list too, and a
    /// file:// URI with a host other than localhost is another machine's. Avalonia reads the paths themselves when the files are dropped.
    /// </summary>
    public static bool HasLocalFile(string list) => list.Split('\n').Any(line =>
        Uri.TryCreate(line.Trim('\r', '\0', ' '), UriKind.Absolute, out var uri) && uri.IsFile
        && (uri.Host.Length == 0 || uri.Host.Equals("localhost", StringComparison.OrdinalIgnoreCase)));
}
