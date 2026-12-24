namespace Edgepad.Net;

/// <summary>
/// A phone that reached this laptop through the relay and resumed its pairing. A network link to everything that
/// uses it; <see cref="Remote"/> tells it apart.
/// </summary>
internal sealed class RelayLink(Action abort, Stream secure, string address, string label, Action onClosed) : IPhoneLink
{
    private int closed;

    public bool Remote { get; } = true;

    public string Address => address;

    public string Label => label;

    public LinkKind Kind => LinkKind.Network;

    public Stream Input => secure;

    public Stream Output => secure;

    public void Close()
    {
        if (Interlocked.Exchange(ref closed, 1) == 0)
        {
            abort();
            onClosed();
        }
    }

    public void Release()
    {
        Close();
        secure.Dispose();
    }
}
