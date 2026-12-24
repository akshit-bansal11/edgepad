using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// 200 MB from the sender to the receiver through the encrypted records over a loopback socket, the path of a transfer socket.
/// It logs MB/s (also into <c>EDGEPAD_THROUGHPUT_LOG</c> for CI) and asserts only a loose floor: machines vary.
/// </summary>
public sealed class TransferThroughputTests : IDisposable
{
    private const int Size = 200_000_000;
    private const double FloorMbPerSecond = 1;

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    /// <summary>What a file to the phone did before the phone opened the second socket to receive: the control link and its pace.</summary>
    [Fact]
    public void OnTheControlLinkTheSameSenderKeepsItsPace()
    {
        const int size = 4_000_000;
        Directory.CreateDirectory(dir);
        var path = Path.Combine(dir, "small.bin");
        File.WriteAllBytes(path, new byte[size]);
        using var ended = CancellationTokenSource.CreateLinkedTokenSource(TestContext.Current.CancellationToken);
        TransferSender? sender = null;
        using var receiver = new TransferReceiver(
            Path.Combine(dir, "saved"),
            Path.Combine(dir, "partial"),
            status => sender!.Take(status),
            freeSpace: _ => long.MaxValue / 2);
        sender = new TransferSender(
            frame => _ = frame switch
            {
                XferBegin f => receiver.Take(f),
                XferChunk f => receiver.Take(f),
                XferEnd f => receiver.Take(f),
                _ => false,
            },
            LinkKind.Network,
            () => -10_000,
            ended.Token);

        var watch = Stopwatch.StartNew();
        var code = sender.Send(path, 1, cancel: ended.Token);
        watch.Stop();

        Assert.Equal(XferCode.Saved, code);
        var line = FormattableString.Invariant($"throughput csharp control link: {size / 1e6 / watch.Elapsed.TotalSeconds:F1} MB/s ({Environment.OSVersion.Platform})");
        Console.WriteLine(line);
        if (Environment.GetEnvironmentVariable("EDGEPAD_THROUGHPUT_LOG") is { } log)
        {
            File.AppendAllText(log, line + "\n");
        }
    }

    [Fact]
    public void AFileCrossesTheEncryptedChannelAboveTheFloor()
    {
        var cancel = TestContext.Current.CancellationToken;
        Directory.CreateDirectory(dir);
        var path = Path.Combine(dir, "big.bin");
        var data = new byte[Size];
        new Random(1).NextBytes(data);
        File.WriteAllBytes(path, data);

        using var listener = new TcpListener(IPAddress.Loopback, 0);
        listener.Start();
        using var near = new TcpClient();
        near.Connect((IPEndPoint)listener.LocalEndpoint);
        using var far = listener.AcceptTcpClient();
        near.NoDelay = true;
        var prk = SHA256.HashData([1]);
        using var from = new SecureStream(near.GetStream(), prk, isPhone: false);
        using var to = new SecureStream(far.GetStream(), prk, isPhone: true);
        var outgoing = new FrameStream(from, from);
        var incoming = new TransferReader(to);

        using var ended = CancellationTokenSource.CreateLinkedTokenSource(cancel);
        var sender = new TransferSender(outgoing.Send, LinkKind.Network, () => -10_000, ended.Token, onBulkSocket: () => true, sendBulk: bytes => outgoing.SendRaw(bytes.Span));
        using var receiver = new TransferReceiver(
            Path.Combine(dir, "saved"),
            Path.Combine(dir, "partial"),
            status => sender.Take(status),
            freeSpace: _ => long.MaxValue / 2);
        var reading = new Thread(() =>
        {
            try
            {
                while (true)
                {
                    _ = incoming.Read() switch
                    {
                        XferBegin f => receiver.Take(f),
                        XferChunk f => receiver.Take(f),
                        XferEnd f => receiver.Take(f),
                        _ => false,
                    };
                }
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException)
            {
                // The socket closed: the test is over.
            }
        });
        reading.Start();

        var watch = Stopwatch.StartNew();
        var code = sender.Send(path, 1, cancel: cancel);
        watch.Stop();
        near.Close();
        reading.Join(TimeSpan.FromSeconds(10));

        Assert.Equal(XferCode.Saved, code);
        var speed = Size / 1e6 / watch.Elapsed.TotalSeconds;
        var line = FormattableString.Invariant($"throughput csharp: {speed:F1} MB/s ({Environment.OSVersion.Platform})");
        Console.WriteLine(line);
        if (Environment.GetEnvironmentVariable("EDGEPAD_THROUGHPUT_LOG") is { } log)
        {
            File.AppendAllText(log, line + "\n");
        }

        Assert.True(speed > FloorMbPerSecond, line);
    }
}
