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

    private static bool IsNetwork(string root) => new DriveInfo(root).DriveType == DriveType.Network;
}
