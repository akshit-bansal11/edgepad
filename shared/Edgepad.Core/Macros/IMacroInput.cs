using Edgepad.Dispatch;

namespace Edgepad.Macros;

/// <summary>Presses a Shortcut macro's keys and types a Text macro's text on this laptop.</summary>
internal interface IMacroInput
{
    /// <summary>The chord from <see cref="ShortcutKeys.TryParse"/>: modifiers first, then one key.</summary>
    void Chord(IReadOnlyList<ushort> chord);

    void Type(string text);
}

/// <summary>
/// <see cref="IMacroInput"/> through the session's own <see cref="IPlatform"/>, the same keyboard the phone's KEY frames
/// use. Modifiers go down in order, the key goes down and up, and the modifiers come up in reverse; whatever went down is
/// released even when a press throws, so no Ctrl is left held on the laptop. Nothing here logs a key or the text.
/// </summary>
internal sealed class PlatformMacroInput(IPlatform platform) : IMacroInput
{
    public void Chord(IReadOnlyList<ushort> chord)
    {
        var held = new List<ushort>(chord.Count);
        try
        {
            foreach (var code in chord.Where(ShortcutKeys.IsModifier))
            {
                platform.Key(code, true);
                held.Add(code);
            }

            foreach (var code in chord.Where(code => !ShortcutKeys.IsModifier(code)))
            {
                platform.Key(code, true);
                held.Add(code);
                platform.Key(code, false);
                held.Remove(code);
            }
        }
        finally
        {
            for (var index = held.Count - 1; index >= 0; index--)
            {
                try
                {
                    platform.Key(held[index], false);
                }
                catch (Exception e)
                {
                    // One stuck release must not keep the others down. The type only: a message could name the key.
                    Log.Write($"A macro key could not be released: {e.GetType().Name}");
                }
            }
        }
    }

    public void Type(string text) => platform.Type(text);
}
