namespace Edgepad.Dispatch;

/// <summary>What counts as an editable text box, from what each system says of the focused element.</summary>
internal static class TextBoxRules
{
    // UI Automation's Edit and Document control types, and the read-only bit of the legacy state.
    private const int UiaEdit = 50004;
    private const int UiaDocument = 50030;
    private const int UiaReadOnly = 0x40;

    // Positions in AT-SPI's state set.
    private const int AtSpiEditable = 7;
    private const int AtSpiFocused = 12;
    private const int AtSpiReadOnly = 43;

    /// <summary>An Edit or Document with a value that can be set or, with no value, text that is not read-only.</summary>
    public static bool Uia(int controlType, bool hasValue, bool valueReadOnly, bool hasText, int legacyState) =>
        controlType is UiaEdit or UiaDocument && (hasValue ? !valueReadOnly : hasText && (legacyState & UiaReadOnly) == 0);

    public static bool AtSpiHasFocus(IReadOnlyList<uint> states) => Has(states, AtSpiFocused);

    public static bool AtSpi(IReadOnlyList<uint> states) =>
        Has(states, AtSpiFocused) && Has(states, AtSpiEditable) && !Has(states, AtSpiReadOnly);

    internal static bool Has(IReadOnlyList<uint> states, int bit) =>
        bit / 32 < states.Count && (states[bit / 32] & (1u << (bit % 32))) != 0;
}

/// <summary>
/// After a click of the phone's, asks the system once, a moment later, whether a text box has the focus, and says so only
/// if it does. It runs off the reader thread and is given up on after <see cref="Limit"/>, so a hung app never holds input.
/// </summary>
internal sealed class TextBoxWatch(Func<bool> probe, Action found, Func<TimeSpan, Task>? wait = null)
{
    internal static readonly TimeSpan Settle = TimeSpan.FromMilliseconds(200);
    internal static readonly TimeSpan Limit = TimeSpan.FromMilliseconds(500);

    private readonly Func<TimeSpan, Task> pause = wait ?? (span => Task.Delay(span));
    private Task<bool>? running;
    private int latest;
    private int failures;

    /// <summary>Checks that gave no answer. The only thing about them that is ever logged.</summary>
    public int Failures => Volatile.Read(ref failures);

    public void Clicked() => _ = CheckAsync();

    internal async Task CheckAsync()
    {
        var mine = Interlocked.Increment(ref latest);
        await pause(Settle).ConfigureAwait(false);

        // A later click asks for itself.
        if (mine != Volatile.Read(ref latest))
        {
            return;
        }

        // One stuck in a hung app is not joined by another.
        if (running is { IsCompleted: false })
        {
            Interlocked.Increment(ref failures);
            return;
        }

        var asking = running = Task.Run(probe);
        if (await Task.WhenAny(asking, pause(Limit)).ConfigureAwait(false) != asking || !asking.IsCompletedSuccessfully)
        {
            Interlocked.Increment(ref failures);
            return;
        }

        if (await asking.ConfigureAwait(false) && mine == Volatile.Read(ref latest))
        {
            found();
        }
    }
}
