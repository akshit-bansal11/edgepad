using System.Net;
using System.Net.Sockets;
using Edgepad.Net;

namespace Edgepad.Network;

/// <summary>
/// A phone connected over Wi-Fi or USB tethering, once <see cref="LinkResponder"/> has let it through: the encrypted
/// stream, and the socket under it to close.
/// </summary>
internal sealed class NetworkLink(Socket socket, LinkResult result) : IPhoneLink
{
    public string Address => result.Address;

    public string Label => result.PhoneName;

    public LinkKind Kind => LinkKind.Network;

    /// <summary>This laptop's own address on the link, or null once the socket is gone.</summary>
    public IPAddress? LocalAddress
    {
        get
        {
            try
            {
                return (socket.LocalEndPoint as IPEndPoint)?.Address;
            }
            catch (ObjectDisposedException)
            {
                return null;
            }
        }
    }

    /// <summary>The speed lab: the socket's receive buffer, set first when <paramref name="bytes"/> is above 0.</summary>
    public int ReceiveBuffer(int bytes)
    {
        try
        {
            if (bytes > 0)
            {
                socket.ReceiveBufferSize = bytes;
            }

            return socket.ReceiveBufferSize;
        }
        catch (Exception e) when (e is SocketException or ObjectDisposedException)
        {
            return -1;
        }
    }

    /// <summary>The speed lab: the socket's send buffer, set first when <paramref name="bytes"/> is above 0.</summary>
    public int SendBuffer(int bytes)
    {
        try
        {
            if (bytes > 0)
            {
                socket.SendBufferSize = bytes;
            }

            return socket.SendBufferSize;
        }
        catch (Exception e) when (e is SocketException or ObjectDisposedException)
        {
            return -1;
        }
    }

    // One stream both ways, as the socket is: SecureStream reads and writes under separate locks.
    public Stream Input => result.Secure;

    public Stream Output => result.Secure;

    private volatile bool closed;

    /// <summary>True once <see cref="Close"/> or <see cref="Release"/> has run, as every session's end does.</summary>
    public bool Closed => closed;

    public void Close()
    {
        closed = true;
        socket.Dispose();
    }

    public void Release()
    {
        // The socket first: a link refused before any session was never closed.
        Close();
        result.Secure.Dispose();
    }
}
