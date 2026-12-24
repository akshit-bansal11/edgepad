using System.Globalization;
using System.Text;

namespace Edgepad.Ui;

/// <summary>
/// Says who is watching this screen, with Stop. Topmost at the top of the primary screen, shown without taking the
/// keyboard, and reachable by it from the taskbar. Closing it is Stop: it never goes while the picture is still sent.
/// Made, used and closed on the UI thread.
/// </summary>
internal sealed class ViewingBar : Form
{
    private static readonly CompositeFormat Watching = CompositeFormat.Parse(Strings.Viewing_Now);

    private readonly Label text = new() { AutoSize = true, UseMnemonic = false };
    private readonly FlatButton stop;
    private readonly Action onStop;
    private bool dismissed;

    public ViewingBar(string phone, Action onStop)
    {
        this.onStop = onStop;
        var palette = Palette.Current;
        var watching = string.Format(CultureInfo.CurrentCulture, Watching, phone);

        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedSingle;
        ControlBox = false;
        TopMost = true;
        StartPosition = FormStartPosition.Manual;
        Text = watching;
        BackColor = palette.Card;
        AccessibleRole = AccessibleRole.Alert;
        text.Text = watching;
        text.ForeColor = palette.Ink;
        stop = new FlatButton(Strings.Viewing_Stop, ButtonKind.Primary, palette);
        stop.Click += (_, _) => onStop();
        Controls.Add(text);
        Controls.Add(stop);
    }

    protected override bool ShowWithoutActivation => true;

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
        var label = text.PreferredSize;
        var button = new Size(stop.FitWidth(dpi), Theme.Scale(32, dpi));
        var height = Math.Max(label.Height, button.Height) + (2 * edge);
        ClientSize = new Size(gap + label.Width + gap + button.Width + edge, height);
        text.Location = new Point(gap, (height - label.Height) / 2);
        stop.Bounds = new Rectangle(new Point(gap + label.Width + gap, (height - button.Height) / 2), button);

        var work = Screen.PrimaryScreen?.WorkingArea ?? SystemInformation.WorkingArea;
        Location = new Point(work.Left + ((work.Width - Width) / 2), work.Top + edge);
    }
}
