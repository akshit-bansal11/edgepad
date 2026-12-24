using System.Runtime.InteropServices;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Edgepad.Wake;

namespace Edgepad.Bluetooth;

internal sealed partial class Session
{
    /// <summary>
    /// A transfer socket's whole life after HELLO_ACK: it reads only file-transfer frames, hands them to the session it is
    /// attached to, and ends on anything else (a repeated BULK_HELLO included) or after 30 s without a frame.
    /// </summary>
    private void RunBulk(Session live)
    {
        bulkLive = true;
        var shaken = System.Diagnostics.Stopwatch.GetTimestamp();
        using var silence = new SilenceWatch(
            Handshake.BulkSilenceLimit,
            () =>
            {
                Log.Write($"Transfer socket of {address} closed: no frame for 30 s");
                Dispose();
            },
            every: TimeSpan.FromSeconds(5),
            held: () => live.ReceiveHeld || live.SendHeld,
            heldLimit: TransferLimits.HeldSocketCap);
        var reader = new TransferReader(frames.Input);
        var onDirect = direct?.Serves(LocalAddress) == true;
        if (onDirect)
        {
            Log.Write("Direct link: transfer socket opened on it");
        }

        long bytes = 0, first = 0, last = 0;
        try
        {
            while (true)
            {
                var frame = reader.Read();
                silence.Touch();
                if (!Handshake.IsLegalOnBulk(frame))
                {
                    Log.Write($"Transfer socket of {address} closed: it sent a frame that is not part of a file transfer");
                    return;
                }

                if (frame is XferChunk chunk)
                {
                    last = Environment.TickCount64;
                    first = bytes == 0 ? last : first;
                    bytes += chunk.Data.Length;
                }

                if (frame is Text { Kind: (byte)TextKind.XferFolder } mark && mark.Value.StartsWith(SpeedLab.Mark, StringComparison.Ordinal))
                {
                    LabMark(mark.Value, reader, silence.Touch, shaken);
                    continue;
                }

                var began = frame is XferBegin ? System.Diagnostics.Stopwatch.GetTimestamp() : 0;
                if (began != 0)
                {
                    SpeedLab.Current?.Lap("beginHeard", began);
                }

                live.TakeTransfer(frame);
                if (began != 0 && SpeedLab.Current is { } lab)
                {
                    lab.Lap("readySent");
                    lab.ReadyTicks = System.Diagnostics.Stopwatch.GetTimestamp() - began;
                }
            }
        }
        finally
        {
            SpeedLab.Current = null;
            if (onDirect && last > first)
            {
                Log.Write($"Direct link: received {bytes / 1e6:F0} MB at {bytes / 1e3 / (last - first):F1} MB/s");
            }
        }
    }

    // The speed lab's word before a file, `lab:<variant>:<size>`, from the admitted phone's transfer socket only. From C on
    // the receive buffer is larger. F is that many raw bytes, read, decrypted and dropped.
    private void LabMark(string value, TransferReader reader, Action alive, long shaken)
    {
        var parts = value.Split(':');
        if (parts is not [_, "A" or "B" or "C" or "D" or "E" or "F", var sizeText]
            || !long.TryParse(sizeText, System.Globalization.NumberStyles.None, System.Globalization.CultureInfo.InvariantCulture, out var size))
        {
            return;
        }

        var variant = parts[1];
        var wanted = string.CompareOrdinal(variant, "C") >= 0 ? SpeedLab.SocketBytes : 0;
        var buffer = link is Edgepad.Network.NetworkLink network ? network.ReceiveBuffer(wanted) : -1;
        var lab = new SpeedLab(variant, buffer, acceptedAt);
        lab.Lap("handshake", shaken);
        lab.Lap("markHeard");
        SpeedLab.Current = lab;
        if (variant == "F")
        {
            reader.Skip(size, alive);
            lab.Bytes = size;
            lab.Lap("rawData");
            Log.Write($"{lab.Line()} {lab.Steps()}");
            SpeedLab.Current = null;
            frames.Send(new Text((byte)TextKind.XferFolder, SpeedLab.Done));
        }
    }

    /// <summary>
    /// Makes <paramref name="bulk"/> this session's one transfer socket; false when the session has ended. One already held
    /// is closed: the phone, which passed the same handshake, opens another only when that one is dead to it.
    /// </summary>
    internal bool ReserveBulk(Session bulk)
    {
        Session? replaced;
        lock (watchGate)
        {
            if (disposed)
            {
                return false;
            }

            replaced = bulkOwner;
            bulkOwner = bulk;
        }

        Drop(replaced, "a new one replaced it");
        return true;
    }

    // The phone sends a file's frames on the control link only once it has no transfer socket, so one still held here is
    // dead: answers must not go into it.
    private void DropTransferSocket()
    {
        Session? stale;
        lock (watchGate)
        {
            stale = bulkOwner;
            bulkOwner = null;
        }

        Drop(stale, "the phone sends on the control link");
    }

    // Off the caller's thread: Dispose takes the send lock, which a write to a dead socket holds until the close aborts it.
    private static void Drop(Session? socket, string why)
    {
        if (socket is not null)
        {
            Log.Write($"Transfer socket of {socket.address} dropped: {why}");
            _ = Task.Run(socket.Dispose);
        }
    }

    internal void ReleaseBulk(Session bulk)
    {
        lock (watchGate)
        {
            if (ReferenceEquals(bulkOwner, bulk))
            {
                bulkOwner = null;
            }
        }
    }

    // Off: on the test devices Windows refuses the phone's join (status 12). No ask is answered, so no Wi-Fi group is
    // ever started; DirectHost and its tests stay for the version that turns it on.
    private static bool DirectLinkOn => false;

    // TEXT 59, from the admitted phone's own read loop. The radio takes a moment, so not on that thread, which answers
    // PING. Only a network link is answered: over Bluetooth the offer is never made.
    private void AnswerDirectAsk()
    {
        if (!DirectLinkOn || direct is null || !OnNetwork)
        {
            return;
        }

        Log.Write("Direct link: asked");
        _ = Task.Run(() =>
        {
            var offer = direct.Ask(this, () => !IsDisposed, () => HasTransferSocket);
            Log.Write(offer.Length > 0 ? "Direct link: offer sent" : "Direct link: no offer, the router path stays");
            Guarded(() => Send(new Text((byte)TextKind.DirectOffer, offer)));
        });
    }

    private bool IsDisposed
    {
        get
        {
            lock (watchGate)
            {
                return disposed;
            }
        }
    }

    private bool HasTransferSocket
    {
        get
        {
            lock (watchGate)
            {
                return bulkOwner is not null;
            }
        }
    }

    /// <summary>A file arriving is held, by either end or while its part is read, so its transfer socket is quiet on purpose.</summary>
    private bool ReceiveHeld => receiver?.Held == true;

    private bool SendHeld => sender?.Held == true;

    /// <summary>A file-transfer frame from either socket. Only these four and TEXT 50 reach here, and the receiver and sender hold their own locks.</summary>
    internal void TakeTransfer(Frame frame) => _ = frame switch
    {
        Text f => receiver?.TakeFolder(f.Value) ?? false,
        XferBegin f => receiver?.Take(f) ?? false,
        XferChunk f => receiver?.Take(f) ?? false,
        XferEnd f => receiver?.Take(f) ?? false,
        XferStatus f => (sender?.Take(f) ?? false) | (receiver?.Take(f) ?? false),
        _ => false,
    };

    /// <summary>Sends <paramref name="path"/> to the phone and blocks until it ends; never call it on the read thread.</summary>
    internal XferCode SendFile(string path, CancellationToken cancel, Action<ulong>? progress = null, string? wireName = null)
    {
        if (sender is not { } current)
        {
            return XferCode.SessionEnded;
        }

        var id = (byte)((uint)Interlocked.Increment(ref transferId) % 255 + 1);
        SpeedLabSend.Current = link.Kind == LinkKind.Bluetooth ? null : new SpeedLabSend { SendBuffer = BulkSendBuffer };
        try
        {
            return current.Send(path, id, progress, wireName, cancel);
        }
        finally
        {
            SpeedLabSend.Current = null;
        }
    }

    // The speed lab: the send buffer of the transfer socket attached now; -1 when there is none.
    private int BulkSendBuffer(int bytes)
    {
        Session? bulk;
        lock (watchGate)
        {
            bulk = bulkOwner;
        }

        return bulk?.OwnSendBuffer(bytes) ?? -1;
    }

    private int OwnSendBuffer(int bytes) => link is Edgepad.Network.NetworkLink network ? network.SendBuffer(bytes) : -1;

    /// <summary>Whether the phone named FEATURE folders, so a folder may be sent and received.</summary>
    internal bool FoldersOn => dispatcher.FoldersOn;

    /// <summary>TEXT 51 on this session's network link, when the wake switch is on; for a switch turned on while linked.</summary>
    internal void AnnounceWake()
    {
        if (LocalMac.Announce(link, wakeOn?.Invoke() == true) is { } mac)
        {
            Guarded(() => Send(mac));
        }
    }

    /// <summary>Sends TEXT 50, down the socket the folder's files go on, before the first of them; false when the write failed (the read loop will end the session), so the announcement stays owed.</summary>
    internal bool AnnounceFolder(string announcement)
    {
        try
        {
            SendTransfer(new Text((byte)TextKind.XferFolder, announcement));
            return true;
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            return false;
        }
    }

    /// <summary>Holds the file moving in the given direction. False when none moves or it is held already.</summary>
    internal bool PauseTransfer(bool sending) => sending ? sender?.Pause() == true : receiver?.Pause() == true;

    /// <summary>Lets go of this end's hold on the file moving in the given direction.</summary>
    internal bool ResumeTransfer(bool sending) => sending ? sender?.Resume() == true : receiver?.Resume() == true;

    /// <summary>Stops the file arriving and tells the phone. False when none arrives.</summary>
    internal bool StopReceive() => receiver?.Cancel() == true;

    // Sends FEATURES again; null until the first one went.
    private volatile Action? resendFeatures;

    /// <summary>A notification switch moved in the tray. From the UI thread, which a slow link must not hold.</summary>
    internal void NotifyChanged()
    {
        if (resendFeatures is { } resend)
        {
            _ = Task.Run(resend);
        }
    }

    /// <summary>The phone's SET NOTIFY: forwards this laptop's notifications while it is 1.</summary>
    internal void SetNotify(bool on) => notifications?.SetPhone(on);

    /// <summary>Sends <paramref name="text"/> to the phone's clipboard now and blocks until it ends; never call it on the read thread. False when it did not go.</summary>
    internal bool SendClipboardText(string text) =>
        clipboardSync?.SendNow(BlobKind.ClipText, System.Text.Encoding.UTF8.GetBytes(text)) == true;

    // Everything this laptop says about a file goes down the transfer socket while one is attached, else the control one.
    // Locks: watchGate only guards who owns the transfer socket and a FrameStream's SendGate only orders its writes;
    // neither is held while the other is taken, and watchGate is never held across a write.
    private void SendTransfer(Frame frame) => OnTransferStream(to => to.Send(frame));

    // A batch of chunks, the way SendTransfer goes.
    private void SendTransferBytes(ReadOnlyMemory<byte> bytes) => OnTransferStream(to => to.SendRaw(bytes.Span));

    // The socket attached now is looked up for each write, so one that replaced a dead one takes over a running send.
    // The control read thread answers on its own link and never writes to the transfer socket: a write to a dead one blocks,
    // and that thread is the one that answers PING. watchGate is let go before the write.
    private void OnTransferStream(Action<FrameStream> write)
    {
        Session? bulk = null;
        if (Environment.CurrentManagedThreadId != readThread)
        {
            lock (watchGate)
            {
                bulk = bulkOwner;
            }
        }

        BulkFallback.Send(bulk is { bulkLive: true } ? bulk.frames : null, frames, write, () => DropBulk(bulk!));
    }

    // A transfer socket that would not take a write: no more goes on it, and closing it ends its read loop.
    private static void DropBulk(Session bulk)
    {
        bulk.bulkLive = false;
        bulk.Dispose();
    }

    private bool OnBulkSocket()
    {
        lock (watchGate)
        {
            return bulkOwner is { bulkLive: true };
        }
    }
}
