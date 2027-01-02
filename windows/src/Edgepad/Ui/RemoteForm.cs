using Edgepad.Net;

namespace Edgepad.Ui;

/// <summary>
/// The direct remote access window: Off/On toggle with status, listed paired phones (player-2-only phones hidden),
/// Remove per allowed phone, and Turn off and delete. Opened only under <c>SessionHost.HoldOff</c> so a connected
/// phone cannot click inside it.
/// </summary>
internal sealed partial class RemoteForm : Form
{
    private const int DialogWidth = 480;
    private const int Pad = 24;
    private const int Box = 36;
    private const int RowHeight = 40;
    private const int ToggleWidth = 68;
    private const int DotSize = 8;

    private readonly RemoteActions actions;
    private readonly Palette palette;
    private readonly Action<RemoteState> stateChanged;

    private readonly Label heading = new() { AutoSize = false, UseMnemonic = false, Text = Strings.Remote_Title };
    private readonly FlatButton offPrimary;
    private readonly FlatButton offOutline;
    private readonly FlatButton onPrimary;
    private readonly FlatButton onOutline;
    private readonly Dot onlineDot;
    private readonly Label statusLabel = new() { AutoSize = false, UseMnemonic = false, TextAlign = ContentAlignment.MiddleRight };
    private readonly Label pinHint = new() { AutoSize = false, UseMnemonic = false, Text = Strings.Remote_SetPinFirst };
    private readonly Label stateHint = new() { AutoSize = false, UseMnemonic = false, Text = Strings.Remote_SetUpAgainHint };
    private readonly Label phonesHeading = new() { AutoSize = false, UseMnemonic = false, Text = Strings.Remote_Phones };
    private readonly Label noPhones = new() { AutoSize = false, UseMnemonic = false, Text = Strings.Remote_NoPhones };
    private readonly Panel phoneList = new() { AutoScroll = true };
    private readonly List<PhoneRowControls> phoneRows = [];
    private readonly Label errorLabel = new() { AutoSize = false, UseMnemonic = false, Visible = false };
    private bool errorIsNote;
    private readonly FlatButton turnOffDelete;
    private readonly FlatButton closeButton;

    private bool filling;
    private bool busy;
    private bool fitScreen = true;
    private bool skipReveal;
    private bool unwatched;

    /// <param name="actions">What the window reads and runs.</param>
    /// <param name="colours">The colours; the system's light or dark set when null (the design gallery passes one).</param>
    public RemoteForm(RemoteActions actions, Palette? colours = null)
    {
        this.actions = actions;
        palette = colours ?? Palette.Current;
        stateChanged = _ =>
        {
            if (IsDisposed || !IsHandleCreated)
            {
                return;
            }

            BeginInvoke(() =>
            {
                if (!IsDisposed)
                {
                    RefreshState();
                }
            });
        };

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

        offPrimary = new FlatButton(Strings.Remote_Off, ButtonKind.Primary, palette);
        offOutline = new FlatButton(Strings.Remote_Off, ButtonKind.Outline, palette);
        onPrimary = new FlatButton(Strings.Remote_On, ButtonKind.Primary, palette);
        onOutline = new FlatButton(Strings.Remote_On, ButtonKind.Outline, palette);
        onlineDot = new Dot(palette.Card);
        turnOffDelete = new FlatButton(Strings.Remote_TurnOffDelete, ButtonKind.Ghost, palette) { Danger = true };
        closeButton = new FlatButton(Strings.Common_Close, ButtonKind.Outline, palette) { DialogResult = DialogResult.Cancel };

        offOutline.Click += (_, _) => ConfirmDisable();
        onOutline.Click += (_, _) => TurnOn();
        turnOffDelete.Click += (_, _) => ConfirmDisable();
        CancelButton = closeButton;

        Controls.AddRange(
        [
            heading,
            offPrimary,
            offOutline,
            onPrimary,
            onOutline,
            onlineDot,
            statusLabel,
            pinHint,
            stateHint,
            phonesHeading,
            noPhones,
            phoneList,
            errorLabel,
            turnOffDelete,
            closeButton,
        ]);

        actions.WatchState?.Invoke(stateChanged);
        Refill();
    }

    /// <summary>For the design gallery: sizes the window to all its content, whatever the screen.</summary>
    internal void ShowInFull()
    {
        fitScreen = false;
        Relayout();
    }

    /// <summary>
    /// For the design gallery: renders the window into a bitmap by showing it off-screen briefly without a message loop.
    /// </summary>
    internal Bitmap Render()
    {
        skipReveal = true;
        StartPosition = FormStartPosition.Manual;
        Location = new Point(-20000, -20000);
        ShowInTaskbar = false;
        Show();
        Relayout();
        var origin = PointToScreen(Point.Empty);
        using var full = new Bitmap(Width, Height);
        DrawToBitmap(full, new Rectangle(Point.Empty, Size));
        var bitmap = full.Clone(new Rectangle(origin.X - Left, origin.Y - Top, ClientSize.Width, ClientSize.Height), full.PixelFormat);
        Hide();
        return bitmap;
    }

    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);
        if (!skipReveal)
        {
            Reveal.Window(this);
        }
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        Theme.DarkTitleBar(Handle, palette.IsDark);
        if (palette.IsDark)
        {
            Theme.DarkScrollbars(phoneList.Handle);
        }

        Relayout();
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        Unwatch();
        base.OnFormClosed(e);
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            Unwatch();
        }

        base.Dispose(disposing);
    }

    private void Unwatch()
    {
        if (!unwatched)
        {
            unwatched = true;
            actions.UnwatchState?.Invoke(stateChanged);
        }
    }

    private int S(int value) => Theme.Scale(value, DeviceDpi);

    private void Refill()
    {
        foreach (var row in phoneRows)
        {
            phoneList.Controls.Remove(row.Check);
            phoneList.Controls.Remove(row.LastUsed);
            phoneList.Controls.Remove(row.Remove);
            phoneList.Controls.Remove(row.Divider);
            row.Dispose();
        }

        phoneRows.Clear();
        filling = true;
        try
        {
            var now = DateTimeOffset.Now;
            foreach (var phone in actions.List())
            {
                var check = new CheckBox
                {
                    AutoSize = false,
                    UseMnemonic = false,
                    Text = phone.Name,
                    Checked = phone.Allowed,
                    AccessibleName = phone.Name,
                    TextAlign = ContentAlignment.MiddleLeft,
                };
                var lastUsed = new Label
                {
                    AutoSize = false,
                    UseMnemonic = false,
                    Text = RemoteRules.LastUsedText(phone.LastUsed, now),
                    TextAlign = ContentAlignment.MiddleRight,
                    AutoEllipsis = true,
                };
                var remove = new FlatButton(Strings.Remote_Remove, ButtonKind.Ghost, palette)
                {
                    Danger = true,
                    AccessibleName = Strings.Remote_RemovePhoneName.Fill(phone.Name),
                    Visible = phone.Allowed,
                };
                var divider = new Panel { BackColor = palette.Line, TabStop = false };

                check.CheckedChanged += (_, _) => OnPhoneToggled(phone, check);
                remove.Click += (_, _) => ConfirmRemove(phone);

                phoneRows.Add(new PhoneRowControls(phone, check, lastUsed, remove, divider));
                phoneList.Controls.AddRange([check, lastUsed, remove, divider]);
            }
        }
        finally
        {
            filling = false;
        }

        RefreshState();
    }

    private void RefreshState() => Relayout();

    private void TurnOn()
    {
        if (busy || !RemoteRules.CanTurnOn(actions.HasPin()))
        {
            RefreshState();
            return;
        }

        ClearError();
        actions.Enable();
        if (actions.State() == RemoteState.Off)
        {
            ShowError(Strings.Error_SettingNotSaved);
        }

        RefreshState();
    }

    private void ConfirmDisable()
    {
        if (busy || !Ask.Confirm(
            this,
            Strings.Remote_TurnOffDeleteText,
            Strings.Remote_TurnOffDeleteHeading,
            MessageBoxIcon.Warning,
            Strings.Remote_TurnOffDelete,
            Strings.Common_Cancel))
        {
            return;
        }

        ClearError();
        busy = true;
        RefreshState();
        _ = Task.Run(() =>
        {
            actions.Disable();
            if (!IsDisposed && IsHandleCreated)
            {
                BeginInvoke(() =>
                {
                    if (!IsDisposed)
                    {
                        busy = false;
                        Refill();
                    }
                });
            }
        });
    }

    private void OnPhoneToggled(RemotePhoneRow phone, CheckBox check)
    {
        if (filling || busy)
        {
            return;
        }

        if (!phone.Allowed)
        {
            if (actions.Allow?.Invoke(phone.LinkId) == true)
            {
                // The window holds phones off, so the phone is asked once it is closed and the phone is back.
                ShowError(Strings.Remote_AddOnPhone, note: true);
                BeginInvoke(Refill);
                return;
            }

            filling = true;
            check.Checked = false;
            filling = false;
            ShowError(Strings.Remote_AddFailed);
            return;
        }

        if (!check.Checked && !ConfirmRemove(phone))
        {
            filling = true;
            check.Checked = true;
            filling = false;
        }
    }

    private bool ConfirmRemove(RemotePhoneRow phone)
    {
        if (busy || !Ask.Confirm(
            this,
            Strings.Remote_RemoveText.Fill(phone.Name),
            Strings.Remote_RemoveHeading.Fill(phone.Name),
            MessageBoxIcon.Warning,
            Strings.Remote_Remove,
            Strings.Common_Cancel))
        {
            return false;
        }

        ClearError();
        if (!RemoteRules.RemovePhone(phone.LinkId, actions))
        {
            ShowError(Strings.Remote_RemoveFailed);
        }

        BeginInvoke(() =>
        {
            if (!IsDisposed)
            {
                Refill();
            }
        });
        return true;
    }

    private void ShowError(string message, bool note = false)
    {
        errorIsNote = note;
        errorLabel.Text = message;
        errorLabel.Visible = true;
        Relayout();
    }

    private void ClearError()
    {
        errorLabel.Text = string.Empty;
        errorLabel.Visible = false;
    }
}
