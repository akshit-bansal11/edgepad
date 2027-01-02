using System.Collections.Concurrent;
using System.Security.Cryptography;
using System.Text;
using Edgepad.Protocol;
using static System.FormattableString;

namespace Edgepad.Transfer;

/// <summary>
/// Takes one file at a time from the peer, in either direction of a session: XFER_BEGIN, XFER_CHUNKs and XFER_END in, XFER_STATUS
/// out. Chunks must arrive contiguously; one that does not is answered with the bytes held, and the sender restarts there. The
/// file grows as <c>name.size.part</c> in <c>partialFolder</c>, hashed as it arrives, and is only renamed into
/// <c>destination</c> (never over a file, never opened) when the peer's SHA-256 matches; to another volume it is copied under a
/// temporary name there first, so a cut-off file never has the real name. A session that ends keeps the part,
/// and a begin for the same name and size resumes it; parts older than <see cref="TransferLimits.PartialKept"/> go when this
/// is created. Called on the session's read thread; <see cref="Cancel"/> may come from any other.
/// <para>
/// Marking the file (Mark of the Web, the quarantine attribute) is the platform's, in <c>beforeSave</c>, which gets the part before
/// it is moved into <c>destination</c>: a file there is never seen unmarked.
/// </para>
/// </summary>
internal sealed class TransferReceiver : IDisposable
{
    private readonly Lock gate = new();
    private readonly string destination;
    private readonly string partialFolder;
    private readonly Action<XferStatus> reply;
    private readonly Action<string>? arrived;
    private readonly Func<string, long> freeSpace;
    private readonly Func<DateTimeOffset> clock;
    private readonly Action<string>? beforeSave;
    private readonly Action? savingStarted;
    private readonly Func<string, string, bool> rename;
    private readonly Action<string, string> copy;
    private readonly Action<string, ulong, ulong>? progress;
    private readonly Action<string, XferCode>? failed;
    private readonly Action<bool>? pausedChanged;
    private readonly TimeSpan holdWatch;
    private readonly Func<bool> bigFiles;
    private readonly bool bluetooth;
    private readonly int blockBytes;
    private readonly Func<string, string?> volumeFormat;
    private readonly Func<bool> folders;
    private readonly Action<FolderAnnouncement>? folderAnnounced;
    private readonly int maxFolderFiles;
    private Active? active;
    private readonly string peer;
    private readonly Action<byte>? tellStop;
    private readonly UnconfirmedSaves? unconfirmed;
    private bool closed;

    // Names this link in the unconfirmed saves without keeping it alive.
    private readonly object token = new();

    // The BEGIN that came while a file whose sender cancelled was still being saved. Under the gate.
    private XferBegin? next;

    // For the whole app: the destinations whose left-over copies were cleared, and the copies being written now.
    private static readonly ConcurrentDictionary<string, bool> Purged = new(StringComparer.Ordinal);
    private static readonly ConcurrentDictionary<string, bool> Writing = new(StringComparer.Ordinal);
    private readonly long inlineHashBytes;
    private readonly Action<Action> background;

    // The folders taken, by their name on the wire (the first segment): the name each was given here and the files taken. Every one
    // is kept, not only the last: Try again can send a file of an earlier folder after a later one was announced. A folder
    // announced over a cap is kept as full, so its files are refused. The count is of files saved, so a file tried again is not counted twice.
    // For this session only, and that is enough: the phone's Try again runs only on the link that sent the batch,
    // and a reconnect is a new link there (Transfers.retryLast).
    private readonly Dictionary<string, (string Local, int Files)> folderTops = new(StringComparer.Ordinal);

    /// <summary>The name the failed hook gives a file whose own name could not be made safe; language-neutral.</summary>
    internal const string UnnamedFile = "…";

    public TransferReceiver(
        string destination,
        string partialFolder,
        Action<XferStatus> reply,
        Action<string>? arrived = null,
        Func<string, long>? freeSpace = null,
        Func<DateTimeOffset>? now = null,
        Action<string>? beforeSave = null,
        Action<string, ulong, ulong>? progress = null,
        Action<string, XferCode>? failed = null,
        Action<bool>? pausedChanged = null,
        TimeSpan? holdWatch = null,
        Func<bool>? bigFiles = null,
        bool bluetooth = false,
        int blockBytes = BlockDigest.BlockBytes,
        Func<string, string?>? volumeFormat = null,
        Func<bool>? folders = null,
        Action<FolderAnnouncement>? folderAnnounced = null,
        int maxFolderFiles = WirePath.MaxFiles,
        long inlineHashBytes = 32L * 1024 * 1024,
        Action<Action>? background = null,
        Action? savingStarted = null,
        Func<string, string, bool>? rename = null,
        Action<string, string>? copy = null,
        string peer = "",
        UnconfirmedSaves? unconfirmed = null,
        Action<byte>? tellStop = null)
    {
        this.tellStop = tellStop;
        this.peer = peer;
        this.unconfirmed = unconfirmed;
        this.savingStarted = savingStarted;
        this.rename = rename ?? PartMove.Rename;
        this.copy = copy ?? PartMove.Copy;
        this.inlineHashBytes = inlineHashBytes;
        this.background = background ?? (work => _ = Task.Run(work));
        this.folders = folders ?? (() => false);
        this.folderAnnounced = folderAnnounced;
        this.maxFolderFiles = maxFolderFiles;
        this.bigFiles = bigFiles ?? (() => false);
        this.bluetooth = bluetooth;
        this.blockBytes = blockBytes;
        this.volumeFormat = volumeFormat ?? FormatOf;
        this.pausedChanged = pausedChanged;
        this.holdWatch = holdWatch ?? TimeSpan.FromSeconds(5);
        this.destination = destination;
        this.partialFolder = partialFolder;
        this.reply = reply;
        this.arrived = arrived;
        this.freeSpace = freeSpace ?? FreeSpaceOf;
        this.beforeSave = beforeSave;
        this.progress = progress;
        this.failed = failed;
        clock = now ?? (() => DateTimeOffset.UtcNow);
        Purge(clock());

        // The whole destination is walked, which can take long: off this thread, once per app start.
        if (Directory.Exists(destination) && Purged.TryAdd(destination, true))
        {
            this.background(PurgeCopies);
        }
    }

    /// <summary>
    /// Whether the file arriving is quiet on purpose: held by either end, its part is still being read for a resume, or it
    /// is being saved.
    /// </summary>
    public bool Held
    {
        get
        {
            lock (gate)
            {
                return active is { } a && (a.HeldSince is not null || a.Preparing || a.Saving);
            }
        }
    }

    /// <summary>Whether a file is arriving.</summary>
    public bool Busy
    {
        get
        {
            lock (gate)
            {
                DropIfIdle();
                return active is not null;
            }
        }
    }

    /// <summary>
    /// Something came from the peer on the session's own socket, of any kind: what a saved file's SAVED needed to be
    /// confirmed (<see cref="UnconfirmedSaves"/>).
    /// </summary>
    public void Heard() => unconfirmed?.Heard(token, clock());

    public bool Take(XferBegin begin)
    {
        lock (gate)
        {
            unconfirmed?.WentOn(token);
            DropIfIdle();
            answered = null;
            // A "/" in the name is a file of a folder once FEATURE folders is in force (before that the name is cut to its last
            // segment, as always). The part's key is then a hash of the whole path, so two files of one name never share a part.
            var inFolder = begin.Name.Contains('/') && folders();
            var relative = inFolder ? WirePath.Clean(begin.Name) : null;
            var name = inFolder ? relative?[(relative.LastIndexOf('/') + 1)..] : SafeFileName.Clean(begin.Name);
            var key = relative is null ? name : "folder-" + Convert.ToHexStringLower(SHA256.HashData(Encoding.UTF8.GetBytes(relative)))[..32];
            if (active is { Saving: true, Cancelled: true })
            {
                // Held until the save has ended: the sender waits out a PAUSED, then RESUME and READY.
                next = begin;
                Reply(begin.Id, XferCode.Paused, 0);
                return true;
            }

            if (active is { } current)
            {
                // The same file begun again while held: the sender gave up first (its cap runs out before ours) and is
                // back. The held transfer is let go, its part kept, and the begin resumes from it.
                if (current.Saving || current.HeldSince is null || name is null || key != current.Key || begin.Size != current.Size)
                {
                    Reply(begin.Id, XferCode.Busy, 0);
                    return true;
                }

                Finish(deletePart: false);
            }

            // The phone's raw name (control, format, bidi characters) never reaches the UI: the cleaned one or a stand-in.
            var shown = name ?? UnnamedFile;
            var blocks = bigFiles() && !bluetooth;
            var folder = relative is null ? null : Place(relative);
            if (name is null || key is null || begin.Size > TransferLimits.CapFor(blocks, bluetooth)
                || (relative is not null && folder is null))
            {
                Fail(begin.Id, shown, XferCode.Rejected);
                return true;
            }

            try
            {
                Directory.CreateDirectory(destination);
                Directory.CreateDirectory(partialFolder);
                // The part file grows in partialFolder, which can be another volume than the destination it is renamed into.
                // A part held for a resume already has its bytes on disk: only the rest needs room. A destination on another
                // volume takes the whole file.
                var part = new FileInfo(PartPathOf(key, begin.Size));
                var held = part.Exists && (ulong)part.Length <= begin.Size ? part.Length : 0;
                var need = (long)begin.Size - held + TransferLimits.FreeSpaceMargin;
                var moved = SameVolume(destination, partialFolder) ? need : (long)begin.Size + TransferLimits.FreeSpaceMargin;
                if (freeSpace(destination) < moved || freeSpace(partialFolder) < need
                    || (begin.Size >= TransferLimits.FatLimit && (IsFat(destination) || IsFat(partialFolder))))
                {
                    Fail(begin.Id, shown, XferCode.Rejected);
                    return true;
                }

                Open(begin, name, key, blocks, folder, relative?.Split('/')[0]);
            }
            catch (ArgumentException)
            {
                // A destination the volume probe cannot name (a share): free space is unknown, so the file is refused.
                Fail(begin.Id, shown, XferCode.Rejected);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Fail(begin.Id, shown, XferCode.WriteFailed);
            }

            return true;
        }
    }

    /// <summary>
    /// TEXT 50 XFER_FOLDER, sent before the first file of a folder: starts a new folder here, so a second folder of the same name
    /// becomes <c>Name (2)</c>. The counts are the sender's promise and only shown (<c>folderAnnounced</c>); a folder announced over
    /// the file limit or the byte cap has its files refused. False, and dropped, when folders are off or the text is malformed.
    /// An earlier folder of the same wire name loses its entry here, on purpose: the phone's batch starts with no failures to retry,
    /// so Try again never sends a file of an earlier folder, and a second folder of that name sent while the first is still going
    /// out gets another wire name.
    /// </summary>
    public bool TakeFolder(string value)
    {
        if (!folders() || !FolderAnnouncement.TryParse(value, out var announced))
        {
            return false;
        }

        var refused = announced.Files > WirePath.MaxFiles || announced.Bytes > TransferLimits.CapFor(bigFiles(), bluetooth);
        lock (gate)
        {
            folderTops.Remove(announced.Name);
            if (refused)
            {
                folderTops[announced.Name] = (announced.Name, WirePath.MaxFiles);
            }
        }

        if (!refused)
        {
            folderAnnounced?.Invoke(announced);
        }

        return true;
    }

    /// <summary>
    /// Places a file of a folder: the folder under <c>destination</c> that holds <paramref name="relative"/>, the top folder as it is
    /// named here, or null when its folder was announced too big or already holds <see cref="WirePath.MaxFiles"/> files saved (a file tried again is not counted twice). The first file
    /// of a folder gives it a name no file or folder holds. Called with the gate held.
    /// </summary>
    private string? Place(string relative)
    {
        var parts = relative.Split('/');
        var known = folderTops.TryGetValue(parts[0], out var top);
        if (known && top.Files >= maxFolderFiles)
        {
            return null;
        }

        var local = known ? top.Local : SafeFileName.Unique(parts[0], n => Taken(Path.Combine(destination, n)) || Reserved(n));
        if (!known)
        {
            folderTops[parts[0]] = (local, 0);
        }

        parts[0] = local;
        return Path.Combine(parts[..^1]);
    }

    // A name a folder was given here but has no directory for yet (it is made when its first file saves): no other file or folder takes it.
    private bool Reserved(string name) => folderTops.Values.Any(top => string.Equals(top.Local, name, StringComparison.OrdinalIgnoreCase));

    public bool Take(XferChunk chunk)
    {
        lock (gate)
        {
            if (active is not { } a || a.Id != chunk.Id)
            {
                // A sender whose transfer socket broke after END asks with a chunk no part can hold: the last answer is
                // said again, in case it went down with the socket.
                if (active is null && chunk.Offset == ulong.MaxValue && answered is { } last && last.Id == chunk.Id)
                {
                    reply(last);
                    return true;
                }

                return false;
            }

            a.LastChunk = clock();

            // The part is being read or saved on another thread: nothing is written or hashed here.
            if (a.Preparing || a.Saving)
            {
                return true;
            }

            if (chunk.Offset != a.Held)
            {
                Reply(a.Id, XferCode.Progress, a.Held);
                return true;
            }

            // The file is held already, saved: what comes is only counted, and END is checked against it.
            if (a.Copy is not null && a.Held + (ulong)chunk.Data.Length <= a.Size)
            {
                a.Held += (ulong)chunk.Data.Length;
                progress?.Invoke(a.Name, a.Held, a.Size);
                return true;
            }

            if (a.Held + (ulong)chunk.Data.Length > a.Size)
            {
                Finish(deletePart: true);
                Fail(chunk.Id, a.Name, XferCode.Rejected);
                return true;
            }

            try
            {
                a.File.Write(chunk.Data);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                // A full disk is not a bad file: the part and its sidecar stay, for a resume once there is room. Bytes this write
                // did land are the file's own next ones, and a resume hashes the part from disk, as long as it then is.
                Finish(deletePart: false);
                Fail(chunk.Id, a.Name, XferCode.WriteFailed);
                return true;
            }

            if (a.Blocks is { } blocks)
            {
                blocks.Append(chunk.Data, a.Sidecar is { } sidecar ? sidecar.Add : null);
            }
            else
            {
                a.Hash.AppendData(chunk.Data);
            }

            a.Held += (ulong)chunk.Data.Length;
            progress?.Invoke(a.Name, a.Held, a.Size);
            if (a.Held - a.Reported >= TransferLimits.ProgressEveryBytes)
            {
                a.Reported = a.Held;
                Reply(a.Id, XferCode.Progress, a.Held);
            }

            return true;
        }
    }

    public bool Take(XferEnd end)
    {
        lock (gate)
        {
            if (active is not { } a || a.Id != end.Id)
            {
                return false;
            }

            // Short of the size is not a bad file, it is not all of it yet: say where it stands and let the sender go on.
            if (a.Preparing || a.Saving)
            {
                return true;
            }

            if (a.Held != a.Size)
            {
                Reply(a.Id, XferCode.Progress, a.Held);
                return true;
            }

            if (a.Copy is { } copy)
            {
                savingStarted?.Invoke();
                if (a.Size > (ulong)inlineHashBytes)
                {
                    a.Saving = true;
                    background(() => Verify(a, copy, end.Sha256));
                    return true;
                }

                Verify(a, copy, end.Sha256);
                return true;
            }

            if (!CryptographicOperations.FixedTimeEquals(a.Blocks?.Final() ?? a.Hash.GetCurrentHash(), end.Sha256))
            {
                Finish(deletePart: true);
                Fail(end.Id, a.Name, XferCode.BadHash);
                return true;
            }

            // A save can take longer than the phone's silence limit (a destination on another volume is a copy), so a big one
            // leaves the read thread, as a big part's read does. The owner's stall clock stops until the save has ended.
            savingStarted?.Invoke();
            if (a.Size > (ulong)inlineHashBytes)
            {
                a.Saving = true;
                background(() => Save(a));
                return true;
            }

            Save(a);
            return true;
        }
    }

    /// <summary>
    /// The sender's CANCELLED, PAUSED or RESUME. Any other status is the sender's to receive, not this side's. PAUSED holds the
    /// transfer here too (no idle drop). RESUME is answered with READY at the bytes held, unless this end holds it as well,
    /// when <see cref="Resume"/> answers.
    /// </summary>
    public bool Take(XferStatus status)
    {
        lock (gate)
        {
            if (next is { } waiting && waiting.Id == status.Id)
            {
                if (status.Status == (byte)XferCode.Cancelled)
                {
                    next = null;
                }

                return true;
            }

            if (active is not { } a || a.Id != status.Id)
            {
                return false;
            }

            // The file is all here and on its way to its place, so it is kept: a cancel now only says the sender gave up
            // waiting, and its next BEGIN is held until the save has ended.
            if (a.Saving)
            {
                a.Cancelled |= status.Status == (byte)XferCode.Cancelled;
                return true;
            }

            switch (status.Status)
            {
                case (byte)XferCode.Cancelled:
                    Finish(deletePart: true);
                    failed?.Invoke(a.Name, a.StoppedByPeer ? XferCode.Stopped : XferCode.Cancelled);
                    return true;
                case (byte)XferCode.Paused:
                    SetHold(a, peer: true);
                    return true;
                case (byte)XferCode.Resume:
                    SetHold(a, peer: false);
                    a.LastChunk = clock();
                    if (!a.Paused && !a.Preparing)
                    {
                        Reply(a.Id, XferCode.Ready, a.Held);
                    }

                    return true;
                default:
                    return false;
            }
        }
    }

    /// <summary>
    /// Holds the file arriving: the sender is told with PAUSED and stops after its chunk in flight, which is still taken; the
    /// idle drop stops until <see cref="Resume"/>. False when none arrives or it is held already.
    /// </summary>
    public bool Pause()
    {
        lock (gate)
        {
            DropIfIdle();
            if (active is not { Saving: false } a || a.Paused)
            {
                return false;
            }

            SetHold(a, own: true);
            Reply(a.Id, XferCode.Paused, a.Held);
            return true;
        }
    }

    /// <summary>
    /// Lets go of this end's hold: RESUME, then READY at the bytes held so the sender goes on from there. Where the sender
    /// still holds it, only RESUME goes and the sender's own RESUME is answered with the READY. False when this end does not hold it.
    /// </summary>
    public bool Resume()
    {
        lock (gate)
        {
            DropIfIdle();
            if (active is not { } a || !a.Paused)
            {
                return false;
            }

            SetHold(a, own: false);
            a.LastChunk = clock();

            // The part is still being read: its end says RESUME and READY.
            if (a.Preparing)
            {
                return true;
            }

            Reply(a.Id, XferCode.Resume, a.Held);
            if (!a.PeerPaused)
            {
                Reply(a.Id, XferCode.Ready, a.Held);
            }

            return true;
        }
    }

    /// <summary>Stops the file arriving, deletes its part and tells the sender. False when none is, or it is being saved.</summary>
    public bool Cancel()
    {
        lock (gate)
        {
            if (active is not { Saving: false } a)
            {
                return false;
            }

            Finish(deletePart: true);
            tellStop?.Invoke(a.Id);
            Fail(a.Id, a.Name, XferCode.Cancelled);
            return true;
        }
    }

    /// <summary>TEXT XFER_STOP from the sender. False when <paramref name="id"/> is not the file arriving.</summary>
    public bool TakeStop(byte id)
    {
        lock (gate)
        {
            if (active is not { Saving: false } a || a.Id != id)
            {
                return false;
            }

            a.StoppedByPeer = true;
            return true;
        }
    }

    /// <summary>
    /// The session is over: the part stays, for the next BEGIN of the same name and size. A file still arriving is reported
    /// to the failed hook as SESSION_ENDED; one already being saved goes on to be saved.
    /// </summary>
    public void Dispose()
    {
        lock (gate)
        {
            next = null;
            closed = true;
            if (active is { Saving: false } a)
            {
                Finish(deletePart: false);
                failed?.Invoke(a.Name, XferCode.SessionEnded);
            }
        }
    }

    /// <summary>
    /// The free bytes on the volume that holds <paramref name="folder"/>, or -1 when they cannot be read (a share, a drive that
    /// is not ready, anything unknown), which the caller refuses on.
    /// </summary>
    private static long FreeSpaceOf(string folder)
    {
        try
        {
            var mounts = DriveInfo.GetDrives().Select(d => (d.RootDirectory.FullName, (Func<long>)(() => d.IsReady ? d.AvailableFreeSpace : -1))).ToList();
            return FreeSpaceFor(Path.GetFullPath(folder), mounts);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or ArgumentException or NotSupportedException)
        {
            return -1;
        }
    }

    /// <summary>
    /// The free bytes of the mount whose root is the longest prefix of <paramref name="folder"/> (a separate /home beats /),
    /// or -1 when none holds it. The root counts only at a separator, so /home does not hold /homework. Only that mount's
    /// free space is read, so a stale mount elsewhere (a dead FUSE share) that throws on being read cannot refuse the file.
    /// </summary>
    internal static long FreeSpaceFor(string folder, IReadOnlyList<(string Root, Func<long> Free)> mounts)
    {
        var best = MountOf(folder, [.. mounts.Select(m => m.Root)]);
        return best < 0 ? -1 : mounts[best].Free();
    }

    /// <summary>The index of the root that is the longest prefix of <paramref name="folder"/> at a separator, or -1 when none is.</summary>
    private static int MountOf(string folder, IReadOnlyList<string> roots)
    {
        var comparison = OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal;
        var best = -1;
        for (var i = 0; i < roots.Count; i++)
        {
            var root = roots[i];
            var holds = folder.StartsWith(root, comparison)
                && (folder.Length == root.Length || root[^1] == Path.DirectorySeparatorChar || folder[root.Length] == Path.DirectorySeparatorChar);
            if (holds && (best < 0 || root.Length > roots[best].Length))
            {
                best = i;
            }
        }

        return best;
    }

    /// <summary>The file system of the volume that holds <paramref name="folder"/> (FAT32, NTFS, vfat, ext4...), or null when unknown.</summary>
    private static string? FormatOf(string folder)
    {
        try
        {
            var drives = DriveInfo.GetDrives();
            var best = MountOf(Path.GetFullPath(folder), [.. drives.Select(d => d.RootDirectory.FullName)]);
            return best >= 0 && drives[best].IsReady ? drives[best].DriveFormat : null;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or ArgumentException or NotSupportedException)
        {
            return null;
        }
    }

    /// <summary>Whether both folders are on one mount. False when that is unknown, so that room for the whole file is asked for.</summary>
    private static bool SameVolume(string a, string b)
    {
        try
        {
            return SameVolume(Path.GetFullPath(a), Path.GetFullPath(b), [.. DriveInfo.GetDrives().Select(d => d.RootDirectory.FullName)]);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or ArgumentException or NotSupportedException)
        {
            return false;
        }
    }

    internal static bool SameVolume(string a, string b, IReadOnlyList<string> roots) =>
        MountOf(a, roots) is >= 0 and var mount && mount == MountOf(b, roots);

    /// <summary>Whether <paramref name="folder"/> is on a FAT volume, which cannot hold a file of <see cref="TransferLimits.FatLimit"/>.</summary>
    private bool IsFat(string folder) =>
        volumeFormat(folder) is { } format
        && (format.Equals("FAT", StringComparison.OrdinalIgnoreCase)
            || format.Equals("FAT32", StringComparison.OrdinalIgnoreCase)
            || format.Equals("vfat", StringComparison.OrdinalIgnoreCase)
            || format.Equals("msdos", StringComparison.OrdinalIgnoreCase));

    /// <summary>
    /// A transfer that has had no chunk for <see cref="TransferLimits.IdleDrop"/> is let go (its part stays, for a resume), so a
    /// sender that gave up never leaves the receiver answering BUSY, and a sender still there is told with CANCELLED. The owner
    /// hears it as TIMED_OUT.
    /// Called with the gate held.
    /// </summary>
    private void DropIfIdle()
    {
        if (active is not { } a || a.Preparing || a.Saving)
        {
            return;
        }

        // Held by either end: no idle drop, only the cap, and that ends it as CANCELLED, the part kept.
        if (a.HeldSince is { } since)
        {
            if (clock() - since > TransferLimits.PauseCap)
            {
                Finish(deletePart: false);
                Reply(a.Id, XferCode.Cancelled, 0);
                failed?.Invoke(a.Name, XferCode.Cancelled);
            }

            return;
        }

        if (clock() - a.LastChunk > TransferLimits.IdleDrop)
        {
            Finish(deletePart: false);
            Reply(a.Id, XferCode.Cancelled, 0);
            failed?.Invoke(a.Name, XferCode.TimedOut);
        }
    }

    private void Watch(Active a)
    {
        lock (gate)
        {
            if (ReferenceEquals(active, a))
            {
                DropIfIdle();
            }
        }
    }

    // Under the gate: sets this end's hold, the sender's, or both, and tells the owner when the file starts or stops being held.
    private void SetHold(Active a, bool? own = null, bool? peer = null)
    {
        var was = a.Paused || a.PeerPaused;
        a.Paused = own ?? a.Paused;
        a.PeerPaused = peer ?? a.PeerPaused;
        var held = a.Paused || a.PeerPaused;
        a.HeldSince = held ? a.HeldSince ?? clock() : null;
        if (held != was)
        {
            // While held nothing else would look at the clock, so a timer does: the cap shows without a touch.
            a.Watch?.Dispose();
            a.Watch = held ? new Timer(_ => Watch(a), null, holdWatch, holdWatch) : null;
            pausedChanged?.Invoke(held);
        }
    }

    /// <summary>
    /// Opens the part, new or held. With <paramref name="blocks"/> (<c>bigfiles</c> in force) the digest is per block: a sealed
    /// sidecar that matches the part gives the whole blocks' digests and only the tail after them is read; without one the whole
    /// part is read once, as in the plain scheme, and a new sidecar is built from that read.
    /// </summary>
    private void Open(XferBegin begin, string name, string key, bool blocks, string? folder, string? top)
    {
        var partPath = PartPathOf(key, begin.Size);
        var known = blocks ? PartSidecar.Load(partPath, blockBytes) : null;
        var hash = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
        var hasher = blocks ? new BlockHasher(blockBytes) : null;
        FileStream? file = null;
        PartSidecar? sidecar = null;
        try
        {
            file = new FileStream(partPath, FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None);
            if ((ulong)file.Length > begin.Size)
            {
                file.SetLength(0);
                known = null;
            }

            if (hasher is not null && known is not null)
            {
                hasher.Done.AddRange(known);
                file.Position = (long)known.Count * blockBytes;
            }

            // What is held is hashed again from disk: the digest at the far end is of the whole file, not of this run. That
            // can be gigabytes, so a big read runs off the session's read thread, which must go on answering the phone.
            var held = (ulong)file.Length;
            // The same file as one saved whose SAVED was never confirmed, and nothing held of it since: answered as all
            // here but its last byte, so that END brings the digest to check the saved file against. The byte left over
            // lets a mismatch be answered with PROGRESS 0, which every sender takes as a rewind of the whole file.
            var copy = held == 0 && begin.Size > 0 ? unconfirmed?.Find(peer, key, begin.Size, token, clock()) : null;
            if (copy is not null && (!copy.Unchanged || copy.Path != Path.Combine(destination, folder ?? "", Path.GetFileName(copy.Path))))
            {
                copy = null;
            }

            held = copy is null ? held : begin.Size - 1;
            var made = new Active(begin.Id, begin.Size, name, partPath, file, hash)
            {
                Key = key,
                Folder = folder,
                Top = top,
                Held = held,
                Reported = held,
                LastChunk = clock(),
                Blocks = hasher,
                Copy = copy,
                Preparing = file.Length - file.Position > inlineHashBytes,
            };
            if (made.Preparing)
            {
                active = made;

                // PAUSED stops the phone's wait for READY from running out; RESUME and READY follow the read.
                Reply(begin.Id, XferCode.Paused, held);
                background(() => Prepare(made));
                return;
            }

            while (made.ReadHeld())
            {
            }

            sidecar = hasher is null ? null : PartSidecar.Create(partPath, hasher.Done);
            made.Sidecar = sidecar;
            active = made;
            Reply(begin.Id, XferCode.Ready, held);
        }
        catch
        {
            file?.Dispose();
            hash.Dispose();
            hasher?.Dispose();
            sidecar?.Dispose();
            active = null;
            throw;
        }
    }

    // Reads the part held into the digest, then answers. A cancel or an ended session abandons it between two reads.
    private void Prepare(Active a)
    {
        try
        {
            while (a.ReadHeld())
            {
            }

            lock (gate)
            {
                if (!ReferenceEquals(active, a))
                {
                    return;
                }

                a.Sidecar = a.Blocks is null ? null : PartSidecar.Create(a.PartPath, a.Blocks.Done);
                a.Preparing = false;
                a.LastChunk = clock();
                if (!a.Paused)
                {
                    Reply(a.Id, XferCode.Resume, a.Held);
                    Reply(a.Id, XferCode.Ready, a.Held);
                }
            }
        }
        catch (Exception e)
        {
            // Whatever it was, the file must not stay preparing for good, and an exception on this thread is nobody else's.
            Log.Write($"A part could not be read for a resume: {e}");
            lock (gate)
            {
                if (ReferenceEquals(active, a))
                {
                    Finish(deletePart: false);
                    Fail(a.Id, a.Name, XferCode.WriteFailed);
                }
            }
        }
    }

    private string PartPathOf(string key, ulong size) =>
        Path.Combine(partialFolder, Invariant($"{key}.{size}{TransferLimits.PartialExtension}"));

    private void Save(Active a)
    {
        var id = a.Id;
        var size = a.Size;
        string? finalPath = null;
        var source = a.PartPath;
        string? temporary = null;
        try
        {
            // Without the gate when this runs in the background: a frame or the silence watch must not wait on the disk.
            a.File.Flush(flushToDisk: true);
            a.File.Dispose();
            beforeSave?.Invoke(a.PartPath);
            var folder = a.Folder is null ? destination : Path.Combine(destination, a.Folder);
            Directory.CreateDirectory(folder);
            while (finalPath is null)
            {
                // A folder of that name is as much in the way as a file: the move would fail, and keep failing.
                var candidate = Path.Combine(folder, SafeFileName.Unique(a.Name, n => Taken(Path.Combine(folder, n)) || (a.Folder is null && ReservedNow(n))));

                // A rename never overwrites: a file that appeared since the check makes it throw, and the loop names around it.
                try
                {
                    if (rename(source, candidate))
                    {
                        finalPath = candidate;
                    }
                    else if (temporary is null)
                    {
                        // Another volume: the copy is made beside its place, and only a whole one is renamed. The part stays.
                        temporary = Path.Combine(folder, Guid.NewGuid().ToString("N") + PartMove.TemporaryExtension);
                        Writing[temporary] = true;
                        copy(a.PartPath, temporary);
                        source = temporary;
                    }
                    else
                    {
                        throw new IOException("The copy could not be renamed where it was made.");
                    }
                }
                catch (IOException) when (Taken(candidate))
                {
                    // Taken in the meantime: the next pass names around it.
                }
            }
        }
        catch (Exception e)
        {
            // Whatever it was: the transfer must not stay saving for good, and an exception on this thread is nobody else's.
            Log.Write($"A received file could not be saved: {e}");
            finalPath = null;
        }

        if (finalPath is null)
        {
            if (temporary is not null)
            {
                Discard(temporary);
                Writing.TryRemove(temporary, out _);
            }

            lock (gate)
            {
                Finish(deletePart: false);
                Fail(id, a.Name, XferCode.WriteFailed);
            }

            TakeHeldBegin();
            return;
        }

        if (temporary is not null)
        {
            Writing.TryRemove(temporary, out _);
            Discard(a.PartPath);
        }

        lock (gate)
        {
            Finish(deletePart: false);
            Saved(a, finalPath);
        }

        arrived?.Invoke(finalPath);
        TakeHeldBegin();
    }

    // Under the gate, the file at `path`: counts it, keeps it as unconfirmed and says SAVED.
    private void Saved(Active a, string path)
    {
        if (a.Top is { } wire && folderTops.TryGetValue(wire, out var taken))
        {
            folderTops[wire] = (taken.Local, taken.Files + 1);
        }

        try
        {
            unconfirmed?.Add(new(peer, a.Key, a.Size, path, File.GetLastWriteTimeUtc(path), clock(), token));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // Not remembered: a second send of it is saved again.
        }

        Reply(a.Id, XferCode.Saved, a.Size);
    }

    /// <summary>
    /// END of a file answered as held: SAVED, with nothing written, when the saved file is still as it was and has the
    /// sender's digest. Else the file is taken from its start, as any other.
    /// </summary>
    private void Verify(Active a, UnconfirmedSaves.Save copy, byte[] sha256)
    {
        var same = false;
        try
        {
            using var file = new FileStream(copy.Path, FileMode.Open, FileAccess.Read, FileShare.Read);
            var digest = a.Blocks is null ? SHA256.HashData(file) : BlockDigest.Combine(BlockDigest.Of(file, blockBytes));
            same = copy.Unchanged && CryptographicOperations.FixedTimeEquals(digest, sha256);
        }
        catch (Exception e)
        {
            // Whatever it was: unread is not the same file.
            Log.Write($"A saved file could not be checked: {e.Message}");
        }

        lock (gate)
        {
            if (!ReferenceEquals(active, a))
            {
                return;
            }

            if (same)
            {
                Finish(deletePart: true);
                Saved(a, copy.Path);
            }
            else
            {
                unconfirmed?.Forget(copy);
                if (closed || a.Cancelled)
                {
                    Finish(deletePart: true);
                    failed?.Invoke(a.Name, closed ? XferCode.SessionEnded : XferCode.Cancelled);
                }
                else
                {
                    a.Copy = null;
                    a.Saving = false;
                    a.Held = 0;
                    a.Reported = 0;
                    a.LastChunk = clock();
                    Reply(a.Id, XferCode.Progress, 0);
                }
            }
        }

        if (same)
        {
            arrived?.Invoke(copy.Path);
        }

        TakeHeldBegin();
    }

    // After the owner has heard how the saved file ended, so the next file's progress never comes before it.
    private void TakeHeldBegin()
    {
        lock (gate)
        {
            if (next is { } begin)
            {
                next = null;
                Reply(begin.Id, XferCode.Resume, 0);
                _ = Take(begin);
            }
        }
    }

    // A part or copy that will not delete is purged by age.
    private static void Discard(string path)
    {
        try
        {
            File.Delete(path);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"A temporary file could not be deleted: {e.Message}");
        }
    }

    private bool ReservedNow(string name)
    {
        lock (gate)
        {
            return Reserved(name);
        }
    }

    private static bool Taken(string path) => File.Exists(path) || Directory.Exists(path);

    private void Finish(bool deletePart)
    {
        if (active is not { } a)
        {
            return;
        }

        active = null;
        a.Abandon();
        a.Watch?.Dispose();
        try
        {
            a.File.Dispose();
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // Closing writes the buffer once more, and a full disk refuses it again. The file is closed all the same, and the part
            // is whatever reached the disk; let out, this would read as a dead link and drop the phone.
        }

        a.Hash.Dispose();
        a.Blocks?.Dispose();

        // A part kept for a resume gets its sidecar sealed; a part saved (moved away) or deleted takes its sidecar with it.
        if (!deletePart && File.Exists(a.PartPath))
        {
            a.Sidecar?.Seal();
        }
        else
        {
            a.Sidecar?.Delete();
        }

        if (a.HeldSince is not null)
        {
            pausedChanged?.Invoke(false);
        }

        if (!deletePart)
        {
            return;
        }

        try
        {
            File.Delete(a.PartPath);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // A part that will not delete is purged by age.
        }
    }

    private void Purge(DateTimeOffset now)
    {
        try
        {
            // Parts and their sidecars (name.size.part.blocks).
            foreach (var path in Directory.EnumerateFiles(partialFolder, "*" + TransferLimits.PartialExtension + "*"))
            {
                if (now - File.GetLastWriteTimeUtc(path) > TransferLimits.PartialKept)
                {
                    File.Delete(path);
                }
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // No folder yet, or one in use: nothing to purge, or it is purged next time.
        }
    }

    private void PurgeCopies()
    {
        var now = clock();

        // Copies an app that quit mid-save left in the destination: ours by their suffix, and nothing else there is touched.
        try
        {
            // Hidden files are not skipped, as a dot name counts as one on Linux; links are not followed.
            var everywhere = new EnumerationOptions { RecurseSubdirectories = true, AttributesToSkip = FileAttributes.ReparsePoint };
            foreach (var path in Directory.EnumerateFiles(destination, "*" + PartMove.TemporaryExtension, everywhere))
            {
                if (!Writing.ContainsKey(path) && now - File.GetLastWriteTimeUtc(path) > TransferLimits.PartialKept)
                {
                    File.Delete(path);
                }
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // As above.
        }
    }

    /// <summary>Tells the sender and the owner's UI that a file ended badly. Called with the gate held, so the callee only enqueues.</summary>
    private void Fail(byte id, string name, XferCode code)
    {
        Reply(id, code, 0);
        failed?.Invoke(name, code);
    }

    // The last answer that ended a file, for a sender that asks again. Cleared by the next BEGIN.
    private XferStatus? answered;

    private void Reply(byte id, XferCode code, ulong offset)
    {
        var status = new XferStatus(id, (byte)code, offset);
        if (code is XferCode.Saved or XferCode.BadHash or XferCode.Rejected or XferCode.WriteFailed or XferCode.Cancelled)
        {
            answered = status;
        }

        reply(status);
    }

    private sealed class Active(byte id, ulong size, string name, string partPath, FileStream file, IncrementalHash hash)
    {
        public byte Id { get; } = id;

        public ulong Size { get; } = size;

        public string Name { get; } = name;

        public string PartPath { get; } = partPath;

        public FileStream File { get; } = file;

        public IncrementalHash Hash { get; } = hash;

        /// <summary>What names the part and tells a begin of the same file from another: the file name, or a hash of a folder file's whole path.</summary>
        public required string Key { get; init; }

        /// <summary>For a file of a folder, where it is saved under <c>destination</c> (made when it is saved); null for a single file.</summary>
        public string? Folder { get; init; }

        /// <summary>For a file of a folder, the folder's name on the wire (its first segment), to count the file against it once saved; null for a single file.</summary>
        public string? Top { get; init; }

        /// <summary>With <c>bigfiles</c> in force, the per-block digest that replaces <see cref="Hash"/>; null otherwise.</summary>
        public BlockHasher? Blocks { get; init; }

        /// <summary>Where the finished blocks' digests are kept for a resume; null in the plain scheme or when it could not be written.</summary>
        public PartSidecar? Sidecar { get; set; }

        /// <summary>The part is still being read for a resume: no chunk is taken and READY is owed. Under the receiver's gate.</summary>
        public bool Preparing { get; set; }

        /// <summary>The file is whole and on its way to its place; nothing else touches it. Under the receiver's gate.</summary>
        public bool Saving { get; set; }

        /// <summary>The saved file this one is answered as holding; null for a file taken as usual. Under the receiver's gate.</summary>
        public UnconfirmedSaves.Save? Copy { get; set; }

        /// <summary>The sender cancelled while it was being saved. Under the receiver's gate.</summary>
        public bool Cancelled;

        public bool StoppedByPeer { get; set; }

        private readonly Lock reading = new();
        private readonly byte[] buffer = new byte[64 * 1024];
        private bool abandoned;

        /// <summary>Takes one buffer of what is held into the digest; false at its end, or once abandoned.</summary>
        public bool ReadHeld()
        {
            lock (reading)
            {
                if (abandoned)
                {
                    return false;
                }

                var read = File.Read(buffer);
                if (read <= 0)
                {
                    return false;
                }

                if (Blocks is null)
                {
                    Hash.AppendData(buffer.AsSpan(0, read));
                }
                else
                {
                    Blocks.Append(buffer.AsSpan(0, read));
                }

                return true;
            }
        }

        /// <summary>No read after this returns, so the file and the digests may be closed.</summary>
        public void Abandon()
        {
            lock (reading)
            {
                abandoned = true;
            }
        }

        public ulong Held { get; set; }

        public ulong Reported { get; set; }

        public DateTimeOffset LastChunk { get; set; }

        /// <summary>This end holds the file.</summary>
        public bool Paused { get; set; }

        /// <summary>The sender holds the file.</summary>
        public bool PeerPaused { get; set; }

        /// <summary>When the hold began, or null when no end holds the file.</summary>
        public DateTimeOffset? HeldSince { get; set; }

        /// <summary>Looks at the cap while held; null otherwise.</summary>
        public Timer? Watch { get; set; }
    }
}
