using System.ComponentModel;
using Edgepad.Injection;
using Edgepad.Macros;

namespace Edgepad.Ui;

/// <summary>
/// A read-only box that fills with the keys pressed while it has the focus: focus it, press the combination, and it
/// shows it as <see cref="ShortcutKeys.Format"/> writes it. Tab, Shift+Tab, Enter and Esc on their own keep their usual
/// jobs, so the keyboard is never trapped in it. Keys Windows keeps for itself (Win+L, Ctrl+Alt+Del) never arrive and so
/// are never recorded. What is recorded is never logged.
/// </summary>
internal sealed class KeyRecorder : TextBox
{
    private ushort[] chord = [];

    public KeyRecorder()
    {
        ReadOnly = true;
        ShortcutsEnabled = false;
        BorderStyle = BorderStyle.None;
        PlaceholderText = Strings.Macro_PressKeys;
        AccessibleName = Strings.Macro_KindShortcut;
    }

    /// <summary>Raised on the UI thread each time a combination is recorded.</summary>
    public event EventHandler? Recorded;

    /// <summary>True for a global hotkey, which needs at least one of Ctrl, Alt, Shift or Win with its key.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool NeedsModifier { get; init; }

    /// <summary>The keys shown, as Windows virtual-key codes in the order <see cref="ShortcutKeys.Format"/> writes them.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public IReadOnlyList<ushort> Chord
    {
        get => chord;
        set
        {
            chord = [.. value];
            Text = chord.Length == 0 ? string.Empty : ShortcutKeys.Format(chord, "Win");
        }
    }

    /// <summary>
    /// The combination for a key press, or null for a press of a modifier alone, which says nothing yet. Modifiers come first,
    /// in the order Ctrl, Alt, Shift, Win; the key last.
    /// </summary>
    internal static ushort[]? Chorded(Keys key, Keys modifiers, bool win)
    {
        var vk = (ushort)key;
        if (key == Keys.None || ShortcutKeys.IsModifier(vk))
        {
            return null;
        }

        var chord = new List<ushort>(5);
        if ((modifiers & Keys.Control) != 0)
        {
            chord.Add((ushort)Keys.ControlKey);
        }

        if ((modifiers & Keys.Alt) != 0)
        {
            chord.Add((ushort)Keys.Menu);
        }

        if ((modifiers & Keys.Shift) != 0)
        {
            chord.Add((ushort)Keys.ShiftKey);
        }

        if (win)
        {
            chord.Add((ushort)Keys.LWin);
        }

        chord.Add(vk);
        return [.. chord];
    }

    /// <summary>The Win key is not among the modifiers WinForms reports, so it is asked of the keyboard.</summary>
    private static bool Down(Keys key) => NativeMethods.GetAsyncKeyState((int)key) < 0;

    protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
    {
        var key = keyData & Keys.KeyCode;
        var modifiers = keyData & Keys.Modifiers;
        if ((modifiers == Keys.None && key is Keys.Escape or Keys.Enter or Keys.Tab) || (modifiers == Keys.Shift && key == Keys.Tab))
        {
            return base.ProcessCmdKey(ref msg, keyData);
        }

        if (Chorded(key, modifiers, Down(Keys.LWin) || Down(Keys.RWin)) is { } next && (!NeedsModifier || next.Length > 1))
        {
            Chord = next;
            Recorded?.Invoke(this, EventArgs.Empty);
        }

        // Everything else is swallowed too, so a lone Alt does not light the title bar's menu and no beep sounds.
        return true;
    }
}
