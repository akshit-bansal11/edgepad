namespace Edgepad.Macros;

/// <summary>
/// Whether a path may be read without anyone having asked for it. Merely looking at a file on another machine makes
/// Windows sign in there, handing that server this user's password hash, so only a path on this laptop passes: a drive
/// letter and its root, on a drive that is not a network one. Every other spelling (UNC with either slash, device and
/// <c>\??\</c> prefixes, a relative path, an address) does not.
/// </summary>
internal static class LocalPath
{
    public static bool Is(string? path, Func<string, bool>? networkDrive = null)
    {
        var plain = path?.Trim().Trim('"').Trim().Replace('/', '\\');
        return plain is [var letter, ':', '\\', ..]
            && char.IsAsciiLetter(letter)
            && !(networkDrive ?? IsNetwork)(plain[..3]);
    }

    /// <summary>
    /// The file a macro's picture may be read from, or null. A full path must pass <see cref="Is"/>. A bare name is looked
    /// for where pressing it would: <paramref name="folders"/> in order, then <paramref name="appPath"/>'s registration.
    /// What is found must pass too, and no place that does not is so much as looked at. A relative path with folders in it
    /// finds nothing.
    /// </summary>
    public static string? Find(
        string path,
        Func<string, bool> exists,
        IEnumerable<string> folders,
        Func<string, string?> appPath,
        Func<string, bool>? networkDrive = null)
    {
        bool There(string candidate) => Is(candidate, networkDrive) && exists(candidate);

        if (path.AsSpan().IndexOfAny('\\', '/', ':') >= 0)
        {
            return There(path) ? path : null;
        }

        string[] names = Path.HasExtension(path) ? [path] : [path + ".exe", path + ".com", path + ".bat", path + ".cmd"];
        var found = folders.SelectMany(folder => names.Select(name => folder.TrimEnd('\\') + "\\" + name)).FirstOrDefault(There);
        if (found is not null || appPath(names[0])?.Trim().Trim('"') is not { } registered)
        {
            return found;
        }

        return There(registered) ? registered : null;
    }

    private static bool IsNetwork(string root) => new DriveInfo(root).DriveType == DriveType.Network;
}
