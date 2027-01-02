using Edgepad.Blob;
using Edgepad.Capture;
using Edgepad.Dashboard;
using Edgepad.Dispatch;
using Edgepad.Foreground;
using Edgepad.Macros;
using Edgepad.Media;
using Edgepad.Net;
using Edgepad.Notify;
using Edgepad.Platform;
using Edgepad.Power;
using Edgepad.Protocol;
using Edgepad.Security;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Wake;

namespace Edgepad.Bluetooth;

/// <summary>
/// One connected phone over its link: the shared handshake (trust, asked through
/// askTrust, then the PIN, then the server's word through onAdmitted), then a blocking read loop on its own thread
/// that turns each frame straight into input, as the Windows session does. The platform reports state (volume,
/// brightness, media, macros) through the sink the session hands it after the handshake, from threads of its own.
/// </summary>
internal sealed partial class LinuxSession : IDisposable
{
    private readonly IPhoneLink link;
    private readonly FrameStream frames;
    private readonly Thread thread;
    private readonly TrustStore trust;
    private readonly PinStore pin;
    private readonly Func<string, CancellationToken, bool> askTrust;
    private readonly Dispatcher dispatcher;
    private readonly Action releaseHeldInput;
    private readonly Func<string> probePad;
    private readonly Func<Action<Frame>, Func<long>, Action<bool>?> startReporting;
    private readonly Func<MacroStore> macros;
    private readonly LinkIdentity identity;
    private readonly Action<LaptopStatus> onStatus;
    private readonly Func<LinuxSession, bool> onAdmitted;
    private readonly Action<LinuxSession> onEnded;
    private readonly Func<LinuxSession, LinuxSession?> liveFor;
    private int disposed;

    // Frames a guest sent that a guest may not.
    private int guestDropped;

    // How this session ended as a SessionEnd, or -1 for a lost link: the first of GOODBYE and this laptop's own hang-up wins.
    private int endedAs = -1;
    private Action<bool>? inputState;
    private Action<string?>? playingObserver;
    private Action<string>? sendPower;
    private PowerSource? powerSource;
    private PowerReporter? power;
    private ForegroundReporter? foreground;
    private volatile NotificationMonitor? notifications;
    private Action? phoneNotify;
    private DashboardLink? dashboard;

    // Which icon run may still send: each WANT_ICONS and Dispose move it on, and a run that sees it moved stops.
    private int iconRun;

    // 1 while a screen peek picture is being taken or sent; a further ask is dropped.
    private int screenPeekBusy;

    // Files. The receiver and sender are the control session's; a transfer socket (a LinuxSession of its own, see RunBulk)
    // only reads XFER frames into them and carries what they send while it is attached.
    private volatile TransferReceiver? receiver;
    private volatile TransferSender? fileSender;
    private volatile SendQueue? queue;

    // The batch whose file may wait for, or be sent on, its session's successor. Internal for the Stop test.
    internal static volatile SendQueue? Waiting;
    private int transferId;

    // The transfer socket this session holds, or is about to: set when it asks, cleared when it ends. Under bulkGate.
    private readonly Lock bulkGate = new();
    private LinuxSession? bulkOwner;

    // On a transfer socket's own session: HELLO_ACK went out, so the live session may send on it.
    private volatile bool bulkLive;

    // The managed id of the thread reading the control link; 0 until the phone is admitted.
    private volatile int readThread;

    // Cancelled by Dispose, so a trust question open for this session, or about to be put, is withdrawn.
    private readonly CancellationTokenSource ended = new();

    /// <summary>
    /// Takes ownership of <paramref name="link"/>. <paramref name="releaseHeldInput"/> releases every key and
    /// button the phone still holds down when the session ends, and unplugs its virtual controller.
    /// <paramref name="probePad"/> answers the PAD_STATUS token sent once after the handshake, and
    /// <paramref name="startReporting"/> is given the sink the platform sends its state reports through and answers
    /// with the macro apps' watch, if this desktop has one, and
    /// <paramref name="macros"/> is read each time the phone asks for the macro icons.
    /// </summary>
    public LinuxSession(
        IPhoneLink link,
        TrustStore trust,
        PinStore pin,
        Func<string, CancellationToken, bool> askTrust,
        Dispatcher dispatcher,
        Action releaseHeldInput,
        Func<string> probePad,
        Func<Action<Frame>, Func<long>, Action<bool>?> startReporting,
        Func<MacroStore> macros,
        LinkIdentity identity,
        Action<LaptopStatus> onStatus,
        Func<LinuxSession, bool> onAdmitted,
        Action<LinuxSession> onEnded,
        Func<LinuxSession, LinuxSession?> liveFor)
    {
        this.liveFor = liveFor;
        this.identity = identity;
        this.link = link;
        Address = link.Address;
        this.trust = trust;
        this.pin = pin;
        this.askTrust = askTrust;
        this.dispatcher = dispatcher;
        this.releaseHeldInput = releaseHeldInput;
        this.probePad = probePad;
        this.startReporting = startReporting;
        this.macros = macros;
        // The status line is the connected phone's; a guest never changes it.
        this.onStatus = status =>
        {
            if (!Guest)
            {
                onStatus(status);
            }
        };
        this.onAdmitted = onAdmitted;
        this.onEnded = onEnded;
        frames = new FrameStream(link.Input, link.Output);

        // A dedicated thread, not the thread pool: the read loop blocks for the life of the connection, and
        // input is injected from this thread directly, so nothing queues behind other work.
        thread = new Thread(Run) { IsBackground = true, Name = "edgepad-session", Priority = ThreadPriority.AboveNormal };
    }

    private TextBoxWatch? textBoxes;

    /// <summary>Admitted as player 2: set at admission, on this session's thread, before HELLO_ACK.</summary>
    internal bool Guest { get; set; }

    /// <summary>For a guest: whether the first phone's place is free (<see cref="Admission{T}.MayPromote"/>).</summary>
    internal Func<bool>? PlaceFree { get; set; }

    /// <summary>The phone's address, as the log and the trust file name it.</summary>
    public string Address { get; }

    /// <summary>The connected phone's session if the address is its phone, never a guest's (<see cref="Admission{T}.Primary"/>).</summary>
    public Func<string, LinuxSession?>? Primary { get; set; }

    public void Start() => thread.Start();

    /// <summary>How the session ended: <see cref="SessionEnd.Lost"/> unless the phone said GOODBYE or <see cref="End"/> named another cause.</summary>
    internal SessionEnd EndedAs
    {
        get
        {
            var cause = Volatile.Read(ref endedAs);
            return cause >= 0 ? (SessionEnd)cause : SessionEnd.Lost;
        }
    }

    /// <summary>Wi-Fi or USB carries the session, not Bluetooth.</summary>
    internal bool OnNetwork => link.Kind == LinkKind.Network;

    /// <summary>The laptop address a network link came in on; null on Bluetooth.</summary>
    internal System.Net.IPAddress? LocalAddress => (link as Edgepad.Network.NetworkLink)?.LocalAddress;

    /// <summary>Ends the session as <paramref name="cause"/>, unless it already has one.</summary>
    internal void End(SessionEnd cause)
    {
        Mark(cause);
        Dispose();
    }

    private void Mark(SessionEnd cause) => _ = Interlocked.CompareExchange(ref endedAs, (int)cause, -1);

    /// <summary>The phone's SET NOTIFY. Nothing before the handshake: the monitor does not exist yet.</summary>
    public void SetNotify(bool on)
    {
        notifyOffOnPhone = !on;
        notifications?.SetPhone(on);
    }

    // The phone's last SET NOTIFY was 0; false until it says.
    private volatile bool notifyOffOnPhone;

    internal bool NotifyOffOnPhone => notifyOffOnPhone;

    /// <summary>The phone named its features and not phonenotify: its switch, or its access, is off.</summary>
    internal bool PhoneNotifyOffOnPhone => dispatcher.PhoneFeatures.Count > 0 && !dispatcher.PhoneFeatures.Contains(Feature.PhoneNotify);

    /// <summary>Waits up to <paramref name="timeout"/> for the read loop's own cleanup, which releases held input.</summary>
    public void Join(TimeSpan timeout)
    {
        if (thread.IsAlive)
        {
            thread.Join(timeout);
        }
    }

    /// <summary>
    /// Player 2's whole session: told it is a guest and whether a pad can be made, then nothing but what
    /// <see cref="GuestGate"/> lets through. No state, clipboard, watches, macros or files are set up for it.
    /// </summary>
    private void RunGuest()
    {
        dispatcher.Goodbye = () => Mark(SessionEnd.Goodbye);
        frames.Send(new Text((byte)TextKind.Role, "guest"));
        dispatcher.PadStatusReply = status => frames.Send(new Text((byte)TextKind.PadStatus, status));
        frames.Send(new Text((byte)TextKind.PadStatus, probePad()));
        using var silence = new SilenceWatch(SilenceWatch.PhoneSilence, () => { Log.Write($"Session with {Address} ended: no frame for 30 s"); Dispose(); }, every: TimeSpan.FromSeconds(5));
        var offered = false;
        while (true)
        {
            var frame = frames.ReadFrame();
            silence.Touch();

            // Asked on every frame, a PING at the latest; said once, and the phone connects again.
            if (!offered && PlaceFree?.Invoke() == true)
            {
                offered = true;
                frames.Send(new Text((byte)TextKind.Role, "full"));
            }

            if (!GuestGate.Handle(frame, dispatcher, frames.Send))
            {
                guestDropped++;
            }
        }
    }

    private void Run()
    {
        LinuxSession? live = null;
        byte stream = 0;
        try
        {
            // A refusal comes back here and the finally below closes the socket; a phone gone silent mid-handshake
            // is ended through Dispose, which wakes the blocked read. A transfer socket (BULK_HELLO) is answered without
            // trust, PIN or onAdmitted and attaches only to the connected phone's live session, which liveFor finds and reserves.
            var outcome = Handshake.Open(
                frames,
                Address,
                trust,
                pin,
                askTrust,
                () => onAdmitted(this),
                onStatus,
                Log.Write,
                Dispose,
                ended.Token,
                hasLiveSession: () => (live = liveFor(this)) is not null,
                linkKind: link.Kind,
                attachMedia: kind => (live = LiveForMedia?.Invoke(this, stream = kind)) is not null);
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
                // ReserveMedia lets only the screen in.
                if (stream == ScreenStream)
                {
                    live!.ServeMedia(this);
                }

                return;
            }

            if (Guest)
            {
                RunGuest();
                return;
            }

            // On the read loop's thread, like a PONG: a dead socket here should end the session. The opening answer is
            // sent before the phone can ask, so it can hide the pad rather than offer a button that does nothing.
            // The same id the link's INFO reply gives, so a phone sees one laptop over Bluetooth and Wi-Fi.
            frames.Send(new Text((byte)TextKind.Device, identity.DeviceText(DeviceOs.Linux)));

            // TEXT 18: whether this laptop may create input devices, now and on every change while connected.
            // Check raises Changed only on a flip, on the probing thread; a send to a dead socket is ignored. Subscribed
            // before the first answer, so a flip between the two is not lost.
            inputState = SendInputState;
            UinputAccess.Changed += inputState;
            var inputBlocked = UinputAccess.Check() is not null;
            frames.Send(new Text((byte)TextKind.InputState, UinputAccess.StateText(inputBlocked)));

            // The same word feeds TEXT 24 (capture needs the device), which the annotator sends with TEXT 9.
            Annotator.InputBlocked(inputBlocked);

            // TEXT 23, best effort: only the recordings this phone started are seen.
            dispatcher.CaptureStateReply = state => frames.Send(new Text((byte)TextKind.CaptureState, state));

            // TEXT 39 and the power controls: only what logind allows is offered (the same Caps gate the feature tokens). A
            // countdown a dropped session left running is told to this phone, so it can cancel it.
            // The countdown outlives the session that started it, so its state goes to whichever session is current.
            sendPower = state =>
            {
                try
                {
                    frames.Send(new Text((byte)TextKind.PowerState, state));
                }
                catch (Exception e) when (e is IOException or ObjectDisposedException)
                {
                    // This session's socket is gone; the read loop ends it.
                }
            };
            LinuxPower.Listen(sendPower);
            var control = new PowerControl(LinuxPower.Shared, LinuxPower.Report);
            dispatcher.Power = control;
            if (control.CurrentState() is { Length: > 0 } counting)
            {
                frames.Send(new Text((byte)TextKind.PowerState, counting));
            }

            // Files, both ways, one at a time each. A part is kept when the session ends, for the next BEGIN of the same file.
            var incoming = new TransferReceiver(
                LinuxTransfers.Destination(),
                LinuxTransfers.PartialFolder(),
                status => Guarded(() => SendTransfer(status)),
                LinuxTransfers.Arrived,
                progress: LinuxTransfers.OnProgress,
                savingStarted: LinuxTransfers.OnSaving,
                failed: LinuxTransfers.OnFailed,
                pausedChanged: LinuxTransfers.OnPaused,
                bigFiles: () => dispatcher.BigFilesOn,
                bluetooth: link.Kind == LinkKind.Bluetooth,
                folders: () => dispatcher.FoldersOn,
                folderAnnounced: LinuxTransfers.OnFolder,
                peer: Address,
                unconfirmed: UnconfirmedSaves.Shared,
                tellStop: id => Guarded(() => SendStop(id)));
            dispatcher.Transfers = incoming;
            receiver = incoming;
            var outgoing = new TransferSender(SendTransfer, link.Kind, () => dispatcher.LastInputMs, ended.Token, pausedChanged: LinuxTransfers.OnPaused, onBulkSocket: OnBulkSocket, bigFiles: () => dispatcher.BigFilesOn, sendBulk: SendTransferBytes, tellsStop: () => PhoneTakesStop);
            dispatcher.StopKnown = () => Guarded(() => frames.Send(new Text((byte)TextKind.XferStop, "")));
            dispatcher.Sending = outgoing;
            fileSender = outgoing;

            // The files the owner sends go through one queue per session, so the session ending ends a held batch too.
            queue = new SendQueue(
                (path, size, cancel) => SendQueued(Edgepad.Transfer.SendItem.Of(path), size, cancel),
                LinuxTransfers.Feed,
                path => File.Exists(path) ? new FileInfo(path).Length : null,
                outgoing.Pause,
                outgoing.Resume,
                SendQueued,
                ended.Token);

            dispatcher.PadStatusReply = status => frames.Send(new Text((byte)TextKind.PadStatus, status));
            frames.Send(new Text((byte)TextKind.PadStatus, probePad()));

            // Made before the reports start: the dashboard's link adds its tokens to FEATURES and UNAVAILABLE on their way out.
            var sender = new BlobSender(frames.Send, link.Kind, () => dispatcher.LastInputMs, ended.Token);
            dispatcher.ScreenPeek = () => StartScreenPeek(sender);

            // A click of this phone's may leave a text box focused; only this phone hears of it, and only "yes".
            // Always made: without the accessibility bus it answers no, and a later click finds a bus that came up late.
            textBoxes = new TextBoxWatch(LinuxTextBox.Editable, () => frames.Send(new Text((byte)TextKind.TextBox, "")));
            dispatcher.Clicked = textBoxes.Clicked;

            // The dashboard: one host per phone, which samples, reads or polls nothing until the phone's DASH_WATCH asks, and with
            // every integration off adds nothing to what is sent.
            // TEXT 9 leaves as its pair, TEXT 64 first, held together so that two threads cannot cross their pairs.
            void Put(Frame frame)
            {
                if (frame is not Text { Kind: (byte)TextKind.Features } named)
                {
                    frames.Send(frame);
                    return;
                }

                lock (frames.SendGate)
                {
                    foreach (var part in FeatureList.Frames(named.Value))
                    {
                        frames.Send(part);
                    }
                }
            }

            Action<Frame> report = Put;
            if (LinuxDashboard.Shared is { } shared)
            {
                var dash = new DashboardLink(shared, frames.Send, sender);
                dashboard = dash;
                dispatcher.DashWatch = dash.OnWatch;
                dispatcher.SpeedTest = dash.OnSpeedTest;
                dispatcher.PermAnswer = dash.Answer;
                dispatcher.Developer = shared.SetDeveloper;
                report = frame => Put(dash.Annotate(frame));
            }

            report = OfferScreen(report);

            // A phone that pages the list (FEATURE macrolist) is not sent the old grid's TEXT 44; it asks by TEXT 53 and 56.
            var reportAll = report;
            report = frame =>
            {
                if (frame is not Text { Kind: (byte)TextKind.MacroInfo } || !dispatcher.MacroListOn)
                {
                    reportAll(frame);
                }
            };
            // TEXT 51 follows every TEXT 9, so a wake switch turned on while linked gives the phone the address at once. Only
            // while the switch is on, only to this admitted phone's network link, never logged.
            var reportFeatures = report;
            report = frame =>
            {
                reportFeatures(frame);
                if (frame is Text { Kind: (byte)TextKind.Features } && LocalMac.Announce(link, WakeSetting.Shared.Enabled) is { } mac)
                {
                    reportFeatures(mac);
                }
            };
            dispatcher.OffersMacroList = true;
            dispatcher.MacroListAsk = (start, folder, query) =>
            {
                var store = macros();
                frames.Send(new Text((byte)TextKind.MacroPage, MacroWire.Page(store.Macros, store.Folders, start, folder, query)));
            };
            dispatcher.MacroIconsAsk = (side, indexes) => StartIcons(MacroIconChunks.Snap(side, LinuxMacroIcons.MaxSize), indexes);
            dispatcher.MacroWatch = startReporting(report, () => dispatcher.LastInputMs);
            dashboard?.Start();

            // TEXT 21: the app in front, from CONTROL 11. Wayland cannot see it, so the control stays unset there and is dropped and counted.
            // TEXT 40, the kind of app in front, rides on the same watch: the token in front, and what MPRIS says plays.
            var kind = new ForegroundKind("linux", MprisMap.SameLinux, text => frames.Send(new Text((byte)TextKind.ForegroundKind, text)));
            var reporter = new ForegroundReporter(
                new LinuxForeground(),
                text => frames.Send(new Text((byte)TextKind.ForegroundApp, text)),
                kind: kind);
            foreground = reporter;

            void WatchForeground(bool on)
            {
                reporter.Watch(on);
                if (playingObserver is { } old)
                {
                    StateReporter.MediaPlaying -= old;
                    playingObserver = null;
                }

                if (on)
                {
                    playingObserver = kind.SetPlaying;
                    StateReporter.MediaPlaying += playingObserver;
                    kind.SetPlaying(StateReporter.PlayingApp);
                }
            }

            dispatcher.ForegroundWatch = LinuxForeground.Offered ? WatchForeground : null;

            // TEXT 19/20: the batteries every 60 s, the default output every 3 s, each sent only when it changed. The
            // reporter reads on its own timers, so a slow UPower or sound tool never holds up this read loop.
            powerSource = new PowerSource();
            power = new PowerReporter(powerSource.ReadBatteries, powerSource.ReadOutput, frames.Send, TimeSpan.FromSeconds(60), TimeSpan.FromSeconds(3));
            power.Start();

            // The shared clipboard: moves nothing until the phone asks on this link, and stops at once when the tray
            // switch goes off. Polled, since there is no change event to listen to.
            var surface = new LinuxClipboard(
                Environment.GetEnvironmentVariable("WAYLAND_DISPLAY"),
                Environment.GetEnvironmentVariable("DISPLAY"));

            // Captures go to the phone once it asks (SET CAPTURE_TARGET); until then, and after the session, they stay here.
            // A shot that only reached the clipboard is found through the same tool, while a capture is being waited for.
            dispatcher.Capture = new CaptureToPhone(
                new LinuxCaptureFolders(surface.Fingerprint, surface.Read, () => surface.Available), frames.Send, () => dispatcher.LastInputMs);
            var sync = new ClipboardSync(new QuietClipboard(surface), sender, () => ClipboardSetting.Enabled, ended.Token) { Held = () => Edgepad.Injection.PromptGate.Shared.Held };
            dispatcher.Clipboard = sync;
            _ = Task.Run(() => LinuxClipboard.Poll(surface.Fingerprint, sync, () => ClipboardSetting.Enabled, ended.Token));

            // Notification forwarding: no bus connection until the tray switch is on and the phone sent SET NOTIFY 1.
            notifications = new NotificationMonitor((label, data) => sender.Send(BlobKind.Notification, label, data));

            // Phone notifications (BLOB 9): taken only while the tray switch is on, which is also when TEXT 9 names phonenotify.
            phoneNotify = () => dispatcher.ShowPhoneNotification = PhoneNotifySetting.Shared.Enabled ? ShowPhoneNotification : null;
            PhoneNotifySetting.Changed += phoneNotify;
            phoneNotify();

            // Auto-lock: GOODBYE marks this end as meant, so it never locks. CONTROL 15 is the host's (dispatcher.AutoLock).
            dispatcher.Goodbye = () => Mark(SessionEnd.Goodbye);

            // The apps the phone may pick from: a pick is a token into a list built here, never a path from the phone.
            dispatcher.Apps = new AppPicker(new DesktopEntryCatalog(), macros(), sender, ended.Token);

            // Shortcut and Text macros press keys through this admitted phone's own keyboard, the one its KEY frames use.
            macros().Input = new PlatformMacroInput(dispatcher.Platform);
            dispatcher.AppAddReply = status => frames.Send(new Text((byte)TextKind.AppAddStatus, status));
            dispatcher.OpenApps = () =>
            {
                // One TEXT per chunk of whole lines: a TEXT is cut at 255 bytes.
                foreach (var chunk in OpenApps.Chunks(LinuxOpenApps.Body(macros().Macros)))
                {
                    frames.Send(new Text((byte)TextKind.OpenApps, chunk));
                }

                return true;
            };

            // A vanished peer holds the blocked read for minutes; Dispose from the timer's thread closes the link and wakes it.
            using var silence = new SilenceWatch(SilenceWatch.PhoneSilence, () => { Log.Write($"Session with {Address} ended: no frame for 30 s"); Mark(SessionEnd.Silent); Dispose(); }, every: TimeSpan.FromSeconds(5));

            readThread = Environment.CurrentManagedThreadId;
            while (true)
            {
                var frame = frames.ReadFrame();
                silence.Touch();
                receiver?.Heard();
                if (frame is Ping ping)
                {
                    frames.Send(new Pong(ping.Time));
                }
                else if (frame is Text { Kind: (byte)TextKind.WantIcons } want)
                {
                    // Answered here rather than in the dispatcher, for the same reason PONG is: the reply goes back
                    // down this socket, and the dispatcher holds no reference to it.
                    StartIcons(MacroIconChunks.Snap(want.Value, LinuxMacroIcons.MaxSize), null);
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
        // The HELLO timeout, a replacing phone and the server quitting all shut the socket down under a blocked
        // read, which then ends the stream or finds the stream disposed.
        catch (Exception e) when (e is IOException or InvalidDataException or ObjectDisposedException or OperationCanceledException)
        {
            Log.Write($"Session with {Address} ended: {e.Message}");
        }
        // Anything else is a bug on this side. It ends this one session, with the whole exception in the log,
        // rather than the app.
        catch (Exception e)
        {
            Log.Write($"Session with {Address} failed: {e}");
        }
        finally
        {
            // A transfer socket gives its place back to the session it was attached to, ended or never attached.
            live?.ReleaseBulk(this);
            live?.ReleaseMedia(this);

            // Releases anything still held down: Alt in the middle of an app switch, a button mid-drag. Unplugs the
            // pad too, so a phone that drops mid-game does not leave a stick pushed forward.
            // Each step nested, so one that throws still lets the rest run: held input is released and the server
            // told the session ended whatever happens before it.
            try
            {
                if (sendPower is { } powerListener)
                {
                    LinuxPower.Unlisten(powerListener);
                }

                if (inputState is { } handler)
                {
                    UinputAccess.Changed -= handler;
                }

                if (phoneNotify is { } follow)
                {
                    PhoneNotifySetting.Changed -= follow;
                }

                if (playingObserver is { } observer)
                {
                    StateReporter.MediaPlaying -= observer;
                }

                // Held input first: a reporter that is slow to stop must never leave keys down. The reporter no
                // longer holds its lock across a blocked send, so stopping it after cannot hang.
                releaseHeldInput();
            }
            finally
            {
                try
                {
                    // The reporter before its source, so no new timer read starts once the source is closed. A read
                    // already under way runs outside the reporter's lock, so it can still finish against the closed source.
                    foreground?.Dispose();
                    try
                    {
                        power?.Dispose();
                    }
                    finally
                    {
                        powerSource?.Dispose();
                    }

                    notifications?.Dispose();

                    // Stops counting this phone, then ends its host: asks that waited on it go back to the agent's own prompt.
                    dashboard?.Dispose();
                    receiver?.Dispose();
                    if (receiver is not null)
                    {
                        LinuxTransfers.OnLinkEnded();
                    }

                    dispatcher.Capture?.Dispose();
                    if (dispatcher.Cadence.Summary() is { } cadence)
                    {
                        Log.Write($"Pointer frames from {Address} over {link.Kind}: {cadence}");
                    }

                    if (textBoxes is { Failures: > 0 } watch)
                    {
                        Log.Write($"Text box checks with no answer: {watch.Failures}");
                    }

                    if (dispatcher.Dropped + guestDropped > 0)
                    {
                        Log.Write($"Session with {Address}: {dispatcher.Dropped + guestDropped} frames dropped");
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
    }

    /// <summary>
    /// A transfer socket's whole life after HELLO_ACK: it reads only file-transfer frames, hands them to the session it is
    /// attached to, and ends on anything else (a repeated BULK_HELLO included) or after 30 s without a frame.
    /// </summary>
    private void RunBulk(LinuxSession live)
    {
        bulkLive = true;
        using var silence = new SilenceWatch(
            Handshake.BulkSilenceLimit,
            () =>
            {
                Log.Write($"Transfer socket of {Address} closed: no frame for 30 s");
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
                Log.Write($"Transfer socket of {Address} closed: it sent a frame that is not part of a file transfer");
                return;
            }

            live.TakeTransfer(frame);
        }
    }

    /// <summary>
    /// Makes <paramref name="bulk"/> this session's one transfer socket; false when the session has ended. One already held
    /// is closed: the phone, which passed the same handshake, opens another only when that one is dead to it.
    /// </summary>
    internal bool ReserveBulk(LinuxSession bulk)
    {
        LinuxSession? replaced;
        lock (bulkGate)
        {
            if (Volatile.Read(ref disposed) != 0)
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
        LinuxSession? stale;
        lock (bulkGate)
        {
            stale = bulkOwner;
            bulkOwner = null;
        }

        Drop(stale, "the phone sends on the control link");
    }

    // Off the caller's thread: Dispose takes the send lock, which a write to a dead socket holds until the close aborts it.
    private static void Drop(LinuxSession? socket, string why)
    {
        if (socket is not null)
        {
            Log.Write($"Transfer socket of {socket.Address} dropped: {why}");
            _ = Task.Run(socket.Dispose);
        }
    }

    internal void ReleaseBulk(LinuxSession bulk)
    {
        lock (bulkGate)
        {
            if (ReferenceEquals(bulkOwner, bulk))
            {
                bulkOwner = null;
            }
        }
    }

    /// <summary>A file arriving is held, by either end or while its part is read, so its transfer socket is quiet on purpose.</summary>
    private bool ReceiveHeld => receiver?.Held == true;

    private bool SendHeld => fileSender?.Held == true;

    /// <summary>A file-transfer frame from either socket. Only these four and TEXT 50 reach here, and the receiver and sender hold their own locks.</summary>
    internal void TakeTransfer(Frame frame) => _ = frame switch
    {
        Text { Kind: (byte)TextKind.XferStop } f => TransferLimits.TryParseStop(f.Value, out var id)
            && ((fileSender?.TakeStop(id) ?? false) | (receiver?.TakeStop(id) ?? false)),
        Text f => receiver?.TakeFolder(f.Value) ?? false,
        XferBegin f => receiver?.Take(f) ?? false,
        XferChunk f => receiver?.Take(f) ?? false,
        XferEnd f => receiver?.Take(f) ?? false,
        XferStatus f => (fileSender?.Take(f) ?? false) | (receiver?.Take(f) ?? false),
        _ => false,
    };

    /// <summary>Announces a folder to the phone before its first file (TEXT 50), then sends the file under its wire name on a worker thread.</summary>
    private Task<XferCode?> SendQueued(SendItem item, ulong size, CancellationToken cancel)
    {
        if (item.Announce is { Sent: false } announce)
        {
            try
            {
                SendTransfer(new Text((byte)TextKind.XferFolder, announce.Format()));
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException)
            {
                // The link, not the file: the queue would call a thrown write unreadable.
                return Task.FromResult<XferCode?>(XferCode.SessionEnded);
            }

            announce.Sent = true;
        }

        return Task.Run(() => (XferCode?)SendFileAgain(item, cancel), CancellationToken.None);
    }

    /// <summary><see cref="SendFile"/>, and again on the phone's next link when only its answer was lost.</summary>
    private XferCode SendFileAgain(SendItem item, CancellationToken cancel)
    {
        var mine = queue;

        // Stop must reach it whether or not a session is live by then (Stop below).
        Waiting = mine;
        try
        {
            return SendAgain.Run(
                this,
                on => (on.SendFile(item, LinuxTransfers.Feed.Bytes, cancel), on.fileSender?.Unanswered == true),
                old =>
                {
                    return Primary?.Invoke(old.Address) is { } now && now != old && now.PhoneTakesStop ? now : null;
                },
                cancel);
        }
        finally
        {
            if (Waiting == mine)
            {
                Waiting = null;
            }
        }
    }

    /// <summary>Sends <paramref name="item"/> to the phone and blocks until it ends; never call it on the read thread.</summary>
    private XferCode SendFile(SendItem item, Action<ulong> progress, CancellationToken cancel)
    {
        if (fileSender is not { } current)
        {
            return XferCode.SessionEnded;
        }

        var id = (byte)((uint)Interlocked.Increment(ref transferId) % 255 + 1);
        return current.Send(item.Path, id, progress, item.WireName, cancel);
    }

    /// <summary>When someone last used the phone's pointer, keys or pad, on Environment.TickCount64.</summary>
    internal long LastUsedMs => dispatcher.LastUsedMs;

    /// <summary>
    /// Adds files and folders to the batch going to the phone. A folder goes only when the phone named FEATURE folders; otherwise
    /// the owner is told and nothing of it is sent. False before the handshake has built the queue.
    /// </summary>
    internal bool Enqueue(IReadOnlyList<string> paths)
    {
        if (queue is not { } current)
        {
            return false;
        }

        List<SendItem> items = [];
        foreach (var path in paths)
        {
            if (!Directory.Exists(path))
            {
                items.Add(SendItem.Of(path));
            }
            else if (!dispatcher.FoldersOn)
            {
                Notifier.Send(LinuxStrings.App_Name, LinuxStrings.Send_FoldersNeedUpdate);
            }
            else if (FolderWalker.Walk(path) is var plan && plan.TooMany)
            {
                Notifier.Send(LinuxStrings.App_Name, Say.Format(LinuxStrings.Send_FolderTooMany, WirePath.MaxFiles));
            }
            else
            {
                if (plan.Skipped > 0)
                {
                    Notifier.Send(LinuxStrings.App_Name, Say.Format(LinuxStrings.Send_FolderSkipped, plan.Skipped));
                }

                items.AddRange(plan.Items);
            }
        }

        if (items.Count > 0)
        {
            current.Enqueue(items);
        }

        return true;
    }

    /// <summary>Holds the file moving in the given direction. False when none moves or it is held already.</summary>
    internal bool PauseTransfer(bool sending)
    {
        // Said first: the hold shows as the card is redrawn.
        LinuxTransfers.Feed.SetHeldHere(true);
        var taken = sending ? queue?.Pause() == true : receiver?.Pause() == true;
        if (!taken)
        {
            LinuxTransfers.Feed.SetHeldHere(false);
        }

        return taken;
    }

    /// <summary>Lets go of a hold of this end.</summary>
    internal bool ResumeTransfer(bool sending)
    {
        LinuxTransfers.Feed.SetHeldHere(false);
        return sending ? queue?.Resume() == true : receiver?.Resume() == true;
    }

    /// <summary>The card's Stop. With no session live, a batch waiting for its phone is still stopped.</summary>
    internal static void Stop(LinuxSession? live, bool sending)
    {
        if (live is not null)
        {
            live.StopTransfer(sending);
        }
        else if (sending)
        {
            Waiting?.Cancel();
        }
    }

    /// <summary>Stops what moves in the given direction: the rest of the batch going out, or the file coming in.</summary>
    internal void StopTransfer(bool sending)
    {
        if (sending)
        {
            fileSender?.StopByOwner();
            (Waiting ?? queue)?.Cancel();
        }
        else
        {
            _ = receiver?.Cancel();
        }
    }

    private bool PhoneTakesStop => dispatcher.PhoneFeatures.Contains(Feature.XferStop);

    // Ahead of the CANCELLED, on the socket it takes.
    private void SendStop(byte id)
    {
        if (PhoneTakesStop)
        {
            SendTransfer(new Text((byte)TextKind.XferStop, id.ToString(System.Globalization.CultureInfo.InvariantCulture)));
        }
    }

    // Everything this laptop says about a file goes down the transfer socket while one is attached, else the control one.
    private void SendTransfer(Frame frame) => OnTransferStream(to => to.Send(frame));

    // A batch of chunks, the way SendTransfer goes.
    private void SendTransferBytes(ReadOnlyMemory<byte> bytes) => OnTransferStream(to => to.SendRaw(bytes.Span));

    // The socket attached now is looked up for each write, so one that replaced a dead one takes over a running send.
    // The control read thread answers on its own link and never writes to the transfer socket: a write to a dead one blocks,
    // and that thread is the one that answers PING. bulkGate is let go before the write.
    private void OnTransferStream(Action<FrameStream> write)
    {
        LinuxSession? bulk = null;
        if (Environment.CurrentManagedThreadId != readThread)
        {
            lock (bulkGate)
            {
                bulk = bulkOwner;
            }
        }

        BulkFallback.Send(bulk is { bulkLive: true } ? bulk.frames : null, frames, write, () => DropBulk(bulk!));
    }

    // A transfer socket that would not take a write: no more goes on it, and closing it ends its read loop.
    private static void DropBulk(LinuxSession bulk)
    {
        bulk.bulkLive = false;
        bulk.Dispose();
    }

    private bool OnBulkSocket()
    {
        lock (bulkGate)
        {
            return bulkOwner is { bulkLive: true };
        }
    }

    /// <summary>Shows one phone notification. Its Reply keeps only the phone's id for it, never what was shown.</summary>
    private void ShowPhoneNotification(PhoneNotification notification)
    {
        var bare = notification with { App = "", Title = "", Body = "" };
        Notifier.ShowPhone(
            notification,
            notification.CanReply ? () => Avalonia.Threading.Dispatcher.UIThread.Post(() => _ = ReplyAsync(bare)) : null,
            ended.Token);
    }

    /// <summary>
    /// On the UI thread: asks for the reply and sends it as TEXT 52 only when Send is pressed, and only to this session
    /// while it lasts: a reply to an ended one is dropped, never sent to whichever phone came next.
    /// </summary>
    private async Task ReplyAsync(PhoneNotification bare)
    {
        if (await Dialogs.Ask(LinuxStrings.Notify_Reply, LinuxStrings.Notify_Send, NotifyMessage.MaxBodyCodePoints) is { } text
            && !ended.IsCancellationRequested)
        {
            Guarded(() => frames.Send(new Text((byte)TextKind.NotifyReply, bare.Reply(text))));
        }
    }

    private static void Guarded(Action send)
    {
        try
        {
            send();
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or OperationCanceledException)
        {
            // The read loop notices the dead socket and ends the session; a lost status costs nothing.
        }
    }

    private void SendInputState(bool blocked)
    {
        try
        {
            frames.Send(new Text((byte)TextKind.InputState, UinputAccess.StateText(blocked)));
            Annotator.InputBlocked(blocked);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException)
        {
            // The socket is gone; the read loop ends the session.
        }
    }

    /// <summary>
    /// SCREEN_PEEK: one picture of the screen with the annotation ink in it (the phone draws over it), sent as BLOB 8 from a pool thread. False (dropped and
    /// counted) while the last one is still on its way, or where no screenshot tool is found.
    /// </summary>
    private bool StartScreenPeek(BlobSender sender)
    {
        if (!LinuxScreenPeek.Available || Interlocked.CompareExchange(ref screenPeekBusy, 1, 0) != 0)
        {
            return false;
        }

        _ = Task.Run(async () =>
        {
            try
            {
                var screen = Annotator.PrimaryBounds ?? (0, 0, 1920, 1080);
                var jpeg = LinuxScreenPeek.Capture(screen);

                // Empty is the locked screen's answer: the phone drops its still and says so.
                sender.Send(BlobKind.ScreenPeek, "", jpeg, () => ended.IsCancellationRequested);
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

    /// <summary>
    /// Sends the icons from a pool thread, never the read loop: the phone asks as soon as it connects and whenever
    /// the list changes, so a macro tapped then would otherwise wait behind every icon's rendering. A newer
    /// WANT_ICONS supersedes this run, and Dispose ends it. Not the platform's worker thread: a long icon run would
    /// hold up the volume and mute jobs queued behind it. A TEXT 56 supersedes a run too; <paramref name="asked"/> is its
    /// indexes, or null for WANT_ICONS (the old grid).
    /// </summary>
    private void StartIcons(int size, IReadOnlyList<int>? asked)
    {
        var run = Interlocked.Increment(ref iconRun);
        _ = Task.Run(async () =>
        {
            // Nothing may escape a pool thread.
            try
            {
                SendIcons(run, size, asked);
                await SendSiteIcons(run, size, asked).ConfigureAwait(false);
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException or OperationCanceledException)
            {
                // The read loop notices the dead socket and ends the session; a lost icon costs nothing.
            }
            catch (Exception e)
            {
                Log.Write($"Macro icons for {Address} failed: {e}");
            }
        });
    }

    /// <summary>
    /// Every macro icon this laptop can read, at <paramref name="size"/> and in pieces, for as long as
    /// <paramref name="run"/> is the current run. An icon that cannot be read is not sent, and its button keeps its name.
    /// A link macro's site icon is sent here when it was fetched before.
    /// </summary>
    private void SendIcons(int run, int size, IReadOnlyList<int>? asked)
    {
        var store = macros();
        var current = store.Macros;
        foreach (var slot in MacroIconChunks.Slots(current.Count, asked))
        {
            // Before each render too, so a superseded run stops reading icons nobody will be sent.
            if (Volatile.Read(ref iconRun) != run)
            {
                return;
            }

            var macro = current[slot];
            var png = LinuxMacroIcons.Png(macro, size)
                ?? (store.Favicons.CachedPath(macro) is { } site ? LinuxMacroIcons.Render(site, size) : null);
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
        var store = macros();
        var current = store.Macros;
        foreach (var slot in MacroIconChunks.Slots(current.Count, asked))
        {
            var macro = current[slot];
            if (Volatile.Read(ref iconRun) != run)
            {
                return;
            }

            if (Favicons.SiteOf(macro) is null || store.Favicons.CachedPath(macro) is not null
                || await store.Favicons.EnsureAsync(macro, ended.Token).ConfigureAwait(false) is not { } file
                || LinuxMacroIcons.Render(file, size) is not { } png)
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
            // The list can be reloaded while this runs, which swaps it. Checked under the send lock, no chunk of
            // the old list can follow the new one to the phone, where it would land on whatever macro moved into
            // its slot. The phone asks again for the new list. Checking the run there too keeps a superseded run
            // from interleaving with the one after it, and a disposed session from writing at all: Dispose moves
            // the run on before closing anything.
            lock (frames.SendGate)
            {
                if (!ReferenceEquals(macros().Macros, current) || Volatile.Read(ref iconRun) != run)
                {
                    return false;
                }

                frames.Send(new Text((byte)TextKind.MacroIcon, chunk));
            }
        }

        return true;
    }

    public void Dispose()
    {
        // Reached twice for a session the server replaced: once by the server, once by its own read loop.
        if (Interlocked.Exchange(ref disposed, 1) != 0)
        {
            return;
        }

        LinuxSession? transferSocket;
        lock (bulkGate)
        {
            transferSocket = bulkOwner;
            bulkOwner = null;
        }

        ended.Cancel();
        Interlocked.Increment(ref iconRun);

        // The transfer socket goes with the session it belongs to.
        transferSocket?.Dispose();
        DisposeMedia();

        // Closed first, and outside the send lock: a Send blocked in a write to a phone that has stopped
        // reading holds that lock for as long as the write blocks. Closing the link fails that write and
        // ends the blocked read, and only then are the streams disposed, never under a writer's feet.
        link.Close();

        lock (frames.SendGate)
        {
            link.Release();
        }

        // Already cancelled, so a question still reading the token sees that, never a live one.
        ended.Dispose();
    }
}
