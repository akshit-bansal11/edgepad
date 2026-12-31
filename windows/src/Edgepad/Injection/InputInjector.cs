using System.Runtime.InteropServices;

namespace Edgepad.Injection;

/// <summary>
/// Sends input into the user's desktop and remembers what it is holding down, so a dropped connection
/// can never leave a key or a mouse button stuck: <see cref="Dispose"/> releases everything, whether it
/// was pressed as a typed <see cref="Keys"/> or as a raw virtual-key code the phone named.
/// Used from one session thread only, but for <see cref="ReleaseButtons"/> and <see cref="ReleaseAll"/>.
/// </summary>
internal sealed class InputInjector : IDisposable
{
    private static readonly int InputSize = Marshal.SizeOf<NativeInput>();

    private readonly HashSet<Keys> heldKeys = [];
    private readonly HashSet<byte> heldButtons = [];

    // Around what is held: another thread empties it (ReleaseButtons, ReleaseAll).
    private readonly Lock buttonGate = new();

    /// <summary>
    /// Keys the phone is holding by raw virtual-key code, which is every key the on-screen keyboard and
    /// the gamepad press. Kept apart from <see cref="heldKeys"/> because that one is keyed by the typed
    /// <see cref="Keys"/> this app presses for itself; a key can therefore sit in both, and the extra
    /// release <see cref="Dispose"/> then sends is a key-up on an already-up key, which does nothing.
    /// </summary>
    private readonly HashSet<ushort> heldCodes = [];

    private readonly BlockedTracker blocked;

    // Set by Dispose: releasing held keys as the session ends says nothing to a phone that is going away.
    private bool releasing;

    private readonly Func<NativeInput[], bool> send;

    // Releases Windows refused, sent again until it takes them.
    private readonly OwedReleases owed;

    private readonly PromptGate? prompts;

    public InputInjector()
        : this(SendToWindows, OwedReleases.Shared, PromptGate.Shared)
    {
    }

    internal InputInjector(Func<NativeInput[], bool> send, OwedReleases owed, PromptGate? prompts = null)
    {
        this.send = send;
        this.owed = owed;
        blocked = new(() => Environment.TickCount64, state => BlockedChanged?.Invoke(state));
        this.prompts = prompts;
        if (prompts is not null)
        {
            prompts.Opened += ReleaseAll;
        }
    }

    internal static bool SendToWindows(NativeInput[] batch) => Taken(
        batch,
        events => NativeMethods.SendInput((uint)events.Length, events, InputSize) == events.Length,
        ForegroundLevel.Shared);

    /// <summary>
    /// Sends the batch, and says whether it got through. SendInput's own answer is not enough: with an elevated window in
    /// front it says it took input that Windows then discards (<see cref="ForegroundLevel"/>).
    /// </summary>
    internal static bool Taken(NativeInput[] batch, Func<NativeInput[], bool> send, ForegroundLevel front) => send(batch) && !front.Higher();

    // A press cancels what is still owed for that key, or the retry would lift it again.
    private void Press(int id, NativeInput down)
    {
        owed.Forget(id);
        Send([down]);
    }

    private void LetGo(int id, NativeInput up)
    {
        NativeInput[] batch = [up];
        if (!Send(batch))
        {
            owed.Owe(id, up);
        }
    }

    private static int ButtonId(byte id) => 0x10000 + id;

    /// <summary>
    /// Batches that did not get through. Windows silently blocks input while an elevated window has focus (UIPI),
    /// so this is the only trace of it; the session logs it once when it ends.
    /// </summary>
    public int RefusedBatches { get; private set; }

    /// <summary>Told true when Windows starts refusing input and false once it takes it again (<see cref="BlockedTracker"/>).</summary>
    public Action<bool>? BlockedChanged { get; set; }

    public void Move(int dx, int dy) => Send([InputBuilder.Mouse(NativeMethods.MouseMove, dx, dy)]);

    /// <summary>Puts the pointer on this pixel of the desktop, every monitor together.</summary>
    public void MoveTo(int pixelX, int pixelY) => Send([InputBuilder.MoveTo(pixelX, pixelY, SystemInformation.VirtualScreen)]);

    public void Button(byte id, bool down)
    {
        var (downFlag, upFlag) = InputBuilder.ButtonFlags(id);
        lock (buttonGate)
        {
            if (down)
            {
                heldButtons.Add(id);
                Press(ButtonId(id), InputBuilder.Mouse(downFlag));
            }
            else
            {
                heldButtons.Remove(id);
                LetGo(ButtonId(id), InputBuilder.Mouse(upFlag));
            }
        }
    }

    /// <summary>Lets go of every mouse button held. Safe from any thread, so it keeps no count of what Windows refused.</summary>
    public void ReleaseButtons()
    {
        lock (buttonGate)
        {
            foreach (var id in heldButtons)
            {
                var up = InputBuilder.Mouse(InputBuilder.ButtonFlags(id).Up);
                if (!send([up]))
                {
                    owed.Owe(ButtonId(id), up);
                }
            }

            heldButtons.Clear();
        }
    }

    public void SideClick(bool back) => Send(InputBuilder.SideClick(back));

    public void Scroll(int dx, int dy) => Send(InputBuilder.Scroll(dx, dy));

    public void Zoom(int delta) => Send(InputBuilder.Zoom(delta));

    public void Chord(params ReadOnlySpan<Keys> keys) => Send(InputBuilder.Chord(keys));

    /// <summary>
    /// Types text as the phone's keyboard produced it; backspace and newline become their keys. A Qt window
    /// is posted the characters instead, which a Chinese IME cannot reorder (<see cref="QtTyping"/>).
    /// </summary>
    public void Type(string text)
    {
        var qt = QtTyping.Target();
        foreach (var c in text)
        {
            if (qt != 0)
            {
                var posted = c switch
                {
                    '\b' => QtTyping.Key(qt, (ushort)Keys.Back, '\b'),
                    '\n' => QtTyping.Key(qt, (ushort)Keys.Return, '\r'),
                    _ => QtTyping.Char(qt, c),
                };
                Counted(posted);

                continue;
            }

            switch (c)
            {
                case '\b':
                    Chord(Keys.Back);
                    break;
                case '\n':
                    Chord(Keys.Return);
                    break;
                default:
                    Send(InputBuilder.Unicode(c));
                    break;
            }
        }
    }

    /// <summary>
    /// Presses or releases one key by raw Windows virtual-key code, as the phone named it, and remembers
    /// it while it is down. Remembering matters most here: a thumb holding a gamepad stick forward is a
    /// key held across many frames, and a link that drops in that moment would otherwise leave it pressed
    /// with nothing left to lift it.
    /// </summary>
    public void Key(ushort code, bool down)
    {
        lock (buttonGate)
        {
            if (down)
            {
                heldCodes.Add(code);
                Press(code, InputBuilder.VirtualKey(code, up: false));
            }
            else
            {
                heldCodes.Remove(code);
                LetGo(code, InputBuilder.VirtualKey(code, up: true));
            }
        }
    }

    public bool IsHeld(Keys key) => heldKeys.Contains(key);

    public void Hold(Keys key)
    {
        lock (buttonGate)
        {
            if (heldKeys.Add(key))
            {
                Press((int)key, InputBuilder.Key(key, up: false));
            }
        }
    }

    public void Release(Keys key)
    {
        lock (buttonGate)
        {
            if (heldKeys.Remove(key))
            {
                LetGo((int)key, InputBuilder.Key(key, up: true));
            }
        }
    }

    /// <summary>Lets go of every key and button held. Safe from any thread.</summary>
    public void ReleaseAll()
    {
        ReleaseButtons();
        lock (buttonGate)
        {
            foreach (var up in heldKeys.Select(key => (Id: (int)key, Up: InputBuilder.Key(key, up: true)))
                .Concat(heldCodes.Select(code => (Id: (int)code, Up: InputBuilder.VirtualKey(code, up: true)))))
            {
                if (!send([up.Up]))
                {
                    owed.Owe(up.Id, up.Up);
                }
            }

            heldKeys.Clear();
            heldCodes.Clear();
        }
    }

    public void Dispose()
    {
        releasing = true;
        if (prompts is not null)
        {
            prompts.Opened -= ReleaseAll;
        }

        lock (buttonGate)
        {
            foreach (var key in heldKeys)
            {
                LetGo((int)key, InputBuilder.Key(key, up: true));
            }

            foreach (var code in heldCodes)
            {
                LetGo(code, InputBuilder.VirtualKey(code, up: true));
            }

            heldKeys.Clear();
            heldCodes.Clear();

            foreach (var id in heldButtons)
            {
                LetGo(ButtonId(id), InputBuilder.Mouse(InputBuilder.ButtonFlags(id).Up));
            }

            heldButtons.Clear();
        }
    }

    private bool Send(NativeInput[] batch)
    {
        if (batch.Length == 0)
        {
            return true;
        }

        var taken = send(batch);
        Counted(taken);
        if (taken)
        {
            owed.Retry();
        }

        return taken;
    }

    private void Counted(bool taken)
    {
        if (!taken)
        {
            RefusedBatches++;
        }

        if (releasing)
        {
            return;
        }

        if (taken)
        {
            blocked.Accepted();
        }
        else
        {
            blocked.Refused();
        }
    }
}
