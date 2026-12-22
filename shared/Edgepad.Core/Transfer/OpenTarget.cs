namespace Edgepad.Transfer;

/// <summary>
/// What "Open folder" shows once a transfer ends: <paramref name="Path"/> itself, or with <paramref name="Select"/> the
/// folder holding it, with it picked out. Pure.
/// </summary>
internal sealed record OpenTarget(string Path, bool Select)
{
    /// <summary>
    /// What a send that began with <paramref name="path"/> shows: a folder itself, a file picked out in its folder. A folder
    /// named Name.{CLSID} is a shell object to Explorer: it is picked out, never opened.
    /// </summary>
    public static OpenTarget Sent(string path) =>
        new(path, !Directory.Exists(path) || System.IO.Path.GetFileName(path).Contains(".{", StringComparison.Ordinal));

    /// <summary>
    /// The received folder a saved file belongs to, or the file picked out in the save folder; null for anything that is not
    /// inside <paramref name="destination"/>. The names below it are the peer's, so nothing outside is ever offered.
    /// </summary>
    public static OpenTarget? Received(string destination, string saved)
    {
        var relative = System.IO.Path.GetRelativePath(destination, System.IO.Path.GetFullPath(saved));
        var separator = System.IO.Path.DirectorySeparatorChar;
        if (System.IO.Path.IsPathRooted(relative) || relative is "." or ".." || relative.StartsWith($"..{separator}", StringComparison.Ordinal))
        {
            return null;
        }

        var cut = relative.IndexOf(separator);
        if (cut < 0)
        {
            return new OpenTarget(System.IO.Path.Combine(destination, relative), Select: true);
        }

        // A folder named Name.{CLSID} is a shell object to Explorer: it is picked out, never opened.
        var top = relative[..cut];
        return new OpenTarget(System.IO.Path.Combine(destination, top), top.Contains(".{", StringComparison.Ordinal));
    }
}
