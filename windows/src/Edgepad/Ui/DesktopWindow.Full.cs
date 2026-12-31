namespace Edgepad.Ui;

/// <summary>
/// Full screen on the monitor the window is on. The bar hides, and comes back while the pointer is at the top edge or the
/// bar is in use; hidden it is not there at all, so it takes no click.
/// </summary>
internal sealed partial class DesktopWindow
{
    private const int RevealEveryMs = 100;
    private const int RevealEdge = 2;

    // UI thread only; the timer runs only in full screen.
    private readonly System.Windows.Forms.Timer fullTimer = new() { Interval = RevealEveryMs };
    private bool full;
    private Rectangle placeBefore;
    private FormWindowState stateBefore;

    private void ToggleFull()
    {
        if (full)
        {
            LeaveFull();
            return;
        }

        stateBefore = WindowState;
        placeBefore = WindowState == FormWindowState.Normal ? Bounds : RestoreBounds;
        var screen = Screen.FromControl(this).Bounds;
        CloseSlider();
        full = true;
        WindowState = FormWindowState.Normal;
        FormBorderStyle = FormBorderStyle.None;
        Bounds = screen;

        // Over the picture now, not above it, so that the picture does not move as the bar comes and goes.
        bar.Visible = false;
        bar.Dock = DockStyle.None;
        bar.Bounds = new Rectangle(0, 0, ClientSize.Width, bar.Height);
        bar.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;
        bar.BringToFront();
        bar.Full = true;
        fullTimer.Tick -= RevealBar;
        fullTimer.Tick += RevealBar;
        fullTimer.Start();
    }

    private void LeaveFull()
    {
        if (!full)
        {
            return;
        }

        CloseSlider();
        full = false;
        fullTimer.Stop();
        FormBorderStyle = FormBorderStyle.Sizable;
        Bounds = placeBefore;
        WindowState = stateBefore;
        bar.Full = false;

        // Behind the others in z-order, which docks it first.
        bar.Dock = DockStyle.Top;
        bar.SendToBack();
        bar.Visible = barShown;
        KeepOnScreen();
    }

    private void RevealBar(object? sender, EventArgs e)
    {
        var at = PointToClient(Cursor.Position);
        var y = ActiveForm == this && ClientRectangle.Contains(at) ? at.Y : -1;
        bar.Visible = BarRules.Reveal(bar.Visible, y, Theme.Scale(RevealEdge, DeviceDpi), bar.Height, MouseButtons != MouseButtons.None, bar.Reached || slider is { Visible: true });
    }
}
