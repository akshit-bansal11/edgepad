using Edgepad.Dispatch;
using Edgepad.Input;
using Edgepad.Macros;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad.Platform;

/// <summary>
/// Linux's half of the <see cref="Dispatcher"/>, one per session: what each action, control and input frame does to
/// this desktop. Keys, pointer and typing go to the uinput device (<see cref="LinuxInput"/>), the gamepad to a second
/// one plugged in when the phone asks (<see cref="LinuxPad"/>), levels and media to the sound server, logind and
/// MPRIS, and macros to the shared <see cref="MacroStore"/> with <see cref="LinuxLauncher"/>.
///
/// Everything slow (starting wpctl, a D-Bus call, loginctl) is posted to <see cref="Worker"/> and answers true at
/// once, so the session's reader never waits on it; the cost is that a frame whose work then fails is not counted as
/// dropped. Pen, the annotate and sign actions and the pen colour go to the session's <see cref="Annotator"/>, best
/// effort (docs/LINUX.md). Disposing releases whatever the phone still holds down, unplugs the pad, takes the overlay
/// down and stops the threads.
/// </summary>
internal sealed partial class LinuxPlatform : IPlatform, IMacroRunner, IDisposable
{
    private const int BrightnessStep = 10;

    // Windows virtual-key codes, for the keys that are the same on every desktop.
    private const ushort VkEscape = 0x1B;
    private const ushort VkAlt = 0x12;
    private const ushort VkTab = 0x09;
    private const ushort VkShift = 0x10;
    private const ushort VkControl = 0x11;
    private const ushort Vk0 = 0x30;
    private const ushort VkMute = 0xAD;
    private const ushort VkVolumeDown = 0xAE;
    private const ushort VkVolumeUp = 0xAF;
    private const ushort VkNext = 0xB0;
    private const ushort VkPrevious = 0xB1;
    private const ushort VkPlayPause = 0xB3;

    // The virtual keyboard and pointer, made by Open once the phone is admitted, so a phone that is refused (an untrusted
    // one reconnecting, a wrong PIN) never makes a keyboard appear and vanish. Kept after Dispose, which empties it.
    private LinuxInput? input;
    private readonly LinuxPad pad = new();
    private readonly DesktopEnvironment desktop = Desktop.Detect(Environment.GetEnvironmentVariable("XDG_CURRENT_DESKTOP"));
    private readonly Audio speakers = new(microphone: false);
    private readonly Audio microphone = new(microphone: true);
    private readonly Backlight backlight = new();
    private readonly Mpris mpris = new();
    private readonly Annotator annotator = new();

    /// <summary>Whether Annotate is open now; screen peeks are answered only then.</summary>
    public bool Annotating => annotator.Annotating;
    private readonly LinuxDisplayModes displayModes = new(
        Environment.GetEnvironmentVariable("WAYLAND_DISPLAY"), Environment.GetEnvironmentVariable("DISPLAY"));
    private static readonly MacroStore macros = new(
        Path.Combine(Xdg.ConfigFolder, "macros.txt"), new LinuxLauncher(), windows: new LinuxMacroWindows());
    private readonly Worker worker;
    private readonly CaptureOverlay capture = new(() => Environment.TickCount64);
    private readonly Lock reporting = new();
    private StateReporter? reporter;
    private MacroOpenWatcher? openApps;
    private bool ended;

    // Whether the app switcher's Alt is down, so Next and Previous without a Begin are dropped, not a bare Tab. Only
    // the session's reader touches it.
    private bool switching;

    // Typing and keys posted to the worker and not yet done. A key counts too, so a key-up that arrives once the text
    // is done cannot overtake its own key-down still in the queue.
    private int queued;

    // Asked before each input while a view is open, and before each capture. Never remembered.
    private readonly Func<bool> locked;
    private readonly ScreenLock? screenLock;
    private int views;

    public LinuxPlatform(Func<bool>? locked = null)
    {
        screenLock = locked is null ? new ScreenLock() : null;
        this.locked = locked ?? screenLock!.Locked;
        worker = new Worker(Apply);
    }

    /// <summary>A view is open and the screen may not be shown. With no view open, a phone can still type the password.</summary>
    public bool InputHeld => Volatile.Read(ref views) > 0 && locked();

    /// <summary>A screen view began; <see cref="EndScreenView"/> ends it.</summary>
    public void BeginScreenView() => Interlocked.Increment(ref views);

    public void EndScreenView() => Interlocked.Decrement(ref views);

    // No input frame is read before the handshake admits the phone, which is when Open runs.
    private LinuxInput Device => Volatile.Read(ref input) ?? throw new InvalidOperationException("Input arrived before the phone was admitted");

    /// <summary>Makes the virtual input device, once, when the handshake admits the phone. Nothing after Dispose.</summary>
    public void Open()
    {
        lock (reporting)
        {
            if (!ended && input is null)
            {
                Volatile.Write(ref input, new LinuxInput());
            }
        }
    }

    public void Move(int dx, int dy) => Device.Move(dx, dy);

    /// <summary>In order like a key: a click overtaking queued text would move the focus the text is meant for.</summary>
    public void Button(byte id, bool down) => InOrder(() => Device.Button(id, down));

    /// <summary>
    /// On the worker: the bus call waits on the player, so this answers true once the seek is passed on, not whether a
    /// player moved (see <see cref="IPlatform.Seek"/>).
    /// </summary>
    public bool Seek(int seconds)
    {
        worker.Post(() => mpris.SeekBy(seconds));
        return true;
    }

    /// <summary>
    /// TEXT MEDIA_SWITCH: on the worker, pins the next (+1) or previous (-1) player and has the new card sent at once.
    /// </summary>
    public void SwitchMedia(int delta) =>
        worker.Post(() =>
        {
            if (mpris.Switch(delta))
            {
                StateReporter? current;
                lock (reporting)
                {
                    current = reporter;
                }

                current?.Refresh();
            }
        });

    public void Scroll(int dx, int dy) => Device.Scroll(dx, dy);

    public void Zoom(int delta) => Device.Zoom(delta);

    /// <summary>On the worker: typing can wait on localectl, a clipboard tool and the paste's restore.</summary>
    public void Type(string text) => Queue(() =>
    {
        // Asked again: the screen may have locked while this waited its turn.
        if (!InputHeld)
        {
            Device.Type(text);
        }
    });

    /// <summary>Direct, unless text or a key is still queued, which a KEY frame (an Enter after the text) must not overtake.</summary>
    public void Key(ushort code, bool down) => InOrder(() => Device.Key(code, down));

    /// <summary>The actions that only let go or call something off, which a locked screen never stops.</summary>
    internal static bool LetsGo(ActionId id) => id is ActionId.AppSwitchEnd or ActionId.CaptureCancel or ActionId.AnnotateEnd;

    public bool Run(ActionId id)
    {
        // A capture is a picture of the screen, so it asks with or without a view.
        var capturing = id is ActionId.CaptureRegion or ActionId.CaptureScreen or ActionId.CaptureRecord;
        if (capturing ? locked() : !LetsGo(id) && InputHeld)
        {
            return false;
        }

        switch (id)
        {
            case ActionId.MuteToggle:
                return Press(VkMute);
            case ActionId.VolumeUp:
                return Press(VkVolumeUp);
            case ActionId.VolumeDown:
                return Press(VkVolumeDown);
            case ActionId.PlayPause:
                return Player("PlayPause", VkPlayPause);
            case ActionId.NextTrack:
                return Player("Next", VkNext);
            case ActionId.PreviousTrack:
                return Player("Previous", VkPrevious);
            case ActionId.NavBack:
            case ActionId.NavForward:
                InOrder(() => Device.SideClick(id == ActionId.NavBack));
                return true;
            case ActionId.MicMuteToggle:
                worker.Post(() => microphone.ToggleMute());
                return true;
            case ActionId.Lock:
                // The caller's own session, with no argument. The desktop's screen locker answers the signal.
                worker.Post(() => Proc.Run("loginctl", ["lock-session"]));
                return true;
            case ActionId.TaskView:
            case ActionId.ShowDesktop:
            case ActionId.Search:
            case ActionId.Notifications:
            case ActionId.DesktopLeft:
            case ActionId.DesktopRight:
                // A desktop with no known chord for it drops the action: the dispatcher counts a false.
                return Desktop.Chord(desktop, id) is { } shortcut && Keys(() => Device.Chord(shortcut));
            case ActionId.CaptureRegion:
            case ActionId.CaptureScreen:
            case ActionId.CaptureRecord:
                return Capture(id);
            case ActionId.CaptureCancel:
                // Only a screenshot tool still waiting is dismissed; a recording that is running is never touched,
                // since its shortcut is a toggle and Escape does not stop it.
                if (capture.Cancel())
                {
                    worker.Post(() => Tap(VkEscape));
                }

                return true;
            case ActionId.AppSwitchBegin:
                // Alt stays down across frames, as a three-finger swipe keeps the switcher open; released by End or
                // by the session ending.
                switching = true;
                return Keys(() =>
                {
                    Device.Key(VkAlt, true);
                    Device.Key(VkTab, true);
                    Device.Key(VkTab, false);
                });
            case ActionId.AppSwitchNext:
                return switching && Keys(() => Tap(VkTab));
            case ActionId.AppSwitchPrevious:
                return switching && Keys(() => Tap(VkShift, VkTab));
            case ActionId.AppSwitchEnd:
                switching = false;
                return Keys(() => Device.Key(VkAlt, false));
            case ActionId.ZoomReset:
                return Keys(() => Tap(VkControl, Vk0));
            case ActionId.BrightnessUp:
                return backlight.Available && Do(() => worker.Post(() => backlight.Step(BrightnessStep)));
            case ActionId.BrightnessDown:
                return backlight.Available && Do(() => worker.Post(() => backlight.Step(-BrightnessStep)));
            case ActionId.AnnotateBegin:
            case ActionId.AnnotateEnd:
            case ActionId.AnnotateUndo:
            case ActionId.AnnotateClear:
            case ActionId.ToolPen:
            case ActionId.ToolHighlighter:
            case ActionId.ToolLine:
            case ActionId.ToolArrow:
            case ActionId.ToolRectangle:
            case ActionId.ToolEllipse:
            case ActionId.ToolLaser:
            case ActionId.ToolLaserTrail:
            case ActionId.ToolEraser:
            case ActionId.ToolLaserPen:
            case ActionId.SignBegin:
            case ActionId.SignSave:
                // The annotator decides which of these the current mode allows; a tool while signing is dropped.
                return annotator.Run(id);
            default:
                // The pad actions never get here, the dispatcher answers them.
                return false;
        }
    }

    /// <summary>The phone's SET NOTIFY, true for 1. Set by the host before the session starts.</summary>
    public Action<bool>? NotifyRequested { get; set; }

    public bool Set(ControlId control, byte percent)
    {
        switch (control)
        {
            case ControlId.Volume:
            case ControlId.MicLevel:
            case ControlId.MediaPosition:
                worker.Set(control, percent);
                return true;
            case ControlId.Brightness:
                // A desktop PC has no panel to dim.
                if (!backlight.Available)
                {
                    return false;
                }

                worker.Set(control, percent);
                return true;
            case ControlId.PenColor:
                return annotator.SetColour(percent);
            // As the phone sent them; the board refuses what is out of range, 0 for the width included.
            case ControlId.PenWidth:
                return annotator.SetWidth(percent);
            case ControlId.PenOpacity:
                return annotator.SetOpacity(percent);
            case ControlId.Notify:
                // 1 or 0; the session that owns this platform decides what it means. Anything else is dropped.
                if (percent > 1)
                {
                    return false;
                }

                NotifyRequested?.Invoke(percent == 1);
                return true;
            case ControlId.RefreshRate:
                // An index into the list sent as TEXT 4; one past its end is refused, as on Windows.
                if (percent >= displayModes.Rates.Count)
                {
                    return false;
                }

                worker.Set(control, percent);
                return true;
            default:
                return false;
        }
    }

    /// <summary>While the screen is held every frame is taken as all let go, so nothing on the pad stays down.</summary>
    public bool Pad(PadState state) => pad.Update(InputHeld ? new PadState(0, 0, 0, 0, 0, 0, 0) : state);

    public bool Pen(Pen pen) => annotator.Handle(pen);

    public bool PenRgb(int rgb) => annotator.SetRgb(rgb);

    public string AttachPad() => pad.Attach();

    public string DetachPad() => pad.Detach();

    /// <summary>The PAD_STATUS token sent once after the handshake, before the phone can ask.</summary>
    public string ProbePad() => pad.Probe();

    public bool Run(int index) => !InputHeld && macros.Run(index);

    public bool Close(int index) => !InputHeld && macros.Close(index);

    public bool LaunchScene(int folder) => !InputHeld && macros.LaunchScene(folder);

    /// <summary>The one list every session and the Macros… editor share, so a save reaches the connected phone at once.</summary>
    public static MacroStore Shared => macros;

    /// <summary>
    /// Starts reporting the laptop's levels, media, macro names and features through <paramref name="send"/>, for the
    /// rest of the session. Called once, on the session's reader, after the handshake. Returns what turns the macro
    /// apps' watch on and off, or null where this desktop cannot be surveyed. The features name that watch before the
    /// caller has this, which is safe because the same reader must return here before it can read the phone's answer.
    /// </summary>
    public Action<bool>? StartReporting(Action<Frame> send, Func<long> lastInputMs)
    {
        // A failed survey or send stays inside the watcher, so nothing here can cost a macro its launch.
        var open = macros.CreateWatcher(send);

        // On the reader, before the reporter's thread: the features and the screen size go out first.
        annotator.Start(send, open is not null);
        lock (reporting)
        {
            reporter ??= new StateReporter(speakers, microphone, backlight, mpris, macros, displayModes, send, lastInputMs);
            openApps = open;
        }

        return open is null ? null : on => WatchMacros(open, on);
    }

    /// <summary>Under the lock Dispose takes, because a start after Dispose would leave the timer running for the life of the app.</summary>
    private void WatchMacros(MacroOpenWatcher open, bool on)
    {
        lock (reporting)
        {
            if (ended)
            {
                return;
            }

            if (on)
            {
                open.Start();
            }
            else
            {
                open.Stop();
            }
        }
    }

    public void Dispose()
    {
        // Input first: letting go of keys and unplugging the pad is what matters if a join below runs long. Ended
        // first of all, so an Open racing this makes nothing.
        lock (reporting)
        {
            ended = true;
        }

        EndView();
        input?.Dispose();
        pad.Dispose();
        annotator.Dispose();
        lock (reporting)
        {
            ended = true;
            openApps?.Dispose();
            reporter?.Dispose();
        }

        worker.Dispose();
        screenLock?.Dispose();
        displayModes.Dispose();
        backlight.Dispose();
        mpris.Dispose();
    }

    /// <summary>The worker's side of <see cref="Set"/>: one control, one level, off the reader's thread.</summary>
    private void Apply(ControlId control, byte percent)
    {
        switch (control)
        {
            case ControlId.Volume:
                speakers.SetLevel(percent);
                break;
            case ControlId.MicLevel:
                microphone.SetLevel(percent);
                break;
            case ControlId.Brightness:
                backlight.Set(percent);
                break;
            case ControlId.MediaPosition:
                mpris.Seek(percent);
                break;
            case ControlId.RefreshRate:
                displayModes.Apply(percent);
                break;
            default:
                break;
        }
    }

    /// <summary>
    /// Asks the playing MPRIS player, and presses the media key when there is none to ask. The key goes to whatever
    /// the desktop thinks is the active player, which is the best that can be done for a player with no MPRIS.
    /// </summary>
    private bool Player(string method, ushort fallbackKey)
    {
        worker.Post(() =>
        {
            if (!mpris.Command(method))
            {
                Tap(fallbackKey);
            }
        });
        return true;
    }

    /// <summary>
    /// A capture shortcut, after dismissing a screenshot tool that may still be open. Print opens the desktop's tool
    /// (an overlay, for Region and Screen alike); the recording shortcut is a toggle that opens none. The Escape and
    /// the pause go through the worker, so the session's reader does not wait, and the order is kept.
    /// </summary>
    private bool Capture(ActionId id)
    {
        if (Desktop.Chord(desktop, id) is not { } shortcut)
        {
            return false;
        }

        var dismiss = capture.Begin(id != ActionId.CaptureRecord);
        worker.Post(() =>
        {
            if (dismiss)
            {
                Tap(VkEscape);
                Thread.Sleep(CaptureOverlay.DismissWaitMs);
            }

            Device.Chord(shortcut);
        });
        return true;
    }

    /// <summary>
    /// Posts keyboard work in order. Disposing destroys the device before the worker stops, which is safe: a job left
    /// in the queue then finds no device and does nothing.
    /// </summary>
    private void Queue(Action job)
    {
        Interlocked.Increment(ref queued);
        worker.Post(() =>
        {
            try
            {
                job();
            }
            finally
            {
                Interlocked.Decrement(ref queued);
            }
        });
    }

    /// <summary>Keyboard work from the reader: direct, unless typing or keys are still queued, which it must not overtake.</summary>
    private void InOrder(Action job)
    {
        if (Volatile.Read(ref queued) > 0)
        {
            Queue(job);
        }
        else
        {
            job();
        }
    }

    private bool Keys(Action job)
    {
        InOrder(job);
        return true;
    }

    private bool Press(ushort windowsKey) => Keys(() => Tap(windowsKey));

    /// <summary>Presses Windows virtual keys together, in order, and releases them in reverse.</summary>
    private void Tap(params ReadOnlySpan<ushort> windowsKeys)
    {
        Span<ushort> keys = stackalloc ushort[windowsKeys.Length];
        for (var i = 0; i < keys.Length; i++)
        {
            keys[i] = KeyMap.ToEvdev(windowsKeys[i]);
        }

        Device.Chord(keys);
    }

    private static bool Do(Action action)
    {
        action();
        return true;
    }
}
