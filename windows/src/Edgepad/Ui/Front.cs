namespace Edgepad.Ui;

/// <summary>
/// Something for a dialog to stand on: a tray program has no window of its own to take the foreground, so a dialog would
/// open behind whatever has focus.
/// </summary>
internal static class Front
{
    /// <summary>
    /// A shown, activated, topmost window nobody sees, mid-screen so that a dialog centred on it is too. The caller
    /// disposes it once the dialog has closed.
    /// </summary>
    public static Form Owner()
    {
        var screen = Screen.PrimaryScreen?.WorkingArea ?? SystemInformation.WorkingArea;
        var owner = new Form
        {
            TopMost = true,
            ShowInTaskbar = false,
            FormBorderStyle = FormBorderStyle.None,
            Opacity = 0,
            StartPosition = FormStartPosition.Manual,
            Location = new Point(screen.Left + (screen.Width / 2), screen.Top + (screen.Height / 2)),
            Size = new Size(1, 1),
        };
        owner.Show();
        owner.Activate();
        return owner;
    }
}
