namespace Edgepad.Transfer;

/// <summary>Whether a batch has not started, is moving, or has ended, however it ended.</summary>
internal enum TransferPhase { Idle, Running, Finished }

/// <summary>Why one file of a batch did not arrive. Pure: each platform maps it to its own words.</summary>
internal enum TransferFailure { Refused, Damaged, WriteFailed, Busy, TimedOut, LinkLost, Unreadable, Cancelled, NotSent, Stopped, NoPhone }

/// <summary>Maps the protocol's per-file result codes to <see cref="TransferFailure"/>. Pure.</summary>
internal static class TransferOutcome
{
    /// <summary>How a transfer's final code reads as a failure; null for <see cref="XferCode.Saved"/>.</summary>
    public static TransferFailure? Of(XferCode code) => code switch
    {
        XferCode.Saved => null,
        XferCode.Rejected => TransferFailure.Refused,
        XferCode.BadHash => TransferFailure.Damaged,
        XferCode.WriteFailed => TransferFailure.WriteFailed,
        XferCode.Busy => TransferFailure.Busy,
        XferCode.TimedOut => TransferFailure.TimedOut,
        XferCode.Cancelled => TransferFailure.Cancelled,
        XferCode.Stopped => TransferFailure.Stopped,
        // SessionEnded, and Ready/Progress, which are never a final answer: treat the link as gone.
        _ => TransferFailure.LinkLost,
    };

    /// <summary>
    /// Whether a batch goes on to its next file after this one failed: a fault with this file does not stop the rest,
    /// a fault with the link, the peer's state or the user's cancel does.
    /// </summary>
    public static bool ContinuesAfter(TransferFailure failure) =>
        failure is TransferFailure.Refused or TransferFailure.Damaged or TransferFailure.WriteFailed or TransferFailure.Unreadable;
}

/// <summary>One file of a batch that did not arrive, and why.</summary>
internal sealed record TransferFailed(string Name, TransferFailure Why);

/// <summary>
/// One moment of a batch, for a progress card or toast. <paramref name="Total"/> is 0 when it is not known (receiving: the
/// protocol has no file count), and <paramref name="Index"/> is then a running count. <paramref name="Index"/> is 1-based.
/// <paramref name="BatchSize"/> is the bytes of every file of the batch (0 = not known), <paramref name="BatchDone"/> those of the
/// files before this one, <paramref name="Folder"/> the folder all of them come from, and <paramref name="Floor"/> the
/// highest percent the batch has shown since its total last changed, so the bar does not go back.
/// </summary>
internal sealed record TransferView(
    TransferPhase Phase,
    bool Sending,
    int Index,
    int Total,
    string Name,
    ulong Sent,
    ulong Size,
    long BytesPerSecond,
    int Done,
    IReadOnlyList<TransferFailed> Failed,
    int Skipped,
    bool Cancelling,
    bool Paused = false,
    ulong BatchSize = 0,
    ulong BatchDone = 0,
    string Folder = "",
    int Floor = 0,
    bool HeldHere = false)
{
    /// <summary>Whether this is shown as one batch of several files, under one title and one bar.</summary>
    public bool Several => Total > 1 || Folder.Length > 0;

    /// <summary>0-100: of the whole batch when its bytes or its file count are known, else of the current file.</summary>
    public int Percent => Math.Max(Floor, BatchProgress.Percent(BatchSize, BatchDone, Sent, Size, Index, Total));

    public static readonly TransferView Idle = new(TransferPhase.Idle, false, 0, 0, "", 0, 0, 0, 0, [], 0, false);
}

/// <summary>Whether a laptop shows its transfer card for a view. Pure.</summary>
internal static class TransferNotice
{
    /// <summary>
    /// <paramref name="on"/> is the owner's "Show file transfer notifications" switch, which hides progress and success but never
    /// a failure, nor a success that left files out. A batch a person stopped, <paramref name="stoppedHere"/> by this laptop's own
    /// button or <see cref="TransferFailure.Stopped"/> on the phone, is not a failure. A phone too old to say so sends only the
    /// wire's CANCELLED, which also ends a timeout or a read error, and stays one.
    /// </summary>
    public static bool Shows(TransferView view, bool on, bool stoppedHere) => view.Phase switch
    {
        TransferPhase.Running => on,
        TransferPhase.Finished when view.Failed.Count == 0 => on || view.Skipped > 0,
        TransferPhase.Finished => !Deliberate(view, stoppedHere),
        _ => false,
    };

    private static bool Deliberate(TransferView view, bool stoppedHere) =>
        (stoppedHere || view.Failed.Any(f => f.Why == TransferFailure.Stopped))
        && view.Failed.All(f => f.Why is TransferFailure.Stopped or TransferFailure.NotSent
            || (stoppedHere && f.Why == TransferFailure.Cancelled));
}

/// <summary>The arithmetic of one bar over a whole batch. Pure. The totals may be a peer's promise, so the answer is clamped.</summary>
internal static class BatchProgress
{
    /// <summary>
    /// Bytes done over <paramref name="batchSize"/>; with that unknown, files done over <paramref name="count"/>; with neither,
    /// the current file alone. 0-100.
    /// </summary>
    public static int Percent(ulong batchSize, ulong done, ulong sent, ulong size, int index, int count)
    {
        var file = size == 0 ? 0 : (double)Math.Min(sent, size) / size;
        var share = batchSize > 0 ? ((double)done + Math.Min(sent, size)) / batchSize
            : count > 1 ? (Math.Max(index, 1) - 1 + file) / count
            : file;
        return (int)Math.Clamp(share * 100, 0, 100);
    }
}

/// <summary>
/// Bytes per second as an exponential average over about <see cref="WindowMs"/> of samples. A sample closer than
/// <see cref="MinSampleMs"/> to the last kept one is ignored, so a burst of chunk callbacks costs nothing. Not thread-safe:
/// <see cref="TransferFeed"/> calls it under its own lock.
/// </summary>
internal sealed class SpeedMeter(Func<long>? clock = null)
{
    public const int MinSampleMs = 250;
    public const int WindowMs = 2000;

    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);

    private long? lastAt;
    private ulong lastBytes;
    private double rate;
    private bool hasRate;

    public long BytesPerSecond => hasRate ? (long)rate : 0;

    /// <summary>Takes the running total of bytes moved so far in this file.</summary>
    public void Add(ulong totalBytes)
    {
        var at = now();
        if (lastAt is not { } then || totalBytes < lastBytes)
        {
            lastAt = at;
            lastBytes = totalBytes;
            return;
        }

        var ms = at - then;
        if (ms < MinSampleMs)
        {
            return;
        }

        var sample = (totalBytes - lastBytes) * 1000.0 / ms;
        rate = hasRate ? rate + (Math.Min(1.0, (double)ms / WindowMs) * (sample - rate)) : sample;
        hasRate = true;
        lastAt = at;
        lastBytes = totalBytes;
    }

    public void Reset()
    {
        lastAt = null;
        lastBytes = 0;
        rate = 0;
        hasRate = false;
    }
}

/// <summary>
/// The progress of a batch of transfers, sending or receiving, as a pure model with no UI in it. <see cref="Changed"/> is
/// raised outside the lock, on whichever thread made the change, so a UI handler marshals to its own thread and only that.
/// While bytes move it is raised at most every <see cref="ThrottleMs"/>; any other change raises it at once.
/// </summary>
internal sealed class TransferFeed(Func<long>? clock = null)
{
    public const int ThrottleMs = 250;

    /// <summary>With no byte moved for this long the speed is no longer true, and goes until bytes move again.</summary>
    public const int StallMs = 3000;

    private readonly Lock gate = new();
    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);
    private readonly SpeedMeter meter = new(clock);
    private readonly List<TransferFailed> failed = [];

    private TransferPhase phase;
    private bool sending;
    private int index;
    private int total;
    private string name = "";
    private ulong sent;
    private ulong size;
    private int done;
    private int skipped;
    private bool cancelling;
    private bool paused;
    private bool heldHere;
    private ulong batchSize;
    private ulong batchDone;
    private string folder = "";
    private int floor;
    private bool counted;
    private long? raisedAt;
    private long movedAt;
    private bool watching;

    public event Action<TransferView>? Changed;

    public TransferView View
    {
        get
        {
            lock (gate)
            {
                return Snapshot();
            }
        }
    }

    /// <summary>Starts a batch, clearing whatever the last one left. <paramref name="total"/> 0 = not known (receiving).</summary>
    public void BeginBatch(bool sending, int total, int skipped = 0, ulong bytes = 0, string folder = "") => Change(() =>
    {
        Clear();
        phase = TransferPhase.Running;
        this.sending = sending;
        this.total = total;
        this.skipped = skipped;
        batchSize = bytes;
        this.folder = folder;
        return true;
    });

    /// <summary>More files joined the running batch (Send to again while it runs). Ignored when no batch runs.</summary>
    public void AddToBatch(int more, int skipped = 0, ulong bytes = 0, string folder = "") => Change(() =>
    {
        if (phase != TransferPhase.Running)
        {
            return false;
        }

        // More to do: the share shown so far was of a smaller total.
        if (more > 0 || bytes > 0)
        {
            floor = 0;
        }

        total += more;
        this.skipped += skipped;
        batchSize = Add(batchSize, bytes);
        if (this.folder != folder)
        {
            this.folder = "";
        }

        return true;
    });

    /// <summary>
    /// A folder of <paramref name="files"/> and <paramref name="bytes"/> comes into the running receive, as its sender promised.
    /// Ignored for a send. The numbers are only shown.
    /// </summary>
    public void Expect(int files, ulong bytes, string name) => Change(() =>
    {
        if (phase != TransferPhase.Running || sending)
        {
            return false;
        }

        var first = index == 0 && total == 0;

        // The share shown so far was of a smaller batch, or a loose file's own.
        floor = 0;

        batchSize = Add(batchSize > 0 ? batchSize : Add(batchDone, counted ? size : 0), bytes);
        total = (int)Math.Min(int.MaxValue, (long)Math.Max(total, index) + files);
        folder = first ? name : "";
        return true;
    });

    public void StartFile(string name, ulong size) => Change(() =>
    {
        if (counted)
        {
            batchDone = Add(batchDone, this.size);
            counted = false;
        }

        // Nothing known of the batch: the bar is this file's own, from 0.
        if (batchSize == 0 && total <= 1)
        {
            floor = 0;
        }

        index++;
        this.name = name;
        this.size = size;
        sent = 0;
        movedAt = now();
        meter.Reset();
        meter.Add(0);
        return true;
    });

    /// <summary>The bytes of the current file moved so far. Throttled: cheap to call per chunk.</summary>
    public void Bytes(ulong sent)
    {
        TransferView? view = null;
        lock (gate)
        {
            var at = now();
            if (sent != this.sent)
            {
                // After a stall the meter starts over: the silence is no part of the speed.
                if (at - movedAt >= StallMs)
                {
                    meter.Reset();
                }

                movedAt = at;
                if (!watching)
                {
                    watching = true;
                    Watch(StallMs);
                }
            }

            this.sent = sent;
            meter.Add(sent);
            if (raisedAt is not { } then || at - then >= ThrottleMs)
            {
                raisedAt = at;
                view = Snapshot();
            }
        }

        if (view is not null)
        {
            Changed?.Invoke(view);
        }
    }

    /// <summary>
    /// Takes the speed off a batch whose bytes stopped moving. Cards redraw only when told, so this runs on a timer of
    /// its own while bytes move. It changes what is shown, never when a transfer is given up.
    /// </summary>
    internal void Stall()
    {
        TransferView? view = null;
        lock (gate)
        {
            var idle = now() - movedAt;
            if (phase == TransferPhase.Running && idle < StallMs)
            {
                Watch((int)(StallMs - idle));
                return;
            }

            watching = false;
            if (phase == TransferPhase.Running && meter.BytesPerSecond > 0)
            {
                meter.Reset();
                view = Snapshot();
            }
        }

        if (view is not null)
        {
            Changed?.Invoke(view);
        }
    }

    private void Watch(int ms) => _ = Task.Delay(ms).ContinueWith(_ => Stall(), TaskScheduler.Default);

    /// <summary>Try again was pressed with no phone to send to: the card says that, and keeps the button.</summary>
    public void RetryRefused() => Change(() =>
    {
        if (phase != TransferPhase.Finished || !sending || failed.Count == 0)
        {
            return false;
        }

        for (var i = 0; i < failed.Count; i++)
        {
            failed[i] = failed[i] with { Why = TransferFailure.NoPhone };
        }

        return true;
    });

    /// <summary>The file named ended: arrived when <paramref name="failure"/> is null.</summary>
    public void FileDone(string name, TransferFailure? failure) => Change(() =>
    {
        // A file that ended is not held, whatever ended it.
        paused = false;

        // Its bytes are behind the batch, saved or passed over. A failure that stops the batch leaves the bar where it was.
        counted = failure is not { } end || TransferOutcome.ContinuesAfter(end);
        if (counted && (batchSize > 0 || total > 1))
        {
            sent = size;
        }

        if (failure is { } why)
        {
            failed.Add(new TransferFailed(name, why));
        }
        else
        {
            done++;
            sent = size;
        }

        return true;
    });

    /// <summary>The file moving now, or the batch about to start its next, is held (true) or goes on (false). Ignored when no batch runs.</summary>
    public void SetPaused(bool value) => Change(() =>
    {
        if (phase != TransferPhase.Running || paused == value)
        {
            return false;
        }

        paused = value;
        return true;
    });

    /// <summary>
    /// Whether this laptop's own hold is among what pauses the batch. Only then does a Resume here do anything: the protocol
    /// has no word that lifts the peer's hold.
    /// </summary>
    public void SetHeldHere(bool value) => Change(() =>
    {
        if (heldHere == value)
        {
            return false;
        }

        heldHere = value;
        return true;
    });

    public void RequestCancel() => Change(() =>
    {
        if (phase != TransferPhase.Running || cancelling)
        {
            return false;
        }

        cancelling = true;
        return true;
    });

    /// <summary>The batch is over; the view stays, for its results, until <see cref="Dismiss"/>.</summary>
    public void EndBatch() => Change(() =>
    {
        if (phase != TransferPhase.Running)
        {
            return false;
        }

        phase = TransferPhase.Finished;
        return true;
    });

    public void Dismiss() => Change(() =>
    {
        if (phase == TransferPhase.Idle)
        {
            return false;
        }

        Clear();
        return true;
    });

    private void Change(Func<bool> apply)
    {
        TransferView view;
        lock (gate)
        {
            if (!apply())
            {
                return;
            }

            raisedAt = now();
            view = Snapshot();
        }

        Changed?.Invoke(view);
    }

    private void Clear()
    {
        phase = TransferPhase.Idle;
        sending = false;
        index = 0;
        total = 0;
        name = "";
        sent = 0;
        size = 0;
        done = 0;
        skipped = 0;
        cancelling = false;
        paused = false;
        heldHere = false;
        batchSize = 0;
        batchDone = 0;
        folder = "";
        floor = 0;
        counted = false;
        failed.Clear();
        meter.Reset();
    }

    private static ulong Add(ulong a, ulong b) => a > ulong.MaxValue - b ? ulong.MaxValue : a + b;

    private TransferView Snapshot()
    {
        if (phase == TransferPhase.Idle)
        {
            return TransferView.Idle;
        }

        var view = new TransferView(
            phase, sending, index, total, name, sent, size, meter.BytesPerSecond, done, failed.ToArray(), skipped, cancelling, paused,
            batchSize, batchDone, folder, floor, heldHere);
        floor = view.Percent;
        return view;
    }
}
