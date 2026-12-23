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
internal sealed class Session(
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
    Action<FolderAnnouncement>? onFolder = null) : IDisposable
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

    /// <summary>Wi-Fi or USB carries the session, not Bluetooth.</summary>
    internal bool OnNetwork => link.Kind == LinkKind.Network;

    /// <summary>The laptop address a network link came in on; null on Bluetooth.</summary>
    internal System.Net.IPAddress? LocalAddress => (link as Edgepad.Network.NetworkLink)?.LocalAddress;

    /// <summary>Ends the session from this side: a forgotten phone, a hold, Wi-Fi switched off, or quitting.</summary>
    internal void HangUp()
    {
        hungUp = true;
        Dispose();
    }

    /// <summary>
    /// Raised on a session's thread when its injector starts or stops being refused by a window that outranks this copy. The
    /// tray offers Restart as administrator while it holds.
    /// </summary>
    public static event Action<bool>? InputBlocked;

    public void Run()
    {
        Session? live = null;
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
                onStatus,
                Log.Write,
                Dispose,
                ended.Token,
                hasLiveSession: () => (live = liveFor(this)) is not null,
                linkKind: link.Kind);
            if (outcome == HandshakeOutcome.Refused)
            {
                return;
            }

            if (outcome == HandshakeOutcome.Bulk)
            {
                RunBulk(live!);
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

            while (true)
            {
                var frame = frames.ReadFrame();
                silence.Touch();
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
            Log.Write($"Session with {address} ended: {e.Message}");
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

                if (dispatcher.Cadence.Summary() is { } cadence)
                {
                    Log.Write($"Pointer frames from {address} over {link.Kind}: {cadence}");
                }

                if (dispatcher.Dropped > 0 || injector.RefusedBatches > 0)
                {
                    Log.Write($"Session with {address}: {dispatcher.Dropped} frames dropped, "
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
            heldLimit: TransferLimits.PauseCap + Handshake.BulkSilenceLimit);
        while (true)
        {
            var frame = frames.ReadFrame();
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

    private bool OnBulkSocket()
    {
        lock (watchGate)
        {
            return bulkOwner is { bulkLive: true };
        }
    }

    private void ReportState()
    {
        // The same id the link's INFO reply gives, so a phone sees one laptop over Bluetooth and Wi-Fi.
        Send(new Text((byte)TextKind.Device, identity.DeviceText(DeviceOs.Windows)));
        SendState(ControlId.Volume, speakers.Read());
        SendState(ControlId.MicLevel, microphone.Read());
        if (brightness.Read() is { } level)
        {
            SendBrightness(level);
        }

        ReportRefreshRates();
        ReportPad();

        // Captures go to the phone once it asks (SET CAPTURE_TARGET); until then, and after the session, they stay here.
        var capture = new CaptureToPhone(new WindowsCaptureFolders(clipboard.Read), Send, () => dispatcher.LastInputMs);
        dispatcher.Capture = capture;
        Keep(capture);

        // The phone starts and stops this as its macro grid opens and closes. Set before FEATURES names it.
        var open = macros.CreateWatcher(frame => Guarded(() => Send(frame)));
        if (open is not null)
        {
            Keep(open);
            dispatcher.MacroWatch = on => WatchMacros(open, on);
        }

        // Which app is in front, only once the phone sets CONTROL 11; until then no hook exists. The app is never logged.
        // TEXT 40, the kind of app in front, rides on the same watch: the token in front, and what the media session says plays.
        var kind = new ForegroundKind("windows", SameWindows, text => Guarded(() => Send(new Text((byte)TextKind.ForegroundKind, text))));
        appKind = kind;
        var front = new ForegroundReporter(foreground, text => Guarded(() => Send(new Text((byte)TextKind.ForegroundApp, text))), kind: kind);
        Keep(front);
        dispatcher.ForegroundWatch = front.Watch;

        // The clipboard stays here until the phone asks (SET CLIPBOARD), and the owner's switch is read at every step, so
        // turning it off holds even for a phone that was told it was on. It only reaches FEATURES at the next connection.
        // One sender for the session, as on Linux: it sends one blob at a time, and the phone holds one transfer, so a
        // second sender's BLOB_BEGIN (the app list's beside the clipboard's) would abort the first.
        var blobs = new BlobSender(Send, link.Kind, () => dispatcher.LastInputMs, ended.Token);
        blobSender = blobs;
        var sharing = new ClipboardSync(clipboard, blobs, shareClipboard, ended.Token);
        dispatcher.Clipboard = sharing;
        clipboardSync = sharing;
        Keep(clipboard.Watch(sharing.LocalChanged));

        // The Start menu apps the phone may pick from. A pick is a token into the list built here, and the owner is told
        // when one lands, since it is the one macro that appears without anyone typing it on the laptop.
        dispatcher.Apps = new AppPicker(new StartMenuCatalog(), macros, blobs, ended.Token);
        dispatcher.OpenApps = () =>
        {
            // One TEXT per chunk of whole lines: a TEXT is cut at 255 bytes.
            foreach (var chunk in OpenApps.Chunks(WindowsOpenApps.Body(macros.Macros)))
            {
                Guarded(() => Send(new Text((byte)TextKind.OpenApps, chunk)));
            }

            return true;
        };
        dispatcher.AppAddReply = status =>
        {
            Send(new Text((byte)TextKind.AppAddStatus, status));
            if (status == AppAddStatus.Added && macros.Macros is [.., var added])
            {
                onMacroAdded(added.Name);
            }
        };

        // Files, both ways, one at a time each. A part is kept when the session ends, for the next BEGIN of the same file.
        var incoming = new TransferReceiver(
            WindowsTransfers.Destination(), WindowsTransfers.PartialFolder(), status => Guarded(() => SendTransfer(status)), onFileArrived, beforeSave: WindowsTransfers.MarkFromWeb, progress: onFileProgress, failed: onFileFailed, pausedChanged: held => onTransferPaused?.Invoke(false, held), bigFiles: () => dispatcher.BigFilesOn, bluetooth: link.Kind == LinkKind.Bluetooth, folders: () => dispatcher.FoldersOn, folderAnnounced: onFolder);
        Keep(incoming);
        dispatcher.Transfers = incoming;
        receiver = incoming;
        var outgoing = new TransferSender(
            SendTransfer, link.Kind, () => dispatcher.LastInputMs, ended.Token, pausedChanged: held => onTransferPaused?.Invoke(true, held), onBulkSocket: OnBulkSocket, bigFiles: () => dispatcher.BigFilesOn);
        dispatcher.Sending = outgoing;
        sender = outgoing;

        // Only what this build can do: the phone hides a feature that is not named, so naming one that is
        // not there would be a button that quietly does nothing.
        // Sleep, hibernate, restart and shut down (ACTIONs 7 to 11), named only for what this laptop can do. The countdown
        // window is one for the app, so a phone that reconnects mid-countdown is told it below.
        var power = new WindowsPower();
        Action<string> sendPower = text => Guarded(() => Send(new Text((byte)TextKind.PowerState, text)));
        WindowsPower.Listen(sendPower);
        Keep(new Subscription(() => WindowsPower.Unlisten(sendPower)));
        var powerControl = new PowerControl(power, WindowsPower.Report);
        dispatcher.Power = powerControl;

        List<string> features = [Feature.Annotate, Feature.Capture, Feature.Apps, Feature.Foreground, Feature.AppKind, Feature.OpenApps, PowerControl.Features(power.Caps), Feature.NavKeys, Feature.Seek, Feature.MacroFolders];
        if (open is not null)
        {
            features.Add(Feature.Running);
        }

        // Eraser and laser pen, the media card's player switch, and the screen picture.
        features.AddRange([Feature.Annotate2, Feature.MediaSwitch, Feature.ScreenPeek, Feature.BigFiles, Feature.Folders]);

        // Up to 1000 macros, paged by TEXT 53 to 56 when the phone names it too; else the first-15 grid.
        features.Add(Feature.MacroList);
        dispatcher.OffersMacroList = true;

        // The tray's "Pair a phone" shows a QR code a phone can pair by.
        features.Add(Feature.QrPair);

        // Wake-on-LAN, only while the tray's wake switch is on; a switch moved while linked reaches the phone next time.
        var wake = wakeOn?.Invoke() == true;
        if (wake)
        {
            features.Add(Feature.Wake);
        }

        // Auto-lock: the phone switches it with CONTROL 15 (the host listens) and sends GOODBYE before it closes on purpose.
        features.Add(Feature.AutoLock);
        dispatcher.Goodbye = () => saidGoodbye = true;
        dispatcher.MediaSwitch = delta => _ = media.SwitchAsync(delta);
        dispatcher.ScreenPeek = StartScreenPeek;
        dispatcher.Annotating = () => annotator.Annotating;

        if (shareClipboard())
        {
            features.Add(Feature.Clipboard);
        }

        // Notifications, both ways, each behind its own tray switch, named only while it is on: a switch moved while linked
        // sends FEATURES again, and is read again for every notification. Nothing from a notification is logged.
        if (notify is not null)
        {
            dispatcher.ShowPhoneNotification = shown =>
            {
                if (notify.ShowPhone())
                {
                    // The card is tied to this session: its reply goes only here, never once it ended, and its end
                    // takes the card down. The reply leaves the UI thread first: a slow link must not hold the card up.
                    notify.Show(
                        shown,
                        text =>
                        {
                            if (!ended.IsCancellationRequested)
                            {
                                Task.Run(() => Guarded(() => Send(new Text((byte)TextKind.NotifyReply, FrameCodec.Truncate(shown.Reply(text))))));
                            }
                        },
                        ended.Token);
                }
            };

            // Idle until the phone's SET NOTIFY, and reads nothing while the switch is off.
            if (WindowsNotificationMonitor.Offered)
            {
                var monitor = new WindowsNotificationMonitor((label, data) => blobs.Send(BlobKind.Notification, label, data, () => ended.IsCancellationRequested), notify.Forward);
                Keep(monitor);
                notifications = monitor;
            }
        }

        // The dashboard (stats, Claude Code, Codex, Gemini, OpenCode) only while the owner has turned one of them on in the
        // Integrations window: with every switch off nothing is made here and the phone hears what it always heard. A switch
        // changed while connected reaches FEATURES at the next connection, as the clipboard's does.
        var dash = integrations?.Attach(frame => Guarded(() => Send(frame)), blobs);
        IReadOnlyList<string> unavailable = [];
        if (dash is not null)
        {
            Keep(dash);
            // Through the link, not its current host or broker: an agent switched on or off while linked moves it to new ones.
            dispatcher.DashWatch = dash.OnWatch;
            dispatcher.SpeedTest = dash.OnSpeedTest;
            dispatcher.PermAnswer = dash.Answer;
            dispatcher.Developer = on => integrations?.SetDeveloper(on);

            unavailable = dash.Host.Unavailable();
        }

        void SendFeatures()
        {
            List<string> named = [.. features];
            if (notify?.ShowPhone() == true)
            {
                named.Add(Feature.PhoneNotify);
            }

            if (notify?.Forward() == true)
            {
                named.Add(Feature.Notify);
            }

            if (dash is not null)
            {
                named.AddRange(dash.Host.Features());
            }

            Send(new Text((byte)TextKind.Features, string.Join('/', named)));
        }

        SendFeatures();

        // From here a notification switch moved in the tray, or an agent that starts working with Edgepad (first hook
        // heard, Codex trusted), is named at once.
        resendFeatures = () => Guarded(SendFeatures);
        if (dash is not null)
        {
            dash.FeaturesChanged = resendFeatures;
        }

        // TEXT 51: this admitted phone's network link only, never Bluetooth, and never logged.
        if (LocalMac.Announce(link, wake) is { } mac)
        {
            Send(mac);
        }

        if (unavailable.Count > 0)
        {
            Send(new Text((byte)TextKind.Unavailable, string.Join('/', unavailable)));
        }

        var countdown = powerControl.CurrentState();
        if (countdown.Length > 0)
        {
            Send(new Text((byte)TextKind.PowerState, countdown));
        }

        dash?.Host.Start();
        ReportScreen();

        Watch(speakers, ControlId.Volume);
        Watch(microphone, ControlId.MicLevel);
        Keep(media.Watch(state => Guarded(() => SendMedia(state))));

        // The macro names label buttons the phone only ever names by index, and the list changes while the
        // phone is connected: the owner adds one in the tray editor and expects the button, not a reason to
        // restart the app. Watching rather than asking once also covers the empty list, which is what tells
        // the phone to say "add some on the laptop" instead of drawing a grid that looks broken.
        // TEXT 45 (folders) and TEXT 44 (kind and folder per named macro) go just before the names they describe, so a phone
        // that knows folders has them when the grid redraws. An older phone ignores both.
        // A phone that pages the list (FEATURE macrolist) is not sent the old grid's TEXT 44; it asks by TEXT 53 and 56.
        Keep(macros.WatchList(list => Guarded(() =>
        {
            lock (frames.SendGate)
            {
                Send(new Text((byte)TextKind.MacroFolders, MacroWire.Folders(list.Folders)));
                if (!dispatcher.MacroListOn)
                {
                    Send(new Text((byte)TextKind.MacroInfo, MacroWire.Info(list.Macros, list.Folders, list.Count)));
                }

                Send(new Text((byte)TextKind.Macros, list.Names));
            }
        })));
        dispatcher.MacroListAsk = (start, folder, query) =>
            Send(new Text((byte)TextKind.MacroPage, MacroWire.Page(macros.Macros, macros.Folders, start, folder, query)));
        dispatcher.MacroIconsAsk = (side, indexes) => StartIcons(MacroIconChunks.Snap(side, MacroIcons.MaxSize), indexes);
        Send(new Text((byte)TextKind.MacroCap, IMacroRunner.MaxMacros.ToString(CultureInfo.InvariantCulture)));

        // Whether a capture is recording: idle first, then every toggle. A feature Windows cannot do is left out of FEATURES;
        // TEXT 24 is sent above only for a dashboard switch that is on but cannot work.
        dispatcher.CaptureStateReply = state => Guarded(() => Send(new Text((byte)TextKind.CaptureState, state)));
        Send(new Text((byte)TextKind.CaptureState, CaptureStateToken.Idle));

        // Brightness changed on the laptop itself (keys, Windows' slider) reaches the phone as it does for audio.
        Keep(brightness.Watch(level => Guarded(() => SendBrightness(level))));
        ReportPower();
    }

    /// <summary>
    /// Holds a watch until the session ends. One that arrives after the end, because another thread disposed
    /// the session while this one was still setting it up, is released at once: nothing else ever would, and it
    /// would go on writing reports to a closed socket for the life of the app.
    /// </summary>
    private void Keep(IDisposable? watch)
    {
        if (watch is null)
        {
            return;
        }

        lock (watchGate)
        {
            if (!disposed)
            {
                watches.Add(watch);
                return;
            }
        }

        watch.Dispose();
    }

    /// <summary>
    /// Under the watch gate, because the read loop can land here after Dispose has been through the list: a start
    /// then would leave the timer running against a closed socket for the life of the app.
    /// </summary>
    private void WatchMacros(MacroOpenWatcher watcher, bool on)
    {
        lock (watchGate)
        {
            if (disposed)
            {
                return;
            }

            if (on)
            {
                watcher.Start();
            }
            else
            {
                watcher.Stop();
            }
        }
    }

    /// <summary>
    /// The rates this display offers and which one is in force. The list goes first because the level is an
    /// index into it, though the phone corrects itself either way if they arrive the other way round.
    /// A display that offers nothing sends an empty list, and the phone's dial then has no travel.
    /// </summary>
    private void ReportRefreshRates()
    {
        display.Refresh();
        Send(new Text((byte)TextKind.RefreshRates, string.Join('/', display.Rates)));
        if (display.Current >= 0)
        {
            Send(new StateReport((byte)ControlId.RefreshRate, (byte)display.Current, 0));
        }
    }

    /// <summary>
    /// The primary display's size, which the phone shapes its drawing surface to, now and whenever it changes
    /// (a resolution switch, a docked monitor taking over as primary), and where SIGN_SAVE's answer goes.
    /// </summary>
    private void ReportScreen()
    {
        // From this thread when there is no ink, like the pad's answer; otherwise from the export's own thread,
        // where the annotator guards it, because a dead socket is the read loop's to notice.
        annotator.SignStatusReply = status => Send(new Text((byte)TextKind.SignStatus, status));
        SendScreenSize();
        annotator.ScreenChanged = SendScreenSize;

        // SystemEvents may raise this on the UI thread. The write is moved off it, because a write to a phone that
        // has stopped reading blocks, and the tray must not freeze with it.
        // The refresh rates are read again too: a resolution change makes the list read at connect stale, and the
        // dial's next switch would replay a mode at the old resolution, switching the desktop back.
        EventHandler changed = (_, _) =>
        {
            annotator.Refresh();
            _ = Task.Run(() =>
            {
                Guarded(SendScreenSize);
                Guarded(ReportRefreshRates);
            });
        };
        SystemEvents.DisplaySettingsChanged += changed;
        Keep(new Subscription(() => SystemEvents.DisplaySettingsChanged -= changed));
    }

    /// <summary>
    /// The battery list and the audio output, now and on change. Batteries are polled every minute and at once on a
    /// power event (plugged in, unplugged, resumed); the output at once when the default device changes or a device
    /// comes or goes, and every 30 s as the fallback. The reporter and the device watch are kept before their source,
    /// so they stop before the source is released.
    /// </summary>
    private void ReportPower()
    {
        var source = new PowerSource();
        var reporter = new PowerReporter(
            source.ReadBatteries, source.ReadOutput, text => Send(text), TimeSpan.FromSeconds(60), TimeSpan.FromSeconds(30));
        Keep(reporter);
        Keep(source.WatchOutput(() => Guarded(reporter.Poke)));
        Keep(source);

        // Raised on the UI thread, like DisplaySettingsChanged, and moved off it for the same reason.
        PowerModeChangedEventHandler changed = (_, _) => _ = Task.Run(() => Guarded(reporter.Poke));
        SystemEvents.PowerModeChanged += changed;
        Keep(new Subscription(() => SystemEvents.PowerModeChanged -= changed));
        reporter.Start();
    }

    /// <summary>
    /// SCREEN_PEEK: one picture of the screen the annotation layer covers, with its ink in it (the phone draws over it), sent as BLOB 8 from a pool thread.
    /// False (dropped and counted) while the last one is still on its way.
    /// </summary>
    private bool StartScreenPeek()
    {
        if (blobSender is not { } blobs || Interlocked.CompareExchange(ref screenPeekBusy, 1, 0) != 0)
        {
            return false;
        }

        var screen = annotator.Bounds();
        _ = Task.Run(() =>
        {
            try
            {
                blobs.Send(BlobKind.ScreenPeek, "", ScreenPeek.Capture(screen), () => ended.IsCancellationRequested);
            }
            catch (Exception e)
            {
                // Top-level boundary of a fire-and-forget: a failed picture must not touch the session.
                Log.Write($"Screen peek failed: {e.Message}");
            }
            finally
            {
                Volatile.Write(ref screenPeekBusy, 0);
            }
        });
        return true;
    }

    private void SendScreenSize()
    {
        var screen = annotator.Bounds();
        Send(new Text((byte)TextKind.ScreenSize, string.Create(CultureInfo.InvariantCulture, $"{screen.Width}/{screen.Height}")));
    }

    /// <summary>
    /// Whether this laptop can offer a virtual controller, and where the answers to PAD_ATTACH and
    /// PAD_DETACH go from here on. Both land on the read loop's thread, so they are written like a PONG and
    /// not like a watcher's report: a dead socket here should end the session, not be swallowed as a lost
    /// update. The opening one is sent before the phone can ask, so it can hide the pad rather than offer a
    /// button that quietly does nothing.
    /// </summary>
    private void ReportPad()
    {
        dispatcher.PadStatusReply = status => Send(new Text((byte)TextKind.PadStatus, status));
        Send(new Text((byte)TextKind.PadStatus, pad.Probe()));
    }

    /// <summary>
    /// Sends the icons from a pool thread, never the read loop: the phone asks as soon as it connects and
    /// whenever the list changes, so a macro tapped then would otherwise wait behind every icon's extraction.
    /// A newer WANT_ICONS or TEXT 56 supersedes this run, and Dispose ends it. <paramref name="asked"/> is the TEXT 56
    /// indexes, or null for WANT_ICONS (the old grid).
    /// </summary>
    private void StartIcons(int size, IReadOnlyList<int>? asked)
    {
        var run = Interlocked.Increment(ref iconRun);
        _ = Task.Run(async () =>
        {
            // Nothing may escape a pool thread. A dead socket is the read loop's to notice, as for any report.
            try
            {
                SendIcons(run, size, asked);
                await SendSiteIcons(run, size, asked).ConfigureAwait(false);
            }
            catch (Exception e)
            {
                Log.Write($"Macro icons for {address} failed: {e}");
            }
        });
    }

    /// <summary>
    /// Every macro icon this laptop can read, at <paramref name="size"/> and in pieces, for as long as
    /// <paramref name="run"/> is the current run. An icon that cannot be read is simply not sent, and its button keeps the label it already had.
    /// A link macro's site icon is sent here when it was fetched before.
    /// </summary>
    private void SendIcons(int run, int size, IReadOnlyList<int>? asked)
    {
        var current = macros.Macros;
        foreach (var slot in MacroIconChunks.Slots(current.Count, asked))
        {
            // Before each extraction too, so a superseded run stops reading icons nobody will be sent.
            if (Volatile.Read(ref iconRun) != run)
            {
                return;
            }

            var macro = current[slot];
            var png = MacroIcons.Png(macro, size)
                ?? (macros.Favicons.CachedPath(macro) is { } site ? MacroIcons.PngForPath(site, size) : null);
            if (png is null)
            {
                continue;
            }

            if (!SendIcon(run, current, slot, png))
            {
                return;
            }
        }
    }

    /// <summary>
    /// The second pass, after every icon already on this laptop went: the site icons of link macros not fetched yet, one
    /// request at a time, each sent as it arrives. Off the read loop like the first pass, and ended by the same run.
    /// </summary>
    private async Task SendSiteIcons(int run, int size, IReadOnlyList<int>? asked)
    {
        var current = macros.Macros;
        foreach (var slot in MacroIconChunks.Slots(current.Count, asked))
        {
            var macro = current[slot];
            if (Volatile.Read(ref iconRun) != run)
            {
                return;
            }

            if (Favicons.SiteOf(macro) is null || macros.Favicons.CachedPath(macro) is not null
                || await macros.Favicons.EnsureAsync(macro, ended.Token).ConfigureAwait(false) is not { } file
                || MacroIcons.PngForPath(file, size) is not { } png)
            {
                continue;
            }

            if (!SendIcon(run, current, slot, png))
            {
                return;
            }
        }
    }

    /// <summary>One icon in pieces. False once the list or the run moved on, when the caller should stop.</summary>
    private bool SendIcon(int run, IReadOnlyList<Macro> current, int slot, byte[] png)
    {
        foreach (var chunk in MacroIconChunks.Chunks(slot, png))
        {
            // A save in the tray editor swaps the list and then sends it from another thread. Checked
            // under the send lock, no chunk of the old list can follow the new one to the phone, where
            // it would land on whatever macro moved into its slot. The phone asks again for the new list.
            // Checking the run there too keeps a superseded run from interleaving with the one after it,
            // and a disposed session from writing at all: Dispose moves the run on before closing anything.
            lock (frames.SendGate)
            {
                if (!ReferenceEquals(macros.Macros, current) || Volatile.Read(ref iconRun) != run)
                {
                    return false;
                }

                Send(new Text((byte)TextKind.MacroIcon, chunk));
            }
        }

        return true;
    }

    private void SendBrightness(int level) =>
        Send(new StateReport((byte)ControlId.Brightness, (byte)Math.Clamp(level, 0, 100), 0));

    /// <summary>Whether the foreground token ("spotify.exe") names the program of the playing session's AUMID, ignoring case.</summary>
    internal static bool SameWindows(string token, string aumid)
    {
        var name = token.EndsWith(".exe", StringComparison.OrdinalIgnoreCase) ? token[..^4] : token;
        return name.Equals(MediaSessions.Executable(aumid), StringComparison.OrdinalIgnoreCase);
    }

    private void SendMedia(MediaState state)
    {
        // Text only when it changes; the position every time, since it is what moves.
        if (state.NowPlaying != lastMedia.NowPlaying)
        {
            Send(new Text((byte)TextKind.NowPlaying, state.NowPlaying));
        }

        var full = state.NowPlayingFull != state.NowPlaying ? state.NowPlayingFull : "";
        if (full != lastFull)
        {
            Send(new Text((byte)TextKind.NowPlayingFull, full));
            lastFull = full;
        }

        if (state.App != lastMedia.App)
        {
            Send(new Text((byte)TextKind.App, state.App));
        }

        // Seconds in and the length, so the phone can show 1:24 of 3:47; empty when the player has no timeline.
        var timeline = state.DurationSeconds > 0
            ? string.Create(CultureInfo.InvariantCulture, $"{state.PositionSeconds}/{state.DurationSeconds}")
            : "";
        if (timeline != lastTimeline)
        {
            Send(new Text((byte)TextKind.Timeline, timeline));
            lastTimeline = timeline;
        }

        // Which player of the open ones this is, for the phone's dots; only when it changes.
        var (playerIndex, playerCount) = media.Players;
        var players = string.Create(CultureInfo.InvariantCulture, $"{playerIndex}/{playerCount}");
        if (players != lastPlayers)
        {
            Send(new Text((byte)TextKind.MediaPlayers, players));
            lastPlayers = players;
        }

        lastMedia = state;

        // HW: verify on device (the AUMID Chrome reports is assumed to name chrome.exe)
        appKind?.SetPlaying(state.Playing && state.NowPlaying.Length > 0 ? state.Aumid : null);
        SendMediaIcon(state);
        Send(new StateReport((byte)ControlId.MediaPosition, (byte)state.PositionPercent, state.Playing ? PlayingFlag : (byte)0));
    }

    /// <summary>Starts the app icon once per app and the artwork once per track, off the caller's thread; a newer change supersedes an older one.</summary>
    private void SendMediaIcon(MediaState state)
    {
        var appKey = MediaIcon.AppKey(state);
        var artKey = MediaIcon.ArtKey(state);
        var app = appKey.Length > 0 && appKey != lastIconKey;
        var art = artKey.Length > 0 && artKey != lastArtKey;
        if ((!app && !art) || blobSender is not { } blobs)
        {
            return;
        }

        if (app)
        {
            lastIconKey = appKey;
        }

        if (art)
        {
            lastArtKey = artKey;
        }

        var run = Interlocked.Increment(ref mediaIconRun);
        _ = Task.Run(async () =>
        {
            try
            {
                await MediaIcon.SendAsync(state, app, art, blobs, () => Volatile.Read(ref mediaIconRun) != run || ended.IsCancellationRequested, ended.Token);
            }
            catch (Exception e)
            {
                // Top-level boundary of a fire-and-forget: a failed icon must not touch the session.
                Log.Write($"Media icon failed: {e.Message}");
            }
        }, ended.Token);
    }

    private void Watch(AudioEndpoint endpoint, ControlId control)
    {
        Keep(endpoint.Watch((percent, muted) => Guarded(() => SendState(control, (percent, muted)))));
    }

    private static void Guarded(Action send)
    {
        try
        {
            send();
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            // The read loop notices the dead socket and ends the session; a lost report costs nothing.
        }
    }

    private void SendState(ControlId control, (int Percent, bool Muted)? state)
    {
        if (state is { } s)
        {
            Send(new StateReport((byte)control, (byte)s.Percent, s.Muted ? MutedFlag : (byte)0));
        }
    }

    private void Send(Frame frame) => frames.Send(frame);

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
        Interlocked.Increment(ref iconRun);

        // The link first, before the watches and outside the send lock. A Send blocked in a write to a phone that
        // has stopped reading holds that lock for as long as the write blocks, and a watch blocked in such a send
        // (the power reporter's) holds up its own Dispose with it; waiting for either here stalled the server's
        // thread, and with it the new phone's session. Closing the link aborts the write, the Send throws and lets
        // go, and only then are the watches stopped and the streams disposed, never under a writer's feet.
        link.Close();

        // The transfer socket goes with the session it belongs to.
        transferSocket?.Dispose();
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
