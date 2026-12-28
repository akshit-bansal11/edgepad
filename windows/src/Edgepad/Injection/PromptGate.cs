namespace Edgepad.Injection;

/// <summary>
/// Open while a window that lets a phone in (trust, pairing, QR) is up: a connected phone's mouse, keyboard and controller
/// reach nothing then, so that it cannot answer for the person at the laptop. Any thread.
/// </summary>
internal sealed class PromptGate
{
    private int open;

    public static PromptGate Shared { get; } = new();

    /// <summary>Raised as a window opens: whatever a phone holds down is to be let go now.</summary>
    public event Action? Opened;

    public bool Held => Volatile.Read(ref open) > 0;

    /// <summary>Held until the result is disposed.</summary>
    public IDisposable Open()
    {
        _ = Interlocked.Increment(ref open);
        Opened?.Invoke();
        return new Closer(this);
    }

    /// <summary>
    /// Held until <paramref name="window"/> is closed or disposed, however that comes about, or until the result is disposed
    /// by a window whose question ended while it stays up.
    /// </summary>
    public IDisposable While(Form window)
    {
        var hold = Open();
        window.FormClosed += (_, _) => hold.Dispose();
        window.Disposed += (_, _) => hold.Dispose();
        return hold;
    }

    private sealed class Closer(PromptGate gate) : IDisposable
    {
        private int closed;

        public void Dispose()
        {
            if (Interlocked.Exchange(ref closed, 1) == 0)
            {
                _ = Interlocked.Decrement(ref gate.open);
            }
        }
    }
}
