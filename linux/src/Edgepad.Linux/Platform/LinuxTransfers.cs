using Edgepad.Transfer;
using Edgepad.Ui;

namespace Edgepad.Platform;

/// <summary>
/// Where Linux keeps a file the phone sends: the Downloads folder the desktop names (<c>$XDG_DOWNLOAD_DIR</c>, else
/// <c>user-dirs.dirs</c>, else <c>~/Downloads</c>), under <c>Edgepad</c>. The receiver never overwrites and never opens what it
/// saves; this makes the file readable and writable by its owner only, and never executable.
/// </summary>
internal static class LinuxTransfers
{
    /// <summary>Where received files land.</summary>
    public static string Destination() => Path.Combine(SignatureExport.UserFolder("DOWNLOAD", "Downloads"), "Edgepad");

    /// <summary>Where a file still arriving, or cut short, is kept (private to the owner); the receiver deletes parts after a week.</summary>
    public static string PartialFolder()
    {
        var home = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        var folder = Path.Combine(Xdg.Resolve(Environment.GetEnvironmentVariable("XDG_STATE_HOME"), home, ".local/state"), "edgepad", "partial");
        try
        {
            if (!OperatingSystem.IsWindows())
            {
                _ = Directory.CreateDirectory(folder, UnixFileMode.UserRead | UnixFileMode.UserWrite | UnixFileMode.UserExecute);
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The partial folder could not be made: {e.Message}");
        }

        return folder;
    }

    /// <summary>Owner read and write only: no execute bit, nothing for anyone else. A file that cannot be changed is logged and kept.</summary>
    internal static void Restrict(string file)
    {
        try
        {
            if (!OperatingSystem.IsWindows())
            {
                File.SetUnixFileMode(file, UnixFileMode.UserRead | UnixFileMode.UserWrite);
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"A received file's permissions could not be set: {e.Message}");
        }
    }

    /// <summary>The one feed both directions report to; the card reads it.</summary>
    internal static readonly TransferFeed Feed = new();

    private static readonly ReceiveBatch Receiving = new(Feed);

    private static volatile OpenTarget? received;
    private static volatile OpenTarget? sentFrom;

    /// <summary>A new batch goes out, the first of it picked at <paramref name="path"/>.</summary>
    internal static void SentFrom(string path) => sentFrom = OpenTarget.Sent(path);

    /// <summary>What "Open folder" shows for the last send or receive.</summary>
    internal static OpenTarget? Target(bool sending) => sending ? sentFrom : received;

    /// <summary>The receiver's tick: <paramref name="held"/> of <paramref name="size"/> bytes of <paramref name="name"/> are in.</summary>
    internal static void OnProgress(string name, ulong held, ulong size) => Receiving.Progress(name, held, size);

    /// <summary>The file is all here and being saved.</summary>
    internal static void OnSaving() => Receiving.Saving();

    /// <summary>A file from the phone did not arrive.</summary>
    internal static void OnFailed(string name, XferCode code)
    {
        Log.Write($"Receive from phone: {code}");
        // Shown once, as a receive: on the card, or by a notification when a send has it or there is none.
        if (!Receiving.Failed(name, code) || !TransferCard.CanShow)
        {
            var why = TransferCardText.Reason(TransferOutcome.Of(code) ?? TransferFailure.LinkLost, sending: false);
            Notifier.Send(LinuxStrings.App_Name, Say.Format(LinuxStrings.Xfer_NotReceived, why));
        }
    }

    /// <summary>The phone promised a folder, whose files follow.</summary>
    internal static void OnFolder(FolderAnnouncement folder) => Receiving.Expect(folder);

    /// <summary>The phone's link ended: a folder it promised has no files coming.</summary>
    internal static void OnLinkEnded() => Receiving.Forget();

    /// <summary>Either end held or released the file in flight.</summary>
    internal static void OnPaused(bool held)
    {
        Feed.SetPaused(held);
        if (!held)
        {
            Receiving.Rearm();
        }
    }

    /// <summary>
    /// A file has arrived whole and checked. The file name is the phone's, already made safe by the receiver. The card says so;
    /// a notification does only when a send has the card or it cannot be shown.
    /// </summary>
    public static void Arrived(string file)
    {
        Restrict(file);
        received = OpenTarget.Received(Destination(), file);
        // The batch is fed first, whatever the switch says.
        var onCard = Receiving.Arrived(Path.GetFileName(file)) && TransferCard.CanShow;
        if (!onCard && TransferNotifySetting.Shared.Enabled)
        {
            Notifier.Send(LinuxStrings.App_Name, Say.Format(LinuxStrings.Balloon_FileReceived, Say.MiddleTruncate(Path.GetFileName(file))));
        }
    }
}

/// <summary>
/// Turns what the receiver reports (a tick, an arrival, a failure) into one batch on the feed, and ends the batch once nothing
/// more comes: a short while after the last file, or past the receiver's idle drop when one went quiet. A send batch that is
/// showing is never touched.
/// </summary>
internal sealed class ReceiveBatch : IDisposable
{
    internal static readonly TimeSpan Linger = TimeSpan.FromMilliseconds(300);

    private readonly Lock gate = new();
    private readonly TransferFeed feed;
    private readonly Timer end;
    private bool open;
    private string? current;
    private FolderAnnouncement? promised;

    public ReceiveBatch(TransferFeed feed)
    {
        this.feed = feed;
        end = new Timer(_ => End(), null, Timeout.Infinite, Timeout.Infinite);
    }

    public void Dispose() => end.Dispose();

    /// <summary>TEXT 50 comes before its folder's first file: held until that file opens the batch, or counted into the one open.</summary>
    public void Expect(FolderAnnouncement folder)
    {
        lock (gate)
        {
            if (Sending())
            {
                return;
            }

            if (ReceiveOpen())
            {
                feed.Expect(folder.Files, folder.Bytes, folder.Name);
            }
            else
            {
                promised = folder;
            }
        }
    }

    /// <summary>Drops a promised folder whose first file never opened a batch.</summary>
    public void Forget()
    {
        lock (gate)
        {
            promised = null;
        }
    }

    public void Progress(string name, ulong held, ulong size)
    {
        lock (gate)
        {
            if (Sending())
            {
                return;
            }

            Begin(name, size, incoming: true);
            feed.Bytes(held);
            Arm();
        }
    }

    /// <summary>The phone is silent while the file is saved, so the stall clock stops; the save's end arms it again.</summary>
    public void Saving()
    {
        lock (gate)
        {
            if (ReceiveOpen())
            {
                end.Change(Timeout.Infinite, Timeout.Infinite);
            }
        }
    }

    /// <summary>False when a send has the card, so the arrival is not on it.</summary>
    public bool Arrived(string name)
    {
        lock (gate)
        {
            if (Sending())
            {
                Drop();
                return false;
            }

            Begin(name, 0, incoming: false);
            feed.FileDone(current ?? name, null);
            current = null;
            Arm();
            return true;
        }
    }

    /// <summary>False when a send has the card, so the failure is not on it.</summary>
    public bool Failed(string name, XferCode code)
    {
        lock (gate)
        {
            if (Sending())
            {
                Drop();
                return false;
            }

            Begin(name, 0, incoming: false);
            feed.FileDone(current ?? name, TransferOutcome.Of(code) ?? TransferFailure.LinkLost);
            current = null;
            Arm();
            return true;
        }
    }

    // A send took the card: the receive batch is gone with it, and its clock, which a save had stopped. Under the gate.
    private void Drop()
    {
        open = false;
        current = null;
    }

    // A running send, or a finished one with failures: its Try again stays on the card until it is closed.
    private bool Sending() => feed.View is { Sending: true, Phase: TransferPhase.Running } or { Sending: true, Phase: TransferPhase.Finished, Failed.Count: > 0 };

    // A send can start and finish, or be closed, while a file is saved: the batch is then gone from the card.
    private bool ReceiveOpen() => open && feed.View is { Phase: TransferPhase.Running, Sending: false };

    // `incoming` is the name the phone sends under, and a new one there is a new file. An arrival's name can differ (a numbered
    // copy), so it only starts a file when none is open.
    private void Begin(string name, ulong size, bool incoming)
    {
        if (!ReceiveOpen())
        {
            open = true;
            current = null;
            feed.BeginBatch(sending: false, 0);
            if (promised is { } folder)
            {
                feed.Expect(folder.Files, folder.Bytes, folder.Name);
                promised = null;
            }
        }

        if (current is null || (incoming && current != name))
        {
            current = name;
            feed.StartFile(name, size);
        }
    }

    /// <summary>A hold was released: the idle clock starts afresh from now.</summary>
    internal void Rearm()
    {
        lock (gate)
        {
            if (open)
            {
                Arm();
            }
        }
    }

    private void Arm() => end.Change(current is null ? Linger : TransferLimits.IdleDrop + Linger, Timeout.InfiniteTimeSpan);

    private void End()
    {
        lock (gate)
        {
            if (!open)
            {
                return;
            }

            // A held receive is not idle: the receiver keeps its part for up to ten minutes, so the batch waits for the hold.
            if (feed.View.Paused && !Sending())
            {
                Arm();
                return;
            }

            open = false;
            if (Sending())
            {
                current = null;
                return;
            }

            // A file still open went quiet past the receiver's idle drop with no word from it: it did not arrive.
            if (current is { } stalled && feed.View is { Phase: TransferPhase.Running, Sending: false })
            {
                feed.FileDone(stalled, TransferFailure.TimedOut);
            }

            current = null;
            feed.EndBatch();
        }
    }
}
