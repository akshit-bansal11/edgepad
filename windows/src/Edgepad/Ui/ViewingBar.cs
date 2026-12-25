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
internal sealed partial class ViewingBar : Form
{
    private static readonly CompositeFormat Watching = CompositeFormat.Parse(Strings.Viewing_Now);

    private static readonly CompositeFormat Connected = CompositeFormat.Parse(Strings.Remote_Connected);

    private readonly bool away;
    private readonly Label text = new() { AutoSize = true, UseMnemonic = false };
    private readonly FlatButton stop;
    private readonly FlatButton? close;
    private readonly ToolTip? tip;
    private readonly Action onStop;
    private bool dismissed;
    private volatile nint window;
    private Rectangle? shownOn;

    // The away bar only: the viewing bar is raised by its stream.
    private readonly System.Windows.Forms.Timer? raise;

    public ViewingBar(string phone, Action onStop, bool away = false, Func<bool>? hidden = null)
    {
        this.onStop = onStop;
        this.away = away;
        var palette = Palette.Current;
        var watching = string.Format(CultureInfo.CurrentCulture, away ? Connected : Watching, phone);

        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedSingle;
        ControlBox = false;
        MinimizeBox = false;
        MaximizeBox = false;
        TopMost = true;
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
        if (hidden is not null)
        {
            close = new FlatButton("", ButtonKind.Ghost, palette, Icons.Close) { AccessibleName = Strings.Viewing_Hide };
            tip = new ToolTip();
            tip.SetToolTip(close, Strings.Viewing_Hide);

            // The view goes on; the card goes only once something else says so.
            close.Click += (_, _) =>
            {
                if (hidden())
                {
                    Hide();
                }
            };
            Controls.Add(close);
        }

        if (away)
        {
            raise = new System.Windows.Forms.Timer { Interval = 1000 };
            raise.Tick += (_, _) => Raise();
            raise.Start();
        }
    }

    private const int CloakedAttribute = 14; // DWMWA_CLOAKED
    private const nint TopMostWindow = -1; // HWND_TOPMOST
    private const uint NoSize = 0x0001;
    private const uint NoMove = 0x0002;
    private const uint NoActivate = 0x0010;
    private const uint AsyncPosition = 0x4000;

    /// <summary>The window, for <see cref="Probe"/> from another thread; 0 until it is made.</summary>
    public nint Window => window;

    /// <summary>An away bar has been sized and waits to be placed among the others.</summary>
    public event Action? Sized;

    protected override bool ShowWithoutActivation => true;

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

        var cloaked = DwmGetWindowAttribute(window, CloakedAttribute, out var cloak, sizeof(int)) < 0 || cloak != 0;
        var middle = new Point((box.Left + box.Right) / 2, (box.Top + box.Bottom) / 2);
        return new BarState(true, IsWindowVisible(window), IsIconic(window), cloaked, screen.Contains(middle));
    }

    /// <summary>Puts the bar back above other topmost windows, without taking the keyboard.</summary>
    public void Raise()
    {
        if (!IsDisposed && IsHandleCreated)
        {
            _ = SetWindowPos(Handle, TopMostWindow, 0, 0, 0, 0, NoSize | NoMove | NoActivate | AsyncPosition);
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
        raise?.Dispose();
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
            Location = new Point(work.Left + ((work.Width - Width) / 2), work.Top + edge);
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
