namespace Edgepad.Transfer;

/// <summary>What <see cref="FolderWalker.Walk"/> found. <paramref name="Items"/> is empty when <paramref name="TooMany"/> is true.</summary>
/// <param name="Items">The files, in a stable order, with their wire names.</param>
/// <param name="Bytes">Their total size.</param>
/// <param name="Skipped">Entries left out: a name or depth the wire refuses, or something unreadable.</param>
/// <param name="TooMany">The folder holds more than the file limit: nothing is sent, and the caller says so.</param>
internal readonly record struct FolderPlan(IReadOnlyList<SendItem> Items, ulong Bytes, int Skipped, bool TooMany);

/// <summary>Lists a folder's files for sending, as <see cref="SendItem"/>s named <c>Top/sub/file</c>.</summary>
internal static class FolderWalker
{
    /// <summary>
    /// Every file under <paramref name="root"/>, in ordinal name order, so a retry sends the same order. Empty folders, symbolic
    /// links and junctions (anything reparse-pointed) are skipped, and so is a path <see cref="WirePath.Clean"/> refuses once each
    /// name is cleaned. More than <paramref name="maxFiles"/> files is refused whole. <paramref name="nameTop"/> may give the top folder
    /// another name on the wire, for a second folder of one name in the same batch.
    /// </summary>
    public static FolderPlan Walk(string root, int maxFiles = WirePath.MaxFiles, Func<string, string>? nameTop = null)
    {
        var items = new List<SendItem>();
        var bytes = 0UL;
        var skipped = 0;
        var tooMany = false;
        var top = SafeFileName.Clean(Path.GetFileName(Path.TrimEndingDirectorySeparator(root)));
        var start = new DirectoryInfo(root);
        if (top is not null && start.Exists)
        {
            top = nameTop?.Invoke(top) ?? top;
            Visit(start, top);
            if (items.Count > 0)
            {
                var announce = new FolderAnnouncement(items.Count, bytes, top);
                items = [.. items.Select(item => item with { Announce = announce })];
            }
        }

        return tooMany ? new FolderPlan([], 0, skipped, true) : new FolderPlan(items, bytes, skipped, false);

        void Visit(DirectoryInfo directory, string wire)
        {
            List<FileSystemInfo> entries;
            try
            {
                entries = [.. directory.EnumerateFileSystemInfos().OrderBy(e => e.Name, StringComparer.Ordinal)];
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                skipped++;
                return;
            }

            foreach (var entry in entries)
            {
                if (tooMany)
                {
                    return;
                }

                if (entry.Attributes.HasFlag(FileAttributes.ReparsePoint))
                {
                    continue;
                }

                // Cleaned here as the receiver cleans a single file's name: "10:30" is a fine name on Linux and a Mac, and the
                // path check refuses a colon whole, for the drive letter it could be.
                if (SafeFileName.Clean(entry.Name) is not { } name || WirePath.Clean($"{wire}/{name}") is not { } child)
                {
                    skipped++;
                    continue;
                }

                if (entry is DirectoryInfo sub)
                {
                    Visit(sub, child);
                }
                else if (items.Count >= maxFiles)
                {
                    tooMany = true;
                }
                else if (entry is FileInfo file)
                {
                    try
                    {
                        bytes += (ulong)file.Length;
                        items.Add(new SendItem(file.FullName, child));
                    }
                    catch (Exception e) when (e is IOException or UnauthorizedAccessException)
                    {
                        skipped++;
                    }
                }
            }
        }
    }
}
