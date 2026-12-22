using System.Drawing.Drawing2D;
using Edgepad.Injection;
using Edgepad.Trust;
using Edgepad.Ui;

namespace Edgepad.Transfer;

/// <summary>Where the drop circle is in one file drag.</summary>
internal enum DropPhase
{
    Hidden,
    Up,
    Over,
}

/// <summary>What happens to the drop circle: a drag starts, files come over it or leave it, the drag ends.</summary>
internal enum DropEvent
{
    DragStart,
    FilesEnter,
    Leave,
    End,
}

/// <summary>
/// When a drag is over, told from the mouse buttons and Escape on the circle's clock, since no event says it reliably.
/// A release is given a grace, or the window would be gone before OLE delivers the drop on it; with files over the circle
/// the drop or the leave is waited for, a little longer. Pure.
/// </summary>
internal sealed class DropEnd
{
    public const int GraceMs = 300;
    public const int OverGraceMs = 1000;

    private long? releasedAt;

    /// <summary>Escape was pressed with the button still down: the circle stays away until it is let go.</summary>
    public bool Cancelled { get; private set; }

    public void Reset()
    {
        releasedAt = null;
        Cancelled = false;
    }

    /// <summary>Whether the circle should go now.</summary>
    public bool IsOver(DropPhase phase, bool buttonDown, bool escape, long now)
    {
        if (buttonDown)
        {
            releasedAt = null;
            Cancelled |= escape;
            return Cancelled;
        }

        releasedAt ??= now;
        return now - releasedAt >= (phase == DropPhase.Over ? OverGraceMs : GraceMs);
    }
}

/// <summary>The drop circle's show and hide rules and its size and place. Pure, so a test needs no desktop.</summary>
internal static class DropRules
{
    /// <summary>How much bigger the circle is while files are over it.</summary>
    public const float Grown = 1.3f;

    /// <summary>The phase <paramref name="happened"/> leads to from <paramref name="now"/>; null for one that cannot happen there.</summary>
    public static DropPhase? Next(DropPhase now, DropEvent happened) => (now, happened) switch
    {
        (DropPhase.Hidden, DropEvent.DragStart) => DropPhase.Up,
        (DropPhase.Up, DropEvent.FilesEnter) => DropPhase.Over,
        (DropPhase.Over, DropEvent.Leave) => DropPhase.Up,
        (DropPhase.Up or DropPhase.Over, DropEvent.End) => DropPhase.Hidden,
        _ => null,
    };

    /// <summary>A <paramref name="side"/> square at the middle of the work area's left edge, inside it however small it is.</summary>
    public static Rectangle Frame(Rectangle work, int side, int margin)
    {
        var x = work.Left + Math.Clamp(margin, 0, Math.Max(0, work.Width - side));
        var y = work.Top + Math.Max(0, (work.Height - side) / 2);
        return new Rectangle(x, y, side, side);
    }

    /// <summary>The circle's diameter <paramref name="grow"/> of the way (0 to 1) from rest to grown.</summary>
    public static int Diameter(int size, double grow) => (int)Math.Round(size * (1 + ((Grown - 1) * Math.Clamp(grow, 0, 1))));
}

/// <summary>
/// <c>drop-circle.txt</c>: the tray's Drop circle switch, <c>enabled=0|1</c>. On unless the owner turned it off: the circle
/// sends nothing by itself, only files dropped on it.
/// </summary>
internal sealed class DropCircleSetting(string path) : SwitchFile(path, "drop circle", whenUnset: true)
{
    public static DropCircleSetting In(string directory) => new(Path.Combine(directory, "drop-circle.txt"));
}

/// <summary>
/// The blue circle at the middle of the left edge that takes files dragged onto it. Up only while a drag is in progress;
/// hidden, it takes no clicks and no drops. It never takes focus, and accepts only files (CF_HDROP). UI thread only.
/// </summary>
internal sealed class DropCircle : Form
{
    private const int RestSize = 56;
    private const int EdgeGap = 12;
    private const int IconSize = 22;
    private const int FrameMs = 25;

    // How often a settled circle looks for the drag's end.
    private const int WatchMs = 50;
    private const int WsExToolWindow = 0x00000080;
    private const int WsExNoActivate = 0x08000000;

    private readonly Action<IReadOnlyList<string>> onDrop;

    // Known limit (UX-D25): WinForms has no interpolator, so the fade and the grow are stepped by hand. Runs only while the
    // circle is up, or until the button of a drag cancelled with Escape is let go.
    private readonly System.Windows.Forms.Timer clock = new() { Interval = FrameMs };
    private readonly DropEnd end = new();

    private DropPhase phase; // Hidden
    private long shownAt;
    private long growAt;
    private double growFrom;
    private double grow;

    public DropCircle(Action<IReadOnlyList<string>> onDrop)
    {
        this.onDrop = onDrop;
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.Manual;
        ShowInTaskbar = false;
        TopMost = true;
        DoubleBuffered = true;
        AllowDrop = true;

        // Every size comes from Theme.Scale and DeviceDpi; WinForms' own scaling would fight it.
        AutoScaleMode = AutoScaleMode.None;
        clock.Tick += (_, _) => Step();
    }

    /// <summary>The phone files go to, as the owner reads it, for Narrator.</summary>
    public void ShowsPhone(string phone) => AccessibleName = Strings.Drop_SendTo.Fill(phone);

    /// <summary>WS_EX_NOACTIVATE keeps focus in the app the files come from; WS_EX_TOOLWINDOW keeps the circle out of Alt-Tab.</summary>
    protected override CreateParams CreateParams
    {
        get
        {
            var parameters = base.CreateParams;
            parameters.ExStyle |= WsExNoActivate | WsExToolWindow;
            return parameters;
        }
    }

    /// <summary>The other half of not stealing focus: WinForms shows this with SW_SHOWNOACTIVATE.</summary>
    protected override bool ShowWithoutActivation => true;

    /// <summary>A drag was seen. True when that put the circle up; a repeat within one drag does nothing.</summary>
    public bool DragStarted()
    {
        if (phase != DropPhase.Hidden || end.Cancelled)
        {
            return false;
        }

        // Read once, so an Escape pressed before this drag is not taken for one during it.
        _ = NativeMethods.GetAsyncKeyState((int)Keys.Escape);
        end.Reset();
        Apply(DropEvent.DragStart);
        return true;
    }

    public void DragEnded()
    {
        end.Reset();
        clock.Stop();
        Apply(DropEvent.End);
    }

    protected override void OnDragEnter(DragEventArgs drgevent)
    {
        base.OnDragEnter(drgevent);
        if (drgevent.Data?.GetDataPresent(DataFormats.FileDrop) == true)
        {
            Apply(DropEvent.FilesEnter);
        }

        drgevent.Effect = phase == DropPhase.Over ? DragDropEffects.Copy : DragDropEffects.None;
    }

    protected override void OnDragOver(DragEventArgs drgevent)
    {
        base.OnDragOver(drgevent);
        drgevent.Effect = phase == DropPhase.Over ? DragDropEffects.Copy : DragDropEffects.None;
    }

    protected override void OnDragLeave(EventArgs e)
    {
        base.OnDragLeave(e);
        Apply(DropEvent.Leave);
    }

    protected override void OnDragDrop(DragEventArgs drgevent)
    {
        base.OnDragDrop(drgevent);
        Apply(DropEvent.End);
        if (drgevent.Data?.GetData(DataFormats.FileDrop) is string[] { Length: > 0 } paths)
        {
            onDrop(paths);
        }
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
        Reshape();
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        var palette = Palette.Current;
        var graphics = e.Graphics;
        graphics.SmoothingMode = SmoothingMode.AntiAlias;
        graphics.Clear(palette.Accent);
        var icon = DropRules.Diameter(Theme.Scale(IconSize, DeviceDpi), grow);
        Icons.Draw(graphics, Icons.Download, new RectangleF((Width - icon) / 2f, (Height - icon) / 2f, icon, icon), palette.OnAccent);
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            clock.Dispose();
        }

        base.Dispose(disposing);
    }

    private void Apply(DropEvent happened)
    {
        if (DropRules.Next(phase, happened) is not { } next)
        {
            return;
        }

        var was = phase;
        phase = next;
        if (next == DropPhase.Hidden)
        {
            if (end.Cancelled)
            {
                clock.Interval = WatchMs;
            }
            else
            {
                clock.Stop();
            }

            Hide();
            return;
        }

        var now = Environment.TickCount64;
        if (was == DropPhase.Hidden)
        {
            shownAt = now;
            grow = 0;
            Relayout();
            Reshape();
            Opacity = Theme.Motion.Reveal == 0 ? 1 : 0;
            Show();
        }
        else
        {
            growFrom = grow;
            growAt = now;
        }

        clock.Interval = FrameMs;
        clock.Start();
    }

    private void Step()
    {
        if (phase == DropPhase.Hidden)
        {
            // Only after Escape: waiting for the button to be let go.
            if (!ButtonDown())
            {
                end.Reset();
                clock.Stop();
            }

            return;
        }

        var now = Environment.TickCount64;
        if (end.IsOver(phase, ButtonDown(), NativeMethods.GetAsyncKeyState((int)Keys.Escape) != 0, now))
        {
            Apply(DropEvent.End);
            return;
        }

        var fade = Progress.Of(now - shownAt, Theme.Motion.Reveal);
        if (fade != Opacity)
        {
            Opacity = fade;
        }

        var target = phase == DropPhase.Over ? 1 : 0;
        var progress = Progress.Of(now - growAt, Theme.Motion.Press);
        var next = progress >= 1 ? target : growFrom + ((target - growFrom) * progress);
        if (next != grow)
        {
            grow = next;
            Reshape();
        }

        if (fade >= 1 && progress >= 1)
        {
            clock.Interval = WatchMs;
        }
    }

    // Either button: a drag can be made with the right one, and the two can be swapped.
    internal static bool ButtonDown() =>
        NativeMethods.GetAsyncKeyState((int)Keys.LButton) < 0 || NativeMethods.GetAsyncKeyState((int)Keys.RButton) < 0;

    /// <summary>On the screen under the pointer, sized for its dpi, with room to grow.</summary>
    private void Relayout()
    {
        var work = Screen.FromPoint(Cursor.Position).WorkingArea;
        var side = DropRules.Diameter(Theme.Scale(RestSize, DeviceDpi), 1);
        Bounds = DropRules.Frame(work, side, Theme.Scale(EdgeGap, DeviceDpi));
    }

    /// <summary>
    /// The circle is a window region, so drops and the desktop pass through the square around it. Control.Region disposes
    /// the one it replaces.
    /// </summary>
    private void Reshape()
    {
        var diameter = DropRules.Diameter(Theme.Scale(RestSize, DeviceDpi), grow);
        var inset = (Width - diameter) / 2f;
        using var shape = new GraphicsPath();
        shape.AddEllipse(inset, inset, diameter, diameter);
        Region = new Region(shape);
        Invalidate();
    }
}
