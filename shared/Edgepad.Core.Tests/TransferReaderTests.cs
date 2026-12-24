using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The big reads of a transfer socket, and the one rule the unpaced sender needs: after END, reports of bytes still
/// queued are not a lost chunk.
/// </summary>
public sealed class TransferReaderTests
{
    [Fact]
    public void ChunksThatFollowOnComeOutAsOneAndAnythingElseBreaksThem()
    {
        var wire = Wire(
            new XferChunk(1, 0, [1, 2]),
            new XferChunk(1, 2, [3]),
            new XferChunk(1, 9, [4]),
            new XferChunk(2, 10, [5]),
            new XferStatus(2, (byte)XferCode.Paused, 11));
        var reader = new TransferReader(new MemoryStream(wire));

        Assert.Equal(new XferChunk(1, 0, [1, 2, 3]), reader.Read());
        Assert.Equal(new XferChunk(1, 9, [4]), reader.Read());
        Assert.Equal(new XferChunk(2, 10, [5]), reader.Read());
        Assert.Equal(new XferStatus(2, (byte)XferCode.Paused, 11), reader.Read());
        Assert.Throws<EndOfStreamException>(() => reader.Read());
    }

    [Fact]
    public void AFrameCutAcrossReadsIsWaitedFor()
    {
        var reader = new TransferReader(new Trickle(Wire(new XferChunk(1, 0, [1, 2, 3]), new XferEnd(1, new byte[32]))));

        Assert.Equal(new XferChunk(1, 0, [1, 2, 3]), reader.Read());
        Assert.Equal(new XferEnd(1, new byte[32]), reader.Read());
    }

    [Theory]
    [InlineData(true, 256 * 1024, 0)]
    [InlineData(true, 1000, 1)]
    [InlineData(false, 256 * 1024, 1)]
    public void AfterEndOnlyAShortAnswerNearTheLastReportRewinds(bool onBulk, int reported, int rewinds)
    {
        var path = Path.GetTempFileName();
        try
        {
            File.WriteAllBytes(path, new byte[300 * 1024]);
            var ends = 0;
            var begins = 0UL;
            TransferSender? sender = null;
            sender = new TransferSender(
                frame =>
                {
                    if (frame is XferBegin)
                    {
                        sender!.Take(new XferStatus(1, (byte)XferCode.Ready, begins));
                    }
                    else if (frame is XferEnd)
                    {
                        ends++;
                        sender!.Take(ends == 1
                            ? new XferStatus(1, (byte)XferCode.Progress, (ulong)reported)
                            : new XferStatus(1, (byte)XferCode.Saved, 0));
                    }
                },
                LinkKind.Network,
                () => -10_000,
                TestContext.Current.CancellationToken,
                TimeSpan.FromMilliseconds(200),
                pause: _ => true,
                onBulkSocket: () => onBulk);

            sender.Send(path, 1, cancel: TestContext.Current.CancellationToken);

            Assert.Equal(1 + rewinds, ends);
        }
        finally
        {
            File.Delete(path);
        }
    }

    private static byte[] Wire(params Frame[] frames) => [.. frames.SelectMany(FrameCodec.Encode)];

    private sealed class Trickle(byte[] data) : MemoryStream(data)
    {
        public override int Read(byte[] buffer, int offset, int count) => base.Read(buffer, offset, Math.Min(count, 3));
    }
}
