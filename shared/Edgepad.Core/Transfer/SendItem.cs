namespace Edgepad.Transfer;

/// <summary>
/// One file to send: where it is on this device, and the name the other device gets (<c>Top/sub/file.txt</c> in a folder). The
/// files of one folder share one <paramref name="Announce"/>, sent just before whichever of them goes first: the first in the list may be too
/// big or unreadable. Kept with the files and not by the folder's name, since two folders of one name can wait in the same queue.
/// </summary>
internal readonly record struct SendItem(string Path, string WireName, FolderAnnouncement? Announce = null)
{
    /// <summary>A single file: its own name goes on the wire.</summary>
    public static SendItem Of(string path) => new(path, System.IO.Path.GetFileName(path));
}
