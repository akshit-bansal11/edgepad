using System.ComponentModel;
using System.Runtime.InteropServices;
using System.Text;

namespace Edgepad.Transfer;

/// <summary>
/// The two ways a checked part gets to its place: a rename that never copies, and, for a destination on another volume, a
/// flushed copy under a temporary name beside it. <see cref="File.Move(string, string)"/> is not used: across volumes it copies
/// straight into the final name, and an app that quits mid-copy leaves a cut-off file there.
/// </summary>
internal static class PartMove
{
    /// <summary>Ends the name of a copy still being made in the destination; nothing else is named so.</summary>
    internal const string TemporaryExtension = ".edgepad-saving";

    private const int NotSameDevice = 17;
    private const int Exists = 17;
    private const int CrossDevice = 18;

    /// <summary>
    /// Renames without ever copying or overwriting. False when <paramref name="to"/> is on another volume; throws
    /// <see cref="IOException"/> when the name is taken or the rename fails.
    /// </summary>
    internal static bool Rename(string from, string to)
    {
        if (OperatingSystem.IsWindows())
        {
            if (MoveFileEx(Extended(from), Extended(to), 0))
            {
                return true;
            }

            var error = Marshal.GetLastPInvokeError();
            return error == NotSameDevice ? false : throw Failed(error);
        }

        // A link never replaces a file, so a name taken meanwhile is never overwritten.
        var (source, target) = (Utf8(from), Utf8(to));
        if (Link(source, target) == 0)
        {
            try
            {
                File.Delete(from);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                // The file is in its place; a part that stays is purged by age.
            }

            return true;
        }

        var linkError = Marshal.GetLastPInvokeError();
        if (linkError == CrossDevice)
        {
            return false;
        }

        // A file system without hard links (vfat): a rename, after a look, as it would overwrite.
        if (linkError == Exists || File.Exists(to) || Directory.Exists(to))
        {
            throw Failed(linkError);
        }

        if (RenameUnix(source, target) == 0)
        {
            return true;
        }

        var renameError = Marshal.GetLastPInvokeError();
        return renameError == CrossDevice ? false : throw Failed(renameError);
    }

    /// <summary>Copies to a new file and flushes it to disk. On Windows the alternate streams (Mark of the Web) go along.</summary>
    internal static void Copy(string from, string to)
    {
        File.Copy(from, to, overwrite: false);
        // Shared, so a virus scanner or indexer already reading the new file does not fail the save.
        using var copy = new FileStream(to, FileMode.Open, FileAccess.Write, FileShare.ReadWrite | FileShare.Delete);
        copy.Flush(flushToDisk: true);
    }

    // A C string: UTF-8 with its terminating zero, so no string is marshalled.
    private static byte[] Utf8(string path) => Encoding.UTF8.GetBytes(path + '\0');

    private static IOException Failed(int error) => new(new Win32Exception(error).Message);

    // Past MAX_PATH the raw call needs the prefix that File.Move would have added itself.
    private static string Extended(string path)
    {
        if (path.Length < 248 || path.StartsWith(@"\\?\", StringComparison.Ordinal))
        {
            return path;
        }

        var full = Path.GetFullPath(path);
        return full.StartsWith(@"\\", StringComparison.Ordinal) ? @"\\?\UNC\" + full[2..] : @"\\?\" + full;
    }

    [DllImport("kernel32.dll", EntryPoint = "MoveFileExW", CharSet = CharSet.Unicode, ExactSpelling = true, SetLastError = true)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool MoveFileEx(string from, string to, uint flags);

    [DllImport("libc", EntryPoint = "link", SetLastError = true)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern int Link(byte[] from, byte[] to);

    [DllImport("libc", EntryPoint = "rename", SetLastError = true)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern int RenameUnix(byte[] from, byte[] to);
}
