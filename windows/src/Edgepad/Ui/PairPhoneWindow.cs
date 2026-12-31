using System.Drawing.Drawing2D;
using System.Globalization;
using Edgepad.Injection;
using Edgepad.Net;
using Edgepad.Network;

namespace Edgepad.Ui;

/// <summary>
/// The tray's "Pair a phone": a QR code a phone scans to pair, with the time it still lives and Cancel. One window at a
/// time; asking again puts a new code in the one that is up. It closes on Cancel, the close box, the countdown reaching
/// zero, or a phone using the code, and every close kills the code. The text holds the secret, so it is never logged.
/// UI thread only, except the code's Spent event, which is posted to it.
/// </summary>
internal sealed class PairPhoneWindow : Form
{
    private const int DialogWidth = 340;
    private const int Pad = 24;
    private const int Box = 36;

    // The picture's side at 96 dpi, to the whole module.
    private const int Side = 270;

    private static PairPhoneWindow? current;

    private readonly Palette palette = Palette.Current;
    private readonly QrPairing qr;
    private readonly SynchronizationContext ui;
    private readonly Action<string?> spent;
    private readonly Label heading = new() { AutoSize = false, Text = Strings.Pair_Title };
    private readonly Label clock = new() { AutoSize = false };
    private readonly Label access = new() { AutoSize = false };
    private readonly QrBox picture = new();
    private readonly FlatButton cancel;
    private readonly System.Windows.Forms.Timer tick = new() { Interval = 250 };
    private long deadline;
    private bool ended;

    private PairPhoneWindow(QrPairing qr, string text)
    {
        this.qr = qr;
        ui = SynchronizationContext.Current ?? new WindowsFormsSynchronizationContext();
        Text = Strings.Pair_Title;
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        ShowIcon = false;
        ShowInTaskbar = true;
        StartPosition = FormStartPosition.CenterScreen;
        AutoScaleMode = AutoScaleMode.None;
        BackColor = palette.Card;

        cancel = new FlatButton(Strings.Common_Cancel, ButtonKind.Outline, palette);
        cancel.Click += (_, _) => Close();
        CancelButton = cancel;
        tick.Tick += (_, _) => Count();
        spent = _ => ui.Post(_ => Close(), null);
        qr.Spent += spent;
        access.Text = PairingText.Access(qr.PlayerTwoOnly);
        Controls.AddRange([heading, clock, access, picture, cancel]);
        Replace(text);
        tick.Start();
        Relayout();
    }

    /// <summary>The countdown text, whole seconds as m:ss.</summary>
    internal static string Clock(int seconds) =>
        string.Create(CultureInfo.InvariantCulture, $"{seconds / 60}:{seconds % 60:00}");

    /// <summary>
    /// Opens the window, or puts the one that is up in front with its code unchanged: a new code while a phone is
    /// mid-pairing would be spent by that phone's proof for the old one. Call on the UI thread.
    /// </summary>
    public static void Open(NetworkServer network)
    {
        if (current is { } shown)
        {
            shown.Activate();
            return;
        }

        var text = network.NewQrText();
        if (text is null)
        {
            Log.Write("Pair a phone: no code, since the network is not listening or has no address.");
            Ask.Message(null, Strings.Pair_NoAddress, Strings.Pair_Title, MessageBoxIcon.Information);
            return;
        }

        current = new PairPhoneWindow(network.Qr, text);
        Injection.PromptGate.Shared.While(current);
        current.Show();
    }

    /// <summary>Closes the window if one is up, killing its code: Pair with a QR code was turned off. UI thread only.</summary>
    public static void CloseShown() => current?.Close();

    private void Replace(string text)
    {
        picture.Set(QrMatrix.Of(text));
        deadline = Environment.TickCount64 + (long)QrPairing.Lifetime.TotalMilliseconds;
        Count();
        Relayout();
    }

    private void Count()
    {
        var left = PairingPrompt.SecondsLeft(deadline, Environment.TickCount64);
        clock.Text = Clock(left);
        if (left == 0)
        {
            Close();
        }
    }

    private int S(int value) => Theme.Scale(value, DeviceDpi);

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        Theme.DarkTitleBar(Handle, palette.IsDark);
        Relayout();
    }

    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);
        Reveal.Window(this);
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        if (!ended)
        {
            ended = true;
            tick.Stop();
            qr.Spent -= spent;
            qr.Withdraw();
            current = null;
        }

        base.OnFormClosed(e);
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            tick.Dispose();
        }

        base.Dispose(disposing);
    }

    private void Relayout()
    {
        var width = S(DialogWidth - (Pad * 2));
        var left = S(Pad);
        var y = S(Pad);

        heading.Font = Theme.Font(Theme.Scale(20f, DeviceDpi), Weight.Bold);
        heading.ForeColor = palette.Ink;
        heading.BackColor = palette.Card;
        clock.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        clock.ForeColor = palette.Dim;
        clock.BackColor = palette.Card;
        clock.TextAlign = ContentAlignment.MiddleRight;
        var row = heading.Font.Height;
        var clockWidth = S(64);
        heading.SetBounds(left, y, width - clockWidth, row);
        clock.SetBounds(left + width - clockWidth, y, clockWidth, row);
        y += row + S(16);

        access.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        access.ForeColor = palette.Dim;
        access.BackColor = palette.Card;
        var told = TextRenderer.MeasureText(access.Text, access.Font, new Size(width, 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding).Height;
        access.SetBounds(left, y, width, told);
        y += told + S(16);

        var side = picture.SideFor(S(Side));
        picture.SetBounds(left + ((width - side) / 2), y, side, side);
        y += side + S(16);

        var button = cancel.FitWidth(DeviceDpi);
        cancel.SetBounds(left + ((width - button) / 2), y, button, S(Box));
        ClientSize = new Size(S(DialogWidth), y + S(Box + Pad));
    }

    /// <summary>Black squares on white, one whole number of pixels each, no smoothing; the quiet zone is in the matrix.</summary>
    private sealed class QrBox : Control
    {
        private bool[][] modules = [];

        public QrBox()
        {
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true);
            TabStop = false;
            AccessibleRole = AccessibleRole.Graphic;
            AccessibleName = Strings.Pair_Title;
        }

        public void Set(bool[][] next)
        {
            modules = next;
            Invalidate();
        }

        /// <summary>The side that holds the modules in whole pixels, at most <paramref name="target"/>.</summary>
        public int SideFor(int target) => modules.Length * ModuleFor(target);

        private int ModuleFor(int target) => modules.Length == 0 ? 1 : Math.Max(1, target / modules.Length);

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.SmoothingMode = SmoothingMode.None;
            e.Graphics.PixelOffsetMode = PixelOffsetMode.Half;
            e.Graphics.Clear(Color.White);
            var step = ModuleFor(Math.Min(Width, Height));
            using var ink = new SolidBrush(Color.Black);
            for (var y = 0; y < modules.Length; y++)
            {
                for (var x = 0; x < modules[y].Length; x++)
                {
                    if (modules[y][x])
                    {
                        e.Graphics.FillRectangle(ink, x * step, y * step, step, step);
                    }
                }
            }
        }
    }
}
