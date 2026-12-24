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
        while (true)
        {
            var frame = reader.Read();
            silence.Touch();
            if (!Handshake.IsLegalOnBulk(frame))
            {
                Log.Write($"Transfer socket of {address} closed: it sent a frame that is not part of a file transfer");
                return;
            }

            live.TakeTransfer(frame);
        }
    }

    /// <summary>Reserves this session's one transfer socket for <paramref name="bulk"/>; false when it already has one or has ended.</summary>
    internal bool ReserveBulk(Session bulk)
    {
        lock (watchGate)
        {
            if (disposed || bulkOwner is not null)
            {
                return false;
            }

            bulkOwner = bulk;
            return true;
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

    // TEXT 59, from the admitted phone's own read loop. The radio takes a moment, so not on that thread, which answers
    // PING. Only a network link is answered: over Bluetooth the offer is never made.
    private void AnswerDirectAsk()
    {
        if (direct is null || !OnNetwork)
        {
            return;
        }

        _ = Task.Run(() =>
        {
            var offer = direct.Ask(this, () => !IsDisposed, () => HasTransferSocket);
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
        return current.Send(path, id, progress, wireName, cancel);
    }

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
    private void SendTransfer(Frame frame)
    {
        Session? bulk;
        lock (watchGate)
        {
            bulk = bulkOwner;
        }

        (bulk is { bulkLive: true } ? bulk.frames : frames).Send(frame);
    }

    // A batch of chunks, the way SendTransfer goes.
    private void SendTransferBytes(ReadOnlyMemory<byte> bytes)
    {
        Session? bulk;
        lock (watchGate)
        {
            bulk = bulkOwner;
        }

        (bulk is { bulkLive: true } ? bulk.frames : frames).SendRaw(bytes.Span);
    }

    private bool OnBulkSocket()
    {
        lock (watchGate)
        {
            return bulkOwner is { bulkLive: true };
        }
    }
}
