using System.Globalization;
using System.Runtime.InteropServices;
using Edgepad.Annotation;
using Edgepad.Blob;
using Edgepad.Capture;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Dispatch;
using Edgepad.Foreground;
using Edgepad.Gamepad;
using Edgepad.Injection;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Notify;
using Edgepad.Power;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Wake;
using Microsoft.Win32;

namespace Edgepad.Bluetooth;

/// <summary>
/// One connected phone: handshake, trust check (asking the owner, through askTrust, about a phone not trusted
/// yet), the server's word that it may take over (onAdmitted), then a blocking read loop on its own thread that
/// turns each frame straight into input. There is no queue between the socket and SendInput. The laptop's own
/// state (volume, mute, brightness) goes back as STATE frames: a snapshot after the handshake, then every
/// audio change as it happens, so the phone's dials show what the laptop is really at.
/// </summary>
internal sealed partial class Session(
    IPhoneLink link,
    TrustStore trust,
    PinStore pin,
    Func<string, CancellationToken, bool> askTrust,
    InputInjector injector,
    VirtualPad pad,
    Dispatcher dispatcher,
    Annotator annotator,
    AudioEndpoint speakers,
    AudioEndpoint microphone,
    BrightnessControl brightness,
    MediaSessions media,
    DisplayModes display,
    MacroStore macros,
    IForegroundApp foreground,
    LinkIdentity identity,
    WindowsClipboard clipboard,
    Func<bool> shareClipboard,
    Action<string> onMacroAdded,
    Action<LaptopStatus> onStatus,
    Func<Session, bool> onAdmitted,
    Action<Session> onEnded,
    Func<Session, Session?> liveFor,
    Action<string> onFileArrived,
    Action<string, ulong, ulong>? onFileProgress = null,
    Action<string, XferCode>? onFileFailed = null,
    WindowsIntegrations? integrations = null,
    Action<bool, bool>? onTransferPaused = null,
    NotifyHooks? notify = null,
    Func<bool>? wakeOn = null,
    Action<FolderAnnouncement>? onFolder = null,
    Action? onFileSaving = null,
    DirectHost? direct = null,
    Func<Session, byte, Session?>? liveForMedia = null,
    Func<string>? relayAddress = null,
    Func<string, string?>? remoteJoin = null,
    Action<string, string>? remoteJoined = null) : IDisposable
{
    private const byte MutedFlag = 1;
    private const byte PlayingFlag = 1;

    private readonly FrameStream frames = new(link.Input, link.Output);
    private readonly string address = link.Address;

    // Dispose runs from the server's thread, a timer's or the read loop's, while the read loop may still be
    // adding watches: both the list and the flag are only touched under this.
    private readonly Lock watchGate = new();
    private readonly List<IDisposable> watches = [];

    // Cancelled by Dispose, so a trust question open for this session, or about to be put, is withdrawn.
    private readonly CancellationTokenSource ended = new();
    private bool disposed;
    // Which icon run may still send: each WANT_ICONS and Dispose move it on, and a run that sees it moved stops.
    private int iconRun;

    // Frames a guest sent that a guest may not.
    private int guestDropped;
    private MediaState lastMedia = MediaSessions.Nothing;
    private string lastTimeline = "";
    // What the phone holds as TEXT 26: the uncleaned title, or empty when the cleaned one is the whole line.
    private string lastFull = "";
    private ForegroundKind? appKind;
    // The media icon: the sender it goes through, the key of the last picture asked for, and which run may still send (latest wins).
    private BlobSender? blobSender;
    private string lastIconKey = "";
    private string lastArtKey = "";
    private int mediaIconRun;
    private string lastPlayers = "";
    private int screenPeekBusy;

    // Files. The receiver and sender are the control session's; a transfer socket (a Session of its own, see RunBulk) only
    // reads XFER frames into them and carries what they send while it is attached.
    private volatile TransferReceiver? receiver;
    private volatile TransferSender? sender;
    private int transferId;

    private volatile ClipboardSync? clipboardSync;

    // This laptop's notifications on their way to the phone; made only while the tray switch is on and Windows allows it.
    private volatile WindowsNotificationMonitor? notifications;

    // Under watchGate. The transfer socket this session holds, or is about to: set when it asks, cleared when it ends.
    private Session? bulkOwner;

    // On a transfer socket's own session: HELLO_ACK went out, so the live session may send on it.
    private volatile bool bulkLive;

    // Set as the silence watch closes an idle transfer socket: the read that fails after it is that closing, not news.
    private volatile bool idleClosed;

    // The managed id of the thread reading the control link; 0 until the phone is admitted.
    private volatile int readThread;

    // How the session ended, for auto-lock: the phone said GOODBYE first, or this laptop hung up on purpose.
    private volatile bool saidGoodbye;
    private volatile bool hungUp;

    /// <summary>The phone's address, as the log and the status line name it.</summary>
    public string Address => address;

    /// <summary>The phone sent GOODBYE: the user disconnected or the app is closing, so its end is never a lost link.</summary>
    internal bool SaidGoodbye => saidGoodbye;

    /// <summary>The phone stopped sending and this end closed the session: not the same as a link that broke, see auto-lock.</summary>
    internal bool WentSilent => wentSilent;

    private volatile bool wentSilent;

    /// <summary>This laptop ended the session on purpose (<see cref="HangUp"/>), so its end is never a lost link.</summary>
    internal bool HungUp => hungUp;

    /// <summary>Admitted as player 2: set at admission, on this session's thread, before HELLO_ACK.</summary>
    private TextBoxWatch? textBoxes;

    internal bool Guest { get; set; }

    /// <summary>For a guest: whether the first phone's place is free (<see cref="Admission{T}.MayPromote"/>).</summary>
    internal Func<bool>? PlaceFree { get; set; }

    /// <summary>Wi-Fi or USB carries the session, not Bluetooth.</summary>
    internal bool OnNetwork => link.Kind == LinkKind.Network;

    /// <summary>The session came through the relay.</summary>
    internal bool Remote => link is RelayLink;

    /// <summary>The laptop address a network link came in on; null on Bluetooth.</summary>
    internal System.Net.IPAddress? LocalAddress => (link as Edgepad.Network.NetworkLink)?.LocalAddress;

    /// <summary>Ends the session from this side: a forgotten phone, a hold, Wi-Fi switched off, or quitting.</summary>
    internal void HangUp()
    {
        hungUp = true;
        // Told before the link closes, or its camera runs on until it notices.
        phoneStreams?.StopAll();
        Dispose();
    }

    /// <summary>
    /// Raised on a session's thread when its injector starts or stops being refused by a window that outranks this copy. The
    /// tray offers Restart as administrator while it holds.
    /// </summary>
    public static event Action<bool>? InputBlocked;

    /// <summary>
    /// Player 2's whole session: told it is a guest and whether a pad can be made, then nothing but what
    /// <see cref="GuestGate"/> lets through. No state, clipboard, watches, macros or files are set up for it.
    /// </summary>
    private void RunGuest()
    {
        Send(new Text((byte)TextKind.Role, "guest"));
        dispatcher.PadStatusReply = status => Send(new Text((byte)TextKind.PadStatus, status));
        Send(new Text((byte)TextKind.PadStatus, pad.Probe()));
        using var silence = new SilenceWatch(SilenceWatch.PhoneSilence, () => { Log.Write($"Session with {address} ended: no frame for 30 s"); Dispose(); }, every: TimeSpan.FromSeconds(5));
        var offered = false;
        while (true)
        {
            var frame = frames.ReadFrame();
            silence.Touch();

            // Asked on every frame, a PING at the latest; said once, and the phone connects again.
            if (!offered && PlaceFree?.Invoke() == true)
            {
                offered = true;
                Send(new Text((byte)TextKind.Role, "full"));
            }

            if (!GuestGate.Handle(frame, dispatcher, Send))
            {
                guestDropped++;
            }
        }
    }

    public void Run()
    {
        Session? live = null;
        byte stream = 0;
        try
        {
            // A refusal comes back here and the finally below closes the socket; a phone gone silent mid-handshake
            // is ended through Dispose, which aborts the blocked read.
            // A transfer socket (BULK_HELLO) is answered without trust, PIN or onAdmitted and attaches only to the connected
            // phone's live session, which liveFor finds and reserves; anything else is refused and the finally closes it.
            var outcome = Handshake.Open(
                frames,
                address,
                trust,
                pin,
                askTrust,
                () => onAdmitted(this),
                // The status line is the connected phone's; a guest never changes it.
                status =>
                {
                    if (!Guest)
                    {
                        onStatus(status);
                    }
                },
                Log.Write,
                Dispose,
                ended.Token,
                hasLiveSession: () => (live = liveFor(this)) is not null,
                linkKind: link.Kind,
                attachMedia: kind => (live = liveForMedia?.Invoke(this, stream = kind)) is not null,
                remote: Remote);
            if (outcome == HandshakeOutcome.Refused)
            {
                return;
            }

            if (outcome == HandshakeOutcome.Bulk)
            {
                RunBulk(live!);
                return;
            }

            if (outcome == HandshakeOutcome.Media)
            {
                try
                {
                    RunMedia(live!, stream);
                }
                // Either end closing the socket is how a view ends: not an error, and not a session. A record that breaks
                // the protocol is still logged below.
                catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
                {
                }

                Log.Write(stream is 1 or 5 ? "Screen view ended" : "Phone picture view ended");
                return;
            }

            if (Guest)
            {
                RunGuest();
                return;
            }

            // A vanished peer holds the blocked read for minutes; Dispose from the timer's thread closes the link and wakes it.
            // Started before the first sends, so a phone gone already cannot hold them up either.
            using var silence = new SilenceWatch(SilenceWatch.PhoneSilence, () => { Log.Write($"Session with {address} ended: no frame for 30 s"); wentSilent = true; Dispose(); }, every: TimeSpan.FromSeconds(5));

            // The injector runs on this read thread, the one that sends PONG, so the frames stay in order. No first
            // message: a phone that never hears INPUT_STATE reads "ok".
            injector.BlockedChanged = blocked =>
            {
                InputBlocked?.Invoke(blocked);
                Guarded(() => Send(new Text((byte)TextKind.InputState, blocked ? "blocked" : "ok")));
            };

            // Shortcut and Text macros press keys through this admitted phone's own keyboard, the one its KEY frames use.
            macros.Input = new PlatformMacroInput(dispatcher.Platform);

            ReportState();

            readThread = Environment.CurrentManagedThreadId;
            while (true)
            {
                var frame = frames.ReadFrame();
                silence.Touch();
                receiver?.Heard();
                if (frame is Ping ping)
                {
                    Send(new Pong(ping.Time));
                }
                else if (frame is Text { Kind: (byte)TextKind.WantIcons } want)
                {
                    // Answered here rather than in the dispatcher, for the same reason PONG is: the reply
                    // goes back down this socket, and the dispatcher deliberately holds no reference to it.
                    StartIcons(MacroIconChunks.Snap(want.Value, MacroIcons.MaxSize), null);
                }
                else if (frame is Text { Kind: (byte)TextKind.DirectAsk })
                {
                    AnswerDirectAsk();
                }
                else if (frame is Text { Kind: (byte)TextKind.StreamState } told)
                {
                    HeardStream(told.Value);
                }
                else if (frame is Text { Kind: (byte)TextKind.RemoteJoined } joined && remoteJoined is not null)
                {
                    HandleRemoteJoined(joined.Value);
                }
                else if (frame is XferBegin or XferChunk or XferEnd)
                {
                    DropTransferSocket();
                    dispatcher.Handle(frame);
                }
                else
                {
                    dispatcher.Handle(frame);
                }
            }
        }
        // A read or write the socket's closing aborted can surface as a cancellation from the WinRT stream
        // adapters, and the HELLO timeout and a replacing phone both close the socket under a blocked read.
        catch (Exception e) when (e is IOException or InvalidDataException or ObjectDisposedException or COMException
            or OperationCanceledException)
        {
            // Said already, as the transfer socket's own line: "Session ... ended" would read as the phone's link dropping.
            if (!idleClosed)
            {
                Log.Write($"Session with {address} ended: {e.Message}");
            }
        }
        // Anything else is a bug on this side or a device API failing in a way nobody listed. It ends this one
        // session, with the whole exception in the log, rather than the tray app.
        catch (Exception e)
        {
            Log.Write($"Session with {address} failed: {e}");
        }
        finally
        {
            // A transfer socket gives its place back to the session it was attached to, ended or never attached.
            live?.ReleaseBulk(this);
            live?.ReleaseMedia(this);

            // Nested, so a pad or an annotation layer that throws on the way down still leaves the keys released, the
            // link closed and the host told: a session that never reported its end would hold its phone's place.
            try
            {
                // Releases anything still held down: Alt in the middle of an app switch, a button mid-drag.
                injector.Dispose();
                try
                {
                    // And unplugs the virtual controller, which is the same bug one layer along: a phone that drops
                    // mid-game would otherwise leave a pad plugged into Windows with a stick still pushed forward,
                    // and nothing left alive to centre it.
                    pad.Dispose();
                }
                finally
                {
                    // And takes the annotation layer down with its strokes: a phone that vanishes mid-drawing must not
                    // leave ink over the owner's screen with nothing left alive that could end it.
                    annotator.Dispose();
                }

                if (textBoxes is { Failures: > 0 } watch)
                {
                    Log.Write($"Text box checks with no answer: {watch.Failures}");
                }

                if (dispatcher.Cadence.Summary() is { } cadence)
                {
                    Log.Write($"Pointer frames from {address} over {link.Kind}: {cadence}");
                }

                if (dispatcher.Dropped + guestDropped > 0 || injector.RefusedBatches > 0)
                {
                    Log.Write($"Session with {address}: {dispatcher.Dropped + guestDropped} frames dropped, "
                        + $"{injector.RefusedBatches} input batches refused by Windows (an elevated window had focus?)");
                }
            }
            finally
            {
                try
                {
                    Dispose();
                }
                finally
                {
                    onEnded(this);
                }
            }
        }
    }

    public void Dispose()
    {
        // Reached twice for a session the server replaced: once by the server, once by its own read loop, and
        // those two can race each other and the loop's own setup.
        IDisposable[] ending;
        Session? transferSocket;
        lock (watchGate)
        {
            if (disposed)
            {
                return;
            }

            disposed = true;
            ending = [.. watches];
            watches.Clear();
            transferSocket = bulkOwner;
            bulkOwner = null;
        }

        ended.Cancel();
        phoneStreams?.Lost();
        Interlocked.Increment(ref iconRun);

        // The link first, before the watches and outside the send lock. A Send blocked in a write to a phone that
        // has stopped reading holds that lock for as long as the write blocks, and a watch blocked in such a send
        // (the power reporter's) holds up its own Dispose with it; waiting for either here stalled the server's
        // thread, and with it the new phone's session. Closing the link aborts the write, the Send throws and lets
        // go, and only then are the watches stopped and the streams disposed, never under a writer's feet.
        link.Close();

        // The direct link, if this session asked for one, goes with it.
        direct?.Stop(this);

        // The transfer socket goes with the session it belongs to.
        transferSocket?.Dispose();
        DisposeMedia();
        foreach (var watch in ending)
        {
            // One watch that throws must not leave the others running or skip the release below.
            try
            {
                watch.Dispose();
            }
            catch (Exception e)
            {
                Log.Write($"Session with {address}: a watch failed to stop: {e}");
            }
        }

        lock (frames.SendGate)
        {
            link.Release();
        }

        // Already cancelled, so a question still reading the token sees that, never a live one.
        ended.Dispose();
    }
}
