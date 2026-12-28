namespace Edgepad.Injection;

/// <summary>The WinForms side of <see cref="PromptGate"/>.</summary>
internal static class PromptGateForms
{
    /// <summary>
    /// Held until <paramref name="window"/> is closed or disposed, however that comes about, or until the result is disposed
    /// by a window whose question ended while it stays up.
    /// </summary>
    public static IDisposable While(this PromptGate gate, Form window)
    {
        var hold = gate.Open();
        window.FormClosed += (_, _) => hold.Dispose();
        window.Disposed += (_, _) => hold.Dispose();
        return hold;
    }
}
