using System.Diagnostics;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using System.Windows.Forms.Automation;
using Edgepad.Controls;
using Edgepad.Injection;
using Edgepad.Protocol;
using Edgepad.Streaming;

namespace Edgepad.Ui;

/// <summary>
/// The phone's screen or camera in a window of its own, or a note saying why there is none. While a picture is live the
/// client area holds nothing else (but for a few seconds a note over it, and the <see cref="PhoneBar"/> above it, which
/// hides in full screen), and the title never changes, so another app can find and capture it. Clicks, scrolling and typing over a live picture go to the phone once it allows that. One at a
/// time; closing it ends the sharing and frees it, and the tray stays. Made and closed on the UI thread;
/// <see cref="Present"/>, <see cref="Note"/> and <see cref="Rest"/> may come from any.
/// </summary>
internal sealed partial class DesktopWindow : Form
{
    private const int StartWidth = 360;
    private const int StartHeight = 720;
    private const int Least = 240;
    private const int LingerMs = 10_000;
    private const int HintMs = 6000;
    private const int WheelSideways = 0x020E;
    private const int DisplayChanged = 0x007E;
    private const int HitTest = 0x0084;
    private const nint ThroughToBelow = -1; // HTTRANSPARENT
    private const uint NearestMonitor = 2;

    // UI thread only.
    private static DesktopWindow? current;
    private static int phones;
    private static int networkPhones;

    private readonly Lock gate = new();
    private readonly Label note = new() { Dock = DockStyle.Fill, TextAlign = ContentAlignment.MiddleCenter, UseMnemonic = false };
    private readonly Canvas canvas;
    private readonly SynchronizationContext ui;

    // The note over a live picture.
    private readonly Label hint = new() { Dock = DockStyle.Bottom, TextAlign = ContentAlignment.MiddleCenter, UseMnemonic = false, Visible = false };
    private readonly System.Windows.Forms.Timer hintTimer = new() { Interval = HintMs };

    // Set on the UI thread, cancelled from any.
    private volatile PhoneControl? input;
    private char highSurrogate;

    // The window the graphics card draws into, over the canvas and as large; UI thread only.
    private Surface? surface;
    private nint monitor;
    private int rate;

    // 1 while a picture waits to be painted: newer ones replace it and queue nothing.
    private int pending;

    // Under gate.
    private Bitmap? picture;
    private Size shown; // The live picture's size, whichever way it is drawn; empty with none.
    private bool gone;
    private double paintMs;
    private int paints;

    // UI thread only: the bar, whether it takes its room, whose sound it switches and how.
    private readonly PhoneBar bar = new();
    private bool barShown;
    private object? soundOwner;
    private Action<bool>? switchSound;
    private Action? switchCamera;

    // UI thread only: the picture size the window was last shaped to.
    private Size shaped;

    // UI thread only: who the picture last came from, the streams open now, and whether the owner asked for the window.
    private readonly System.Windows.Forms.Timer linger = new() { Interval = LingerMs };
    private string? phone;
    private int streams;
    private bool kept;
    private bool closingItself;

    private DesktopWindow()
    {
        ui = SynchronizationContext.Current ?? new WindowsFormsSynchronizationContext();
        var palette = Palette.Current;
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        Text = "Edgepad";
        if (Environment.ProcessPath is { } exe)
        {
            Icon = System.Drawing.Icon.ExtractAssociatedIcon(exe);
        }

        BackColor = palette.Card;
        note.ForeColor = palette.Ink;
        note.BackColor = palette.Card;
        KeyPreview = true;
        StartPosition = FormStartPosition.CenterScreen;
        AccessibleRole = AccessibleRole.Window;
        canvas = new Canvas(this) { Dock = DockStyle.Fill, Visible = false };
        Controls.Add(note);
        Controls.Add(canvas);

        // Added last, so it takes its room first and the two below fill what is left.
        Controls.Add(bar);
        bar.Pressed += Use;
        bar.Wheeled += Wheeled;
        hint.ForeColor = palette.Ink;
        hint.BackColor = palette.Card;
        hint.RightToLeft = Theme.Direction;
        canvas.Controls.Add(hint);
        canvas.Resize += (_, _) => FillSurface();
        hintTimer.Tick += (_, _) => HideHint();
        linger.Tick += (_, _) =>
        {
            closingItself = true;
            Close();
        };
        Settle(Resting);
    }

    /// <summary>Closes the window as its owner would, which stops the picture in it. UI thread.</summary>
    public static void CloseShown() => current?.Close();

    /// <summary>The window now open, made if there is none. <paramref name="activate"/> false leaves the keyboard where it is.</summary>
    public static DesktopWindow Open(bool activate)
    {
        if (current is null)
        {
            current = new DesktopWindow();
            current.Show();
        }

        if (activate)
        {
            if (current.WindowState == FormWindowState.Minimized)
            {
                current.WindowState = FormWindowState.Normal;
            }

            current.kept = true;
            current.linger.Stop();
            current.Activate();
        }

        return current;
    }

    /// <summary>A phone is connected until the result is disposed; an open window's note follows.</summary>
    public static IDisposable PhoneLinked(SynchronizationContext ui, bool onNetwork)
    {
        var network = onNetwork ? 1 : 0;
        ui.Post(_ => Count(1, network), null);
        return new Subscription(() => ui.Post(_ => Count(-1, -network), null));
    }

    /// <summary>A stream of <paramref name="from"/> shows here. UI thread.</summary>
    public void Attach(string from)
    {
        phone = from;
        streams++;
        linger.Stop();
        ShowBar(true);
    }

    /// <summary>That stream ended: a window that opened by itself goes after a while with none. UI thread.</summary>
    public void Detach()
    {
        if (--streams > 0 || IsDisposed)
        {
            return;
        }

        LeaveFull();
        ShowBar(false);
        if (!kept)
        {
            linger.Start();
        }
    }

    /// <summary>What clicks, scrolling and keys over this window's picture go to. UI thread.</summary>
    public void Drive(PhoneControl control)
    {
        input?.Cancel();
        input = control;
    }

    /// <summary><paramref name="control"/>'s stream ended. UI thread.</summary>
    public void Release(PhoneControl control)
    {
        if (input == control)
        {
            input = null;
            bar.Allowed = false;
            ForgetLevels();
        }
    }

    /// <summary>The window holds the phone's camera, or its screen. UI thread.</summary>
    public void Holds(bool camera)
    {
        bar.Camera = camera;
        bar.Allowed = false;
        ForgetLevels();
    }

    /// <summary>Whether the phone allows control, as <paramref name="control"/>'s stream says. UI thread.</summary>
    public void Allows(PhoneControl control, bool allowed)
    {
        if (input == control)
        {
            bar.Allowed = allowed;
            if (!allowed)
            {
                ForgetLevels();
            }
        }
    }

    /// <summary><paramref name="owner"/>'s stream offers the sound of <paramref name="device"/>; off until pressed. UI thread.</summary>
    public void OfferSound(object owner, string device, Action<bool> set)
    {
        if (soundOwner != owner)
        {
            bar[BarItem.Sound].On = false;
            bar[BarItem.Sound].Icon = Icons.VolumeOff;
        }

        (soundOwner, switchSound) = (owner, set);
        bar.Named(device);
        bar.Sound = true;
    }

    /// <summary><paramref name="owner"/>'s sound stopped by itself: its button goes back to off. UI thread.</summary>
    public void SoundOff(object owner)
    {
        if (soundOwner == owner)
        {
            bar[BarItem.Sound].On = false;
            bar[BarItem.Sound].Icon = Icons.VolumeOff;
        }
    }

    /// <summary>Says <paramref name="text"/> over the window, and leaves the picture as it is. UI thread.</summary>
    public void Explain(string text) => TaskDialog.ShowDialog(this, new TaskDialogPage { Caption = "Edgepad", Text = text });

    /// <summary><paramref name="owner"/>'s stream offers it no longer. UI thread.</summary>
    public void WithdrawSound(object owner)
    {
        if (soundOwner == owner)
        {
            (soundOwner, switchSound) = (null, null);
            bar[BarItem.Sound].On = false;
            bar.Sound = false;
        }
    }

    /// <summary>What the bar's Switch camera does. UI thread.</summary>
    public void SwitchesCamera(Action flip) => switchCamera = flip;

    // A button of the bar.
    private void Use(BarItem item)
    {
        switch (item)
        {
            case BarItem.Back:
                input?.Key(PhoneKey.Back);
                break;
            case BarItem.Home:
                input?.Key(PhoneKey.Home);
                break;
            case BarItem.Recents:
                input?.Key(PhoneKey.Recents);
                break;
            case BarItem.Notifications:
                input?.Key(PhoneKey.Notifications);
                break;
            case BarItem.Volume or BarItem.Brightness:
                ToggleSlider(item);
                break;
            case BarItem.FullScreen:
                ToggleFull();
                break;
            case BarItem.Screenshot or BarItem.Photo:
                Shot();
                break;
            case BarItem.Record:
                recordable?.Toggle();
                break;
            case BarItem.SwitchCamera:
                switchCamera?.Invoke();
                break;
            case BarItem.Sound:
                var on = !bar[item].On;
                bar[item].On = on;
                bar[item].Icon = on ? Icons.Volume : Icons.VolumeOff;
                switchSound?.Invoke(on);
                break;
            default:
                break;
        }
    }

    // The window grows and shrinks by the bar, so the picture keeps its size.
    private void ShowBar(bool show)
    {
        if (barShown == show || IsDisposed)
        {
            return;
        }

        barShown = show;
        bar.Fit(DeviceDpi);
        var tall = show ? bar.Height : -bar.Height;
        bar.Visible = show && !full;
        if (!full && WindowState == FormWindowState.Normal)
        {
            ClientSize = new Size(ClientSize.Width, ClientSize.Height + tall);
            KeepOnScreen();
        }
    }

    /// <summary>The monitor the window is on, its HMONITOR. Any thread.</summary>
    public nint Monitor => Volatile.Read(ref monitor);

    /// <summary>That monitor's refresh rate in Hz; 0 when Windows does not say. Any thread.</summary>
    public int Rate => Volatile.Read(ref rate);

    /// <summary>The window is on another monitor, or its monitor's rate changed. Raised on the UI thread.</summary>
    public event Action? ScreenChanged;

    /// <summary>
    /// A new child window for the graphics card to draw into, any older one gone: a window takes one swap chain.
    /// <paramref name="resized"/> runs on the UI thread when it needs drawing again, so it must not block. UI thread.
    /// </summary>
    public nint NewSurface(Action resized)
    {
        DropSurface();
        surface = new Surface { Bounds = canvas.ClientRectangle };
        canvas.Controls.Add(surface);
        hint.BringToFront();
        var made = surface.Handle;
        surface.SizeChanged += (_, _) => resized();
        surface.Redraw = resized;
        return made;
    }

    /// <summary>The surface now holds a picture of this size, unless another stream has taken the window.</summary>
    public void Presented(int width, int height, PictureSlot.Turn owner)
    {
        lock (gate)
        {
            if (gone || owner.Replaced)
            {
                return;
            }

            // The card draws it: no bitmap of an earlier picture is kept.
            picture?.Dispose();
            picture = null;
            var same = shown == new Size(width, height);
            shown = new Size(width, height);
            if (same)
            {
                // Already on screen: nothing for the window's thread to do.
                return;
            }
        }

        ui.Post(_ => Reveal(), null);
    }

    protected override bool ShowWithoutActivation => true;

    /// <summary>The note of a window with no sharing going on.</summary>
    public void Rest() => Replace(Resting);

    /// <summary>Takes the picture away at once and says <paramref name="text"/> instead.</summary>
    public void Note(string text) => Replace(() => text);

    /// <summary>Shows one tightly packed BGRA picture, unless another stream has taken the window.</summary>
    public void Present(byte[] bgra, int width, int height, PictureSlot.Turn owner)
    {
        lock (gate)
        {
            // Asked under the lock: the newer stream takes the old picture away after it has replaced this one.
            if (gone || owner.Replaced)
            {
                return;
            }

            if (picture is null || picture.Width != width || picture.Height != height)
            {
                picture?.Dispose();
                picture = new Bitmap(width, height, PixelFormat.Format32bppRgb);
            }

            shown = new Size(width, height);

            var bits = picture.LockBits(new Rectangle(0, 0, width, height), ImageLockMode.WriteOnly, PixelFormat.Format32bppRgb);
            Marshal.Copy(bgra, 0, bits.Scan0, width * height * 4);
            picture.UnlockBits(bits);
        }

        if (Interlocked.Exchange(ref pending, 1) == 0)
        {
            ui.Post(_ => Reveal(), null);
        }
    }

    /// <summary>The average time a paint took since the last call.</summary>
    public double TakePaintMs()
    {
        lock (gate)
        {
            var average = paints == 0 ? 0 : paintMs / paints;
            (paintMs, paints) = (0, 0);
            return average;
        }
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        Theme.DarkTitleBar(Handle, Palette.Current.IsDark);

        // Windows would keep the last picture as the taskbar's thumbnail of a minimised window; it shows the icon instead.
        Theme.IconicOnly(Handle);
    }

    protected override void OnLocationChanged(EventArgs e)
    {
        base.OnLocationChanged(e);
        LookAtScreen(again: false);
    }

    protected override void OnLoad(EventArgs e)
    {
        base.OnLoad(e);
        note.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        MinimumSize = new Size(Theme.Scale(Least, DeviceDpi), Theme.Scale(Least, DeviceDpi));
        var work = Screen.FromControl(this).WorkingArea;
        ClientSize = new Size(Theme.Scale(StartWidth, DeviceDpi), Math.Min(Theme.Scale(StartHeight, DeviceDpi), work.Height * 4 / 5));
        CenterToScreen();
    }

    private Size sizedFrom;

    protected override void OnResizeBegin(EventArgs e)
    {
        base.OnResizeBegin(e);
        sizedFrom = Size;
    }

    // Raised for a move too, which may leave the window part way off the screen; only a resize is put right.
    protected override void OnResizeEnd(EventArgs e)
    {
        base.OnResizeEnd(e);
        if (Size != sizedFrom && !full)
        {
            KeepOnScreen();
        }
    }

    private void KeepOnScreen()
    {
        if (WindowState == FormWindowState.Normal)
        {
            Bounds = Inside(Bounds, Screen.FromControl(this).WorkingArea);
        }
    }

    // The window moved, and shrunk if it has to, until it is completely inside the working area.
    internal static Rectangle Inside(Rectangle window, Rectangle work)
    {
        var width = Math.Min(window.Width, work.Width);
        var height = Math.Min(window.Height, work.Height);
        return new Rectangle(
            Math.Clamp(window.X, work.Left, work.Right - width), Math.Clamp(window.Y, work.Top, work.Bottom - height), width, height);
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        bar.Fit(DeviceDpi);
        note.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        LookAtScreen(again: false);
        if (!full)
        {
            KeepOnScreen();
        }
    }

    // Taken here, before the form's own use of Tab and the arrows; a key taken makes no character. With Alt it is
    // Windows's (Alt+F4) or AltGr's, which types. Escape is Back while the phone takes control, and otherwise leaves full screen, then closes.
    protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
    {
        // Taken and dropped: it makes no character either. With Alt it is for Windows, as Alt+F4 is.
        if ((keyData & Keys.Alt) == 0 && Injected())
        {
            return true;
        }

        var key = keyData & Keys.KeyCode;
        if ((keyData & Keys.Alt) == 0 && slider is { Focused: true })
        {
            // Not the phone's: an arrow left untaken here goes on to the slider.
            return SliderKey(key) || base.ProcessCmdKey(ref msg, keyData);
        }

        if ((keyData & Keys.Alt) == 0 && barShown && BarKey(key, (keyData & Keys.Shift) != 0))
        {
            return true;
        }

        if ((keyData & Keys.Alt) == 0)
        {
            if (key == Keys.F11 && (barShown || full))
            {
                ToggleFull();
                return true;
            }

            var ctrl = (keyData & Keys.Control) != 0;
            if (canvas.Visible && input is { Allowed: true } control)
            {
                if (ctrl && key == Keys.V)
                {
                    Paste(control);
                    return true;
                }

                if (PhoneKeyOf(key, ctrl) is { } phoneKey)
                {
                    control.Key(phoneKey, (keyData & Keys.Shift) != 0, ctrl);
                    return true;
                }
            }

            // A phone that takes control has had Escape above, as Back.
            if (key == Keys.Escape)
            {
                if (BarRules.Escape(control: false, full) == EscapeDoes.LeaveFullScreen)
                {
                    LeaveFull();
                }
                else
                {
                    Close();
                }

                return true;
            }
        }

        return base.ProcessCmdKey(ref msg, keyData);
    }

    // F6 goes to the bar and back, as between panes; Tab does too while the phone takes no control. In full screen the
    // bar comes with the keyboard.
    private bool BarKey(Keys key, bool back)
    {
        if (full && key == Keys.F6 && !bar.Visible)
        {
            bar.Visible = true;
        }

        return bar.Visible && bar.Key(key, back, !(canvas.Visible && input is { Allowed: true }));
    }

    // What the keyboard writes, composed by an input method, a dead key or the emoji panel included.
    protected override void OnKeyPress(KeyPressEventArgs e)
    {
        base.OnKeyPress(e);
        e.Handled = true;
        if (Injected())
        {
            return;
        }

        var typed = e.KeyChar;
        if (char.IsHighSurrogate(typed))
        {
            highSurrogate = typed;
            return;
        }

        if (!char.IsControl(typed) && canvas.Visible)
        {
            _ = input?.Type(char.IsLowSurrogate(typed) ? $"{highSurrogate}{typed}" : typed.ToString());
        }
    }

    protected override void OnMouseWheel(MouseEventArgs e)
    {
        base.OnMouseWheel(e);
        if (!Injected())
        {
            var (dx, dy) = WheelScroll(e.Delta, (ModifierKeys & Keys.Shift) != 0);
            ScrollPhone(dx, dy);
        }
    }

    // As in browsers: with Shift, wheel up is left and wheel down is right.
    internal static (int Dx, int Dy) WheelScroll(int delta, bool shift) => shift ? (-delta, 0) : (0, delta);

    // Edgepad's own input (a phone's trackpad, dials, media keys) must not go back to the phone shown here. Holds for
    // the input message being handled.
    private static bool Injected() => GetMessageExtraInfo() == NativeMethods.OwnInput;

    protected override void WndProc(ref Message m)
    {
        // WinForms has no event for a sideways wheel; positive is to the right.
        if (m.Msg == WheelSideways)
        {
            if (!Injected())
            {
                ScrollPhone((short)(m.WParam.ToInt64() >> 16), 0);
            }

            return;
        }

        base.WndProc(ref m);

        if (m.Msg == DisplayChanged)
        {
            // The same monitor may run at another rate now.
            LookAtScreen(again: true);
        }
    }

    protected override void OnDeactivate(EventArgs e)
    {
        base.OnDeactivate(e);

        // A window of Edgepad's own coming up is not the person leaving.
        _ = GetWindowThreadProcessId(NativeMethods.GetForegroundWindow(), out var owner);
        if (owner != (uint)Environment.ProcessId)
        {
            DropPress("focus");
        }
    }

    // Either of focus and mouse capture may go first; only the one that ends the press says so.
    private void DropPress(string lost)
    {
        if (input?.Cancel() == true)
        {
            Log.Write($"Phone screen window: press cancelled, it lost the {lost}");
        }
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        lock (gate)
        {
            gone = true;
            picture?.Dispose();
            picture = null;
        }

        if (current == this)
        {
            current = null;
        }

        fullTimer.Dispose();
        levelTimer.Dispose();
        recordingTimer.Dispose();
        savedTimer.Dispose();
        // The last value of a slider still held back goes before the window does.
        SendHeld(this, EventArgs.Empty);
        linger.Dispose();
        hintTimer.Dispose();
        input?.Cancel();
        if (e.CloseReason == CloseReason.UserClosing && !closingItself && phone is { } from)
        {
            PhoneViewer.ClosedByOwner(from);
        }

        base.OnFormClosed(e);
    }

    private static string Resting() =>
        networkPhones > 0 ? Strings.Window_Waiting : phones > 0 ? Strings.Window_NeedsNetwork : Strings.Window_NoPhone;

    private static void Count(int change, int network)
    {
        phones += change;
        networkPhones += network;

        // A picture or a note about one stays; only a resting note says which phone there is.
        if (current is { } window && window.note.Visible
            && (window.note.Text == Strings.Window_NoPhone || window.note.Text == Strings.Window_Waiting || window.note.Text == Strings.Window_NeedsNetwork))
        {
            window.Settle(Resting);
        }
    }

    private static PhoneKey? PhoneKeyOf(Keys key, bool ctrl) => key switch
    {
        Keys.Escape => PhoneKey.Back,
        Keys.Enter => PhoneKey.Enter,
        Keys.Back => PhoneKey.Backspace,
        Keys.Delete => PhoneKey.Delete,
        Keys.Left => PhoneKey.Left,
        Keys.Right => PhoneKey.Right,
        Keys.Up => PhoneKey.Up,
        Keys.Down => PhoneKey.Down,
        Keys.Tab => PhoneKey.Tab,
        Keys.Home => PhoneKey.LineStart,
        Keys.End => PhoneKey.LineEnd,
        Keys.A when ctrl => PhoneKey.SelectAll,
        Keys.C when ctrl => PhoneKey.Copy,
        Keys.X when ctrl => PhoneKey.Cut,
        _ => null,
    };

    // Where the picture is drawn in an area: all of it, as large as it goes, in the middle.
    internal static Rectangle Fitted(Size area, Size picture)
    {
        var scale = Math.Min((float)area.Width / picture.Width, (float)area.Height / picture.Height);
        var size = new SizeF(picture.Width * scale, picture.Height * scale);
        return Rectangle.Round(new RectangleF((area.Width - size.Width) / 2, (area.Height - size.Height) / 2, size.Width, size.Height));
    }

    private Rectangle Target()
    {
        lock (gate)
        {
            return shown.IsEmpty ? Rectangle.Empty : Fitted(canvas.ClientSize, shown);
        }
    }

    private void LookAtScreen(bool again)
    {
        if (!IsHandleCreated)
        {
            return;
        }

        var now = MonitorFromWindow(Handle, NearestMonitor);
        if (!again && now == Monitor)
        {
            return;
        }

        Volatile.Write(ref rate, DisplayModes.RateOf(Screen.FromHandle(Handle).DeviceName));
        Volatile.Write(ref monitor, now);
        ScreenChanged?.Invoke();
    }

    // Not docked or anchored: a hidden canvas is not laid out, and the hint must not shrink it.
    private void FillSurface()
    {
        if (surface is not null)
        {
            surface.Bounds = canvas.ClientRectangle;
        }
    }

    private void DropSurface()
    {
        surface?.Dispose();
        surface = null;
    }

    private static bool taughtClicks;

    private void Pressed(MouseEventArgs e)
    {
        CloseSlider();
        if (Injected() || input is not { } control || PhoneControl.Map(e.Location, Target(), clamp: false) is not { } at)
        {
            return;
        }

        if (!control.Allowed)
        {
            ShowHint(Strings.Window_AllowControl);
        }
        else if (e.Button == MouseButtons.Left)
        {
            control.Press(at.X, at.Y);
        }
        else if (e.Button == MouseButtons.Right)
        {
            control.Key(PhoneKey.Back);
        }
        else if (e.Button == MouseButtons.Middle)
        {
            control.Key(PhoneKey.Home);
        }
    }

    private void Moved(MouseEventArgs e)
    {
        if (!Injected() && (e.Button & MouseButtons.Left) != 0 && PhoneControl.Map(e.Location, Target(), clamp: true) is { } at)
        {
            input?.Move(at.X, at.Y);
        }
    }

    private void Released(MouseEventArgs e)
    {
        if (!Injected() && e.Button == MouseButtons.Left && PhoneControl.Map(e.Location, Target(), clamp: true) is { } at)
        {
            input?.Release(at.X, at.Y);

            // Once a run, after the press: the note takes room, which must not happen under a drag.
            if (!taughtClicks && input?.Allowed == true)
            {
                taughtClicks = true;
                ShowHint(Strings.Window_ClickHint);
            }
        }
    }

    private void ScrollPhone(int dx, int dy)
    {
        if (canvas.Visible && PhoneControl.Map(canvas.PointToClient(Cursor.Position), Target(), clamp: false) is { } at)
        {
            input?.Scroll(at.X, at.Y, dx, dy);
        }
    }

    private void Paste(PhoneControl control)
    {
        string text;
        try
        {
            text = Clipboard.GetText();
        }
        catch (ExternalException)
        {
            // Another program holds the clipboard; pressing again reads it.
            return;
        }

        if (!control.Type(text))
        {
            ShowHint(Strings.Window_PasteTooLong);
        }
    }

    private void ShowHint(string text)
    {
        hint.Font = note.Font;
        hint.Text = text;
        var room = new Size(canvas.ClientSize.Width, 0);
        hint.Height = TextRenderer.MeasureText(text, hint.Font, room, TextFormatFlags.WordBreak).Height + Theme.Scale(24, DeviceDpi);
        hint.Visible = true;
        hintTimer.Stop();
        hintTimer.Start();
        _ = hint.AccessibilityObject.RaiseAutomationNotification(
            AutomationNotificationKind.ActionCompleted, AutomationNotificationProcessing.ImportantMostRecent, text);
    }

    private void HideHint()
    {
        hintTimer.Stop();
        hint.Visible = false;
    }

    private void Replace(Func<string> text)
    {
        input?.Cancel();
        lock (gate)
        {
            picture?.Dispose();
            picture = null;
            shown = Size.Empty;
        }

        ui.Post(
            _ =>
            {
                bool newer;
                lock (gate)
                {
                    newer = !shown.IsEmpty;
                }

                // A note asked for before the picture now waiting must not cover it.
                if (newer)
                {
                    Reveal();
                }
                else
                {
                    Settle(text);
                }
            },
            null);
    }

    private void Settle(Func<string> text)
    {
        if (IsDisposed)
        {
            return;
        }

        var said = text();
        var changed = note.Text != said;
        note.Text = said;
        note.Visible = true;
        canvas.Visible = false;
        DropSurface();
        HideHint();
        Interlocked.Exchange(ref pending, 0);
        AccessibleName = said;

        // A screen reader is told as it lands: a label changing its text says nothing on its own.
        if (changed && note.IsHandleCreated)
        {
            _ = note.AccessibilityObject.RaiseAutomationNotification(
                AutomationNotificationKind.ActionCompleted, AutomationNotificationProcessing.ImportantMostRecent, said);
        }
    }

    private void Reveal()
    {
        if (IsDisposed)
        {
            return;
        }

        Size size;
        lock (gate)
        {
            // A note that came after this picture has already taken it away.
            if (shown.IsEmpty)
            {
                Interlocked.Exchange(ref pending, 0);
                return;
            }

            size = shown;
        }

        // A bitmap means the processor draws: the card's window would cover it.
        bool painted;
        lock (gate)
        {
            painted = picture is not null;
        }

        if (painted)
        {
            DropSurface();
        }

        Shape(size);
        note.Visible = false;
        canvas.Visible = true;
        AccessibleName = Strings.Window_Picture;
        canvas.Invalidate();
        FillSurface();
        surface?.Redraw?.Invoke();
    }

    // The window takes the picture's shape once for each new size, so an app capturing it gets the picture and no bars;
    // the owner may resize it after.
    private void Shape(Size size)
    {
        if (size == shaped || full || WindowState != FormWindowState.Normal)
        {
            return;
        }

        shaped = size;
        var work = Screen.FromControl(this).WorkingArea;
        // One of the picture's pixels to one of the monitor's where it fits: nothing is scaled and nothing is lost.
        var above = barShown ? bar.Height : 0;
        var scale = Math.Min(1f, Math.Min((float)work.Width * 4 / 5 / size.Width, ((float)work.Height * 4 / 5 - above) / size.Height));
        ClientSize = new Size((int)(size.Width * scale), (int)(size.Height * scale) + above);
        KeepOnScreen();
    }

    private void Draw(Graphics graphics, Size area)
    {
        var clock = Stopwatch.StartNew();
        Interlocked.Exchange(ref pending, 0);
        lock (gate)
        {
            // Bars the owner's own resizing leaves are black, whatever the theme.
            graphics.Clear(Color.Black);
            if (picture is null)
            {
                return;
            }

            var target = Fitted(area, picture.Size);
            // ClientSize and the graphics are physical pixels (PerMonitorV2). Exact when it fits, else the best filter.
            graphics.InterpolationMode = target.Size == picture.Size ? InterpolationMode.NearestNeighbor : InterpolationMode.HighQualityBicubic;
            graphics.PixelOffsetMode = PixelOffsetMode.HighQuality;

            // Without this the filter blends the picture's edge with the black behind it.
            using var edges = new ImageAttributes();
            edges.SetWrapMode(WrapMode.TileFlipXY);
            graphics.DrawImage(picture, target, 0, 0, picture.Width, picture.Height, GraphicsUnit.Pixel, edges);
            paintMs += clock.Elapsed.TotalMilliseconds;
            paints++;
        }
    }

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint MonitorFromWindow(nint window, uint flags);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint GetMessageExtraInfo();

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint GetWindowThreadProcessId(nint window, out uint process);

    // The card's window. The mouse goes through it to the canvas below, so what is clicked maps as it always did.
    private sealed class Surface : System.Windows.Forms.Control
    {
        public Surface()
        {
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.Opaque, true);
            SetStyle(ControlStyles.Selectable, false);
            TabStop = false;
        }

        // A field: a property of a control would ask the designer what to do with it.
        public Action? Redraw;

        protected override void WndProc(ref Message m)
        {
            if (m.Msg == HitTest)
            {
                m.Result = ThroughToBelow;
                return;
            }

            base.WndProc(ref m);
        }
    }

    // A child is left to right whatever its form is (see MacroWindow.Backdrop), so Arabic never flips the picture.
    private sealed class Canvas : System.Windows.Forms.Control
    {
        private readonly DesktopWindow window;

        public Canvas(DesktopWindow window)
        {
            this.window = window;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            SetStyle(ControlStyles.Selectable, false);
            TabStop = false;
            RightToLeft = RightToLeft.No;
        }

        protected override void OnPaint(PaintEventArgs e) => window.Draw(e.Graphics, ClientSize);

        // Windows holds the mouse to this window while a button is down, so a drag that leaves it still ends here.
        protected override void OnMouseDown(MouseEventArgs e)
        {
            base.OnMouseDown(e);
            window.Pressed(e);
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            base.OnMouseMove(e);
            window.Moved(e);
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            base.OnMouseUp(e);
            window.Released(e);
        }

        // After an up there is no press left to cancel.
        protected override void OnMouseCaptureChanged(EventArgs e)
        {
            base.OnMouseCaptureChanged(e);

            // Windows says so as well when this window takes the mouse again, which loses nothing.
            if (!Capture)
            {
                window.DropPress("mouse");
            }
        }
    }
}
