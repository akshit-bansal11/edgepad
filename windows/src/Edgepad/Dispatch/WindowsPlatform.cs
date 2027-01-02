using Edgepad.Annotation;
using Edgepad.Controls;
using Edgepad.Gamepad;
using Edgepad.Injection;
using Edgepad.Protocol;
using Edgepad.Streaming;
using LevelKind = Edgepad.Controls.LevelKind; // The protocol has one too, for the phone's own levels.
using Pen = Edgepad.Protocol.Pen; // System.Drawing.Pen is in scope too, through the WinForms implicit usings

namespace Edgepad.Dispatch;

/// <summary>
/// Windows' half of the <see cref="Dispatcher"/>: what each action, control and input frame does to this
/// desktop. The dispatcher has already checked every id and bound, so this table only decides what Windows
/// can do with one, and answers false when it cannot.
/// </summary>
internal sealed class WindowsPlatform(
    InputInjector input,
    VirtualPad pad,
    AudioEndpoint speakers,
    AudioEndpoint microphone,
    BrightnessControl brightness,
    MediaSessions media,
    DisplayModes display,
    LevelOverlay overlay,
    Annotator annotator) : IPlatform
{
    private const int BrightnessStep = 10;

    private readonly CaptureOverlay capture = new(() => Environment.TickCount64);

    /// <summary>The phone's SET NOTIFY (1 or 0), for the session that forwards this laptop's notifications. Set by the host.</summary>
    public Action<bool>? NotifyRequested { get; set; }

    // Boxed, so the streaming thread can swap it under the read thread.
    private volatile object? viewedScreen;

    /// <summary>The bounds of the screen the phone is watching now, set by the streamer; POINT lands on it.</summary>
    public Rectangle? ViewedScreen
    {
        get => (Rectangle?)viewedScreen;
        set => viewedScreen = value;
    }

    /// <summary>Set by the streamer for as long as its view is open.</summary>
    public Func<bool>? Held { get; set; }

    /// <summary>Set by the second screen's view: true while there is nothing of it to aim at, and all input is held.</summary>
    public Func<bool>? Unaimed { get; set; }

    public bool InputHeld => PromptGate.Shared.Held || Held?.Invoke() == true || Unaimed?.Invoke() == true;

    public bool PromptOpen => PromptGate.Shared.Held;

    /// <summary>Asked before each capture, which is a picture of the screen with or without a view.</summary>
    public Func<bool> Locked { get; init; } = () => DesktopGate.Now() != LockState.Open;

    /// <summary>A view ended or was blocked: touch lands nowhere, and no button stays down.</summary>
    public void EndView()
    {
        ViewedScreen = null;
        input.ReleaseButtons();
    }

    public bool PointAt(ushort x, ushort y)
    {
        if (ViewedScreen is not { } screen)
        {
            return false;
        }

        input.MoveTo(screen.Left + (int)((long)x * (screen.Width - 1) / ushort.MaxValue), screen.Top + (int)((long)y * (screen.Height - 1) / ushort.MaxValue));
        return true;
    }

    public void Move(int dx, int dy) => input.Move(dx, dy);

    public void Button(byte id, bool down)
    {
        // A release passes the hold above; with nothing aimed at, the view's end has released already, and a lone one
        // would still click where the pointer is.
        if (down || Unaimed?.Invoke() != true)
        {
            input.Button(id, down);
        }
    }

    public void Scroll(int dx, int dy) => input.Scroll(dx, dy);

    public void Zoom(int delta) => input.Zoom(delta);

    public void Type(string text) => input.Type(text);

    public void Key(ushort code, bool down) => input.Key(code, down);

    // False for VLC (it has no timeline) or no player shown. The phone sends a seek only while the card shows a length,
    // which VLC never does, so its skip buttons skip tracks instead.
    public bool Seek(int seconds) => media.SeekBy(seconds);

    public bool Pad(PadState state) => pad.Update(state);

    public bool Pen(Pen pen) => annotator.Handle(pen);

    public bool PenRgb(int rgb) => annotator.SetRgb(rgb);

    public string AttachPad() => pad.Attach();

    public string DetachPad() => pad.Detach();

    public bool Run(ActionId id)
    {
        // The default arm drops what this laptop cannot do; the dispatcher has already rejected ids it does not know.
        switch (id)
        {
            case ActionId.MuteToggle:
                input.Chord(Keys.VolumeMute);
                return true;
            case ActionId.PlayPause:
                return Media(MediaCommand.PlayPause, Keys.MediaPlayPause);
            case ActionId.NextTrack:
                return Media(MediaCommand.Next, Keys.MediaNextTrack);
            case ActionId.PreviousTrack:
                return Media(MediaCommand.Previous, Keys.MediaPreviousTrack);
            case ActionId.NavBack:
            case ActionId.NavForward:
                input.SideClick(id == ActionId.NavBack);
                return true;
            case ActionId.MicMuteToggle:
                return microphone.ToggleMute();
            case ActionId.Lock:
                return NativeMethods.LockWorkStation();
            case ActionId.TaskView:
                input.Chord(Keys.LWin, Keys.Tab);
                return true;
            case ActionId.ShowDesktop:
                input.Chord(Keys.LWin, Keys.D);
                return true;
            case ActionId.Search:
                input.Chord(Keys.LWin, Keys.S);
                return true;
            case ActionId.Notifications:
                input.Chord(NotificationChord(Build));
                return true;
            case ActionId.DesktopLeft:
                input.Chord(Keys.LWin, Keys.ControlKey, Keys.Left);
                return true;
            case ActionId.DesktopRight:
                input.Chord(Keys.LWin, Keys.ControlKey, Keys.Right);
                return true;
            case ActionId.AppSwitchBegin:
                // Alt stays down across frames, exactly as a three-finger swipe keeps the switcher open.
                input.Hold(Keys.Menu);
                input.Chord(Keys.Tab);
                return true;
            case ActionId.AppSwitchNext:
                // Without Alt held this would be a bare Tab into whatever has focus.
                return input.IsHeld(Keys.Menu) && Do(() => input.Chord(Keys.Tab));
            case ActionId.AppSwitchPrevious:
                return input.IsHeld(Keys.Menu) && Do(() => input.Chord(Keys.ShiftKey, Keys.Tab));
            case ActionId.AppSwitchEnd:
                input.Release(Keys.Menu);
                return true;
            case ActionId.ZoomReset:
                input.Chord(Keys.ControlKey, Keys.D0);
                return true;
            case ActionId.VolumeUp:
                input.Chord(Keys.VolumeUp);
                return true;
            case ActionId.VolumeDown:
                input.Chord(Keys.VolumeDown);
                return true;
            case ActionId.BrightnessUp:
                return brightness.Step(BrightnessStep);
            case ActionId.BrightnessDown:
                return brightness.Step(-BrightnessStep);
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
            case ActionId.CaptureRegion:
            case ActionId.CaptureScreen:
            case ActionId.CaptureRecord:
                if (Locked())
                {
                    return false;
                }

                // Region and Record leave a selection overlay open until a drag or Escape. PrtScn is left out: it
                // opens the Snipping Tool overlay only where that setting is on, and a guess here would send an
                // Escape into the person's app on every other machine.
                // Windows 10's record chord opens no overlay, so no later press or cancel may send it an Escape.
                if (capture.Begin(id != ActionId.CaptureScreen && (id != ActionId.CaptureRecord || IsWindows11(Build))))
                {
                    Dismiss();
                }

                input.Chord(CaptureChord(id, Build));
                return true;
            case ActionId.CaptureCancel:
                // A recording that has started is not stopped: Escape does not stop it on Windows, and a second
                // Win+Shift+R would risk starting another. Only a selection still waiting is dismissed.
                if (capture.Cancel())
                {
                    input.Chord(Keys.Escape);
                }

                return true;
            default:
                return false;
        }
    }

    private void Dismiss()
    {
        input.Chord(Keys.Escape);
        Thread.Sleep(CaptureOverlay.DismissWaitMs);
    }

    private static readonly int Build = Environment.OSVersion.Version.Build;

    /// <summary>The one choice between Windows 10's shortcuts and Windows 11's, by build number.</summary>
    internal static bool IsWindows11(int build) => build >= 22000;

    // Windows 10's region capture only fills the clipboard, which goes to a phone only while it is shared.
    internal static bool ShotCannotBeSent(ActionId id, int build, bool shareClipboard) =>
        id == ActionId.CaptureRegion && !IsWindows11(build) && !shareClipboard;

    // Win+N is Windows 11's; Windows 10's action centre is Win+A.
    internal static Keys[] NotificationChord(int build) => [Keys.LWin, IsWindows11(build) ? Keys.N : Keys.A];

    /// <summary>
    /// The keys each capture action presses, apart from the injector so a test can read the table without
    /// pressing anything into the desktop that runs it.
    /// </summary>
    internal static Keys[] CaptureChord(ActionId id, int build) => id switch
    {
        // Windows' own tools, which is why there is no capture code of ours to maintain.
        ActionId.CaptureRegion => [Keys.LWin, Keys.ShiftKey, Keys.S],
        // Windows 10's PrtScn only fills the clipboard; with the Windows key it saves a file too.
        ActionId.CaptureScreen => IsWindows11(build) ? [Keys.PrintScreen] : [Keys.LWin, Keys.PrintScreen],
        // Windows 11's Snipping Tool records a region. Windows 10's does not, so its Game Bar records the window in
        // front, and the same chord stops it.
        ActionId.CaptureRecord => IsWindows11(build) ? [Keys.LWin, Keys.ShiftKey, Keys.R] : [Keys.LWin, Keys.Menu, Keys.R],
        _ => throw new ArgumentOutOfRangeException(nameof(id), id, "Not a capture action."),
    };

    public bool Set(ControlId control, byte percent) => control switch
    {
        ControlId.Volume => Show(LevelKind.Volume, percent, speakers.SetLevel(percent)),
        ControlId.MicLevel => Show(LevelKind.Microphone, percent, microphone.SetLevel(percent)),
        ControlId.Brightness => Show(LevelKind.Brightness, percent, Do(() => brightness.Set(percent))),
        ControlId.MediaPosition => media.Seek(percent),
        // The value is an index into the rate list, never hertz: the dispatcher's 0-100 guard is what makes that
        // safe, and it is also why a rate this display cannot do is unrepresentable rather than merely
        // refused. Queued rather than applied here, because a switch blanks the panel for about a second.
        ControlId.RefreshRate => RefreshRate(percent),
        // A palette index: the dispatcher's guard lets 8..100 through, and the palette refuses them.
        ControlId.PenColor => annotator.SetColour(percent),
        // Width and opacity as the phone sent them; the board refuses what is out of range, 0 for the width included.
        ControlId.PenWidth => annotator.SetWidth(percent),
        ControlId.PenOpacity => annotator.SetOpacity(percent),
        // 1 or 0; anything else is dropped, as on Linux.
        ControlId.Notify => percent <= 1 && NotifyRequested is { } notify && Do(() => notify(percent == 1)),
        _ => false,
    };

    private bool RefreshRate(byte index)
    {
        if (index >= display.Rates.Count)
        {
            return false;
        }

        display.SetLatest(index);
        // No readout for this one. The overlay's number is a percentage with a bar behind it, and a rate is
        // neither; and a mode switch blanks the whole panel, which is feedback nothing needs to improve on.
        return true;
    }

    /// <summary>
    /// Puts the laptop's own readout on screen when a change took. Windows shows one of these for its
    /// volume keys but not for a level set through Core Audio or WMI, so without it the only feedback for
    /// a dial the user is not looking at is the sound itself — and brightness has none at all.
    ///
    /// Muting is not routed here: it goes through the media key, for which Windows draws its own readout.
    /// Reading the mute flag back would also mean a Core Audio call on the receive thread for every frame
    /// of a drag, to draw a state that setting a level cannot have changed.
    /// </summary>
    private bool Show(
        LevelKind kind,
        int percent,
        bool changed)
    {
        if (changed)
        {
            overlay.Show(kind, percent);
        }

        return changed;
    }

    /// <summary>
    /// To the player the phone's card shows, so a second player that Windows happens to call current is left alone; the
    /// media key only when the card shows none, for Windows to pick. A failed send to a shown player does nothing.
    /// </summary>
    private bool Media(MediaCommand command, Keys key)
    {
        var sent = media.Send(command);
        var pressed = PressesMediaKey(sent, media.HasPlayer);
        if (pressed)
        {
            input.Chord(key);
        }

        // A command that works leaves no other trace, and a player paused by surprise has to be traceable.
        var way = pressed ? "media key" : !sent ? "not sent" : media.ShowsVlc ? "VLC key" : "player command";
        Log.Write($"Media {command} from the phone: {way}");
        return true;
    }

    /// <summary>The media key stands in only when nothing was sent and the card shows no player.</summary>
    internal static bool PressesMediaKey(bool sent, bool hasPlayer) => !sent && !hasPlayer;

    private static bool Do(Action action)
    {
        action();
        return true;
    }
}
