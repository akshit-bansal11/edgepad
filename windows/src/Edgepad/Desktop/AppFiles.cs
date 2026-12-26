using System.Runtime.InteropServices;
using System.Security.AccessControl;
using System.Security.Cryptography;
using System.Security.Principal;
using Microsoft.Win32.SafeHandles;

namespace Edgepad.DesktopApp;

/// <summary>
/// Puts the files carried inside the exe on disk, and holds them open so that what was checked is what runs. An elevated
/// engine starts them with its own rights, so there they must sit where only administrators can write.
/// </summary>
internal static partial class AppFiles
{
    private const FileSystemRights Writes = FileSystemRights.WriteData | FileSystemRights.AppendData
        | FileSystemRights.WriteExtendedAttributes | FileSystemRights.DeleteSubdirectoriesAndFiles | FileSystemRights.WriteAttributes
        | FileSystemRights.Delete | FileSystemRights.ChangePermissions | FileSystemRights.TakeOwnership
        // GENERIC_WRITE and GENERIC_ALL, which an entry may carry unmapped.
        | (FileSystemRights)0x50000000;

    private static readonly SecurityIdentifier Administrators = new(WellKnownSidType.BuiltinAdministratorsSid, null);

    private static readonly SecurityIdentifier LocalSystem = new(WellKnownSidType.LocalSystemSid, null);

    private static readonly SecurityIdentifier[] Trusted =
    [
        Administrators,
        LocalSystem,
        // TrustedInstaller, which owns Program Files.
        new("S-1-5-80-956008885-3418522649-1831038044-1853292631-2271478464"),
    ];

    /// <summary>The known folder everything goes under: Program Files when elevated, the user's own otherwise.</summary>
    public static string Anchor(bool elevated) => Environment.GetFolderPath(
        elevated ? Environment.SpecialFolder.ProgramFiles : Environment.SpecialFolder.LocalApplicationData);

    /// <summary>Edgepad's folder below <see cref="Anchor"/>; the camera's files go in <c>app\version</c>.</summary>
    public static string Root(bool elevated) => Path.Combine(Anchor(elevated), "Edgepad");

    /// <summary>
    /// Makes <paramref name="relative"/> below <paramref name="anchor"/> and returns it. Each folder on the way is refused if
    /// it is a link or junction, or, with <paramref name="adminOnly"/>, if anyone but an administrator can write to it.
    /// </summary>
    public static string Folder(string anchor, string relative, bool adminOnly)
    {
        var path = anchor;
        foreach (var part in relative.Split(Path.DirectorySeparatorChar, StringSplitOptions.RemoveEmptyEntries))
        {
            path = Path.Combine(path, Plain(part));
            // One call creates and locks. A folder already there is left as it is, and judged below: never repaired.
            var folder = adminOnly
                ? Locked(new DirectorySecurity(), InheritanceFlags.ContainerInherit | InheritanceFlags.ObjectInherit).CreateDirectory(path)
                : Directory.CreateDirectory(path);
            folder.Refresh();
            RefuseLink(folder.Attributes, path);
            if (adminOnly)
            {
                RefuseWritable(folder.GetAccessControl(), path);
            }
        }

        return path;
    }

    /// <summary>
    /// Makes each of <paramref name="names"/> in the folder equal to its resource, and returns them open so that nothing can
    /// write, delete or rename them. The caller keeps the streams until the program it started from them has exited.
    /// </summary>
    public static IReadOnlyList<FileStream> Prepare(
        Func<string, Stream> resource, IReadOnlyList<string> names, string anchor, string relative, bool adminOnly)
    {
        var folder = Folder(anchor, relative, adminOnly);
        var held = new List<FileStream>(names.Count);
        try
        {
            foreach (var name in names)
            {
                held.Add(Place(resource, name, Path.Combine(folder, Plain(name)), adminOnly));
            }

            return held;
        }
        catch
        {
            held.ForEach(stream => stream.Dispose());
            throw;
        }
    }

    /// <summary>
    /// The path Windows itself gives the held file, with no link left in it, and refused unless it is
    /// <paramref name="expected"/>. That path is the one to start: the held file is what was checked.
    /// </summary>
    public static string RealPath(FileStream held, string expected)
    {
        var buffer = new char[1024];
        var length = (int)GetFinalPathNameByHandle(held.SafeFileHandle, buffer, (uint)buffer.Length, 0);
        return length > 0 && length < buffer.Length
            ? Same(new string(buffer, 0, length), expected)
            : throw new InvalidDataException("The real path of a camera file is unknown");
    }

    /// <summary>
    /// The path Windows itself gives a folder: every junction, subst drive and mapped drive in it followed, a network
    /// share as <c>\\server\share</c>.
    /// </summary>
    public static string RealFolder(string folder)
    {
        // No access asked, shared with everyone; FILE_FLAG_BACKUP_SEMANTICS is what lets a folder be opened.
        using var handle = CreateFile(folder, 0, 7, 0, 3, 0x02000000, 0);
        var buffer = new char[1024];
        var length = handle.IsInvalid ? 0 : (int)GetFinalPathNameByHandle(handle, buffer, (uint)buffer.Length, 0);
        return length > 0 && length < buffer.Length
            ? Unprefixed(new string(buffer, 0, length))
            : throw new IOException($"The real path of {folder} is unknown");
    }

    /// <summary>A final path without its <c>\\?\</c>; <c>\\?\UNC\server\share</c> becomes <c>\\server\share</c>.</summary>
    internal static string Unprefixed(string final) =>
        final.StartsWith(@"\\?\UNC\", StringComparison.OrdinalIgnoreCase) ? @"\\" + final[8..]
        : final.StartsWith(@"\\?\", StringComparison.Ordinal) ? final[4..]
        : final;

    /// <summary>Takes <paramref name="final"/> without its <c>\\?\</c> when it names <paramref name="expected"/>, in any case.</summary>
    internal static string Same(string final, string expected)
    {
        var path = Unprefixed(final);
        return string.Equals(path, Path.GetFullPath(expected), StringComparison.OrdinalIgnoreCase)
            ? path
            : throw new InvalidDataException("A camera file is not where it was put");
    }

    [LibraryImport("kernel32.dll", EntryPoint = "CreateFileW", StringMarshalling = StringMarshalling.Utf16, SetLastError = true)]
    private static partial SafeFileHandle CreateFile(string name, uint access, uint share, nint security, uint disposition, uint flags, nint template);

    [LibraryImport("kernel32.dll", EntryPoint = "GetFinalPathNameByHandleW", StringMarshalling = StringMarshalling.Utf16, SetLastError = true)]
    private static partial uint GetFinalPathNameByHandle(SafeFileHandle file, [Out] char[] path, uint length, uint flags);

    /// <summary>Removes every version folder but <paramref name="keep"/>. One still in use stays.</summary>
    public static void Prune(string appRoot, string keep)
    {
        if (!Directory.Exists(appRoot))
        {
            return;
        }

        foreach (var folder in new DirectoryInfo(appRoot).GetDirectories())
        {
            if (string.Equals(folder.Name, keep, StringComparison.OrdinalIgnoreCase) || folder.Attributes.HasFlag(FileAttributes.ReparsePoint))
            {
                continue;
            }

            try
            {
                folder.Delete(recursive: true);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"An old app folder stayed: {e.GetType().Name}");
            }
        }
    }

    /// <summary>Whether only SYSTEM, administrators and TrustedInstaller can change what carries this security.</summary>
    internal static bool OnlyAdminsCanWrite(FileSystemSecurity security) =>
        security.GetOwner(typeof(SecurityIdentifier)) is SecurityIdentifier owner && Trusted.Contains(owner)
        && security.GetAccessRules(true, true, typeof(SecurityIdentifier)).Cast<FileSystemAccessRule>().All(rule =>
            rule.AccessControlType != AccessControlType.Allow
            || (rule.FileSystemRights & Writes) == 0
            // Not for this object: what it covers is checked where it lands.
            || rule.PropagationFlags.HasFlag(PropagationFlags.InheritOnly)
            || Trusted.Contains((SecurityIdentifier)rule.IdentityReference));

    private static FileStream Place(Func<string, Stream> resource, string name, string path, bool adminOnly)
    {
        byte[] wanted;
        using (var source = resource(name))
        {
            wanted = SHA256.HashData(source);
        }

        if (File.Exists(path))
        {
            var existing = Hold(path, adminOnly);
            if (SHA256.HashData(existing).AsSpan().SequenceEqual(wanted))
            {
                return existing;
            }

            existing.Dispose();
        }

        var temporary = $"{path}.{Guid.NewGuid():N}.tmp";
        try
        {
            using (var source = resource(name))
            using (var target = Create(temporary, adminOnly))
            {
                source.CopyTo(target);
            }

            File.Move(temporary, path, overwrite: true);
        }
        finally
        {
            File.Delete(temporary);
        }

        var held = Hold(path, adminOnly);
        if (SHA256.HashData(held).AsSpan().SequenceEqual(wanted))
        {
            return held;
        }

        held.Dispose();
        throw new InvalidDataException($"{name} changed while it was written");
    }

    private static FileStream Create(string path, bool adminOnly) => adminOnly
        ? new FileInfo(path).Create(
            FileMode.CreateNew, FileSystemRights.Write, FileShare.None, 4096, FileOptions.None, Locked(new FileSecurity(), InheritanceFlags.None))
        : new FileStream(path, FileMode.CreateNew, FileAccess.Write, FileShare.None);

    /// <summary>
    /// Owned by Administrators, nothing inherited from above: SYSTEM and Administrators may do all, Users may read and run.
    /// </summary>
    private static T Locked<T>(T security, InheritanceFlags inherit)
        where T : FileSystemSecurity
    {
        security.SetOwner(Administrators);
        security.SetAccessRuleProtection(isProtected: true, preserveInheritance: false);
        foreach (var (who, rights) in new[]
        {
            (LocalSystem, FileSystemRights.FullControl),
            (Administrators, FileSystemRights.FullControl),
            (new SecurityIdentifier(WellKnownSidType.BuiltinUsersSid, null), FileSystemRights.ReadAndExecute),
        })
        {
            security.AddAccessRule(new FileSystemAccessRule(who, rights, inherit, PropagationFlags.None, AccessControlType.Allow));
        }

        return security;
    }

    /// <summary>Opens the file so that others can only read it, and checks what was opened.</summary>
    private static FileStream Hold(string path, bool adminOnly)
    {
        var stream = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read);
        try
        {
            RefuseLink(File.GetAttributes(path), path);
            if (adminOnly)
            {
                RefuseWritable(stream.GetAccessControl(), path);
            }

            return stream;
        }
        catch
        {
            stream.Dispose();
            throw;
        }
    }

    /// <summary>A bare file or folder name: nothing that leads elsewhere.</summary>
    private static string Plain(string name) =>
        name is "" or "." or ".." || name.IndexOfAny(Path.GetInvalidFileNameChars()) >= 0
            ? throw new ArgumentException($"{name} is not a file name", nameof(name))
            : name;

    private static void RefuseLink(FileAttributes attributes, string path)
    {
        if (attributes.HasFlag(FileAttributes.ReparsePoint))
        {
            throw new UnauthorizedAccessException($"{path} is a link");
        }
    }

    private static void RefuseWritable(FileSystemSecurity security, string path)
    {
        if (!OnlyAdminsCanWrite(security))
        {
            throw new UnauthorizedAccessException($"{path} can be written without administrator rights");
        }
    }
}
