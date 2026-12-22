namespace Edgepad.Transfer;

/// <summary>
/// Sends a batch of files one after another, because the protocol holds one transfer per direction at a time, and
/// reports the batch to a <see cref="TransferFeed"/>. Files added while it runs join the same batch, in order.
/// <para>
/// <c>sendOne(path, size, cancel)</c> sends one file and returns its final code, or null when there is no phone; it may throw
/// <see cref="IOException"/> or <see cref="UnauthorizedAccessException"/> for a file it cannot read. The caller feeds
/// <see cref="TransferFeed.Bytes"/> from the sender's progress callback. <c>sizeOf(path)</c> returns null, or throws an IO
/// error, for a file that is gone or cannot be read. A per-file failure lets the batch go on (<see cref="TransferOutcome.ContinuesAfter"/>); any
/// other stops it, and every file left is listed as <see cref="TransferFailure.NotSent"/> (<see cref="TransferFailure.LinkLost"/>
/// when there was no phone).
/// </para>
/// </summary>
internal sealed class SendQueue(
    Func<string, ulong, CancellationToken, Task<XferCode?>> sendOne,
    TransferFeed feed,
    Func<string, long?> sizeOf,
    Func<bool>? pauseCurrent = null,
    Func<bool>? resumeCurrent = null,
    Func<SendItem, ulong, CancellationToken, Task<XferCode?>>? sendItem = null,
    CancellationToken sessionEnded = default)
{
    private readonly Lock gate = new();
    private readonly Queue<SendItem> pending = new();
    private readonly List<SendItem> failedItems = [];

    private bool running;
    private bool cancelled;
    private TaskCompletionSource? held;
    private Action? cancelCurrent;
    private Task completion = Task.CompletedTask;

    public bool IsRunning
    {
        get
        {
            lock (gate)
            {
                return running;
            }
        }
    }

    /// <summary>Ends when the batch running now does; already complete when none runs. Never faults.</summary>
    public Task Completion
    {
        get
        {
            lock (gate)
            {
                return completion;
            }
        }
    }

    /// <summary>The files of the last batch that did not arrive, failed or not sent, in order, for a Retry.</summary>
    public IReadOnlyList<string> FailedPaths
    {
        get
        {
            lock (gate)
            {
                return [.. failedItems.Select(i => i.Path)];
            }
        }
    }

    /// <summary>The files of the last batch that did not arrive, with the names they were sent under, for a Retry of a folder.</summary>
    public IReadOnlyList<SendItem> FailedItems
    {
        get
        {
            lock (gate)
            {
                return [.. failedItems];
            }
        }
    }

    /// <summary>Single files, each sent under its own name. See <see cref="Enqueue(IReadOnlyList{SendItem}, int)"/>.</summary>
    public void Enqueue(IReadOnlyList<string> paths, int skipped = 0) => Enqueue([.. paths.Select(SendItem.Of)], skipped);

    /// <summary>
    /// Starts a batch when none runs; otherwise adds to the one running. <paramref name="skipped"/> is shown only. A folder's files
    /// are items whose wire name is <c>Top/sub/file</c>; with no <c>sendItem</c> given, only the path reaches <c>sendOne</c>.
    /// </summary>
    public void Enqueue(IReadOnlyList<SendItem> items, int skipped = 0)
    {
        // Sizes now, for one bar over the whole batch. A file that cannot be read counts as nothing and fails in its turn.
        ulong bytes = 0;
        foreach (var item in items)
        {
            bytes += (ulong)Math.Max(0, Probe(item.Path) ?? 0);
        }

        var folder = items.Count > 0 && items[0].Announce is { } first && items.All(i => i.Announce == first) ? first.Name : "";
        lock (gate)
        {
            foreach (var item in items)
            {
                pending.Enqueue(item);
            }

            if (running)
            {
                feed.AddToBatch(items.Count, skipped, bytes, folder);
                return;
            }

            running = true;
            cancelled = false;
            failedItems.Clear();
            feed.BeginBatch(sending: true, items.Count, skipped, bytes, folder);
            completion = Task.Run(Run, CancellationToken.None);
        }
    }

    /// <summary>Whether the batch is held: the file being sent is (<c>pauseCurrent</c>) and the next one does not start.</summary>
    public bool IsPaused
    {
        get
        {
            lock (gate)
            {
                return held is not null;
            }
        }
    }

    /// <summary>
    /// Holds the batch: <c>pauseCurrent</c> holds the file being sent, and no next file starts until <see cref="Resume"/>.
    /// False when no batch runs, it is being cancelled, or it is held already.
    /// </summary>
    public bool Pause()
    {
        lock (gate)
        {
            if (!running || cancelled || held is not null)
            {
                return false;
            }

            held = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        }

        pauseCurrent?.Invoke();
        return true;
    }

    /// <summary>Lets the batch go on. False when it is not held.</summary>
    public bool Resume()
    {
        TaskCompletionSource? release;
        lock (gate)
        {
            release = held;
            held = null;
        }

        if (release is null)
        {
            return false;
        }

        release.TrySetResult();
        resumeCurrent?.Invoke();
        return true;
    }

    /// <summary>Cancels the file being sent and drops the rest as not sent. Nothing when no batch runs.</summary>
    public void Cancel()
    {
        Action? stop;
        TaskCompletionSource? release;
        lock (gate)
        {
            if (!running || cancelled)
            {
                return;
            }

            cancelled = true;
            stop = cancelCurrent;
            release = held;
            held = null;
            feed.RequestCancel();
        }

        // A held batch is let go so its loop sees the cancel; the file in flight sees its token.
        release?.TrySetResult();

        // Outside the gate: cancelling can run the sender's continuation on this thread.
        try
        {
            stop?.Invoke();
        }
        catch (ObjectDisposedException)
        {
            // That file ended and its token went with it; the loop sees `cancelled` before the next one.
        }
    }

    private async Task Run()
    {
        TransferFailure? rest = null;
        SendItem? current = null;
        try
        {
            while (true)
            {
                SendItem item = default;
                using var cancel = new CancellationTokenSource();
                Task? hold = null;
                lock (gate)
                {
                    if (cancelled)
                    {
                        rest ??= TransferFailure.NotSent;
                    }

                    if (rest is { } why)
                    {
                        Drain(why);
                    }

                    if (pending.Count == 0)
                    {
                        Finish();
                        return;
                    }

                    // Held: the next file waits here, outside the gate, and nothing of it starts.
                    hold = held?.Task;
                    if (hold is null)
                    {
                        item = pending.Dequeue();
                        current = item;
                        cancelCurrent = cancel.Cancel;
                    }
                }

                if (hold is not null)
                {
                    feed.SetPaused(true);

                    // Held between files too long, or the session ended under the hold: the rest is not sent, as for a cancel.
                    using var watch = CancellationTokenSource.CreateLinkedTokenSource(sessionEnded);
                    var expiry = Task.Delay(TransferLimits.PauseCap, watch.Token);
                    var over = await Task.WhenAny(hold, expiry).ConfigureAwait(false) != hold;
                    await watch.CancelAsync().ConfigureAwait(false);
                    if (over)
                    {
                        lock (gate)
                        {
                            held = null;
                            rest ??= TransferFailure.NotSent;
                        }

                        resumeCurrent?.Invoke();
                    }

                    feed.SetPaused(false);
                    continue;
                }

                var name = Path.GetFileName(item.Path);
                var failure = await SendOne(item, name, cancel.Token).ConfigureAwait(false);
                lock (gate)
                {
                    cancelCurrent = null;
                    current = null;
                    if (failure is { } why)
                    {
                        failedItems.Add(item);
                        if (!TransferOutcome.ContinuesAfter(why))
                        {
                            rest = why == TransferFailure.LinkLost ? TransferFailure.LinkLost : TransferFailure.NotSent;
                        }
                    }
                }

                feed.FileDone(name, failure);
            }
        }
        catch (Exception e)
        {
            // Not a file's fault: sendOne broke. The batch stops; the type and message are logged, never the path.
            Log.Write($"Send queue: {e.GetType().Name}: {e.Message}");
            lock (gate)
            {
                cancelCurrent = null;
                if (current is { } lost)
                {
                    failedItems.Add(lost);
                    feed.FileDone(Path.GetFileName(lost.Path), TransferFailure.NotSent);
                }

                Drain(TransferFailure.NotSent);
                Finish();
            }
        }
    }

    private async Task<TransferFailure?> SendOne(SendItem item, string name, CancellationToken cancel)
    {
        // A file can go between the Exists and the Length: that is this file unreadable, not the batch broken.
        var known = Probe(item.Path);

        // Started even when unreadable, so the index still counts every file of the batch.
        if (known is not { } length || length < 0)
        {
            feed.StartFile(name, 0);
            return TransferFailure.Unreadable;
        }

        var size = (ulong)length;
        feed.StartFile(name, size);
        try
        {
            return await (sendItem?.Invoke(item, size, cancel) ?? sendOne(item.Path, size, cancel)).ConfigureAwait(false) is { } code
                ? TransferOutcome.Of(code)
                : TransferFailure.LinkLost;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return TransferFailure.Unreadable;
        }
        catch (OperationCanceledException) when (cancel.IsCancellationRequested)
        {
            return TransferFailure.Cancelled;
        }
    }

    private long? Probe(string path)
    {
        try
        {
            return sizeOf(path);
        }
        catch (Exception e)
        {
            // Any fault of the probe is this one file's; the type alone is logged, never the path.
            if (e is not (IOException or UnauthorizedAccessException))
            {
                Log.Write($"Send queue: size of a file: {e.GetType().Name}");
            }

            return null;
        }
    }

    // Under the gate. Every file still waiting ends as `why`.
    private void Drain(TransferFailure why)
    {
        while (pending.TryDequeue(out var item))
        {
            failedItems.Add(item);
            feed.FileDone(Path.GetFileName(item.Path), why);
        }
    }

    // Under the gate, so an Enqueue cannot slip in between the last file and the end and be lost.
    private void Finish()
    {
        running = false;
        held = null;
        feed.EndBatch();
    }
}
