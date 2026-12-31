using System.ComponentModel;
using System.Windows.Forms.Automation;
using Edgepad.Net;

namespace Edgepad.Ui;

/// <summary>The questions and notices the app puts in dialogs, laid out right to left when the UI language reads that way.</summary>
internal static class Ask
{
    /// <summary>A notice with one button, "Close", rather than a bare "OK".</summary>
    public static void Message(IWin32Window? owner, string text, string caption, MessageBoxIcon icon)
    {
        var close = new TaskDialogButton(Strings.Common_Close);
        _ = Show(owner, caption, text, icon, close, [close], close);
    }

    /// <summary>A question whose buttons name what they do, with the second (the refusal) the default, so a stray Enter says no.</summary>
    public static bool Confirm(IWin32Window? owner, string text, string caption, MessageBoxIcon icon, string yes, string no)
    {
        var accept = new TaskDialogButton(yes);
        var refuse = new TaskDialogButton(no);
        return Show(owner, caption, text, icon, refuse, [accept, refuse], refuse) == accept;
    }

    private static TaskDialogButton? Show(
        IWin32Window? owner,
        string caption,
        string text,
        MessageBoxIcon icon,
        TaskDialogButton fallback,
        TaskDialogButton[] buttons,
        TaskDialogButton initial)
    {
        var page = new TaskDialogPage
        {
            Caption = caption,
            Text = text,
            Icon = icon switch
            {
                MessageBoxIcon.Error => TaskDialogIcon.Error,
                MessageBoxIcon.Warning => TaskDialogIcon.Warning,
                _ => TaskDialogIcon.Information,
            },
            RightToLeftLayout = Theme.IsRtl,
            AllowCancel = true,
            DefaultButton = initial,
        };
        foreach (var button in buttons)
        {
            page.Buttons.Add(button);
        }

        try
        {
            return owner is null ? TaskDialog.ShowDialog(page) : TaskDialog.ShowDialog(owner, page);
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            // The safe answer when the dialog cannot even be put is the refusal, and a notice has nothing to answer.
            Log.Write($"Could not show a dialog: {e.Message}");
            return fallback;
        }
    }

    /// <summary>"Cancel" / "Forget", with Cancel the default so a stray Enter forgets nothing. False when it cannot be put.</summary>
    public static bool Forget(IWin32Window owner, string heading, string text)
    {
        var forget = new TaskDialogButton(Strings.Common_Forget);
        var cancel = new TaskDialogButton(Strings.Common_Cancel);
        var page = new TaskDialogPage
        {
            Caption = Strings.Security_Title,
            Heading = heading,
            Text = text,
            Icon = TaskDialogIcon.Warning,
            RightToLeftLayout = Theme.IsRtl,
            AllowCancel = true,
            Buttons = { cancel, forget },
            DefaultButton = cancel,
        };

        try
        {
            return TaskDialog.ShowDialog(owner, page) == forget;
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            // Not forgetting is the safe answer when the question cannot even be put.
            Log.Write($"Could not ask whether to forget: {e.Message}");
            return false;
        }
    }

    /// <summary>
    /// The relay's address, typed or emptied. Null when the owner cancelled or the window could not be shown; "" turns
    /// remote access off. Anything else returned is an address <see cref="RelayAddress.Parse"/> takes.
    /// </summary>
    public static string? Address(string current)
    {
        // One at a time: the menu works while the dialog is up, and asking again brings that one forward.
        if (remote is not null)
        {
            remote.Activate();
            return null;
        }

        using var window = new RemoteWindow(current);
        remote = window;
        try
        {
            return window.ShowDialog() == DialogResult.OK ? window.Typed : null;
        }
        finally
        {
            remote = null;
        }
    }

    private static RemoteWindow? remote;

    private sealed class RemoteWindow : Form
    {
        private readonly Palette palette = Palette.Current;
        private readonly Label heading = new() { Text = Strings.Remote_Field };
        private readonly Label problem = new() { Visible = false };
        // The key in it is a secret: masked, as the PIN is, until the owner asks to see it.
        private readonly TextBox input = new() { BorderStyle = BorderStyle.None, MaxLength = RelayAddress.MaxLength, RightToLeft = RightToLeft.No, UseSystemPasswordChar = true };
        private readonly CheckBox show = new() { Text = Strings.Remote_Show, AutoSize = true };
        private readonly Framed frame;
        private readonly FlatButton cancel;
        private readonly FlatButton save;

        public RemoteWindow(string current)
        {
            Text = Strings.Remote_Title;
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

            input.Text = current;
            input.AccessibleName = Strings.Remote_Field;
            frame = new Framed(input, palette, radius: 8, inset: 12);
            cancel = new FlatButton(Strings.Common_Cancel, ButtonKind.Outline, palette) { DialogResult = DialogResult.Cancel };
            save = new FlatButton(Strings.Common_Save, ButtonKind.Primary, palette);
            input.TextChanged += (_, _) =>
            {
                problem.Visible = false;
                Relayout();
            };
            save.Click += (_, _) => Save();
            AcceptButton = save;
            CancelButton = cancel;

            show.CheckedChanged += (_, _) => input.UseSystemPasswordChar = !show.Checked;

            Controls.AddRange([heading, frame, show, problem, cancel, save]);
            Relayout();
        }

        public string Typed => input.Text.Trim();

        protected override void OnShown(EventArgs e)
        {
            base.OnShown(e);
            Reveal.Window(this);
            input.Focus();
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

        private void Save()
        {
            if (Typed.Length == 0 || RelayAddress.Parse(Typed) is not null)
            {
                DialogResult = DialogResult.OK;
                return;
            }

            // The message never repeats what was typed.
            problem.Text = Strings.Remote_Invalid;
            problem.Visible = true;
            Relayout();
            problem.AccessibleName = problem.Text;
            _ = problem.AccessibilityObject.RaiseAutomationNotification(
                AutomationNotificationKind.ActionCompleted, AutomationNotificationProcessing.ImportantMostRecent, problem.Text);
            input.Focus();
        }

        private int S(int value) => Theme.Scale(value, DeviceDpi);

        private void Relayout()
        {
            var width = S(440 - 48);
            var left = S(24);

            heading.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Bold);
            heading.ForeColor = palette.Ink;
            heading.SetBounds(left, S(24), width, heading.Font.Height);
            input.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
            frame.SetBounds(left, heading.Bottom + S(8), width, S(42));
            show.Font = Theme.Font(Theme.Scale(13f, DeviceDpi), Weight.Regular);
            show.ForeColor = palette.Ink;
            show.Location = new Point(left, frame.Bottom + S(8));
            var y = show.Bottom;
            if (problem.Visible)
            {
                problem.Font = Theme.Font(Theme.Scale(13f, DeviceDpi), Weight.Regular);
                problem.ForeColor = palette.Danger;
                var height = TextRenderer.MeasureText(problem.Text, problem.Font, new Size(width, 0), TextFormatFlags.WordBreak).Height;
                problem.SetBounds(left, y + S(8), width, height);
                y = problem.Bottom;
            }

            var saveWidth = save.FitWidth(DeviceDpi);
            var cancelWidth = cancel.FitWidth(DeviceDpi);
            var top = y + S(16);
            save.SetBounds(left + width - saveWidth, top, saveWidth, S(36));
            cancel.SetBounds(save.Left - S(8) - cancelWidth, top, cancelWidth, S(36));
            ClientSize = new Size(S(440), top + S(36) + S(24));
        }
    }
}
