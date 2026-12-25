using Edgepad.Transfer;
using Edgepad.Ui;

namespace Edgepad;

internal sealed partial class TrayContext
{
    // What "Open folder" shows for the last receive and the last send. UI thread.
    private OpenTarget? receivedAt;

    // A folder the phone promised before its receive opened. UI thread.
    private FolderAnnouncement? promised;

    // The names the folders of the batch running were sent under. UI thread.
    private readonly HashSet<string> folderNames = new(StringComparer.OrdinalIgnoreCase);

    private void PickAndSendFile()
    {
        if (NoPhone())
        {
            return;
        }

        using var dialog = new OpenFileDialog { CheckFileExists = true, Multiselect = true };
        if (dialog.ShowDialog() == DialogResult.OK)
        {
            var (valid, skipped, over) = SendPipe.ValidateAll(dialog.FileNames);
            SendFiles(valid, skipped, over);
        }
    }

    /// <summary>Files and folders dropped on the drop circle: the same checks and queue as Send a file.</summary>
    private void SendDropped(IReadOnlyList<string> paths)
    {
        var (valid, skipped, over) = SendPipe.ValidateAll(paths);
        SendFiles(valid, skipped, over);
    }

    /// <summary>The drop circle's watch follows the phone and the switch. UI thread.</summary>
    // Explorer cannot drop into an elevated window, so an elevated copy shows no circle.
    private void ArmDropCircle() =>
        dragWatch.Arm(wasConnected && dropCircleSetting.Enabled && !Environment.IsPrivilegedProcess ? PhoneLabel() : null);

    private void SaveDropCircle(bool on)
    {
        SaveSwitch(dropCircleSetting, on);
        ArmDropCircle();
    }

    private void SaveSendMenu(bool on)
    {
        SaveSwitch(sendMenuSetting, on);
        if (on)
        {
            ShellMenu.Ensure();
        }
        else if (!ShellMenu.Remove())
        {
            Balloon(Strings.Error_SendMenuNotRemoved, ToolTipIcon.Warning);
        }
    }

    /// <summary>Queues files for the phone; a second call while one batch runs adds to it. UI thread.</summary>
    private void SendFiles(IReadOnlyList<string> paths, int skipped, int over)
    {
        if (paths.Count > 0 && NoPhone())
        {
            return;
        }

        // ponytail: a folder is walked on the UI thread; 20,000 files is the ceiling and takes well under a second.
        var items = new List<SendItem>();
        var refused = false;
        var tooBig = false;
        if (!queue.IsRunning)
        {
            folderNames.Clear();
        }

        foreach (var path in paths)
        {
            if (!Directory.Exists(path))
            {
                items.Add(SendItem.Of(path));
            }
            else if (host.FoldersOn)
            {
                var plan = FolderWalker.Walk(path, nameTop: NameFolder);
                items.AddRange(plan.Items);
                skipped += plan.Skipped + (!plan.TooMany && plan.Items.Count == 0 ? 1 : 0);
                tooBig |= plan.TooMany;
            }
            else
            {
                refused = true;
            }
        }

        if (refused)
        {
            overlay.ShowNotice(Strings.Xfer_FoldersNeedBoth, dropped: true);
        }

        // A limit is said as a limit, never counted as "empty or missing".
        if (over > 0)
        {
            overlay.ShowNotice(CoreStrings.Send_TooManyItems.Fill(SendPipe.MaxFiles), dropped: true);
        }

        if (tooBig)
        {
            overlay.ShowNotice(Strings.Xfer_FolderTooMany.Fill(WirePath.MaxFiles), dropped: true);
        }

        SendItems(items, skipped);
    }

    // Two folders of one name in a batch would be one to the phone: Try again for a file of the first could not say which it belongs to.
    private string NameFolder(string top)
    {
        var name = SafeFileName.Unique(top, folderNames.Contains);
        folderNames.Add(name);
        return name;
    }

    /// <summary>Queues items for the phone. UI thread.</summary>
    private void SendItems(List<SendItem> items, int skipped)
    {
        if (items.Count == 0)
        {
            // Every file picked was refused: say why rather than nothing.
            if (skipped > 0)
            {
                overlay.ShowNotice(Strings.Xfer_SkippedNote.Fill(skipped), dropped: true);
            }

            return;
        }

        if (NoPhone())
        {
            return;
        }

        queue.Enqueue(items, skipped);
    }

    // Queue thread, one file at a time. The first file of a folder to go announces it (TEXT 50), once: the phone starts a new folder at each
    // announcement, and what Try again sends belongs in the first. A retried file carries an announcement already Sent on
    // purpose: the phone keeps its folder map per laptop across links, so announcing again would make a second folder.
    private async Task<XferCode?> SendOneItem(SendItem item, CancellationToken cancel)
    {
        if (item.Announce is { Sent: false } announced)
        {
            announced.Sent = host.AnnounceFolder(announced.Format());
        }

        var code = await host.SendFile(item.Path, sent => feed.Bytes(sent), item.WireName, cancel);
        var file = new FileInfo(item.Path);
        _ = recent.Add(
            file.Name,
            file.Exists ? (ulong)file.Length : 0,
            sending: true,
            failed: code != XferCode.Saved,
            new OpenTarget(item.Path, Select: true),
            DateTimeOffset.UtcNow);
        return code;
    }

    /// <summary>No phone: the queue would end at once with every file unsent; a notice is kinder than a toast flash.</summary>
    private bool NoPhone()
    {
        if (host.CurrentAddress is not null || queue.IsRunning)
        {
            return false;
        }

        overlay.ShowNotice(Strings.Xfer_NoPhone, dropped: true);
        Log.Write("Send to phone: no phone connected");
        return true;
    }

    // Receiving. The protocol has no file count, so the batch is a running count that closes 2 s after its last file.
    // While a send runs its events are not shown (one view at a time); an arrival is then told by a balloon.
    // A finished send that still has failures keeps the toast, and its Try again, until it is closed or a new send starts.
    private bool ReceiveHidden() =>
        queue.IsRunning || feed.View is { Phase: TransferPhase.Finished, Sending: true, Failed.Count: > 0 };

    // Session thread. Latest wins while the last update for this file is still waiting for the UI thread.
    private void PostReceiveProgress(string name, ulong held, ulong size)
    {
        ReceiveTick tick;
        lock (receiveGate)
        {
            if (openTick is { } waiting && waiting.Name == name)
            {
                waiting.Held = held;
                waiting.Size = size;
                return;
            }

            tick = openTick = new ReceiveTick(name) { Held = held, Size = size };
        }

        PostToUi(() => ShowReceiveTick(tick));
    }

    // Session thread. Closes the waiting update, so progress that comes after this end is posted after it, never before.
    private void PostReceiveEnd(Action end)
    {
        lock (receiveGate)
        {
            openTick = null;
        }

        PostToUi(end);
    }

    // A session ending at shutdown reports its open file after the WinForms context may be gone: nothing is left to show it.
    private void PostToUi(Action work)
    {
        try
        {
            ui.Post(_ => work(), null);
        }
        catch (Exception e) when (e is InvalidOperationException or ObjectDisposedException)
        {
            Log.Write($"Transfer update dropped at shutdown: {e.GetType().Name}");
        }
    }

    private void ShowReceiveTick(ReceiveTick tick)
    {
        ulong held;
        ulong size;
        lock (receiveGate)
        {
            if (ReferenceEquals(openTick, tick))
            {
                openTick = null;
            }

            held = tick.Held;
            size = tick.Size;
        }

        OnReceiveProgress(tick.Name, held, size);
    }

    // A send can start and finish, or be closed, while a file is saved: the batch is then gone from the card.
    private bool ReceiveOpen() => receiving && feed.View is { Phase: TransferPhase.Running, Sending: false };

    // `incoming` is the name the phone sends under, and a new one there is a new file. An arrival's name can differ (a
    // numbered copy), so it only starts a file when none is open.
    private void OpenReceiveBatch(string name, ulong size, bool incoming)
    {
        if (!ReceiveOpen())
        {
            receiving = true;
            receivingName = null;
            receivedAt = null;
            feed.BeginBatch(sending: false, 0);
            if (promised is { } folder)
            {
                feed.Expect(folder.Files, folder.Bytes, folder.Name);
                promised = null;
            }
        }

        if (receivingName is null || (incoming && receivingName != name))
        {
            receivingName = name;
            feed.StartFile(name, size);
        }

        RestartReceiveEnd();
    }

    private void RestartReceiveEnd()
    {
        receiveEnd.Stop();
        receiveEnd.Interval = receivingName is null
            ? ReceiveLingerMs
            : (int)TransferLimits.IdleDrop.TotalMilliseconds + ReceiveLingerMs;
        receiveEnd.Start();
    }

    // TEXT 50 comes before its folder's first file: held until that file opens the batch, or counted into the one open.
    private void OnFolderAnnounced(FolderAnnouncement folder)
    {
        if (ReceiveHidden())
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

    private void OnReceiveProgress(string name, ulong held, ulong size)
    {
        // A long file still arriving keeps the count open.
        if (hiddenReceived + hiddenFailed > 0)
        {
            RestartHiddenEnd((int)TransferLimits.IdleDrop.TotalMilliseconds + HiddenLingerMs);
        }

        if (ReceiveHidden())
        {
            return;
        }

        OpenReceiveBatch(name, size, incoming: true);
        feed.Bytes(held);
    }

    // The file is all here. The phone is silent while it is saved, so the stall check stops; the save's end arms it.
    private void OnReceiveSaving()
    {
        if (receiving && !ReceiveHidden())
        {
            receiveEnd.Stop();
        }
    }

    // A send took the card while a file was saved: the receive batch is gone with it, and its stopped clock with it.
    private void DropHiddenBatch()
    {
        if (receiving)
        {
            receiveEnd.Stop();
            receiving = false;
            receivingName = null;
        }
    }

    private void OnReceived(string path)
    {
        var name = Path.GetFileName(path);
        var size = new FileInfo(path) is { Exists: true } saved ? (ulong)saved.Length : 0;
        _ = recent.Add(name, size, sending: false, failed: false, OpenTarget.Received(WindowsTransfers.Destination(), path), DateTimeOffset.UtcNow);
        if (ReceiveHidden() || toast.Stopped)
        {
            hiddenReceived++;
            hiddenName = name;
            RestartHiddenEnd(HiddenLingerMs);
            if (ReceiveHidden())
            {
                DropHiddenBatch();
                return;
            }
        }

        OpenReceiveBatch(name, 0, incoming: false);
        receivedAt = OpenTarget.Received(WindowsTransfers.Destination(), path);
        feed.FileDone(receivingName ?? name, null);
        receivingName = null;
        RestartReceiveEnd();
    }

    private void OnReceiveFailed(string name, XferCode code)
    {
        Log.Write($"Receive from phone: {code}");
        _ = recent.Add(name, 0, sending: false, failed: true, null, DateTimeOffset.UtcNow);
        if (ReceiveHidden())
        {
            // A file the phone's user stopped is not one to report.
            if (code != XferCode.Stopped)
            {
                hiddenFailed++;
                hiddenFailedName = name;
                RestartHiddenEnd(HiddenLingerMs);
            }

            DropHiddenBatch();
            return;
        }

        OpenReceiveBatch(name, 0, incoming: false);
        feed.FileDone(receivingName ?? name, TransferOutcome.Of(code) ?? TransferFailure.LinkLost);
        receivingName = null;
        RestartReceiveEnd();
    }

    private void RestartHiddenEnd(int after)
    {
        hiddenEnd.Stop();
        hiddenEnd.Interval = after;
        hiddenEnd.Start();
    }

    private void TellHidden()
    {
        hiddenEnd.Stop();
        if (hiddenReceived > 0 && transferNotifySetting.Enabled)
        {
            var text = hiddenReceived == 1
                ? Strings.Balloon_FileReceived.Fill(FileNames.Middle(hiddenName, 32))
                : Strings.Balloon_FilesReceived.Fill(hiddenReceived);
            Balloon(text, ToolTipIcon.Info);
        }

        if (hiddenFailed > 0)
        {
            var text = hiddenFailed == 1
                ? Strings.Balloon_FileNotReceived.Fill(FileNames.Middle(hiddenFailedName, 32))
                : Strings.Balloon_FilesNotReceived.Fill(hiddenFailed);
            Balloon(text, ToolTipIcon.Warning);
        }

        hiddenReceived = hiddenFailed = 0;
    }

    private void EndReceiveBatch()
    {
        receiveEnd.Stop();
        if (!receiving)
        {
            return;
        }

        // A held receive is not idle: the receiver keeps its part for up to ten minutes, so the batch waits for the hold.
        if (feed.View.Paused && !ReceiveHidden())
        {
            RestartReceiveEnd();
            return;
        }

        receiving = false;

        // A file still open went quiet past the receiver's idle drop with no word from it: it did not arrive.
        if (receivingName is { } stalled && feed.View is { Phase: TransferPhase.Running, Sending: false })
        {
            feed.FileDone(stalled, TransferFailure.TimedOut);
        }

        receivingName = null;
        if (!queue.IsRunning)
        {
            feed.EndBatch();
        }
    }
}
