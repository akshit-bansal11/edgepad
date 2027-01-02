using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Annotation;
using Edgepad.Blob;
using Edgepad.Capture;
using Edgepad.Macros;
using Edgepad.Media;
using Edgepad.Notify;
using Edgepad.Power;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Edgepad.Trust;

namespace Edgepad.Dispatch;

/// <summary>
/// Turns frames from the trusted phone into input and control changes, on the session thread. Every id is
/// checked against the protocol's own enums: an id this laptop does not know is dropped and counted,
/// never guessed at. The phone can name an action; only this table decides what it does.
///
/// What is the same on every laptop lives here: the bounds, the macro block, the drop count. What an action
/// does to the desktop is the <see cref="IPlatform"/>'s, so each OS supplies only its own table.
/// </summary>
internal sealed class Dispatcher(IPlatform platform, IMacroRunner macros)
{
    private const byte MaxButton = 2;
    private const ushort MaxVirtualKey = 0xFE;
    private const byte MaxPercent = 100;
    private const byte MaxDashWatch = 63;

    /// <summary>
    /// The platform frames are carried to, for the session to press Shortcut and Text macros through once its phone is
    /// admitted (<see cref="MacroStore.Input"/>): the same keyboard the phone's KEY frames reach.
    /// </summary>
    public IPlatform Platform => platform;

    /// <summary>Frames that asked for something unknown, out of range, or unavailable (no microphone).</summary>
    public int Dropped { get; private set; }

    /// <summary>Frames whose handler threw, all of them also counted in <see cref="Dropped"/>.</summary>
    public int Failed { get; private set; }

    /// <summary>
    /// Where the answer to PAD_ATTACH and PAD_DETACH goes. Set by the session once it has a socket to write
    /// to: this class deliberately holds no reference to the connection, for the same reason PONG is
    /// answered in the session and not here. The pad is the one thing in this table the phone has to hear
    /// back about, because it draws a different screen depending on the token.
    /// </summary>
    public Action<string>? PadStatusReply { get; set; }

    /// <summary>
    /// Sends captures to the phone when it asks for that. Set by the session, which owns the link, like
    /// <see cref="PadStatusReply"/>; without one, CAPTURE_TARGET and FILE_RESULT are dropped and counted.
    /// </summary>
    public CaptureToPhone? Capture { get; set; }

    /// <summary>
    /// Told when the phone's macro grid opens (true) and closes (false). Set by the session on a laptop that can see
    /// windows, like <see cref="Capture"/>; without one, MACROS_WATCH and MACROS_UNWATCH are dropped and counted.
    /// </summary>
    public Action<bool>? MacroWatch { get; set; }

    /// <summary>
    /// Told when the phone starts (true) and stops (false) hearing which app is in front. Set by the session on a laptop that can say,
    /// like <see cref="MacroWatch"/>; without one, SET FOREGROUND_WATCH is dropped and counted.
    /// </summary>
    public Action<bool>? ForegroundWatch { get; set; }

    /// <summary>
    /// Told the phone's DASH_WATCH mask (0..63): which dashboard numbers it draws right now. Set by the session's integration host,
    /// like <see cref="ForegroundWatch"/>; without one, or above 63, SET DASH_WATCH is dropped and counted.
    /// </summary>
    public Action<int>? DashWatch { get; set; }

    /// <summary>Told the phone's DEVELOPER (true on); set by the session; without one, or for a value above 1, the frame is dropped and counted.</summary>
    public Action<bool>? Developer { get; set; }

    /// <summary>Told when the phone starts (true) or cancels (false) a speed test; set by the session; without one, or for a value above 1, the frame is dropped and counted.</summary>
    public Action<bool>? SpeedTest { get; set; }

    /// <summary>Told the phone's AUTO_LOCK (true on); set by the session; without one, or for a value above 1, the frame is dropped and counted.</summary>
    public Action<bool>? AutoLock { get; set; }

    /// <summary>
    /// Told the <c>link:</c> address a phone on Bluetooth says it has on a network link (TEXT 58); set by the host; without one, or
    /// for a malformed id, the frame is dropped and counted. The phone's own word, so it is never used for trust.
    /// </summary>
    public Action<string>? PhoneNamed { get; set; }

    /// <summary>Told when the phone sends GOODBYE, so its session ends as a goodbye and never as a lost link; without one, the action is dropped and counted.</summary>
    public Action? Goodbye { get; set; }

    /// <summary>
    /// Takes a TEXT PERM_ANSWER (<c>id/a</c> or <c>id/d</c>) and says whether it answered an approval that waits. Set by the session
    /// (the permission broker's <c>Answer</c>); without one, or when it returns false, the frame is dropped and counted.
    /// </summary>
    public Func<string, bool>? PermAnswer { get; set; }

    /// <summary>
    /// Shares the clipboard when the phone asks for that. Set by the session, like <see cref="Capture"/>; without one,
    /// SET CLIPBOARD and the blob frames are dropped and counted.
    /// </summary>
    public ClipboardSync? Clipboard { get; set; }

    /// <summary>
    /// Receives files from the phone. Set by the session, which also supplies the folders and the reply; without one, XFER_BEGIN,
    /// XFER_CHUNK and XFER_END are dropped and counted.
    /// </summary>
    public TransferReceiver? Transfers { get; set; }

    /// <summary>
    /// Sends files to the phone; it takes the phone's answers. Set by the session, like <see cref="Transfers"/>. A CANCELLED whose id
    /// both a send and a receive hold ends both, which only ever fails safe.
    /// </summary>
    public TransferSender? Sending { get; set; }

    /// <summary>The phone named FEATURE xferstop: the session tells it this laptop understands TEXT XFER_STOP too.</summary>
    public Action? StopKnown { get; set; }

    /// <summary>
    /// Offers this laptop's apps to the phone as macros. Set by the session, like <see cref="Capture"/>; without one,
    /// APPS_LIST, APPS_CANCEL and APP_ADD are dropped and counted.
    /// </summary>
    public AppPicker? Apps { get; set; }

    /// <summary>Where the answer to APP_ADD goes, one <see cref="AppAddStatus"/> token. Set by the session, like <see cref="PadStatusReply"/>.</summary>
    public Action<string>? AppAddReply { get; set; }

    /// <summary>
    /// Answers OPEN_APPS_LIST with one TEXT OPEN_APPS and says whether it could. Set by the session; without one, the action is
    /// dropped and counted.
    /// </summary>
    public Func<bool>? OpenApps { get; set; }

    /// <summary>
    /// Switches the media card to the next (+1) or previous (-1) player. Set by the session on a laptop that can; without
    /// one, TEXT MEDIA_SWITCH is dropped and counted.
    /// </summary>
    public Action<int>? MediaSwitch { get; set; }

    /// <summary>The FEATURE tokens the phone named in TEXT 49 PHONE_FEATURES. Empty for a phone that never sent it, an old phone.</summary>
    public IReadOnlySet<string> PhoneFeatures { get; private set; } = new HashSet<string>();

    /// <summary>FEATURE bigfiles is in force: this laptop always names it, so it is the phone's say. The link kind then decides the cap.</summary>
    public bool BigFilesOn => PhoneFeatures.Contains(Feature.BigFiles);

    /// <summary>The phone named FEATURE folders. The session passes this to <see cref="TransferReceiver"/> as its own folders check once it names the feature in TEXT 9 too; until then folders stay dark.</summary>
    public bool FoldersOn => PhoneFeatures.Contains(Feature.Folders);

    /// <summary>
    /// Whether this laptop names FEATURE macrolist in its TEXT 9. Set by the session that names it; until then the paged
    /// list stays off whatever the phone says.
    /// </summary>
    public bool OffersMacroList { get; set; }

    /// <summary>
    /// FEATURE macrolist is in force: both sides named it. The phone then pages the list (TEXT 53 to 56) and the session no
    /// longer sends it the old grid's TEXT 44. Off, TEXT 53, 55 and 56 are dropped and counted.
    /// </summary>
    public bool MacroListOn => OffersMacroList && PhoneFeatures.Contains(Feature.MacroList);

    /// <summary>
    /// Shows a phone notification (BLOB 9). Set by the session only while this laptop's own switch is on, which is also when it
    /// names FEATURE phonenotify; the blob is taken only once the phone named it too. Otherwise it is drained, dropped and counted.
    /// </summary>
    public Action<PhoneNotification>? ShowPhoneNotification { get; set; }

    /// <summary>FEATURE phonenotify is in force: this laptop's switch is on (<see cref="ShowPhoneNotification"/> is set) and the phone named it.</summary>
    public bool PhoneNotifyOn => ShowPhoneNotification is not null && PhoneFeatures.Contains(Feature.PhoneNotify);

    /// <summary>
    /// Answers a TEXT 53 ask (start, folder, query) with one TEXT 54 page. Set by the session, which holds the list, like
    /// <see cref="OpenApps"/>; without one the ask is dropped and counted.
    /// </summary>
    public Action<int, int, string>? MacroListAsk { get; set; }

    /// <summary>
    /// Sends the icons a TEXT 56 asked for (side, macro indexes), through the same chunks as WANT_ICONS. Set by the session;
    /// without one the ask is dropped and counted.
    /// </summary>
    public Action<int, IReadOnlyList<int>>? MacroIconsAsk { get; set; }

    /// <summary>
    /// Answers SCREEN_PEEK with one picture of the screen; false when one is already on its way. Set by the session on a
    /// laptop that can; without one, the action is dropped and counted.
    /// </summary>
    public Func<bool>? ScreenPeek { get; set; }

    /// <summary>
    /// Told of each left click the phone finished, while the phone names textbox. Set by the session of a connected
    /// phone, never a guest's.
    /// </summary>
    public Action? Clicked { get; set; }

    /// <summary>
    /// Whether Annotate is open on this laptop now. SCREEN_PEEK is answered only then, so a phone cannot take pictures of
    /// the screen while the owner sees no overlay; unset counts as closed.
    /// </summary>
    public Func<bool>? Annotating { get; set; }

    /// <summary>
    /// Sleeps, hibernates, restarts or shuts the laptop down on the phone's request. Set by the session, like <see cref="Capture"/>;
    /// without one, Sleep, Hibernate, Restart, ShutDown and PowerCancel are dropped and counted.
    /// </summary>
    public PowerControl? Power { get; set; }

    /// <summary>
    /// Where "recording" and "idle" go when the phone starts or cancels a recording. Best effort and only that: a recording
    /// the owner stops on the laptop itself is never seen, so the phone may show "recording" until it next toggles.
    /// </summary>
    public Action<string>? CaptureStateReply { get; set; }

    /// <summary>The clock for the cancel window, in milliseconds; a test moves it by hand.</summary>
    public Func<long> Clock { get; set; } = () => Environment.TickCount64;

    private const long CancelRecordingWindowMs = 8_000;

    private bool recording;
    private long recordingSince;

    /// <summary>Phone notification blobs, kept apart from the clipboard's; made on the first one.</summary>
    private BlobReceiver? notifications;

    /// <summary>The blob in progress is a phone notification, so its chunks and end go to <see cref="notifications"/>.</summary>
    private bool notificationBlob;

    // The pad has had a frame and has not been put to rest since.
    private bool padUsed;

    /// <summary>The label of the notification blob in progress, held only until its end.</summary>
    private string notificationLabel = "";

    /// <summary>When the phone last sent input, by <see cref="Environment.TickCount64"/>: a capture on its way slows down for it.</summary>
    public long LastInputMs => Interlocked.Read(ref lastInput);

    private long lastInput;

    /// <summary>
    /// When someone last used the phone's pointer, keys or pad, by <see cref="Environment.TickCount64"/>; zero before any. Text does
    /// not count, as it does for <see cref="LastInputMs"/>: the phone sends some on its own, as soon as it connects.
    /// </summary>
    public long LastUsedMs => Interlocked.Read(ref lastUsed);

    private long lastUsed;

    /// <summary>How evenly this session's Move frames arrived; the session logs it when it ends.</summary>
    public PointerCadence Cadence { get; } = new();

    /// <summary>
    /// Carries out one frame. A handler that throws is dropped and counted like an unknown id, because this
    /// runs on the session thread, where an escape ends the tray app and releases nothing the phone was
    /// holding down. Only what the session reads as a dead link passes through: the pad's reply writes to the
    /// socket, and a write that failed must still end the session rather than be counted and ignored.
    /// </summary>
    public void Handle(Frame frame)
    {
        if (frame is Move or PointerButton or Scroll or Zoom or Key or PadState or Pen or PointAt or Text)
        {
            var now = Environment.TickCount64;
            Interlocked.Exchange(ref lastInput, now);
            if (frame is not Text)
            {
                Interlocked.Exchange(ref lastUsed, now);
            }
        }

        if (frame is Move)
        {
            // Stopwatch, never TickCount64: its resolution is about 15 ms on Windows, coarser than the gaps measured.
            Cadence.Record(Stopwatch.GetTimestamp());
        }

        bool handled;
        try
        {
            // Releases pass, so nothing stays held down.
            var held = Presses(frame) && platform.InputHeld;
            if (held)
            {
                RestPad();
            }

            handled = !held && Carry(frame);
        }
        catch (Exception e) when (e is not (IOException or ObjectDisposedException or COMException or OperationCanceledException))
        {
            // Logged once per connection: the same fault on every frame of a drag would write the log from
            // the input path dozens of times a second. The rest show in the session's closing count.
            if (Failed++ == 0)
            {
                Log.Write($"A {frame.GetType().Name} frame failed and was dropped: {e}");
            }

            handled = false;
        }

        if (!handled)
        {
            Dropped++;
        }
    }

    /// <summary>Whether the frame presses, points, types or starts something. Releases and calling something off do not.</summary>
    private static bool Presses(Frame frame) => frame switch
    {
        Move or Scroll or Zoom or Pen or PointAt or PadState or PointerButton { Down: true } or Key { Down: true } => true,
        RunAction a => !LetsGo((ActionId)a.Id),
        Text t => t.Kind is (byte)TextKind.Type or (byte)TextKind.MacroRun or (byte)TextKind.SceneRun,
        _ => false,
    };

    // ScreenPeek passes too: the capture asks about the lock itself and tells the phone.
    private static bool LetsGo(ActionId id) => id is ActionId.Goodbye or ActionId.AppSwitchEnd or ActionId.AnnotateEnd
        or ActionId.CaptureCancel or ActionId.PowerCancel or ActionId.PadDetach or ActionId.MacrosWatch or ActionId.MacrosUnwatch
        or ActionId.AppsList or ActionId.AppsCancel or ActionId.OpenAppsList or ActionId.ScreenPeek;

    // Once: a stick held as the screen locked must not stay over.
    private void RestPad()
    {
        if (padUsed)
        {
            padUsed = false;
            _ = platform.Pad(new PadState(0, 0, 0, 0, 0, 0, 0));
        }
    }

    private bool Carry(Frame frame) => frame switch
    {
        Move m => Do(() => platform.Move(m.Dx, m.Dy)),
        PointerButton b when b.Id <= MaxButton => Do(() =>
        {
            platform.Button(b.Id, b.Down);
            if (b is { Id: 0, Down: false } && !platform.InputHeld && PhoneFeatures.Contains(Feature.TextBox))
            {
                Clicked?.Invoke();
            }
        }),
        Scroll s => Do(() => platform.Scroll(s.Dx, s.Dy)),
        Zoom z => Do(() => platform.Zoom(z.Delta)),
        RunAction a => Run(a.Id),
        SetValue v when v.Value <= MaxPercent => Set(v.Control, v.Value),
        Text t when t.Kind == (byte)TextKind.Type => Do(() => platform.Type(t.Value)),
        // A colour and only a colour: held to exactly six hex digits here, before any platform sees it.
        Text t when t.Kind == (byte)TextKind.PenRgb => PenStyle.TryParseRgb(t.Value, out var rgb) && platform.PenRgb(rgb),
        // The one phone string that can end in a macro, and it is only ever a token: see AppPicker.
        Text t when t.Kind == (byte)TextKind.AppAdd => AddApp(t.Value),
        // A scene by its folder number, 1..12, and nothing else: what the scene opens is this laptop's list.
        Text t when t.Kind == (byte)TextKind.SceneRun => MacroWire.TryParseScene(t.Value, out var folder) && macros.LaunchScene(folder),
        Text t when t.Kind == (byte)TextKind.PhoneFeatures => Do(() =>
        {
            PhoneFeatures = t.Value.Split('/').ToHashSet(StringComparer.Ordinal);
            if (PhoneFeatures.Contains(Feature.XferStop))
            {
                StopKnown?.Invoke();
            }
        }),
        // A person on the phone stopped a transfer: only the one of that id, in whichever direction.
        Text t when t.Kind == (byte)TextKind.XferStop => TransferLimits.TryParseStop(t.Value, out var stopped)
            && ((Sending?.TakeStop(stopped) ?? false) | (Transfers?.TakeStop(stopped) ?? false)),
        Text t when t.Kind == (byte)TextKind.LinkId =>
            PhoneNamed is { } named && PairedLinks.IsDeviceId(t.Value) && Do(() => named(PairedLinks.AddressOf(t.Value))),
        // What the sender promises about the folder whose files follow; the receiver checks it against its own caps.
        Text t when t.Kind == (byte)TextKind.XferFolder => Transfers?.TakeFolder(t.Value) ?? false,
        // The paged list: a macro by its index in the whole list, and only once both sides named macrolist.
        Text t when t.Kind == (byte)TextKind.MacroRun =>
            MacroListOn && MacroWire.TryParseRun(t.Value, out var close, out var index) && (close ? macros.Close(index) : macros.Run(index)),
        Text t when t.Kind == (byte)TextKind.MacroListAsk =>
            MacroListOn && MacroListAsk is { } ask && MacroWire.TryParseAsk(t.Value, out var start, out var folder, out var query) && Do(() => ask(start, folder, query)),
        Text t when t.Kind == (byte)TextKind.MacroIconsAsk =>
            MacroListOn && MacroIconsAsk is { } icons && MacroWire.TryParseIconsAsk(t.Value, out var side, out var indexes) && Do(() => icons(side, indexes)),
        // Only ever "id/a" or "id/d" for an approval that waits; the broker refuses anything else.
        Text t when t.Kind == (byte)TextKind.PermAnswer => PermAnswer?.Invoke(t.Value) ?? false,
        // Seconds from "+10" or "-15", 1..600; the platform seeks the session it already reports, or drops it.
        Text t when t.Kind == (byte)TextKind.MediaSeek => MediaSeek.TryParse(t.Value, out var seconds) && platform.Seek(seconds),
        // Only "+" or "-"; anything else is dropped and counted.
        Text t when t.Kind == (byte)TextKind.MediaSwitch => MediaSwitch is { } next && t.Value is "+" or "-" && Do(() => next(t.Value == "+" ? 1 : -1)),
        // A Windows virtual-key code, 1..0xFE; any other is no key at all, and SendInput refusing it would read as a UIPI block.
        Key k when k.Code is >= 1 and <= MaxVirtualKey => Do(() => platform.Key(k.Code, k.Down)),
        // A pad frame with no pad plugged in is dropped and counted like any other id this laptop
        // cannot act on. The phone is not meant to send one before its PAD_ATTACH was answered
        // "ready", and a laptop that quietly accepted them would look to it exactly like one playing.
        PadState p => padUsed = platform.Pad(p),
        // An absolute point on the laptop screen, which only the annotator reads; outside a session it is dropped.
        Pen p => platform.Pen(p),
        // A touch on the screen the phone is viewing; a laptop that shows none drops it.
        PointAt p => platform.PointAt(p.X, p.Y),
        // The phone's answer to a capture this laptop sent it. Only the transfer waiting for one takes it.
        FileResult r => Capture?.Take(r) ?? false,
        BlobBegin b => TakeBlob(b),
        BlobChunk c => notificationBlob ? Notifications.Take(c) : Clipboard?.Take(c) ?? false,
        BlobEnd e => notificationBlob ? EndNotification(e) : !platform.PromptOpen && (Clipboard?.Take(e) ?? false),
        XferBegin x => Transfers?.Take(x) ?? false,
        XferChunk x => Transfers?.Take(x) ?? false,
        XferEnd x => Transfers?.Take(x) ?? false,
        // A status answers what this laptop sends, or is the sender cancelling what it receives; each ignores the other's ids.
        XferStatus x => (Sending?.Take(x) ?? false) | (Transfers?.Take(x) ?? false),
        _ => false,
    };

    /// <summary>The cap is null while phonenotify is not in force, so such a blob is drained before a byte of it is kept.</summary>
    private BlobReceiver Notifications => notifications ??= new BlobReceiver(
        _ => PhoneNotifyOn ? NotifyMessage.MaxBytes : null,
        (_, data, _) => PhoneNotifyOn
            && ShowPhoneNotification is { } show
            && PhoneNotification.TryDecode(notificationLabel, data, out var notification)
            && Do(() => show(notification)));

    /// <summary>A new blob ends any notification blob in progress, as <see cref="BlobReceiver"/> does; BLOB 9 goes apart from the clipboard. While a question that gives rights is on screen, the clipboard stays as it is.</summary>
    private bool TakeBlob(BlobBegin begin)
    {
        notifications?.Reset();
        notificationBlob = begin.Kind == (byte)BlobKind.PhoneNotification;
        notificationLabel = notificationBlob ? begin.Label : "";
        return notificationBlob ? Notifications.Take(begin) : !platform.PromptOpen && (Clipboard?.Take(begin) ?? false);
    }

    private bool EndNotification(BlobEnd end)
    {
        notificationBlob = false;
        var taken = Notifications.Take(end);
        notificationLabel = "";
        return taken;
    }

    private bool Run(byte id)
    {
        // Macros are a block of ids, not one each, so they are checked before the table. The phone names a
        // slot and nothing else: what that slot opens was put there on this laptop, by its own editor or from
        // its own app list, which is the whole reason a phone can be trusted with the button at all.
        // The block reaches the old grid only; a macro past it is run by TEXT 55.
        var slot = id - (byte)ActionId.MacroBase;
        if (slot >= 0 && slot < IMacroRunner.LegacySlots)
        {
            return macros.Run(slot);
        }

        // The close block on the same terms: a slot, and the laptop decides what that slot is.
        var closing = id - (byte)ActionId.MacroCloseBase;
        if (closing >= 0 && closing < IMacroRunner.LegacySlots)
        {
            return macros.Close(closing);
        }

        // An id the enum does not name is rejected here, so no platform is ever handed one; an id it names but
        // a laptop cannot do falls to that platform's own table, which drops it.
        var action = (ActionId)id;
        if (!Enum.IsDefined(action))
        {
            return false;
        }

        var handled = Perform(action);
        if (handled)
        {
            NoteCaptureState(action);
        }

        return handled;
    }

    private bool Perform(ActionId action) =>
        action switch
        {
            ActionId.Sleep or ActionId.Hibernate or ActionId.Restart or ActionId.ShutDown or ActionId.PowerCancel => Power?.Run(action) ?? false,
            ActionId.PadAttach => Answer(platform.AttachPad()),
            ActionId.PadDetach => Answer(platform.DetachPad()),
            // The capture lists its folders before the shortcut is pressed, so the press can be told apart from them.
            ActionId.CaptureRegion or ActionId.CaptureScreen or ActionId.CaptureRecord when Capture is { } capture =>
                capture.Run(action, () => platform.Run(action)),
            ActionId.CaptureCancel => Cancel(),
            ActionId.MacrosWatch => Watch(true),
            ActionId.MacrosUnwatch => Watch(false),
            ActionId.AppsList => Apps?.List() ?? false,
            ActionId.AppsCancel => Apps?.Cancel() ?? false,
            ActionId.OpenAppsList => OpenApps?.Invoke() ?? false,
            ActionId.ScreenPeek => Annotating?.Invoke() == true && (ScreenPeek?.Invoke() ?? false),
            ActionId.Goodbye => Goodbye is { } goodbye && Do(goodbye),
            _ => platform.Run(action),
        };

    /// <summary>Runs after the action was handled, so a recording that never started is never reported.</summary>
    private void NoteCaptureState(ActionId action)
    {
        if (action == ActionId.CaptureRecord)
        {
            recording = !recording;
            recordingSince = Clock();
            CaptureStateReply?.Invoke(recording ? CaptureStateToken.Recording : CaptureStateToken.Idle);
        }
        else if (action == ActionId.CaptureCancel && recording && Clock() - recordingSince < CancelRecordingWindowMs)
        {
            recording = false;
            CaptureStateReply?.Invoke(CaptureStateToken.Idle);
        }
    }

    private bool AddApp(string token)
    {
        if (Apps is not { } apps)
        {
            return false;
        }

        // A phone with only the old grid would never show a macro past it, so to that phone the list is full there.
        AppAddReply?.Invoke(apps.Add(token, MacroListOn ? IMacroRunner.MaxMacros : IMacroRunner.LegacySlots));
        return true;
    }

    private bool Watch(bool open)
    {
        if (MacroWatch is not { } watch)
        {
            return false;
        }

        watch(open);
        return true;
    }

    private bool Set(byte control, byte percent) => (ControlId)control switch
    {
        ControlId.CaptureTarget => Capture?.SetTarget(percent) ?? false,
        ControlId.Clipboard => Clipboard?.SetShared(percent) ?? false,
        ControlId.ForegroundWatch => ForegroundWatch is { } watch && percent <= 1 && Do(() => watch(percent == 1)),
        ControlId.DashWatch => DashWatch is { } dash && percent <= MaxDashWatch && Do(() => dash(percent)),
        ControlId.Developer => Developer is { } developer && percent <= 1 && Do(() => developer(percent == 1)),
        ControlId.SpeedTest => SpeedTest is { } speed && percent <= 1 && Do(() => speed(percent == 1)),
        ControlId.AutoLock => AutoLock is { } autoLock && percent <= 1 && Do(() => autoLock(percent == 1)),
        var id => Enum.IsDefined(id) && platform.Set(id, percent),
    };

    /// <summary>The overlay's Escape is the platform's; the watch it may cut short is the capture's.</summary>
    private bool Cancel()
    {
        var handled = platform.Run(ActionId.CaptureCancel);
        Capture?.Cancel();
        return handled;
    }

    /// <summary>
    /// Sends the pad's state back to the phone. Always handled, even for "no-driver": the ask was
    /// understood and answered, and a phone that heard nothing could not tell a laptop without the driver
    /// from one too old to know the id at all — which are two different things to put on its screen.
    /// </summary>
    private bool Answer(string status)
    {
        PadStatusReply?.Invoke(status);
        return true;
    }

    private static bool Do(Action action)
    {
        action();
        return true;
    }
}
