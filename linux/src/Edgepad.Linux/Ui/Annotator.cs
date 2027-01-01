using System.Globalization;
using Avalonia;
using Avalonia.Threading;
using Edgepad.Annotation;
using Edgepad.Platform;
using Edgepad.Power;
using Edgepad.Protocol;

namespace Edgepad.Ui;

/// <summary>
/// One connection's annotate and sign sessions: the strokes, the overlay that shows them, and the signature export,
/// as the Windows and Mac apps have them. Frames arrive on the session's reader and change the board there, under a
/// lock, so each one can be counted as taken or dropped at once; the window lives on the UI thread and only ever
/// reads a copy.
/// <para>
/// There is one overlay for the app, built hidden when the tray starts (<see cref="StartUi"/>), because the screen
/// size the phone needs is read through a window and the session may start before any stroke. Whether annotate is
/// offered (TEXT 9) is decided then, before a phone could ask: the window must be an X11 one (always so with Avalonia
/// 12.2.1 on Linux, which only has an X11 backend, so Wayland means XWayland), the X server must take an empty input
/// shape, and a compositor must make it see-through. If showing it fails later, annotate is turned off and the phone
/// told again. Best effort: whether a Wayland compositor keeps an XWayland window above its own, and passes clicks
/// through it, is UNKNOWN (docs/LINUX.md).
/// </para>
/// </summary>
internal sealed class Annotator : IDisposable
{
    private readonly Lock gate = new();
    private readonly StrokeBoard board = new();

    /// <summary>Whether Annotate (not Sign) is open now.</summary>
    public bool Annotating
    {
        get
        {
            lock (gate)
            {
                return board.Mode == BoardMode.Annotate;
            }
        }
    }

    // Set once, on the session's reader, before the first frame is read.
    private Action<Frame>? send;

    // Set with it: whether this session's TEXT 9 names the running-apps watch.
    private bool offersRunning;
    private int disposed;
    private int posted;

    /// <summary>The laser's redraw timer at screen rate; runs only while a laser shows. UI thread only.</summary>
    private DispatcherTimer? laserTick;

    /// <summary>The primary screen in physical pixels, read on the UI thread; null until the UI is up.</summary>
    private static volatile PrimaryScreen? primary;

    /// <summary>Set once the UI thread is running, so posts to it are ever served.</summary>
    private static volatile bool uiUp;

    /// <summary>Whether the overlay can be shown: set by <see cref="StartUi"/>, cleared when showing it fails.</summary>
    private static volatile bool annotating;

    /// <summary>Only touched on the UI thread.</summary>
    private static AnnotationOverlay? overlay;

    private static nuint overlayWindow;

    /// <summary>The overlay's X window, which covers the screen but hides nothing; 0 before it is built.</summary>
    internal static nuint OverlayWindow => Volatile.Read(ref overlayWindow);

    /// <summary>The session whose strokes the overlay shows, so a replaced session cannot hide the new one's. UI thread only.</summary>
    private static Annotator? owner;

    /// <summary>Raised on the UI thread when the screen or what is offered changes.</summary>
    private static event Action? Changed;

    /// <summary>
    /// The TEXT 9 tokens for a laptop that can, or cannot, show the overlay and see macro apps' windows. Capture is
    /// always offered.
    /// </summary>
    internal static string Features(bool annotate, bool running = false, bool clipboard = false, bool apps = false, bool notify = false, PowerCaps power = PowerCaps.None, bool foreground = false, bool appKind = false, bool openApps = false, bool navKeys = false, bool seek = false, bool annotate2 = false, bool mediaSwitch = false, bool screenPeek = false, bool macroFolders = false, bool qrPair = false, bool bigFiles = false, bool phoneNotify = false, bool autoLock = false, bool folders = false, bool macroList = false, bool wake = false)
    {
        var features = annotate ? $"{Feature.Annotate}/{Feature.Capture}" : Feature.Capture;
        features = running ? $"{features}/{Feature.Running}" : features;
        features = clipboard ? $"{features}/{Feature.Clipboard}" : features;
        features = apps ? $"{features}/{Feature.Apps}" : features;
        features = notify ? $"{features}/{Feature.Notify}" : features;
        features = power != PowerCaps.None ? $"{features}/{PowerControl.Features(power)}" : features;
        features = foreground ? $"{features}/{Feature.Foreground}" : features;
        features = appKind ? $"{features}/{Feature.AppKind}" : features;
        features = openApps ? $"{features}/{Feature.OpenApps}" : features;
        features = navKeys ? $"{features}/{Feature.NavKeys}" : features;
        features = seek ? $"{features}/{Feature.Seek}" : features;
        features = annotate2 ? $"{features}/{Feature.Annotate2}" : features;
        features = mediaSwitch ? $"{features}/{Feature.MediaSwitch}" : features;
        features = screenPeek ? $"{features}/{Feature.ScreenPeek}" : features;
        features = macroFolders ? $"{features}/{Feature.MacroFolders}" : features;
        features = qrPair ? $"{features}/{Feature.QrPair}" : features;
        features = bigFiles ? $"{features}/{Feature.BigFiles}" : features;
        features = phoneNotify ? $"{features}/{Feature.PhoneNotify}" : features;
        features = autoLock ? $"{features}/{Feature.AutoLock}" : features;
        features = folders ? $"{features}/{Feature.Folders}" : features;
        features = macroList ? $"{features}/{Feature.MacroList}" : features;
        return wake ? $"{features}/{Feature.Wake}" : features;
    }

    /// <summary>The primary screen's place and size in the desktop, in pixels; null before the UI is up.</summary>
    internal static (int X, int Y, int Width, int Height)? PrimaryBounds =>
        primary is { Bounds: var b } ? (b.X, b.Y, b.Width, b.Height) : null;

    /// <summary>Tells every connected phone the features again, after the clipboard switch moved.</summary>
    internal static void FeaturesChanged() => Changed?.Invoke();

    /// <summary>
    /// Why the overlay cannot be used, or null when it can: the window is not an X11 one, there is no compositor
    /// (the window would cover the screen opaque), or the input shape could not be set (it would eat every click).
    /// <paramref name="clickThrough"/> is only tried on an X11 window.
    /// </summary>
    internal static string? Refusal(string? handleDescriptor, bool transparent, Func<bool> clickThrough) =>
        handleDescriptor != "XID" ? $"the window is not an X11 one ({handleDescriptor ?? "no handle"})"
        : !transparent ? "no compositor is running, so the window could not be see-through"
        : !clickThrough() ? "the X server did not take an empty input shape (no SHAPE 1.1, or no display)"
        : null;

    /// <summary>
    /// Builds the overlay, hidden, reads the primary screen and decides whether annotate is offered. Once, on the UI
    /// thread, when the tray starts; sessions that began before it are told the outcome.
    /// </summary>
    public static void StartUi()
    {
        uiUp = true;
        var session = Environment.GetEnvironmentVariable("XDG_SESSION_TYPE") ?? "unknown";
        try
        {
            var window = new AnnotationOverlay();
            overlay = window;
            ReadPrimary(window);
            if (window.Screens is { } screens)
            {
                screens.Changed += (_, _) =>
                {
                    ReadPrimary(window);
                    Changed?.Invoke();
                };
            }

            var refusal = window.Prepare();
            if (window.TryGetPlatformHandle() is { HandleDescriptor: "XID" } handle)
            {
                Volatile.Write(ref overlayWindow, (nuint)handle.Handle);
            }

            annotating = refusal is null;
            Log.Write(refusal is null
                ? $"Annotate is offered ({session} session, through X11)"
                : $"Annotate is not offered ({session} session): {refusal}");
        }
        catch (Exception e)
        {
            Log.Write($"The annotation overlay could not be built, so annotate is not offered ({session} session): {e}");
        }

        uiDecided = true;
        Changed?.Invoke();
    }

    /// <summary>Set once <see cref="StartUi"/> has decided whether annotate is offered, so TEXT 24 never blames it early.</summary>
    private static volatile bool uiDecided;

    /// <summary>Whether /dev/uinput cannot be opened; capture then presses nothing.</summary>
    private static volatile bool inputBlocked;

    /// <summary>The session's word on /dev/uinput. Tells every connected phone TEXT 24 again when it flipped.</summary>
    internal static void InputBlocked(bool blocked)
    {
        if (inputBlocked != blocked)
        {
            inputBlocked = blocked;
            Changed?.Invoke();
        }
    }

    /// <summary>
    /// The TEXT 24 payload: "feature:reason" entries joined by "/", empty for none. Annotate is unsupported when the
    /// overlay was refused (no X11 window, as on Wayland); capture needs /dev/uinput for its shortcut keys.
    /// </summary>
    internal static string Unavailable(bool decided, bool annotate, bool blocked)
    {
        var entries = new List<string>(2);
        if (decided && !annotate)
        {
            entries.Add($"{Feature.Annotate}:{UnavailableReason.Unsupported}");
        }

        if (blocked)
        {
            entries.Add($"{Feature.Capture}:{UnavailableReason.NoPermission}");
        }

        return string.Join('/', entries);
    }

    /// <summary>
    /// Sends TEXT 9 and TEXT 10 through <paramref name="sink"/>, now and whenever they change, and keeps it for the
    /// TEXT 11 answers. On the session's reader, after the handshake: a dead socket here ends the session.
    /// <paramref name="running"/> says this session's TEXT 9 may name the running-apps watch.
    /// </summary>
    public void Start(Action<Frame> sink, bool running)
    {
        send = sink;
        offersRunning = running;
        Changed += OnChanged;
        Report();
    }

    /// <summary>One PEN frame. False means dropped, by the board's rules.</summary>
    public bool Handle(Pen pen)
    {
        bool taken;
        bool shown;
        lock (gate)
        {
            taken = board.Pen(pen.X, pen.Y, pen.State);
            shown = board.Mode == BoardMode.Annotate;
        }

        // Signing draws nothing here, so its points cost no repaint.
        if (taken && shown)
        {
            Redraw();
        }

        return taken;
    }

    /// <summary>The colour of the next stroke. False when the index is not in the palette.</summary>
    public bool SetColour(byte index)
    {
        lock (gate)
        {
            return board.SetColour(index);
        }
    }

    /// <summary>The colour of the next stroke from PEN_RGB, already held to six hex digits by the dispatcher.</summary>
    public bool SetRgb(int rgb)
    {
        lock (gate)
        {
            return board.SetRgb(rgb);
        }
    }

    /// <summary>The width of the next stroke, 1..100. False when it is not.</summary>
    public bool SetWidth(byte width)
    {
        lock (gate)
        {
            return board.SetWidth(width);
        }
    }

    /// <summary>The opacity of the next stroke in percent, 10..100. False when it is not.</summary>
    public bool SetOpacity(byte opacity)
    {
        lock (gate)
        {
            return board.SetOpacity(opacity);
        }
    }

    /// <summary>One of the annotate and sign actions, 40..51. False means dropped.</summary>
    public bool Run(ActionId id)
    {
        if (id == ActionId.SignSave)
        {
            return SaveSignature();
        }

        // A phone that has not yet heard annotate was turned off: nothing could show its strokes.
        if (id == ActionId.AnnotateBegin && !annotating)
        {
            return false;
        }

        bool taken;
        lock (gate)
        {
            taken = board.Apply(id);
        }

        if (taken)
        {
            Redraw();
        }

        return taken;
    }

    /// <summary>
    /// Ends whatever is open and takes the overlay down. Called from the session's own cleanup, so a phone that
    /// vanishes mid-drawing leaves no layer over the owner's screen.
    /// </summary>
    public void Dispose()
    {
        if (Interlocked.Exchange(ref disposed, 1) != 0)
        {
            return;
        }

        Changed -= OnChanged;
        lock (gate)
        {
            board.End();
        }

        // A post, so the window is only ever touched on the UI thread; a drain still queued runs first and sees the
        // session gone.
        Post(Remove);
    }

    private static void ReadPrimary(AnnotationOverlay window)
    {
        // Some X setups mark no output primary; the first one is then the one the phone's span maps to.
        var screens = window.Screens;
        var screen = screens?.Primary ?? (screens?.All is { Count: > 0 } all ? all[0] : null);
        primary = screen is null ? null : new PrimaryScreen(screen.Bounds);
    }

    /// <summary>
    /// Runs <paramref name="work"/> on the UI thread, when there is one. Nothing may escape a post: it would end the
    /// app from inside its loop.
    /// </summary>
    private static void Post(Action work)
    {
        if (!uiUp)
        {
            return;
        }

        try
        {
            Dispatcher.UIThread.Post(() =>
            {
                try
                {
                    work();
                }
                catch (Exception e)
                {
                    Log.Write($"Annotation work on the UI thread failed: {e}");
                }
            });
        }
        catch (Exception e) when (e is InvalidOperationException or ObjectDisposedException)
        {
            // The UI loop has gone, so Edgepad is quitting, and the window goes with the process.
        }
    }

    private void OnChanged() => _ = Task.Run(() =>
    {
        try
        {
            Report();
        }
        catch (Exception e)
        {
            // A dead link is the reader's to notice and end; a lost report costs nothing more.
            Log.Write($"The screen size or features could not be sent: {e.Message}");
        }
    });

    private void Report()
    {
        if (Volatile.Read(ref disposed) != 0 || send is not { } sink)
        {
            return;
        }

        sink(new Text((byte)TextKind.Features, Features(annotating, offersRunning, ClipboardSetting.Enabled, apps: true, notify: NotifySetting.Enabled && !NotificationMonitor.Refused, power: LinuxPower.Shared.Caps, foreground: LinuxForeground.Offered, appKind: LinuxForeground.Offered, openApps: LinuxForeground.Offered, navKeys: true, seek: true, annotate2: annotating, mediaSwitch: true, screenPeek: LinuxScreenPeek.Available, macroFolders: true, qrPair: true, bigFiles: true, phoneNotify: PhoneNotifySetting.Shared.Enabled, autoLock: LinuxAutoLock.Available, folders: true, macroList: true, wake: WakeSetting.Shared.Enabled)));
        var unavailable = new[] { Unavailable(uiDecided, annotating, inputBlocked) }.Concat(SwitchedOff()).Where(entry => entry.Length > 0);
        sink(new Text((byte)TextKind.Unavailable, string.Join('/', unavailable)));
        if (primary is { } screen)
        {
            sink(new Text(
                (byte)TextKind.ScreenSize,
                string.Create(CultureInfo.InvariantCulture, $"{screen.Bounds.Width}/{screen.Bounds.Height}")));
        }
    }

    /// <summary>This laptop's switches that are off, so the phone does not show them as missing.</summary>
    private static IEnumerable<string> SwitchedOff()
    {
        if (!ClipboardSetting.Enabled)
        {
            yield return $"{Feature.Clipboard}:{UnavailableReason.Off}";
        }

        if (!NotifySetting.Enabled)
        {
            yield return $"{Feature.Notify}:{UnavailableReason.Off}";
        }

        if (!PhoneNotifySetting.Shared.Enabled)
        {
            yield return $"{Feature.PhoneNotify}:{UnavailableReason.Off}";
        }
    }

    private bool SaveSignature()
    {
        Stroke[] strokes;
        lock (gate)
        {
            if (board.Mode != BoardMode.Sign)
            {
                return false;
            }

            // Finished strokes never change again, so the copy can share them.
            strokes = [.. board.Strokes];
        }

        // Answered here, on the reader like the pad's status, when there is nothing to render or nowhere to render
        // it: no ink means no file and no clipboard, and with no UI thread the export would never run.
        if (strokes.Length == 0 || !uiUp)
        {
            send?.Invoke(new Text((byte)TextKind.SignStatus, strokes.Length == 0 ? SignStatus.Empty : SignStatus.Failed));
            return true;
        }

        // Rendering needs Avalonia's renderer and the clipboard its UI thread.
        Post(() => _ = ExportAsync(strokes));
        return true;
    }

    /// <summary>
    /// Asks the UI thread for a repaint. One post in flight at a time: a finger sends a point every few milliseconds
    /// and only the newest board is worth drawing.
    /// </summary>
    private void Redraw()
    {
        if (Interlocked.Exchange(ref posted, 1) == 0)
        {
            Post(Drain);
        }
    }

    /// <summary>
    /// Draws the newest board on the UI thread, or takes the overlay down when there is nothing to show. The gate is
    /// cleared first, so a point that lands while this draws wins a post of its own.
    /// </summary>
    private void Drain()
    {
        Volatile.Write(ref posted, 0);
        var (strokes, laser, pens, live) = Volatile.Read(ref disposed) != 0 ? (null, null, [], false) : Snapshot();
        if (strokes is null)
        {
            Remove();
            return;
        }

        SetLaserTick(live);

        if (!annotating || overlay is not { } window || primary is not { } screen)
        {
            return;
        }

        try
        {
            window.Present(strokes, laser, pens, screen.Bounds);
            owner = this;
        }
        catch (Exception e)
        {
            // Logged once: annotate is off from here on, and every phone is told so.
            Log.Write($"The annotation overlay could not be shown, so annotate is turned off: {e}");
            annotating = false;
            owner = null;
            Changed?.Invoke();

            // Last: if the half-shown window cannot even be hidden, the post's own catch logs that.
            window.Withdraw();
        }
    }

    /// <summary>
    /// What the overlay should show: the strokes (null when it should not be up), the laser's frame, and whether
    /// the laser still shows anything.
    /// </summary>
    private (Stroke[]? Strokes, LaserFrame? Laser, PenLine[] Pens, bool Live) Snapshot()
    {
        lock (gate)
        {
            if (board.Mode != BoardMode.Annotate)
            {
                return (null, null, [], false);
            }

            var now = board.NowMs;
            board.Prune(now);

            // Laser pen lines: the ones fading, and the one under the finger at full strength.
            var pens = new List<PenLine>();
            if (primary is { } screen)
            {
                var (width, height) = (screen.Bounds.Width, screen.Bounds.Height);
                foreach (var faded in board.Fading)
                {
                    if (LaserGeometry.PenAlpha(now, faded.ReleasedMs) is > 0f and var alpha)
                    {
                        pens.Add(new PenLine(faded.Path(width, height), faded.LaserRadiusPx(height), alpha));
                    }
                }

                if (board.Active is { Tool: StrokeTool.LaserPen } held)
                {
                    pens.Add(new PenLine(held.Path(width, height), held.LaserRadiusPx(height), 1f));
                }
            }

            // The stroke under the finger is still growing on the reader, so it alone is copied.
            if (board.Active is not { } active)
            {
                return ([.. board.Strokes], null, [.. pens], board.LaserVisible(now));
            }

            if (active.IsLaser)
            {
                return ([.. board.Strokes], LaserFrameOf(active, now), [.. pens], board.LaserVisible(now));
            }

            // The eraser and the laser pen draw nothing as strokes: the eraser's catch is already off the board, and
            // the pen's line is in the pen lines.
            if (active.Tool is StrokeTool.Eraser or StrokeTool.LaserPen)
            {
                return ([.. board.Strokes], null, [.. pens], board.LaserVisible(now));
            }

            var copy = new Stroke(active.Tool, active.Style);
            copy.Points.AddRange(active.Points);
            return ([.. board.Strokes, copy], null, [.. pens], board.LaserVisible(now));
        }
    }

    /// <summary>The laser's picture now, or null once it has faded out. Called under the gate.</summary>
    private static LaserFrame? LaserFrameOf(Stroke stroke, long now)
    {
        var visibility = LaserGeometry.Visibility(now, stroke.LastEventMs);
        if (visibility <= 0f || primary is not { } screen)
        {
            return null;
        }

        var (width, height) = (screen.Bounds.Width, screen.Bounds.Height);
        var path = stroke.Path(width, height);
        if (path.Length == 0)
        {
            return null;
        }

        var radius = stroke.LaserRadiusPx(height);
        var (points, ages) = stroke.Trail(width, height, now);
        // Outline takes the half-width; the factors are widths.
        var outline = LaserGeometry.Outline(points, ages, radius * LaserGeometry.TrailWidthFactor / 2f);
        var halo = LaserGeometry.Outline(points, ages, radius * LaserGeometry.TrailHaloWidthFactor / 2f);

        // From nothing at the oldest point to the full colour at the dot.
        var tail = (byte)Math.Round(255f * Math.Clamp(1f - ((ages.Length > 0 ? ages[0] : 0f) / Stroke.TrailWindowMs), 0f, 1f));
        return new LaserFrame(path[^1], radius, visibility, outline, points.Length > 0 ? points[0] : path[^1], tail, halo);
    }

    /// <summary>Runs the 16 ms redraw timer exactly while a laser shows, then stops it. UI thread.</summary>
    private void SetLaserTick(bool live)
    {
        if (!live)
        {
            laserTick?.Stop();
            return;
        }

        laserTick ??= new DispatcherTimer(TimeSpan.FromMilliseconds(16), DispatcherPriority.Render, (_, _) => Redraw());
        laserTick.Start();
    }

    /// <summary>Hides the overlay if it is showing this session's strokes. UI thread.</summary>
    private void Remove()
    {
        if (owner != this)
        {
            return;
        }

        owner = null;
        laserTick?.Stop();
        overlay?.Withdraw();
    }

    /// <summary>The export, on the UI thread. Every outcome is answered, so the phone never waits on nothing.</summary>
    private async Task ExportAsync(Stroke[] strokes)
    {
        // The session ended while this was queued: its strokes are discarded, and there is no one to answer.
        if (Volatile.Read(ref disposed) != 0)
        {
            return;
        }

        string status;
        try
        {
            status = await SaveAsync(strokes);
        }
        catch (Exception e)
        {
            Log.Write($"A signature could not be saved: {e.Message}");
            status = SignStatus.Failed;
        }

        // The reply is a socket write, and one to a phone that has stopped reading blocks: not on the UI thread.
        var sink = send;
        _ = Task.Run(() =>
        {
            try
            {
                sink?.Invoke(new Text((byte)TextKind.SignStatus, status));
            }
            catch (Exception e)
            {
                Log.Write($"The signature status could not be sent: {e.Message}");
            }
        });
    }

    private static async Task<string> SaveAsync(Stroke[] strokes)
    {
        if (primary is not { } screen)
        {
            Log.Write("A signature could not be saved: the screen size is not known");
            return SignStatus.Failed;
        }

        if (SignatureExport.Render(strokes, screen.Bounds.Width, screen.Bounds.Height) is not { } png)
        {
            return SignStatus.Empty;
        }

        var path = SignatureFile.WriteNew(SignatureExport.Folder(), SignatureFile.Stem(DateTime.Now), png);
        Log.Write($"Signature saved to {path}");
        if (!await SignatureExport.CopyAsync(overlay, png))
        {
            Log.Write("The signature was saved but could not be put on the clipboard");
            return SignStatus.Failed;
        }

        return SignStatus.Saved;
    }

    /// <summary>The primary screen's bounds, in physical pixels.</summary>
    private sealed record PrimaryScreen(PixelRect Bounds);
}
