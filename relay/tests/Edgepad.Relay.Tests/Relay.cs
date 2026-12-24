using System.Net;
using System.Net.Sockets;
using System.Text;
using Microsoft.AspNetCore.Builder;
using Microsoft.Extensions.DependencyInjection;
using Xunit;

namespace Edgepad.Relay.Tests;

/// <summary>A real relay on a loopback port.</summary>
internal sealed class Relay : IAsyncDisposable
{
    public static readonly TimeSpan Patience = TimeSpan.FromSeconds(10);
    private readonly WebApplication app;
    private readonly List<Client> clients = [];

    private Relay(WebApplication app) => this.app = app;

    public Pairing Pairing => app.Services.GetRequiredService<Pairing>();

    private static CancellationToken Ct => TestContext.Current.CancellationToken;

    public static async Task<Relay> Start(RelayOptions? options = null)
    {
        var app = Program.Build(["--urls", "http://127.0.0.1:0"], options ?? new RelayOptions());
        await app.StartAsync(Ct);
        return new Relay(app);
    }

    public Task Stop() => app.StopAsync(Ct).WaitAsync(Patience, Ct);

    public async Task<Client> Connect()
    {
        var tcp = new TcpClient();
        await tcp.ConnectAsync(IPAddress.Loopback, new Uri(app.Urls.First()).Port, Ct);
        var client = new Client(tcp);
        clients.Add(client);
        return client;
    }

    /// <summary>Connects and sends a wait or join request. The answer is left to be read.</summary>
    public async Task<Client> Send(
        string path, char id = 'a', char token = 'b', string kind = "main", string? from = null)
    {
        var client = await Connect();
        var forwarded = from is null ? "" : $"X-Forwarded-For: {from}\r\n";
        await client.Write(
            $"GET {path} HTTP/1.1\r\nHost: relay\r\nConnection: Upgrade\r\nUpgrade: edgepad-relay\r\n"
            + $"Edgepad-Id: {new string(id, 32)}\r\nEdgepad-Token: {new string(token, 64)}\r\nEdgepad-Kind: {kind}\r\n{forwarded}\r\n");
        return client;
    }

    /// <summary>Sends a wait and returns once the relay holds it.</summary>
    public async Task<Client> Wait(char id = 'a', char token = 'b', string kind = "main", string? from = null)
    {
        var before = Pairing.Waiting;
        var client = await Send("/v1/wait", id, token, kind, from);
        await Until(() => Pairing.Waiting > before);
        return client;
    }

    public static async Task Until(Func<bool> met)
    {
        using var limit = CancellationTokenSource.CreateLinkedTokenSource(Ct);
        limit.CancelAfter(Patience);
        while (!met())
        {
            await Task.Delay(10, limit.Token);
        }
    }

    public async ValueTask DisposeAsync()
    {
        foreach (var client in clients)
        {
            client.Dispose();
        }

        await app.DisposeAsync();
    }
}

internal sealed class Client(TcpClient tcp) : IDisposable
{
    private static CancellationToken Ct => TestContext.Current.CancellationToken;

    public NetworkStream Stream => tcp.GetStream();

    public void HalfClose() => tcp.Client.Shutdown(SocketShutdown.Send);

    public async Task Write(string text) => await Stream.WriteAsync(Encoding.ASCII.GetBytes(text), Ct);

    public async Task<byte[]> Read(int count)
    {
        var bytes = new byte[count];
        await Stream.ReadExactlyAsync(bytes, Ct).AsTask().WaitAsync(Relay.Patience, Ct);
        return bytes;
    }

    public async Task<string> ReadText(int count) => Encoding.ASCII.GetString(await Read(count));

    /// <summary>The response up to the blank line.</summary>
    public async Task<string> ReadHead()
    {
        var head = new StringBuilder();
        while (!head.ToString().EndsWith("\r\n\r\n", StringComparison.Ordinal))
        {
            head.Append(await ReadText(1));
        }

        return head.ToString();
    }

    public async Task<int> ReadStatus() => int.Parse((await ReadHead()).Split(' ')[1], System.Globalization.CultureInfo.InvariantCulture);

    /// <summary>True when the relay ends the connection, cleanly or not.</summary>
    public async Task<bool> Closed()
    {
        try
        {
            var rest = new byte[4096];
            while (await Stream.ReadAsync(rest, Ct).AsTask().WaitAsync(Relay.Patience, Ct) > 0)
            {
            }

            return true;
        }
        catch (IOException)
        {
            return true;
        }
    }

    public void Dispose() => tcp.Dispose();
}
