using System.Globalization;
using System.Runtime.InteropServices;
using System.Text;
using Edgepad.Streaming;

namespace Edgepad.Ui;

/// <summary>
/// Says who is watching this screen, or is connected from away (then at the bottom, clear of the other), with Stop. Topmost at the top of the primary screen, shown without taking the
/// keyboard, and reachable by it from the taskbar. Closing it is Stop: it never goes while the picture is still sent.
/// Made, used and closed on the UI thread.
/// </summary>
internal sealed partial class ViewingBar : TopmostForm
{
    private static readonly CompositeFormat Watching = CompositeFormat.Parse(Strings.Viewing_Now);

    private static readonly CompositeFormat Connected = CompositeFormat.Parse(Strings.Remote_Connected);

    private readonly bool away;
    private readonly int below;
    private readonly Label text = new() { AutoSize = true, UseMnemonic = false };
    private readonly FlatButton stop;
    private readonly FlatButton? close;
    private readonly ToolTip? tip;
    private readonly Action onStop;
    private bool dismissed;
    private bool crossByMouse;
    private volatile nint window;

    // The small round mark the card shrinks to; made at the first cross, shown while the card is hidden.
    private MarkForm? mark;
    private Rectangle? shownOn;

    // Follows the owner to another virtual desktop; the away bar is raised by it too, the viewing bar by its stream.
    private readonly System.Windows.Forms.Timer follow = new() { Interval = 250 };

    public ViewingBar(string phone, Action onStop, bool away = false, bool cross = false, string? says = null, int below = 0)
    {
        this.onStop = onStop;
        this.away = away;
        this.below = below;
        var palette = Palette.Current;
        var watching = says ?? string.Format(CultureInfo.CurrentCulture, away ? Connected : Watching, phone);

        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedSingle;
        ControlBox = false;
        MinimizeBox = false;
        MaximizeBox = false;
        StartPosition = FormStartPosition.Manual;
        // The sentence is in the body only: a caption repeating it said everything twice. Screen readers get it as the name.
        Text = "Edgepad";
        AccessibleName = watching;
        BackColor = palette.Card;
        AccessibleRole = AccessibleRole.Alert;
        text.Text = watching;
        text.ForeColor = palette.Ink;
        stop = new FlatButton(Strings.Viewing_Stop, ButtonKind.Primary, palette);
        stop.Click += (_, _) => onStop();
        Controls.Add(text);
        Controls.Add(stop);
        if (cross)
        {
            close = new FlatButton("", ButtonKind.Ghost, palette, Icons.Close) { AccessibleName = Strings.Viewing_Hide };
            tip = new ToolTip();
            tip.SetToolTip(close, Strings.Viewing_Hide);

            // The view goes on, and the card shrinks to its mark.
            close.MouseDown += (_, _) => crossByMouse = true;
            close.KeyDown += (_, _) => crossByMouse = false;
            close.Click += (_, _) => Shrink();
            Controls.Add(close);
        }

        follow.Tick += (_, _) =>
        {
            Follow();
            if (away)
            {
                Raise();
            }
        };
        follow.Start();
    }

    /// <summary>Whether Windows holds a window back from the desktop in view; a seam for tests.</summary>
    [System.ComponentModel.DesignerSerializationVisibility(System.ComponentModel.DesignerSerializationVisibility.Hidden)]
    internal Func<nint, bool> Cloaked { get; set; } = IsCloaked;

    private static bool IsCloaked(nint window) =>
        DwmGetWindowAttribute(window, CloakedAttribute, out var cloak, sizeof(int)) < 0 || cloak != 0;

    /// <summary>
    /// Brings the card, or the mark, to the virtual desktop now in view: a window shown again opens there. Windows gives
    /// no documented way to name that desktop for IVirtualDesktopManager.MoveWindowToDesktop, and a tool window, which
    /// is on every desktop, is not on the taskbar for the keyboard to reach. While it cannot be shown, <see cref="Probe"/>
    /// keeps the pictures back.
    /// </summary>
    internal void Follow()
    {
        Form showing = mark is { Visible: true } ? mark : this;
        if (showing.Visible && showing.IsHandleCreated && Cloaked(showing.Handle))
        {
            showing.Hide();
            showing.Show();
            Raise();
        }
    }

    private const int CloakedAttribute = 14; // DWMWA_CLOAKED
    private const nint TopMostWindow = -1; // HWND_TOPMOST
    private const uint NoSize = 0x0001;
    private const uint NoMove = 0x0002;
    private const uint NoActivate = 0x0010;
    private const uint AsyncPosition = 0x4000;

    /// <summary>The window now showing, card or mark, for <see cref="Probe"/> from another thread; 0 until it is made.</summary>
    public nint Window => window;

    /// <summary>The mark, once the card has been shrunk.</summary>
    internal Form? Mark => mark;

    private const int MarkSide = 28;

    private void Shrink()
    {
        mark ??= new MarkForm(AccessibleName!, Restore, onStop) { RightToLeft = RightToLeft };
        PlaceMark();
        // Pressed from the keyboard, the mark takes it on: Enter there brings the card back. A click gives it nothing.
        var held = ContainsFocus && !crossByMouse;
        crossByMouse = false;
        mark.Show();
        window = mark.Handle;
        Hide();
        if (held)
        {
            mark.Activate();
        }
    }

    private void Restore()
    {
        Show();
        window = Handle;
        mark?.Hide();
        Raise();
        Activate();
        stop.Select();
    }

    // The card's own corner, the one its cross is in.
    private void PlaceMark()
    {
        if (mark is not null)
        {
            // Sized again each time: the screen or its scale may have changed.
            mark.Fit(DeviceDpi);
            mark.Location = new Point(Theme.IsRtl ? Left : Right - mark.Width, Top);
        }
    }

    /// <summary>An away bar has been sized and waits to be placed among the others.</summary>
    public event Action? Sized;

    /// <summary>
    /// What Windows says of the bar, from any thread: there, not minimised, not cloaked (another virtual desktop) and on
    /// <paramref name="screen"/>. A question Windows will not answer counts against it.
    /// </summary>
    public static BarState Probe(nint window, Rectangle screen)
    {
        if (window == 0 || !IsWindow(window) || !GetWindowRect(window, out var box))
        {
            return default;
        }

        var cloaked = IsCloaked(window);
        var middle = new Point((box.Left + box.Right) / 2, (box.Top + box.Bottom) / 2);
        return new BarState(true, IsWindowVisible(window), IsIconic(window), cloaked, screen.Contains(middle));
    }

    /// <summary>Puts the bar back above other topmost windows, without taking the keyboard.</summary>
    public void Raise()
    {
        if (!IsDisposed && IsHandleCreated)
        {
            var showing = mark is { Visible: true } ? mark.Handle : Handle;
            _ = SetWindowPos(showing, TopMostWindow, 0, 0, 0, 0, NoSize | NoMove | NoActivate | AsyncPosition);
        }
    }

    /// <summary>Moves the bar to the screen now being shown.</summary>
    public void Place(Rectangle screen)
    {
        shownOn = screen;
        if (!IsDisposed)
        {
            Relayout();
        }
    }

    /// <summary>Takes the bar down because the viewing ended; unlike a close from the owner, it stops nothing.</summary>
    public void Dismiss()
    {
        dismissed = true;
        mark?.Dispose();
        Close();
        Dispose();
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        window = Handle;
        Theme.DarkTitleBar(Handle, Palette.Current.IsDark);
    }

    protected override void OnLoad(EventArgs e)
    {
        base.OnLoad(e);
        Relayout();
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        follow.Dispose();
        tip?.Dispose();
        base.OnFormClosed(e);
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        base.OnFormClosing(e);
        if (!dismissed && e.CloseReason == CloseReason.UserClosing)
        {
            e.Cancel = true;
            onStop();
        }
    }

    private void Relayout()
    {
        var dpi = DeviceDpi;
        var gap = Theme.Scale(16, dpi);
        var edge = Theme.Scale(12, dpi);
        text.Font = Theme.Font(Theme.Scale(14f, dpi), Weight.Regular);
        var button = new Size(stop.FitWidth(dpi), Theme.Scale(32, dpi));
        var work = shownOn is { } screen ? Screen.FromRectangle(screen).WorkingArea : Screen.PrimaryScreen?.WorkingArea ?? SystemInformation.WorkingArea;

        // A long name wraps rather than push Stop off a small screen.
        var cross = close is null ? 0 : button.Height + edge;
        text.MaximumSize = new Size(Math.Max(1, work.Width - (2 * gap) - button.Width - cross - (2 * edge)), 0);
        var label = text.PreferredSize;
        var height = Math.Max(label.Height, button.Height) + (2 * edge);
        ClientSize = new Size(gap + label.Width + gap + button.Width + cross + edge, height);
        text.Location = new Point(gap, (height - label.Height) / 2);
        stop.Bounds = new Rectangle(new Point(gap + label.Width + gap, (height - button.Height) / 2), button);
        if (close is not null)
        {
            close.Bounds = new Rectangle(stop.Right + edge, stop.Top, button.Height, button.Height);
        }

        if (away)
        {
            Sized?.Invoke();
        }
        else
        {
            Location = new Point(work.Left + ((work.Width - Width) / 2), work.Top + edge + (below * (Height + edge)));
            PlaceMark();
        }
    }

    /// <summary>A round button with an eye: pointing names who is viewing, a click or Enter brings the card back.</summary>
    private sealed class MarkForm : TopmostForm
    {
        private readonly ToolTip tip = new();
        private readonly Action stop;

        public MarkForm(string watching, Action open, Action stop)
        {
            this.stop = stop;
            FormBorderStyle = FormBorderStyle.None;
            StartPosition = FormStartPosition.Manual;
            Text = "Edgepad";
            AccessibleName = watching;
            var button = new FlatButton("", ButtonKind.Primary, Palette.Current, Icons.Eye) { AccessibleName = watching, Dock = DockStyle.Fill };
            button.Click += (_, _) => open();
            tip.SetToolTip(button, watching);
            Controls.Add(button);
        }

        /// <summary>A round <see cref="MarkSide"/> at this scale.</summary>
        public void Fit(int dpi)
        {
            var side = Theme.Scale(MarkSide, dpi);
            using var circle = new System.Drawing.Drawing2D.GraphicsPath();
            circle.AddEllipse(0, 0, side, side);
            var old = Region;
            Region = new Region(circle);
            old?.Dispose();
            ClientSize = new Size(side, side);
        }

        protected override void OnDpiChanged(DpiChangedEventArgs e)
        {
            base.OnDpiChanged(e);
            Fit(e.DeviceDpiNew);
        }

        // Closing it from the taskbar is Stop, as closing the card is.
        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            base.OnFormClosing(e);
            if (e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true;
                stop();
            }
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                tip.Dispose();
            }

            base.Dispose(disposing);
        }
    }

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool IsWindow(nint window);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool SetWindowPos(nint window, nint after, int x, int y, int width, int height, uint flags);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool IsWindowVisible(nint window);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool IsIconic(nint window);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool GetWindowRect(nint window, out Box box);

    [LibraryImport("dwmapi.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial int DwmGetWindowAttribute(nint window, int attribute, out int value, int size);

    [StructLayout(LayoutKind.Sequential)]
    private struct Box
    {
        public int Left;
        public int Top;
        public int Right;
        public int Bottom;
    }
}
