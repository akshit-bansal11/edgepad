using System.Security.Cryptography;
using Edgepad.Blob;
using Edgepad.Net;
using Edgepad.Protocol;

namespace Edgepad.Transfer;

/// <summary>
/// Sends one file to the peer as XFER_BEGIN, XFER_CHUNKs and XFER_END, and blocks its caller until the peer has answered it,
/// so it is never called on the session's read thread. The statuses that answer come in through <see cref="Take"/>
/// on that read thread. One per session: a second call waits for the first.
/// <para>
/// It starts where the peer says (READY's offset), hashing the bytes before that from disk without sending them. Pacing is
/// <see cref="BlobSender.ChunksPerTick"/>: each chunk is its own send, so a PONG gets between any two, a tick's budget by link
/// kind and socket (<c>onBulkSocket</c> says when the frames go on the transfer socket), and the smaller busy
/// budget while the phone is sending input. Called again for the same file after a cut link, it resumes.
/// </para>
/// <para>
/// On the transfer socket, given <c>sendBulk</c>, chunks instead go <see cref="BatchChunks"/> to a write, encoded into one
/// buffer, and a blocking write is the pace: nothing sleeps. While the phone is sending input it is
/// <see cref="BusyBatchChunks"/> a tick.
/// </para>
/// </summary>
internal sealed class TransferSender(
    Action<Frame> send,
    LinkKind link,
    Func<long> lastInputMs,
    CancellationToken ended,
    TimeSpan? answerTimeout = null,
    Func<long>? clock = null,
    Func<int, bool>? pause = null,
    Action<bool>? pausedChanged = null,
    Func<bool>? onBulkSocket = null,
    Func<bool>? bigFiles = null,
    int blockBytes = BlockDigest.BlockBytes,
    Action<ReadOnlyMemory<byte>>? sendBulk = null,
    Func<bool>? tellsStop = null)
{
    // A person stopped the file going out, here or on the peer. Under the gate, cleared by the next file.
    private bool stoppedByOwner;
    private bool stoppedByPeer;

    // Chunks to a write on the transfer socket: 63 KiB, four records.
    private const int BatchChunks = 254;

    // A tick while the phone sends input: one record, about 0.8 MB/s. A fifth of the slowest Wi-Fi measured, so pointer
    // frames find the air free four fifths of the time and the file still moves.
    private const int BusyBatchChunks = 63;

    private const int SliceMs = 50;

    // A hold is woken by every change to it; the slice only bounds how late a cancel or the session ending is seen.
    private const int HoldSliceMs = 250;

    private readonly Lock lane = new();
    private readonly object gate = new();
    private readonly TimeSpan timeout = answerTimeout ?? TransferLimits.AnswerTimeout;
    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);
    private readonly Func<int, bool> wait = pause ?? (ms => !ended.WaitHandle.WaitOne(ms));

    // Every byte of the file running has been handed to the link.
    private bool allSent;

    private bool sending;
    private byte activeId;
    private ulong? readyAt;
    private XferCode? final;
    private ulong sentTo;
    private ulong? lastProgress;

    // The offset the peer named last (READY's before any PROGRESS), for the rule of Take.
    private ulong reported;
    private ulong? rewoundTo;
    private ulong? resendAt;
    private bool endSent;

    // Pause: this end's own hold, whether the peer has been told of it, a RESUME still owed to the peer, the peer's hold,
    // when either began (for the cap), and the last state reported to pausedChanged.
    private bool paused;
    private bool pausedSent;
    private bool resumeOwed;
    private bool peerPaused;
    private long? heldSince;
    private bool lastHeld;

    // A Pause that came when no file was being sent (between a queue's files): the next Send starts held.
    private bool pausePending;
    private readonly object notify = new();

    /// <summary>
    /// Holds the file after the chunk in flight: the peer is told with PAUSED and nothing more is sent, and the answer timeout
    /// stops, until <see cref="Resume"/>. False when no file is being sent, it is already held, or END has gone (the answer is
    /// then only waited for). Safe from any thread; the frame itself is written by the sending thread, never this one.
    /// </summary>
    public bool Pause()
    {
        lock (gate)
        {
            if (!sending)
            {
                // Still False: nothing is held yet. The next Send starts held, so a file dequeued a moment before its Send is not missed.
                pausePending = true;
                return false;
            }

            if (endSent || paused)
            {
                return false;
            }

            paused = true;
            Touch();
            Monitor.PulseAll(gate);
        }

        Notify();
        return true;
    }

    /// <summary>
    /// Lets go of this end's hold: the peer is told with RESUME, and the file goes on from the offset READY then names. While the
    /// peer still holds it, it stays held. False when this end does not hold it.
    /// </summary>
    public bool Resume()
    {
        lock (gate)
        {
            if (!sending)
            {
                pausePending = false;
                return false;
            }

            if (!paused)
            {
                return false;
            }

            paused = false;
            resumeOwed = pausedSent;
            Touch();
            Monitor.PulseAll(gate);
        }

        Notify();
        return true;
    }

    /// <summary>
    /// After a <see cref="Send"/>: every byte had gone when the link was lost, and the peer remembers a file it saved (it takes
    /// XFER_STOP, as new as that memory). Only the peer's answer was missing: sending the file again asks for it.
    /// </summary>
    public bool Unanswered { get; private set; }

    /// <summary>
    /// Sends <paramref name="path"/> as transfer <paramref name="id"/> (1..255). Returns <see cref="XferCode.Saved"/> when the peer
    /// has the file whole and checked; any other code is how it ended: the peer's own answer, <see cref="XferCode.Cancelled"/> when
    /// <paramref name="cancel"/> fired (the peer is told), <see cref="XferCode.TimedOut"/> or <see cref="XferCode.SessionEnded"/>.
    /// <paramref name="wireName"/> is the name the peer gets, <c>Top/sub/file</c> for a file of a folder; the file's own name when null.
    /// A file that cannot be read throws; a write that fails is <see cref="XferCode.SessionEnded"/>.
    /// </summary>
    public XferCode Send(string path, byte id, Action<ulong>? progress = null, string? wireName = null, CancellationToken cancel = default)
    {
        lock (lane)
        {
            using var file = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read);
            lock (gate)
            {
                activeId = id;
                sending = true;
                readyAt = null;
                final = null;
                sentTo = 0;
                lastProgress = null;
                rewoundTo = null;
                resendAt = null;
                allSent = false;
                Unanswered = false;
                endSent = false;
                stoppedByOwner = false;
                stoppedByPeer = false;
                ResetPause();
                if (pausePending)
                {
                    pausePending = false;
                    paused = true;
                    Touch();
                }
            }

            Notify();
            try
            {
                XferCode code;
                try
                {
                    code = link != LinkKind.Bluetooth && bigFiles?.Invoke() == true
                        ? RunBlocks(file, path, wireName ?? Path.GetFileName(path), id, progress, cancel)
                        : Run(file, wireName ?? Path.GetFileName(path), id, progress, null, cancel);
                }
                catch (LinkCutException)
                {
                    code = XferCode.SessionEnded;
                }

                Unanswered = code == XferCode.SessionEnded && allSent && tellsStop?.Invoke() == true;
                lock (gate)
                {
                    return code == XferCode.Cancelled && stoppedByPeer ? XferCode.Stopped : code;
                }
            }
            finally
            {
                lock (gate)
                {
                    sending = false;
                    ResetPause();
                }

                Notify();
            }
        }
    }

    /// <summary>The owner pressed Stop: the CANCELLED that follows says so to a peer that understands. Call before cancelling.</summary>
    public void StopByOwner()
    {
        lock (gate)
        {
            stoppedByOwner = sending;
        }
    }

    /// <summary>TEXT XFER_STOP from the peer. False when <paramref name="id"/> is not the file being sent.</summary>
    public bool TakeStop(byte id)
    {
        lock (gate)
        {
            if (!sending || id != activeId)
            {
                return false;
            }

            stoppedByPeer = true;
            return true;
        }
    }

    /// <summary>The peer's answer to the file being sent. False when it is not about that file, or not a status this build knows.</summary>
    public bool Take(XferStatus status)
    {
        if (status.Status is (byte)XferCode.Paused or (byte)XferCode.Resume)
        {
            return TakePause(status);
        }

        // Asked outside the gate: it takes the session's lock.
        var onBulk = onBulkSocket?.Invoke() == true;

        lock (gate)
        {
            if (!sending || status.Id != activeId || status.Status > (byte)XferCode.Busy)
            {
                return false;
            }

            switch ((XferCode)status.Status)
            {
                case XferCode.Ready:
                    readyAt = status.Offset;
                    reported = status.Offset;
                    break;
                case XferCode.Progress:
                    // Right after a rewind, reports still in flight from before it name the offset rewound to or less: not
                    // news, and counted as repeats they would rewind again. A higher one ends that; after END they count.
                    if (rewoundTo is { } floor)
                    {
                        if (status.Offset <= floor && !endSent)
                        {
                            break;
                        }

                        rewoundTo = null;
                    }

                    // A report below what was sent is a lost chunk when it is repeated (every later chunk draws the same
                    // offset) or comes after END; a rising one is only the receiver's pace.
                    // After END on the transfer socket, reports of bytes still queued arrive too. The peer's periodic ones are
                    // each ProgressEveryBytes or more past the one before; its answer to a short END is nearer.
                    var behind = onBulk && status.Offset >= reported + TransferLimits.ProgressEveryBytes;
                    var gap = status.Offset == lastProgress || (endSent && !behind);
                    reported = status.Offset;
                    if (status.Offset < sentTo && gap)
                    {
                        resendAt = status.Offset;
                    }

                    lastProgress = status.Offset;
                    break;
                default:
                    final = (XferCode)status.Status;
                    break;
            }

            Monitor.PulseAll(gate);
            return true;
        }
    }

    // The peer's PAUSED or RESUME for the file being sent.
    private bool TakePause(XferStatus status)
    {
        lock (gate)
        {
            if (!sending || status.Id != activeId)
            {
                return false;
            }

            peerPaused = status.Status == (byte)XferCode.Paused;
            Touch();
            Monitor.PulseAll(gate);
        }

        Notify();
        return true;
    }

    /// <summary>Whether the transfer socket is quiet on purpose: the file is held by either end, or END has gone and the phone is saving.</summary>
    public bool Held
    {
        get
        {
            lock (gate)
            {
                return sending && (heldSince is not null || endSent);
            }
        }
    }

    // Under the gate: when a hold began, or null when none holds.
    private void Touch() => heldSince = paused || peerPaused ? heldSince ?? now() : null;

    // Under the gate.
    private void ResetPause()
    {
        paused = false;
        pausedSent = false;
        resumeOwed = false;
        peerPaused = false;
        heldSince = null;
    }

    // Outside the gate: tells the owner when the transfer starts or stops being held by either end.
    // The state is read and delivered under one lock, so the owner sees the changes in the order they happened.
    private void Notify()
    {
        lock (notify)
        {
            bool held;
            lock (gate)
            {
                held = paused || peerPaused;
                if (held == lastHeld)
                {
                    return;
                }

                lastHeld = held;
            }

            pausedChanged?.Invoke(held);
        }
    }

    /// <summary>
    /// <see cref="Run"/> in the block scheme (<c>bigfiles</c> in force): the file's block digest is taken on a background
    /// thread from its own read of the file, while the chunks go from READY's offset at once, and is waited for only at END.
    /// A cancel, the session ending or any other way out stops it.
    /// </summary>
    private XferCode RunBlocks(FileStream file, string path, string name, byte id, Action<ulong>? progress, CancellationToken cancel)
    {
        // ponytail: the background read hashes the whole file, a second read of every byte, not only the blocks before a
        // resume offset; a disk outruns the link many times over. Hash only the head blocks if DT3 shows the disk is the bottleneck.
        using var stop = CancellationTokenSource.CreateLinkedTokenSource(cancel, ended);
        var size = file.Length;
        var digest = Task.Factory.StartNew(
            () => DigestOf(path, size, blockBytes, stop.Token),
            CancellationToken.None,
            TaskCreationOptions.LongRunning,
            TaskScheduler.Default);
        try
        {
            return Run(file, name, id, progress, digest, cancel);
        }
        finally
        {
            stop.Cancel();
            digest.Wait(CancellationToken.None);
        }
    }

    /// <summary>
    /// The block digest of the first <paramref name="size"/> bytes of the file at <paramref name="path"/>, the bytes that are
    /// sent; null when it cannot be read or <paramref name="stop"/> fired.
    /// </summary>
    private static byte[]? DigestOf(string path, long size, int blockBytes, CancellationToken stop)
    {
        try
        {
            using var file = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read);
            List<byte[]> digests = [];
            foreach (var digest in BlockDigest.Of(file, blockBytes, size))
            {
                if (stop.IsCancellationRequested)
                {
                    return null;
                }

                digests.Add(digest);
            }

            return BlockDigest.Combine(digests);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return null;
        }
    }

    /// <summary>
    /// Sends the file. With <paramref name="digest"/> (the block scheme) END carries its result and nothing is hashed here;
    /// without it the bytes are hashed as they go, the head before READY's offset first, from disk.
    /// </summary>
    private XferCode Run(FileStream file, string name, byte id, Action<ulong>? progress, Task<byte[]?>? digest, CancellationToken cancel)
    {
        var size = (ulong)file.Length;
        if (size > TransferLimits.CapFor(digest is not null, link == LinkKind.Bluetooth))
        {
            return XferCode.Rejected;
        }

        Out(new XferBegin(id, size, name));
        if (Await(() => readyAt is not null, id, 0, cancel) is { } early)
        {
            return early;
        }

        var offset = readyAt!.Value;
        if (offset > size)
        {
            Out(new XferStatus(id, (byte)XferCode.Cancelled, 0));
            return XferCode.Rejected;
        }

        using var hash = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
        var buffer = new byte[FrameCodec.MaxXferChunkBytes];

        // Puts the file at `to`: the block scheme seeks, the plain one hashes the head from the start. False when the file is shorter.
        bool Head(ulong to)
        {
            file.Position = 0;
            hash.GetHashAndReset();
            if (digest is null)
            {
                return HashHead(file, hash, buffer, to);
            }

            file.Position = (long)to;
            return true;
        }

        if (!Head(offset))
        {
            return XferCode.WriteFailed;
        }

        // Only a send on the transfer socket needs these, reused for the whole file.
        byte[]? block = null;
        byte[]? batch = null;
        var sentInTick = 0;
        var at = offset;
        while (true)
        {
            // A hold is honoured here, between chunks and never inside one.
            var stopped = Hold(id, at, cancel) ?? Await(() => true, id, at, cancel);
            if (stopped is { } code)
            {
                return code;
            }

            // The receiver said, twice or after END, that it holds less than was sent: a chunk was lost. Go back to what it holds.
            if (TakeResend() is { } from)
            {
                if (!Head(from))
                {
                    return XferCode.WriteFailed;
                }

                at = from;
            }

            if (at >= size)
            {
                allSent = true;
                var sum = digest is null ? hash.GetHashAndReset() : AwaitDigest(digest, id);
                if (sum is null)
                {
                    // The background read was stopped by a cancel or the session ending, reported as always; or it failed.
                    if (cancel.IsCancellationRequested || ended.IsCancellationRequested)
                    {
                        return Await(() => true, id, at, cancel) ?? XferCode.Cancelled;
                    }

                    Out(new XferStatus(id, (byte)XferCode.Cancelled, at));
                    return XferCode.WriteFailed;
                }

                SetEndSent(true);
                Out(new XferEnd(id, sum));
                if (Await(() => resendAt is not null, id, size, cancel, TransferLimits.SaveAllowance(size)) is { } done)
                {
                    return done;
                }

                SetEndSent(false);
                continue;
            }

            if (sendBulk is not null && link != LinkKind.Bluetooth && onBulkSocket?.Invoke() == true)
            {
                var busy = now() - lastInputMs() < BlobSender.InputQuietMs;
                block ??= new byte[BatchChunks * FrameCodec.MaxXferChunkBytes];
                batch ??= new byte[BatchChunks * FrameCodec.MaxFrameLength];
                var want = (int)Math.Min((ulong)((busy ? BusyBatchChunks : BatchChunks) * FrameCodec.MaxXferChunkBytes), size - at);
                if (file.ReadAtLeast(block.AsSpan(0, want), want, throwOnEndOfStream: false) < want)
                {
                    Out(new XferStatus(id, (byte)XferCode.Cancelled, at));
                    return XferCode.WriteFailed;
                }

                if (digest is null)
                {
                    hash.AppendData(block.AsSpan(0, want));
                }

                var length = 0;
                for (var part = 0; part < want; part += FrameCodec.MaxXferChunkBytes)
                {
                    var piece = block.AsSpan(part, Math.Min(FrameCodec.MaxXferChunkBytes, want - part));
                    length += FrameCodec.PutXferChunk(batch.AsSpan(length), id, at + (ulong)part, piece);
                }

                at += (ulong)want;
                SetSentTo(at);
                OutBulk(batch.AsMemory(0, length));
                progress?.Invoke(at);
                if (busy && at < size && !wait(BlobSender.TickMs))
                {
                    return XferCode.SessionEnded;
                }

                continue;
            }

            var count = file.Read(buffer, 0, (int)Math.Min((ulong)buffer.Length, size - at));
            if (count == 0)
            {
                Out(new XferStatus(id, (byte)XferCode.Cancelled, at));
                return XferCode.WriteFailed;
            }

            if (digest is null)
            {
                hash.AppendData(buffer.AsSpan(0, count));
            }

            SetSentTo(at + (ulong)count);
            Out(new XferChunk(id, at, buffer[..count]));
            at += (ulong)count;
            progress?.Invoke(at);
            if (++sentInTick >= Budget() && at < size)
            {
                sentInTick = 0;
                if (!wait(BlobSender.TickMs))
                {
                    return XferCode.SessionEnded;
                }
            }
        }
    }

    /// <summary>
    /// The background digest, once it is done. A resume near the end of a big file sends its last chunk long before the
    /// whole file is hashed, so meanwhile a chunk at an offset no part can hold goes every <see cref="TransferLimits.KeepAlive"/>:
    /// the receiver answers it with PROGRESS at the bytes it holds and counts it as a chunk, so it never drops the file as idle.
    /// </summary>
    private byte[]? AwaitDigest(Task<byte[]?> digest, byte id)
    {
        while (!digest.Wait(TransferLimits.KeepAlive))
        {
            Out(new XferChunk(id, ulong.MaxValue, [0]));
        }

        return digest.Result;
    }

    /// <summary>
    /// Null when no end holds the file, or when it was held and has been let go and the peer's READY has named where to
    /// go on (a READY below <paramref name="at"/> is a rewind, taken like a lost chunk); otherwise how it ended. While held
    /// the answer timeout does not run. A hold older than <see cref="TransferLimits.PauseCap"/> ends the send as
    /// <see cref="XferCode.Cancelled"/> without telling the peer, which has the same cap and so keeps its part; a user's
    /// cancel tells it, as everywhere else.
    /// </summary>
    private XferCode? Hold(byte id, ulong at, CancellationToken cancel)
    {
        lock (gate)
        {
            if (!paused && !peerPaused && !resumeOwed)
            {
                return null;
            }

            readyAt = null;
        }

        var cancelled = false;
        while (!cancelled)
        {
            XferStatus? tell = null;
            lock (gate)
            {
                if (final is { } answer)
                {
                    return answer;
                }

                if (ended.IsCancellationRequested)
                {
                    return XferCode.SessionEnded;
                }

                if (cancel.IsCancellationRequested)
                {
                    cancelled = true;
                }
                else if (paused && !pausedSent)
                {
                    pausedSent = true;
                    tell = new XferStatus(id, (byte)XferCode.Paused, at);
                }
                else if (!paused && resumeOwed)
                {
                    resumeOwed = false;
                    pausedSent = false;
                    readyAt = null;
                    tell = new XferStatus(id, (byte)XferCode.Resume, at);
                }
                else if (!paused && !peerPaused)
                {
                    break;
                }
                else if (heldSince is { } since && now() - since >= (long)TransferLimits.PauseCap.TotalMilliseconds)
                {
                    return XferCode.Cancelled;
                }
                else
                {
                    Monitor.Wait(gate, HoldSliceMs);
                }
            }

            // Outside the lock: a write to a slow socket must not keep the read thread from delivering statuses.
            if (tell is not null)
            {
                Out(tell);
            }
        }

        // Released, or cancelled: a cancel goes the way a cancel always does, and tells the peer.
        if (cancelled)
        {
            return Await(() => true, id, at, cancel);
        }

        if (Await(() => readyAt is not null, id, at, cancel) is { } over)
        {
            return over;
        }

        lock (gate)
        {
            if (readyAt is { } held && held < at)
            {
                resendAt = held;
            }
        }

        return null;
    }

    /// <summary>Hashes the first <paramref name="upTo"/> bytes from the file's start without sending them. False when the file is shorter.</summary>
    private static bool HashHead(FileStream file, IncrementalHash hash, byte[] buffer, ulong upTo)
    {
        for (var done = 0UL; done < upTo;)
        {
            var read = file.Read(buffer, 0, (int)Math.Min((ulong)buffer.Length, upTo - done));
            if (read == 0)
            {
                return false;
            }

            hash.AppendData(buffer.AsSpan(0, read));
            done += (ulong)read;
        }

        return true;
    }

    private ulong? TakeResend()
    {
        lock (gate)
        {
            var from = resendAt;
            resendAt = null;
            sentTo = from ?? sentTo;
            if (from is not null)
            {
                lastProgress = null;
                rewoundTo = from;
            }

            return from;
        }
    }

    private void SetSentTo(ulong value)
    {
        lock (gate)
        {
            sentTo = value;
        }
    }

    private void SetEndSent(bool value)
    {
        lock (gate)
        {
            endSent = value;
        }
    }

    /// <summary>
    /// Null when <paramref name="ready"/> holds and nothing has ended the transfer; otherwise how it ended. With a condition
    /// that never holds this waits for the peer's final answer, or the timeout.
    /// </summary>
    private XferCode? Await(Func<bool> ready, byte id, ulong at, CancellationToken cancel, TimeSpan extra = default)
    {
        var wait = (long)(timeout + extra).TotalMilliseconds;
        var deadline = now() + wait;
        var timedOut = false;
        lock (gate)
        {
            while (!cancel.IsCancellationRequested)
            {
                if (final is { } answer)
                {
                    return answer;
                }

                if (ended.IsCancellationRequested)
                {
                    return XferCode.SessionEnded;
                }

                if (ready())
                {
                    return null;
                }

                // Held by either end: the wait starts over, until the hold has run out its cap.
                // Past the cap it ends as CANCELLED without telling the peer, as in Hold: its CANCELLED would delete the part.
                // One clock read per pass: a second read could land past a deadline just reset while held.
                var tick = now();
                if (heldSince is { } since)
                {
                    if (tick - since >= (long)TransferLimits.PauseCap.TotalMilliseconds)
                    {
                        return XferCode.Cancelled;
                    }

                    deadline = tick + wait;
                }

                if (tick >= deadline)
                {
                    timedOut = true;
                    break;
                }

                Monitor.Wait(gate, SliceMs);
            }
        }

        // Outside the lock: a write to a slow socket must not keep the read thread from delivering statuses. A
        // timeout says CANCELLED too, so the receiver does not sit on the file answering BUSY.
        bool byOwner;
        lock (gate)
        {
            byOwner = stoppedByOwner && !timedOut;
        }

        if (byOwner && tellsStop?.Invoke() == true)
        {
            Out(new Text((byte)TextKind.XferStop, id.ToString(System.Globalization.CultureInfo.InvariantCulture)));
        }

        Out(new XferStatus(id, (byte)XferCode.Cancelled, at));
        return timedOut ? XferCode.TimedOut : XferCode.Cancelled;
    }

    // A write that fails is the link gone, never a file that cannot be read.
    private void Out(Frame frame)
    {
        try
        {
            send(frame);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException)
        {
            throw new LinkCutException(e);
        }
    }

    private void OutBulk(ReadOnlyMemory<byte> frames)
    {
        try
        {
            sendBulk!(frames);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException)
        {
            throw new LinkCutException(e);
        }
    }

    private sealed class LinkCutException(Exception cause) : Exception(cause.Message, cause);

    private int Budget() =>
        BlobSender.ChunksPerTick(link, now() - lastInputMs() < BlobSender.InputQuietMs);
}
