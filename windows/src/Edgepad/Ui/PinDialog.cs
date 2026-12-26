using Edgepad.Protocol;

namespace Edgepad.Ui;

/// <summary>Two masked boxes that take six digits only; OK is refused until they match.</summary>
internal sealed class PinDialog : Form
{
    private const int DialogWidth = 360;
    private const int Pad = 24;
    private const int Box = 36;

    private readonly Palette palette;
    private readonly TextBox first = new()
    {
        BorderStyle = BorderStyle.None,
        UseSystemPasswordChar = true,
        MaxLength = DigitInput.PasteLimit,
        AccessibleName = Strings.Pin_Title,
    };

    private readonly TextBox again = new()
    {
        BorderStyle = BorderStyle.None,
        UseSystemPasswordChar = true,
        MaxLength = DigitInput.PasteLimit,
        AccessibleName = Strings.Pin_AgainName,
    };

    private readonly Label heading = new() { AutoSize = false, Text = Strings.Pin_Title };
    private readonly Label firstLabel = new() { AutoSize = false, Text = Strings.Pin_Digits };
    private readonly Label againLabel = new() { AutoSize = false, Text = Strings.Pin_Again };

    // Where a refused PIN says why, in the danger ink, under the fields; empty until then. Its slot is always reserved.
    private readonly Label problem = new() { AutoSize = false, AccessibleRole = AccessibleRole.Alert };
    private readonly Framed firstFrame;
    private readonly Framed againFrame;
    private readonly FlatButton cancel;
    private readonly FlatButton ok;

    public PinDialog(Palette palette)
    {
        this.palette = palette;
        Text = Strings.Pin_Title;
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        ShowIcon = false;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.CenterParent;
        AutoScaleMode = AutoScaleMode.None;
        BackColor = palette.Card;

        firstFrame = new Framed(first, palette, radius: 8, inset: 12);
        againFrame = new Framed(again, palette, radius: 8, inset: 12);
        cancel = new FlatButton(Strings.Common_Cancel, ButtonKind.Outline, palette) { DialogResult = DialogResult.Cancel };
        ok = new FlatButton(Strings.Pin_Use, ButtonKind.Primary, palette) { DialogResult = DialogResult.OK };
        foreach (var box in new[] { first, again })
        {
            box.KeyPress += (_, e) => e.Handled = !char.IsControl(e.KeyChar) && !char.IsDigit(e.KeyChar);

            // A paste skips KeyPress.
            box.TextChanged += (_, _) =>
            {
                DigitInput.Apply(box, Pin.Length);
                problem.Text = "";
            };
        }

        ok.Click += (_, _) => Check();
        AcceptButton = ok;
        CancelButton = cancel;
        Controls.AddRange([heading, firstLabel, firstFrame, againLabel, againFrame, problem, ok, cancel]);
        Relayout();
    }

    /// <summary>The PIN typed. Read only after the dialog closed with OK.</summary>
    public string Digits => first.Text;

    private int S(int value) => Theme.Scale(value, DeviceDpi);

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

    private void Relayout()
    {
        var width = S(DialogWidth - (Pad * 2));
        var left = S(Pad);
        var y = S(Pad);

        void Put(Label label, float pixels, Weight weight, int gap)
        {
            label.Font = Theme.Font(Theme.Scale(pixels, DeviceDpi), weight);
            label.ForeColor = palette.Ink;
            label.BackColor = palette.Card;
            label.SetBounds(left, y, width, label.Font.Height);
            y += label.Height + gap;
        }

        int Measure(string words) =>
            TextRenderer.MeasureText(words, problem.Font, new Size(width, 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding).Height;

        Put(heading, 18f, Weight.Bold, S(14));
        Put(firstLabel, 14f, Weight.Bold, S(6));
        firstFrame.Place(new Rectangle(left, y, width, S(Box)), DeviceDpi);
        y += S(Box + 14);
        Put(againLabel, 14f, Weight.Bold, S(6));
        againFrame.Place(new Rectangle(left, y, width, S(Box)), DeviceDpi);
        y += S(Box + 6);
        problem.Font = Theme.Font(Theme.Scale(13f, DeviceDpi), Weight.Regular);
        problem.ForeColor = palette.Danger;
        problem.BackColor = palette.Card;
        var room = Math.Max(Measure(Strings.Pin_NotSix), Measure(Strings.Pin_Mismatch));
        problem.SetBounds(left, y, width, room);
        y += room + S(12);

        cancel.SetBounds(left + width - cancel.FitWidth(DeviceDpi), y, cancel.FitWidth(DeviceDpi), S(Box));
        ok.SetBounds(cancel.Left - S(8) - ok.FitWidth(DeviceDpi), y, ok.FitWidth(DeviceDpi), S(Box));
        ClientSize = new Size(S(DialogWidth), y + S(Box + Pad));
    }

    private void Check()
    {
        // OK has already set the result that closes the dialog.
        DialogResult = DialogResult.None;
        if (first.Text.Length != Pin.Length)
        {
            Refuse(Strings.Pin_NotSix, first);
        }
        else if (first.Text != again.Text)
        {
            Refuse(Strings.Pin_Mismatch, again);
        }
        else
        {
            DialogResult = DialogResult.OK;
        }
    }

    private void Refuse(string message, TextBox where)
    {
        problem.Text = message;
        where.Focus();
    }
}
