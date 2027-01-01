using System.Runtime.InteropServices;
using Edgepad.Blob;
using Edgepad.Controls;
using Edgepad.Injection;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>The tray's clipboard rows: Share clipboard, its shortcut and the panel that pastes a phone's copy.</summary>
internal sealed partial class TrayContext
{
    /// <summary>The Share clipboard switch and the history row that is off with it. Same two moments as the network rows.</summary>
    private void RefreshClipboardRows()
    {
        clipboardRow.Checked = clipboardSetting.Enabled;

        // The panel only lists what sharing recorded, so it is off with sharing (owner, 2026-11-18).
        clipHistoryRow.Enabled = clipboardSetting.Enabled;
        var keyed = hotkey?.Registered == true;
        var keys = ClipboardHotkeySetting.Display(hotkeySetting.Chord);
        clipHistoryRow.Hint = keyed ? keys : null;
        clipHistoryRow.ToolTipText = keyed || !clipboardSetting.Enabled ? Strings.Menu_ClipboardHistoryTip : Strings.Hotkey_Taken.Fill(keys);
        hotkeyRow.Enabled = clipboardSetting.Enabled;
        hotkeyRow.Hint = keys;
    }

    /// <summary>
    /// The window that changes the clipboard shortcut. Save takes the new keys before letting go of the old; when another app
    /// owns them the window says so and the old ones stay.
    /// </summary>
    private void ShowHotkeyWindow()
    {
        if (hotkeyWindow is not null)
        {
            hotkeyWindow.Activate();
            return;
        }

        using var window = new HotkeyWindow(hotkeySetting.Chord, ApplyHotkey);
        hotkeyWindow = window;
        try
        {
            window.ShowDialog();
        }
        finally
        {
            hotkeyWindow = null;
        }

        RefreshClipboardRows();
    }

    private HotkeyWindow? hotkeyWindow;

    private bool ApplyHotkey(IReadOnlyList<ushort> chord)
    {
        // Off with sharing there is no key held, so nothing can be taken; the choice is kept for when it is on.
        if (hotkey is { } live && !live.Change(chord))
        {
            return false;
        }

        _ = hotkeySetting.Set(chord);
        return true;
    }

    /// <summary>
    /// The Share clipboard switch. It holds from this moment whether or not it could be saved, because a session reads it
    /// at every step; a phone already connected keeps showing the old state until it next connects.
    /// </summary>
    private void SaveClipboard(bool on)
    {
        if (!clipboardSetting.Set(on))
        {
            Balloon(Strings.Balloon_ShareClipboardNotSaved, ToolTipIcon.Warning);
        }

        SetHotkey(on);

        // The phone is told at once.
        host.NotifyChanged();

        // Nothing is kept while sharing is off.
        if (!on)
        {
            history.Clear();
            clipPanel?.Close();
        }

        RefreshClipboardRows();
    }

    /// <summary>Win+Alt+V exists only while sharing is on; off, the key goes back to Windows and any other app.</summary>
    private void SetHotkey(bool on)
    {
        if (on)
        {
            hotkey ??= new ClipboardHotkey(() => ShowClipboardPanel(paste: true), hotkeySetting.Chord);
            return;
        }

        hotkey?.Dispose();
        hotkey = null;
    }

    private void OnLaptopCopy()
    {
        if (clipboardSetting.Enabled && clipboard.ReadText() is { } text)
        {
            history.Record(text, ClipSide.Laptop);
        }
    }

    /// <summary>
    /// Win+Alt+V (paste) or the tray row (copy only). A second call while the panel is open closes it. The window to paste
    /// into is taken before the panel activates.
    /// </summary>
    private void ShowClipboardPanel(bool paste)
    {
        if (!clipboardSetting.Enabled)
        {
            return;
        }

        if (clipPanel is { IsDisposed: false } open)
        {
            open.Close();
            return;
        }

        var target = paste ? NativeMethods.GetForegroundWindow() : 0;
        var panelHost = new ClipPanelHost(
            clipboardSetting.Enabled,
            () => shownNow?.IsConnected == true,
            entry => Pick(entry, target),
            async entry =>
            {
                var sent = await host.SendClipboardText(entry.Text) == true;
                overlay.ShowNotice(sent ? Strings.Clip_Sent : Strings.Clip_SendFailed, dropped: !sent);
                return sent;
            },
            entry => history.Remove(entry.Text),
            history.Clear,
            PhoneLabel());
        var panel = new ClipboardPanel(history.Items, panelHost);
        panel.Location = ClipPanelPlacement.Place(Cursor.Position, panel.Size, LevelOverlay.Metrics.Where(), 8);

        // A copy that arrives while the panel is open is handed to it on the UI thread; the subscription ends with the panel.
        void Changed() => ui.Post(_ => panel.Reload(history.Items), null);
        history.Changed += Changed;
        panel.FormClosed += (_, _) =>
        {
            history.Changed -= Changed;
            if (ReferenceEquals(clipPanel, panel))
            {
                clipPanel = null;
            }

            panel.Dispose();
        };
        clipPanel = panel;
        panel.Show();
    }

    /// <summary>
    /// A row was picked: close the panel, put the text on the clipboard without telling the phone, and, when a window
    /// had the focus, give it back and press Ctrl+V once Win/Alt/Shift are up. Otherwise say it is only copied.
    /// </summary>
    private void Pick(ClipEntry entry, nint target)
    {
        clipPanel?.Close();
        var copied = clipboard.SetTextQuietly(entry.Text);
        history.Record(entry.Text, entry.Side);
        if (!copied)
        {
            // Another app held the clipboard: Ctrl+V now would paste what was there before. OnUi has logged it.
            overlay.ShowNotice(Strings.Clip_NotCopied, dropped: true);
            return;
        }

        // A window that closed, or one Windows would not bring forward, would let Ctrl+V land somewhere else.
        if (target == 0 || !NativeMethods.IsWindow(target) || !NativeMethods.SetForegroundWindow(target))
        {
            overlay.ShowNotice(Strings.Clip_CopiedOnly);
            return;
        }

        var timer = new System.Windows.Forms.Timer { Interval = 80 };
        var waited = 0;
        timer.Tick += (_, _) =>
        {
            waited += timer.Interval;
            if (waited < 500 && ModifierDown())
            {
                return;
            }

            timer.Dispose();
            if (NativeMethods.GetForegroundWindow() != target)
            {
                overlay.ShowNotice(Strings.Clip_CopiedOnly);
                return;
            }

            var keys = PasteKeys.CtrlV();
            if (NativeMethods.SendInput((uint)keys.Length, keys, Marshal.SizeOf<NativeInput>()) == 0)
            {
                overlay.ShowNotice(Strings.Clip_CopiedOnly);
            }
        };
        timer.Start();
    }

    // The high bit (a negative short) means the key is down now.
    private static bool ModifierDown() =>
        NativeMethods.GetAsyncKeyState((int)Keys.LWin) < 0 || NativeMethods.GetAsyncKeyState((int)Keys.RWin) < 0
            || NativeMethods.GetAsyncKeyState((int)Keys.Menu) < 0 || NativeMethods.GetAsyncKeyState((int)Keys.ShiftKey) < 0;
}
