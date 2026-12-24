using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using Edgepad.Controls;

namespace Edgepad.Ui;

/// <summary>
/// The phone's screen or camera in a window of its own, or a note saying why there is none. While a picture is live the
/// client area holds nothing else, and the title never changes, so another app can find and capture it. It only shows: nothing
/// typed or clicked in it goes to the phone. One at a time; closing it ends the sharing and frees it, and the tray
/// stays. Made and closed on the UI thread; <see cref="Present"/> and <see cref="Note"/> may come from any.
/// </summary>
internal sealed class DesktopWindow : Form
{
    private const int StartWidth = 360;
    private const int StartHeight = 720;
    private const int Least = 240;

    // UI thread only.
    private static DesktopWindow? current;
    private static int phones;

    private readonly Lock gate = new();
    private readonly Label note = new() { Dock = DockStyle.Fill, TextAlign = ContentAlignment.MiddleCenter, UseMnemonic = false };
    private readonly SynchronizationContext ui;

    // Under gate.
    private Bitmap? picture;
    private bool gone;

    // UI thread only: the picture size the window was last shaped to.
    private Size shaped;

    private DesktopWindow()
    {
        ui = SynchronizationContext.Current ?? new WindowsFormsSynchronizationContext();
        var palette = Palette.Current;
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        Text = "Edgepad";
        BackColor = palette.Card;
        note.ForeColor = palette.Ink;
        note.BackColor = palette.Card;
        DoubleBuffered = true;
        ResizeRedraw = true;
        KeyPreview = true;
        StartPosition = FormStartPosition.CenterScreen;
        AccessibleRole = AccessibleRole.Window;
        Controls.Add(note);
        Rest();
    }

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
            current.WindowState = FormWindowState.Normal;
            current.Activate();
        }

        return current;
    }

    /// <summary>A phone is connected until the result is disposed; an open window's note follows.</summary>
    public static IDisposable PhoneLinked(SynchronizationContext ui)
    {
        ui.Post(_ => Count(1), null);
        return new Subscription(() => ui.Post(_ => Count(-1), null));
    }

    protected override bool ShowWithoutActivation => true;

    /// <summary>The note of a window with no sharing going on.</summary>
    public void Rest() => Note(phones > 0 ? Strings.Window_Waiting : Strings.Window_NoPhone);

    /// <summary>Takes the picture away at once and says <paramref name="text"/> instead.</summary>
    public void Note(string text)
    {
        lock (gate)
        {
            picture?.Dispose();
            picture = null;
        }

        ui.Post(
            _ =>
            {
                if (IsDisposed)
                {
                    return;
                }

                shaped = default;
                note.Text = text;
                note.Visible = true;
                AccessibleName = text;
                Invalidate();
            },
            null);
    }

    /// <summary>Shows one tightly packed BGRA picture.</summary>
    public void Present(byte[] bgra, int width, int height)
    {
        lock (gate)
        {
            if (gone)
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

        ui.Post(
            _ =>
            {
                if (IsDisposed)
                {
                    return;
                }

                // A note posted after this picture has already taken it away.
                Size size;
                lock (gate)
                {
                    if (picture is null)
                    {
                        return;
                    }

                    size = picture.Size;
                }

                Shape(size);
                note.Visible = false;
                AccessibleName = Strings.Window_Picture;
                Invalidate();
            },
            null);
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
        var longSide = Theme.Scale(StartHeight, DeviceDpi);
        var scale = Math.Min((float)longSide / Math.Max(size.Width, size.Height), Math.Min((float)work.Width * 4 / 5 / size.Width, (float)work.Height * 4 / 5 / size.Height));
        ClientSize = new Size((int)(size.Width * scale), (int)(size.Height * scale));
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        Theme.DarkTitleBar(Handle, Palette.Current.IsDark);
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

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        lock (gate)
        {
            if (picture is null)
            {
                return;
            }

            // Bars the owner's own resizing leaves are black, whatever the theme.
            e.Graphics.Clear(Color.Black);
            var scale = Math.Min((float)ClientSize.Width / picture.Width, (float)ClientSize.Height / picture.Height);
            var size = new SizeF(picture.Width * scale, picture.Height * scale);
            e.Graphics.DrawImage(picture, (ClientSize.Width - size.Width) / 2, (ClientSize.Height - size.Height) / 2, size.Width, size.Height);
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

        base.OnFormClosed(e);
    }

    private static void Count(int change)
    {
        phones += change;

        // A picture or a note about one stays; only the resting note says whether a phone is there.
        if (current is { } window && window.note.Visible
            && (window.note.Text == Strings.Window_NoPhone || window.note.Text == Strings.Window_Waiting))
        {
            window.Rest();
        }
    }
}
