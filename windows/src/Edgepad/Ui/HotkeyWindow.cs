using System.Windows.Forms.Automation;
using Edgepad.Blob;

namespace Edgepad.Ui;

/// <summary>
/// The small window that changes the clipboard shortcut: a box that records the keys pressed in it, Reset for the default,
/// Cancel and Save. Save asks <c>apply</c>, which returns false when another app owns the keys; the window then says so and
/// stays open, and the old keys stay in force. Modal, in the tray's own look, laid out right to left in Arabic.
/// </summary>
internal sealed class HotkeyWindow : Form
{
    private const int DialogWidth = 440;
    private const int Pad = 24;
    private const int Box = 36;

    private readonly Func<IReadOnlyList<ushort>, bool> apply;
    private readonly Palette palette = Palette.Current;
    private readonly Label heading = new() { AutoSize = false, Text = Strings.Macro_KindShortcut };
    private readonly Label problem = new() { AutoSize = false, Visible = false };
    private readonly KeyRecorder recorder;
    private readonly Framed recorderFrame;
    private readonly FlatButton reset;
    private readonly FlatButton cancel;
    private readonly FlatButton save;

    public HotkeyWindow(IReadOnlyList<ushort> current, Func<IReadOnlyList<ushort>, bool> apply, bool forMacro = false)
    {
        this.apply = apply;

        // A macro may be one key on its own, and has no default to go back to.
        recorder = new() { NeedsModifier = !forMacro };

        Text = Strings.Macro_KindShortcut;
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        ShowIcon = false;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.CenterScreen;
        AutoScaleMode = AutoScaleMode.None;
        BackColor = palette.Card;

        recorderFrame = new Framed(recorder, palette, radius: 8, inset: 12);
        reset = new FlatButton(Strings.Hotkey_Reset, ButtonKind.Ghost, palette) { Visible = !forMacro };
        cancel = new FlatButton(Strings.Common_Cancel, ButtonKind.Outline, palette) { DialogResult = DialogResult.Cancel };
        save = new FlatButton(Strings.Common_Save, ButtonKind.Primary, palette) { DialogResult = DialogResult.OK };
        recorder.Chord = current;

        recorder.Recorded += (_, _) =>
        {
            problem.Visible = false;
            Relayout();
        };
        reset.Click += (_, _) =>
        {
            recorder.Chord = ClipboardHotkeySetting.Default;
            problem.Visible = false;
            Relayout();
        };
        save.Click += (_, _) => Save();
        AcceptButton = save;
        CancelButton = cancel;

        Controls.AddRange([heading, recorderFrame, problem, reset, cancel, save]);
        Relayout();
    }

    private int S(int value) => Theme.Scale(value, DeviceDpi);

    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);
        Reveal.Window(this);
        recorder.Focus();
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        Theme.DarkTitleBar(Handle, palette.IsDark);
        Relayout();
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
    }

    /// <summary>Takes the keys, or says another app has them and keeps the window open on them.</summary>
    private void Save()
    {
        if (recorder.Chord.Count == 0 || apply(recorder.Chord))
        {
            return;
        }

        // Save is the dialog's OK button, which has already set the result that closes it.
        DialogResult = DialogResult.None;
        problem.Text = Strings.Hotkey_Taken.Fill(ClipboardHotkeySetting.Display(recorder.Chord));
        problem.Visible = true;
        Relayout();

        // A screen reader is told as it lands: a label changing its text says nothing on its own.
        problem.AccessibleName = problem.Text;
        _ = problem.AccessibilityObject.RaiseAutomationNotification(
            AutomationNotificationKind.ActionCompleted, AutomationNotificationProcessing.ImportantMostRecent, problem.Text);
        recorder.Focus();
    }

    private void Relayout()
    {
        var width = S(DialogWidth - (Pad * 2));
        var left = S(Pad);
        var y = S(Pad);

        heading.Font = Theme.Font(Theme.Scale(18f, DeviceDpi), Weight.Bold);
        heading.ForeColor = palette.Ink;
        heading.BackColor = palette.Card;
        heading.SetBounds(left, y, width, heading.Font.Height);
        y = heading.Bottom + S(16);

        recorderFrame.Place(new Rectangle(left, y, width, S(Box)), DeviceDpi);
        y += S(Box);

        if (problem.Visible)
        {
            problem.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
            problem.ForeColor = palette.Danger;
            problem.BackColor = palette.Card;
            var height = TextRenderer.MeasureText(problem.Text, problem.Font, new Size(width, 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding).Height;
            problem.SetBounds(left, y + S(10), width, height);
            y = problem.Bottom;
        }

        y += S(18);
        reset.SetBounds(left, y, reset.FitWidth(DeviceDpi), S(Box));
        cancel.SetBounds(left + width - cancel.FitWidth(DeviceDpi), y, cancel.FitWidth(DeviceDpi), S(Box));
        save.SetBounds(cancel.Left - S(8) - save.FitWidth(DeviceDpi), y, save.FitWidth(DeviceDpi), S(Box));
        ClientSize = new Size(S(DialogWidth), y + S(Box + Pad));
    }
}
