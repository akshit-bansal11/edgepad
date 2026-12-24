using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class BulkFallbackTests
{
    private static readonly XferEnd End = new(1, new byte[32]);

    [Fact]
    public void ALiveTransferSocketTakesTheFrameAlone()
    {
        using var bulk = new MemoryStream();
        using var control = new MemoryStream();

        BulkFallback.Send(new FrameStream(bulk, bulk), new FrameStream(control, control), f => f.Send(End), () => Assert.Fail("not broken"));

        Assert.True(bulk.Length > 0);
        Assert.Equal(0, control.Length);
    }

    [Fact]
    public void ADeadTransferSocketIsDroppedAndTheControlLinkTakesTheFrame()
    {
        var bulk = new MemoryStream();
        var writer = new FrameStream(bulk, bulk);
        bulk.Dispose();
        using var control = new MemoryStream();
        var broken = 0;

        BulkFallback.Send(writer, new FrameStream(control, control), f => f.Send(End), () => broken++);

        Assert.Equal(1, broken);
        Assert.True(control.Length > 0);
    }

    [Fact]
    public void ABatchLostWithTheTransferSocketIsSentAgainOnTheControlLinkAndTheFileArrives()
    {
        var dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(dir);
        try
        {
            var path = Path.Combine(dir, "a.bin");
            var data = new byte[1_000_000];
            new Random(1).NextBytes(data);
            File.WriteAllBytes(path, data);

            using var ended = CancellationTokenSource.CreateLinkedTokenSource(TestContext.Current.CancellationToken);
            TransferSender? sender = null;
            using var receiver = new TransferReceiver(
                Path.Combine(dir, "saved"),
                Path.Combine(dir, "partial"),
                status => sender!.Take(status),
                freeSpace: _ => long.MaxValue / 2);
            void Take(Frame frame) => _ = frame switch
            {
                XferBegin f => receiver.Take(f),
                XferChunk f => receiver.Take(f),
                XferEnd f => receiver.Take(f),
                _ => false,
            };

            var up = true;
            var batches = 0;
            sender = new TransferSender(
                Take,
                LinkKind.Network,
                () => -10_000,
                ended.Token,
                onBulkSocket: () => up,
                sendBulk: bytes =>
                {
                    // The third batch goes into a socket that has just died.
                    if (++batches == 3)
                    {
                        up = false;
                        return;
                    }

                    using var stream = new MemoryStream(bytes.ToArray());
                    var reader = new TransferReader(stream);
                    while (true)
                    {
                        try
                        {
                            Take(reader.Read());
                        }
                        catch (EndOfStreamException)
                        {
                            return;
                        }
                    }
                });

            Assert.Equal(XferCode.Saved, sender.Send(path, 1, cancel: ended.Token));
            Assert.Equal(data, File.ReadAllBytes(Path.Combine(dir, "saved", "a.bin")));
        }
        finally
        {
            Directory.Delete(dir, recursive: true);
        }
    }
}
