using System.Diagnostics;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using System.Windows.Forms.Automation;
using Edgepad.Controls;
using Edgepad.Streaming;

namespace Edgepad.Ui;

/// <summary>
/// The phone's screen or camera in a window of its own, or a note saying why there is none. While a picture is live the
/// client area holds nothing else, and the title never changes, so another app can find and capture it. It only shows:
/// nothing typed or clicked in it goes to the phone. One at a time; closing it ends the sharing and frees it, and the
/// tray stays. Made and closed on the UI thread; <see cref="Present"/>, <see cref="Note"/> and <see cref="Rest"/> may
/// come from any.
/// </summary>
internal sealed class DesktopWindow : Form
{
    private const int StartWidth = 360;
    private const int StartHeight = 720;
    private const int Least = 240;
    private const int LingerMs = 10_000;

    // UI thread only.
    private static DesktopWindow? current;
    private static int phones;
    private static int networkPhones;

    private readonly Lock gate = new();
    private readonly Label note = new() { Dock = DockStyle.Fill, TextAlign = ContentAlignment.MiddleCenter, UseMnemonic = false };
    private readonly Canvas canvas;
    private readonly SynchronizationContext ui;

    // 1 while a picture waits to be painted: newer ones replace it and queue nothing.
    private int pending;

    // Under gate.
    private Bitmap? picture;
    private bool gone;
    private double paintMs;
    private int paints;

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
    }

    /// <summary>That stream ended: a window that opened by itself goes after a while with none. UI thread.</summary>
    public void Detach()
    {
        if (--streams == 0 && !kept && !IsDisposed)
        {
            linger.Start();
        }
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

    protected override void OnLoad(EventArgs e)
    {
        base.OnLoad(e);
        note.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        MinimumSize = new Size(Theme.Scale(Least, DeviceDpi), Theme.Scale(Least, DeviceDpi));
        var work = Screen.FromControl(this).WorkingArea;
        ClientSize = new Size(Theme.Scale(StartWidth, DeviceDpi), Math.Min(Theme.Scale(StartHeight, DeviceDpi), work.Height * 4 / 5));
        CenterToScreen();
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        note.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
    }

    protected override void OnKeyDown(KeyEventArgs e)
    {
        base.OnKeyDown(e);
        if (e.KeyCode == Keys.Escape)
        {
            Close();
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

        linger.Dispose();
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

    private void Replace(Func<string> text)
    {
        lock (gate)
        {
            picture?.Dispose();
            picture = null;
        }

        ui.Post(
            _ =>
            {
                bool newer;
                lock (gate)
                {
                    newer = picture is not null;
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
            if (picture is null)
            {
                Interlocked.Exchange(ref pending, 0);
                return;
            }

            size = picture.Size;
        }

        Shape(size);
        note.Visible = false;
        canvas.Visible = true;
        AccessibleName = Strings.Window_Picture;
        canvas.Invalidate();
    }

    // The window takes the picture's shape once for each new size, so an app capturing it gets the picture and no bars;
    // the owner may resize it after.
    private void Shape(Size size)
    {
        if (size == shaped || WindowState != FormWindowState.Normal)
        {
            return;
        }

        shaped = size;
        var work = Screen.FromControl(this).WorkingArea;
        // One of the picture's pixels to one of the monitor's where it fits: nothing is scaled and nothing is lost.
        var scale = Math.Min(1f, Math.Min((float)work.Width * 4 / 5 / size.Width, (float)work.Height * 4 / 5 / size.Height));
        ClientSize = new Size((int)(size.Width * scale), (int)(size.Height * scale));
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

            var scale = Math.Min((float)area.Width / picture.Width, (float)area.Height / picture.Height);
            var size = new SizeF(picture.Width * scale, picture.Height * scale);
            // ClientSize and the graphics are physical pixels (PerMonitorV2). Exact when it fits, else the best filter.
            graphics.InterpolationMode = scale == 1 ? InterpolationMode.NearestNeighbor : InterpolationMode.HighQualityBicubic;
            graphics.PixelOffsetMode = PixelOffsetMode.HighQuality;

            // Without this the filter blends the picture's edge with the black behind it.
            using var edges = new ImageAttributes();
            edges.SetWrapMode(WrapMode.TileFlipXY);
            var target = Rectangle.Round(new RectangleF((area.Width - size.Width) / 2, (area.Height - size.Height) / 2, size.Width, size.Height));
            graphics.DrawImage(picture, target, 0, 0, picture.Width, picture.Height, GraphicsUnit.Pixel, edges);
            paintMs += clock.Elapsed.TotalMilliseconds;
            paints++;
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
    }
}
