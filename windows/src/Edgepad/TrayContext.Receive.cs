using Edgepad.Transfer;
using Edgepad.Ui;

namespace Edgepad;

internal sealed partial class TrayContext
{
    private void PickAndSendFile()
    {
        if (NoPhone())
        {
            return;
        }

        using var dialog = new OpenFileDialog { CheckFileExists = true, Multiselect = true };
        if (dialog.ShowDialog() == DialogResult.OK)
        {
            var (valid, skipped) = SendPipe.ValidateAll(dialog.FileNames);
            SendFiles(valid, skipped);
        }
    }

    /// <summary>Files and folders dropped on the drop circle: the same checks and queue as Send a file.</summary>
    private void SendDropped(IReadOnlyList<string> paths)
    {
        var (valid, skipped) = SendPipe.ValidateAll(paths);
        SendFiles(valid, skipped);
    }

    /// <summary>The drop circle's watch follows the phone and the switch. UI thread.</summary>
    private void ArmDropCircle() => dragWatch.Arm(wasConnected && dropCircleSetting.Enabled ? PhoneLabel() : null);

    private void SaveDropCircle(bool on)
    {
        SaveSwitch(dropCircleSetting, on);
        ArmDropCircle();
    }

    /// <summary>Queues files for the phone; a second call while one batch runs adds to it. UI thread.</summary>
    private void SendFiles(IReadOnlyList<string> paths, int skipped)
    {
        if (paths.Count > 0 && NoPhone())
        {
            return;
        }

        // ponytail: a folder is walked on the UI thread; 20,000 files is the ceiling and takes well under a second.
        var items = new List<SendItem>();
        var refused = false;
        foreach (var path in paths)
        {
            if (!Directory.Exists(path))
            {
                items.Add(SendItem.Of(path));
            }
            else if (host.FoldersOn)
            {
                var plan = FolderWalker.Walk(path);
                items.AddRange(plan.Items);
                skipped += plan.Skipped + (plan.TooMany || plan.Items.Count == 0 ? 1 : 0);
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

        SendItems(items, skipped);
    }

    /// <summary>Queues items for the phone, each folder announced (TEXT 50) just before its first file goes. UI thread.</summary>
    private void SendItems(IReadOnlyList<SendItem> items, int skipped)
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

        foreach (var folder in items.Where(i => i.WireName.Contains('/')).GroupBy(i => i.WireName.Split('/')[0]))
        {
            folderAnnouncements[folder.Key] = new FolderAnnouncement(folder.Count(), folder.Aggregate(0UL, (sum, i) => sum + SizeOf(i.Path)), folder.Key);
        }

        queue.Enqueue(items, skipped);
    }

    private static ulong SizeOf(string path)
    {
        try
        {
            return (ulong)new FileInfo(path).Length;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return 0;
        }
    }

    // Queue thread, one file at a time. A folder's first file announces it, once: the entry is taken out as it is used.
    private Task<XferCode?> SendOneItem(SendItem item, CancellationToken cancel)
    {
        if (item.WireName.Contains('/') && folderAnnouncements.TryRemove(item.WireName.Split('/')[0], out var announced))
        {
            host.AnnounceFolder(announced.Format());
        }

        return host.SendFile(item.Path, sent => feed.Bytes(sent), item.WireName, cancel);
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

    // `incoming` is the name the phone sends under, and a new one there is a new file. An arrival's name can differ (a
    // numbered copy), so it only starts a file when none is open.
    private void OpenReceiveBatch(string name, ulong size, bool incoming)
    {
        if (!receiving)
        {
            receiving = true;
            feed.BeginBatch(sending: false, 0);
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

    private void OnReceiveProgress(string name, ulong held, ulong size)
    {
        if (ReceiveHidden())
        {
            return;
        }

        OpenReceiveBatch(name, size, incoming: true);
        feed.Bytes(held);
    }

    private void OnReceived(string path)
    {
        var name = Path.GetFileName(path);
        if (ReceiveHidden() || toast.Stopped)
        {
            Balloon(Strings.Balloon_FileReceived.Fill(FileNames.Middle(name, 32)), ToolTipIcon.Info);
            if (ReceiveHidden())
            {
                return;
            }
        }

        OpenReceiveBatch(name, 0, incoming: false);
        feed.FileDone(receivingName ?? name, null);
        receivingName = null;
        RestartReceiveEnd();
    }

    private void OnReceiveFailed(string name, XferCode code)
    {
        Log.Write($"Receive from phone: {code}");
        if (ReceiveHidden())
        {
            return;
        }

        OpenReceiveBatch(name, 0, incoming: false);
        feed.FileDone(receivingName ?? name, TransferOutcome.Of(code) ?? TransferFailure.LinkLost);
        receivingName = null;
        RestartReceiveEnd();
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
        if (receivingName is { } stalled && !ReceiveHidden())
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
