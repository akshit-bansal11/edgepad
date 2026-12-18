using Edgepad.Blob;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// How many chunks a file's first tick carries, by link, socket and whether the phone is sending input, on a fake clock. The
/// peer answers READY at once, and the first tick's pause ends the send, so only that tick is counted.
/// </summary>
public sealed class BlobSenderBudgetTests : IDisposable
{
    private const long Now = 10_000;

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private TransferSender? sender;

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void AnIdleTickOnTheTransferSocketCarriesTheBulkBudget() =>
        Assert.Equal(BlobSender.BulkChunksPerTick, FirstTick(LinkKind.Network, bulk: true, lastInput: 0));

    [Fact]
    public void FreshInputDropsTheTransferSocketToTheBusyBudget() =>
        Assert.Equal(BlobSender.BusyChunksPerTick, FirstTick(LinkKind.Network, bulk: true, lastInput: Now));

    [Fact]
    public void TheSessionSocketKeepsTheNetworkBudget() =>
        Assert.Equal(BlobSender.NetworkChunksPerTick, FirstTick(LinkKind.Network, bulk: false, lastInput: 0));

    [Fact]
    public void BluetoothKeepsItsBudgetEvenOnATransferSocket() =>
        Assert.Equal(BlobSender.BluetoothChunksPerTick, FirstTick(LinkKind.Bluetooth, bulk: true, lastInput: 0));

    private int FirstTick(LinkKind link, bool bulk, long lastInput)
    {
        Directory.CreateDirectory(dir);
        var path = Path.Combine(dir, "big.bin");
        File.WriteAllBytes(path, new byte[(BlobSender.BulkChunksPerTick + 1) * FrameCodec.MaxXferChunkBytes]);
        var chunks = 0;
        int? atTick = null;
        sender = new TransferSender(
            frame =>
            {
                if (frame is XferBegin begin)
                {
                    sender?.Take(new XferStatus(begin.Id, (byte)XferCode.Ready, 0));
                }
                else if (frame is XferChunk)
                {
                    chunks++;
                }
            },
            link,
            () => lastInput,
            TestContext.Current.CancellationToken,
            clock: () => Now,
            pause: _ =>
            {
                atTick ??= chunks;
                return false;
            },
            onBulkSocket: () => bulk);

        Assert.Equal(XferCode.SessionEnded, sender.Send(path, 1, cancel: TestContext.Current.CancellationToken));
        return atTick ?? chunks;
    }
}
