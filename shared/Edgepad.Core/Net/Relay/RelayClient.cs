using System.Globalization;
using System.Net.Security;
using System.Net.Sockets;
using System.Text;

namespace Edgepad.Net;

/// <summary>A connection to the relay: the stream, and what ends it at once, a read blocked on it included.</summary>
internal sealed record RelayPipe(Stream Stream, Action Abort);

/// <summary>
/// The laptop's side of the relay's HTTP/1.1 upgrade (relay/README.md): TLS with the certificate and host name
/// checked, a wait request, then nothing until a phone joins and the relay sends one byte.
/// </summary>
internal static class RelayClient
{
    public const int Joined = 101;

    /// <summary>The relay waited its five minutes and nobody came: wait again.</summary>
    public const int Expired = 408;

    private const int MaxHead = 4096;

    private static readonly TimeSpan ConnectTimeout = TimeSpan.FromSeconds(10);

    /// <summary>The default checks of the platform: no callback here, so a bad certificate or name ends the connection.</summary>
    public static SslClientAuthenticationOptions TlsOptions(RelayAddress address) => new() { TargetHost = address.Host };

    public static async Task<RelayPipe> DialAsync(RelayAddress address, CancellationToken ended)
    {
        var socket = new Socket(SocketType.Stream, ProtocolType.Tcp) { NoDelay = true };
        try
        {
            // A wait is silent for minutes: keep-alive is what finds a connection a router has dropped.
            socket.SetSocketOption(SocketOptionLevel.Socket, SocketOptionName.KeepAlive, true);
            socket.SetSocketOption(SocketOptionLevel.Tcp, SocketOptionName.TcpKeepAliveTime, 60);
            socket.SetSocketOption(SocketOptionLevel.Tcp, SocketOptionName.TcpKeepAliveInterval, 10);
            socket.SetSocketOption(SocketOptionLevel.Tcp, SocketOptionName.TcpKeepAliveRetryCount, 3);
            using var limit = CancellationTokenSource.CreateLinkedTokenSource(ended);
            limit.CancelAfter(ConnectTimeout);
            await socket.ConnectAsync(address.Host, address.Port, limit.Token).ConfigureAwait(false);
            var tls = new SslStream(new NetworkStream(socket, ownsSocket: true));
            await tls.AuthenticateAsClientAsync(TlsOptions(address), limit.Token).ConfigureAwait(false);
            return new RelayPipe(tls, socket.Dispose);
        }
        catch
        {
            socket.Dispose();
            throw;
        }
    }

    /// <summary>
    /// Asks to wait for the phone of <paramref name="id"/> and returns the status once the relay answers. After
    /// <see cref="Joined"/> the relay's byte has been read too, and the stream is the phone's.
    /// </summary>
    public static async Task<int> WaitAsync(Stream stream, RelayAddress address, string id, string token, string kind, CancellationToken ended)
    {
        var request = $"GET /{address.Key}/v1/wait HTTP/1.1\r\nHost: {address.Authority}\r\nConnection: Upgrade\r\nUpgrade: edgepad-relay\r\n"
            + $"Edgepad-Id: {id}\r\nEdgepad-Token: {token}\r\nEdgepad-Kind: {kind}\r\n\r\n";
        await stream.WriteAsync(Encoding.ASCII.GetBytes(request), ended).ConfigureAwait(false);
        await stream.FlushAsync(ended).ConfigureAwait(false);

        // One byte at a time, so nothing past the blank line is taken from the session.
        var head = new StringBuilder();
        var one = new byte[1];
        while (!(head.Length >= 4 && head[^1] == '\n' && head[^2] == '\r' && head[^3] == '\n' && head[^4] == '\r'))
        {
            if (head.Length >= MaxHead)
            {
                throw new IOException("The relay's answer is too long");
            }

            await stream.ReadExactlyAsync(one, ended).ConfigureAwait(false);
            head.Append((char)one[0]);
        }

        var parts = head.ToString().Split(' ', 3);
        if (parts.Length < 2 || !int.TryParse(parts[1].AsSpan(0, Math.Min(3, parts[1].Length)), NumberStyles.None, CultureInfo.InvariantCulture, out var status))
        {
            throw new IOException("The relay's answer is not HTTP");
        }

        if (status == Joined)
        {
            await stream.ReadExactlyAsync(one, ended).ConfigureAwait(false);
            if (one[0] != 1)
            {
                throw new IOException("The relay did not start the connection");
            }
        }

        return status;
    }
}
