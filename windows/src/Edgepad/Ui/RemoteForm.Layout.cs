using System.Drawing.Drawing2D;
using Edgepad.Net;

namespace Edgepad.Ui;

internal sealed partial class RemoteForm
{
    private void Relayout()
    {
        var width = S(DialogWidth - (Pad * 2));
        var left = S(Pad);
        var y = S(Pad);
        var state = actions.State();
        var hasPin = actions.HasPin();
        var isOn = state is RemoteState.Connecting or RemoteState.Online;
        var canTurnOn = RemoteRules.CanTurnOn(hasPin);

        void PutLabel(Label label, float pixels, Weight weight, Color ink, int gap)
        {
            label.Font = Theme.Font(Theme.Scale(pixels, DeviceDpi), weight);
            label.ForeColor = ink;
            label.BackColor = palette.Card;
            var height = TextRenderer.MeasureText(
                label.Text, label.Font, new Size(width, 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding).Height;
            label.SetBounds(left, y, width, height);
            y += height + gap;
        }

        PutLabel(heading, 18f, Weight.Bold, palette.Ink, S(14));

        var offWidth = Math.Max(S(ToggleWidth), Math.Max(offPrimary.FitWidth(DeviceDpi), offOutline.FitWidth(DeviceDpi)));
        var onWidth = Math.Max(S(ToggleWidth), Math.Max(onPrimary.FitWidth(DeviceDpi), onOutline.FitWidth(DeviceDpi)));
        var toggleGap = S(6);

        offPrimary.Visible = !isOn;
        offOutline.Visible = isOn;
        onPrimary.Visible = isOn;
        onOutline.Visible = !isOn;

        offPrimary.Enabled = !busy;
        offOutline.Enabled = !busy;
        onPrimary.Enabled = !busy;
        onOutline.Enabled = !busy && canTurnOn;

        offPrimary.SetBounds(left, y, offWidth, S(Box));
        offOutline.SetBounds(left, y, offWidth, S(Box));
        onPrimary.SetBounds(left + offWidth + toggleGap, y, onWidth, S(Box));
        onOutline.SetBounds(left + offWidth + toggleGap, y, onWidth, S(Box));

        statusLabel.Text = RemoteRules.StateText(state);
        statusLabel.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), state == RemoteState.Online ? Weight.Bold : Weight.Regular);
        statusLabel.ForeColor = state switch
        {
            RemoteState.Online => Theme.Connected,
            RemoteState.SetUpAgain => palette.Danger,
            _ => palette.Dim,
        };
        statusLabel.BackColor = palette.Card;
        var statusStart = left + offWidth + toggleGap + onWidth + S(12);
        var statusWidth = Math.Max(0, left + width - statusStart);
        var measured = TextRenderer.MeasureText(statusLabel.Text, statusLabel.Font, Size.Empty, TextFormatFlags.NoPadding | TextFormatFlags.SingleLine).Width;
        var labelWidth = Math.Min(statusWidth, measured);
        statusLabel.SetBounds(left + width - labelWidth, y, labelWidth, S(Box));
        onlineDot.Visible = state == RemoteState.Online;
        var dot = S(DotSize);
        onlineDot.SetBounds(statusLabel.Left - dot - S(6), y + ((S(Box) - dot) / 2), dot, dot);

        y += S(Box + 8);

        pinHint.Visible = !hasPin;
        if (pinHint.Visible)
        {
            PutLabel(pinHint, 13f, Weight.Regular, palette.Dim, S(8));
        }

        stateHint.Visible = state == RemoteState.SetUpAgain;
        if (stateHint.Visible)
        {
            PutLabel(stateHint, 13f, Weight.Regular, palette.Danger, S(8));
        }

        y += S(8);
        PutLabel(phonesHeading, 15f, Weight.Bold, palette.Ink, S(8));

        noPhones.Visible = phoneRows.Count == 0;
        if (noPhones.Visible)
        {
            PutLabel(noPhones, 14f, Weight.Regular, palette.Dim, S(12));
        }

        var rowStep = S(RowHeight);
        var footer = S(16) + S(Box) + S(Pad) + (errorLabel.Visible ? S(44) : 0);
        var frame = Height - ClientSize.Height;
        var wanted = phoneRows.Count * rowStep;
        var listHeight = fitScreen
            ? Math.Min(wanted, Math.Max(Screen.FromControl(this).WorkingArea.Height - frame - y - footer, Math.Min(wanted, rowStep)))
            : wanted;
        phoneList.Visible = phoneRows.Count > 0;
        phoneList.BackColor = palette.Card;
        phoneList.SetBounds(left, y, width, listHeight);
        var inner = width - (wanted > listHeight ? SystemInformation.VerticalScrollBarWidth : 0);
        var rowY = 0;
        for (var i = 0; i < phoneRows.Count; i++)
        {
            var row = phoneRows[i];
            var removeWidth = row.Phone.Allowed ? row.Remove.FitWidth(DeviceDpi) : 0;
            row.Remove.Visible = row.Phone.Allowed;
            row.Remove.Enabled = !busy && row.Phone.Allowed;
            if (row.Phone.Allowed)
            {
                row.Remove.SetBounds(inner - removeWidth, rowY + ((rowStep - S(30)) / 2), removeWidth, S(30));
            }

            var lastRight = row.Phone.Allowed ? row.Remove.Left - S(8) : inner;
            row.LastUsed.Font = Theme.Font(Theme.Scale(13f, DeviceDpi), Weight.Regular);
            row.LastUsed.ForeColor = palette.Dim;
            row.LastUsed.BackColor = palette.Card;
            var lastWidth = Math.Min(Math.Max(0, lastRight / 2), TextRenderer.MeasureText(row.LastUsed.Text, row.LastUsed.Font, Size.Empty, TextFormatFlags.NoPadding | TextFormatFlags.SingleLine).Width + S(4));
            row.LastUsed.SetBounds(lastRight - lastWidth, rowY, lastWidth, rowStep - 1);

            row.Check.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
            row.Check.ForeColor = palette.Ink;
            row.Check.BackColor = palette.Card;
            row.Check.Enabled = !busy;
            row.Check.SetBounds(0, rowY, Math.Max(0, row.LastUsed.Left - S(8)), rowStep - 1);

            row.Divider.Visible = i < phoneRows.Count - 1;
            row.Divider.SetBounds(0, rowY + rowStep - 1, inner, 1);
            rowY += rowStep;
        }

        y += listHeight + S(12);

        if (errorLabel.Visible)
        {
            PutLabel(errorLabel, 13f, Weight.Regular, errorIsNote ? palette.Ink : palette.Danger, S(12));
        }

        var canDelete = isOn || state == RemoteState.SetUpAgain || phoneRows.Any(r => r.Phone.Allowed);
        turnOffDelete.Enabled = !busy && canDelete;
        turnOffDelete.SetBounds(left, y, turnOffDelete.FitWidth(DeviceDpi), S(Box));
        var closeWidth = closeButton.FitWidth(DeviceDpi);
        closeButton.SetBounds(left + width - closeWidth, y, closeWidth, S(Box));

        ClientSize = new Size(S(DialogWidth), closeButton.Bottom + S(Pad));
        if (fitScreen)
        {
            var area = Screen.FromControl(this).WorkingArea;
            Top = Math.Max(area.Top, Math.Min(Top, area.Bottom - Height));
        }

        Invalidate();
    }

    private sealed class PhoneRowControls(RemotePhoneRow phone, CheckBox check, Label lastUsed, FlatButton remove, Panel divider) : IDisposable
    {
        public RemotePhoneRow Phone { get; } = phone;

        public CheckBox Check { get; } = check;

        public Label LastUsed { get; } = lastUsed;

        public FlatButton Remove { get; } = remove;

        public Panel Divider { get; } = divider;

        public void Dispose()
        {
            Check.Dispose();
            LastUsed.Dispose();
            Remove.Dispose();
            Divider.Dispose();
        }
    }

    private sealed class Dot : Control
    {
        public Dot(Color back)
        {
            TabStop = false;
            BackColor = back;
            SetStyle(ControlStyles.OptimizedDoubleBuffer, true);
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            base.OnPaint(e);
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            using var brush = new SolidBrush(Theme.Connected);
            e.Graphics.FillEllipse(brush, 0, 0, Width - 1, Height - 1);
        }
    }
}
