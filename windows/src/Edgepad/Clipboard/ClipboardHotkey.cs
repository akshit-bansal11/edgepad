using System.Runtime.InteropServices;
using Edgepad.Injection;
using Edgepad.Macros;
using Edgepad.Trust;

// Not Edgepad.Clipboard, for the reason WindowsClipboard.cs gives.
namespace Edgepad.Blob;

/// <summary>
/// The global shortcut that opens the clipboard panel. Made on the UI thread: its message-only window receives
/// WM_HOTKEY there, so <c>pressed</c> runs on that thread. Another app may already own the key; that is logged once
/// and the tray row still opens the panel. <see cref="Change"/> moves it to other keys without a gap: the new keys are
/// registered before the old are released.
/// </summary>
internal sealed class ClipboardHotkey : IDisposable
{
    // Two ids, so the new keys can be taken while the old still hold theirs.
    private const int FirstId = 1;
    private const int SecondId = 2;

    private readonly Window window;
    private int active = FirstId;

    public ClipboardHotkey(Action pressed, IReadOnlyList<ushort> chord)
    {
        window = new Window(pressed);
        window.CreateHandle(new CreateParams { Parent = NativeMethods.MessageOnlyParent });
        Chord = [.. chord];
        if (!Change(chord))
        {
            Log.Write($"{ShortcutKeys.Format(chord, "Win")} could not be registered: error {Marshal.GetLastPInvokeError()}");
        }
    }

    /// <summary>False when another app owns the key.</summary>
    public bool Registered { get; private set; }

    /// <summary>The keys this was asked for, which are the ones in force while <see cref="Registered"/>.</summary>
    public IReadOnlyList<ushort> Chord { get; private set; }

    /// <summary>
    /// Takes <paramref name="chord"/> as the shortcut. False, with the old keys still in force, when it is not a usable
    /// shortcut or another app owns it.
    /// </summary>
    public bool Change(IReadOnlyList<ushort> chord)
    {
        if (!HotkeyKeys.TryFlags(chord, out var modifiers, out var key))
        {
            return false;
        }

        if (Registered && chord.SequenceEqual(Chord))
        {
            return true;
        }

        var next = Registered && active == FirstId ? SecondId : FirstId;
        if (!NativeMethods.RegisterHotKey(window.Handle, next, modifiers | NativeMethods.ModNoRepeat, key))
        {
            return false;
        }

        if (Registered)
        {
            _ = NativeMethods.UnregisterHotKey(window.Handle, active);
        }

        active = next;
        Chord = [.. chord];
        Registered = true;
        return true;
    }

    public void Dispose()
    {
        if (Registered)
        {
            _ = NativeMethods.UnregisterHotKey(window.Handle, active);
            Registered = false;
        }

        window.DestroyHandle();
    }

    private sealed class Window(Action pressed) : NativeWindow
    {
        protected override void WndProc(ref Message m)
        {
            if (m.Msg == NativeMethods.WmHotkey && (int)m.WParam is FirstId or SecondId)
            {
                pressed();
            }

            base.WndProc(ref m);
        }
    }
}

/// <summary>Turns a shortcut's keys into what RegisterHotKey takes. Pure, so a test needs no desktop.</summary>
internal static class HotkeyKeys
{
    /// <summary>
    /// The MOD_* flags and the key of <paramref name="chord"/>: one or more of Ctrl, Alt, Shift and Win, then exactly one
    /// other key. False for anything else, a key with no modifier included: that would take the key from every other app.
    /// </summary>
    public static bool TryFlags(IReadOnlyList<ushort> chord, out uint modifiers, out uint key)
    {
        modifiers = 0;
        key = 0;
        var keys = 0;
        foreach (var code in chord)
        {
            var flag = code switch
            {
                0x11 or 0xA2 or 0xA3 => NativeMethods.ModControl,
                0x12 or 0xA4 or 0xA5 => NativeMethods.ModAlt,
                0x10 or 0xA0 or 0xA1 => NativeMethods.ModShift,
                0x5B or 0x5C => NativeMethods.ModWin,
                _ => 0u,
            };
            if (flag != 0)
            {
                modifiers |= flag;
                continue;
            }

            key = code;
            keys++;
        }

        if (keys != 1 || modifiers == 0)
        {
            return false;
        }

        // Shift with a letter is how a capital is typed, and Ctrl with C or V is copy and paste.
        return !(modifiers == NativeMethods.ModShift && key is >= 0x41 and <= 0x5A)
            && !(modifiers == NativeMethods.ModControl && key is 0x43 or 0x56);
    }
}

/// <summary>
/// <c>clipboard-hotkey.txt</c>: the keys that open the clipboard panel, written as <see cref="ShortcutKeys"/> reads them.
/// No file, or one that holds anything but a usable shortcut, is <see cref="Default"/>.
/// </summary>
internal sealed class ClipboardHotkeySetting(string path)
{
    /// <summary>Win+Alt+V, in the order <see cref="ShortcutKeys.Format"/> writes it.</summary>
    public static readonly ushort[] Default = [0x12, 0x5B, 0x56];

    public IReadOnlyList<ushort> Chord { get; private set; } = Load(path);

    public static ClipboardHotkeySetting ForCurrentUser(string directory) => new(Path.Combine(directory, "clipboard-hotkey.txt"));

    /// <summary>The keys in the words the menu shows.</summary>
    public static string Display(IReadOnlyList<ushort> chord) => ShortcutKeys.Format(chord, "Win");

    /// <summary>Takes effect at once whatever the disk says; false, logged, means the next launch will not remember it.</summary>
    public bool Set(IReadOnlyList<ushort> chord)
    {
        Chord = [.. chord];
        try
        {
            PrivateStorage.Replace(path, temp => File.WriteAllText(temp, Display(chord) + "\n"));
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The clipboard shortcut could not be saved to {path}: {e.Message}");
            return false;
        }
    }

    private static ushort[] Load(string file)
    {
        try
        {
            if (ShortcutKeys.TryParse(File.ReadAllText(file).Trim(), out var chord) && HotkeyKeys.TryFlags(chord, out _, out _))
            {
                return chord;
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // No file is the ordinary case; anything else only costs the owner's choice, and the default is safe.
        }

        return Default;
    }
}

/// <summary>The keystrokes that paste into whatever window has the focus.</summary>
internal static class PasteKeys
{
    public static NativeInput[] CtrlV() => InputBuilder.Chord(Keys.ControlKey, Keys.V);
}
