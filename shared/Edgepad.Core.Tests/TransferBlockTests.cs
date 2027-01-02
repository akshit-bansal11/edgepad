using System.Globalization;
using System.Security.Cryptography;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The block scheme (<c>bigfiles</c> in force): the digest held to protocol/transfer-vectors.txt, resume through the part's
/// sidecar, and the caps. Blocks are a few chunks long here, so no test needs a large file. Both ends are wired straight
/// together in memory, as in <see cref="TransferTests"/>.
/// </summary>
public sealed class TransferBlockTests : IDisposable
{
    private const long Plenty = long.MaxValue / 2;
    private const int Chunk = FrameCodec.MaxXferChunkBytes;

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly CancellationTokenSource ended = new();
    private readonly List<XferStatus> replies = [];
    private readonly List<XferEnd> ends = [];
    private TransferSender sender;
    private TransferReceiver receiver;
    private Func<Frame, Frame?> wire = frame => frame;

    public TransferBlockTests()
    {
        sender = NewSender(2 * Chunk);
        receiver = NewReceiver(2 * Chunk);
    }

    public static TheoryData<string> Vectors() =>
        [.. Fixtures.Lines("transfer-vectors.txt").Where(line => line.StartsWith("BLOCKDIGEST ", StringComparison.Ordinal))];

    private string Destination => Path.Combine(dir, "Downloads", "Edgepad");

    private string Partial => Path.Combine(dir, "partial");

    public void Dispose()
    {
        receiver.Dispose();
        ended.Dispose();
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Theory]
    [MemberData(nameof(Vectors))]
    public void TheBlockDigestMatchesTheVector(string line)
    {
        var (blockBytes, data, expected) = Vector(line);
        using var stream = new MemoryStream(data);

        Assert.Equal(expected, Convert.ToHexStringLower(BlockDigest.Combine(BlockDigest.Of(stream, blockBytes))));
    }

    [Theory]
    [MemberData(nameof(Vectors))]
    public void BytesTakenOneAtATimeGiveTheSameDigest(string line)
    {
        var (blockBytes, data, expected) = Vector(line);
        using var hasher = new BlockHasher(blockBytes);
        foreach (var b in data)
        {
            hasher.Append([b]);
        }

        Assert.Equal(expected, Convert.ToHexStringLower(hasher.Final()));
    }

    [Fact]
    public void AnUninterruptedFileArrivesAndEndCarriesTheBlockDigest()
    {
        var data = RandomNumberGenerator.GetBytes((5 * Chunk) + 17);

        Assert.Equal(XferCode.Saved, Send(Source("whole.bin", data)));

        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "whole.bin")));
        Assert.Equal(Digest(data, 2 * Chunk), ends[^1].Sha256);
        Assert.Empty(Directory.GetFiles(Partial));
    }

    [Theory]
    [InlineData(2)]
    [InlineData(3)]
    public void AResumeAfterACutGivesTheSameDigestAsAnUninterruptedSend(int chunksPerBlock)
    {
        // Four chunks are held when the fifth cuts: two whole blocks of two chunks (a cut at a boundary), or one block of three
        // and a chunk of the next (a cut mid-block).
        sender = NewSender(chunksPerBlock * Chunk);
        receiver.Dispose();
        receiver = NewReceiver(chunksPerBlock * Chunk);
        var data = RandomNumberGenerator.GetBytes((7 * Chunk) + 5);
        var path = Source("cut.bin", data);
        var chunks = 0;
        wire = frame => frame is XferChunk && ++chunks == 5 ? throw new IOException("cut") : frame;

        Assert.Equal(XferCode.SessionEnded, Send(path));
        receiver.Dispose();
        Assert.True(File.Exists(PartPath("cut.bin", data) + PartSidecar.Extension));

        wire = frame => frame;
        replies.Clear();
        receiver = NewReceiver(chunksPerBlock * Chunk);
        Assert.Equal(XferCode.Saved, Send(path));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, 4 * Chunk), replies[0]);
        Assert.Equal(Digest(data, chunksPerBlock * Chunk), ends[^1].Sha256);
        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "cut.bin")));
        Assert.Empty(Directory.GetFiles(Partial));
    }

    [Fact]
    public void ATamperedHeadWithItsSidecarGoneIsHashedAgainAndRefused()
    {
        var data = RandomNumberGenerator.GetBytes(7 * Chunk);
        var path = Source("tampered.bin", data);
        var chunks = 0;
        wire = frame => frame is XferChunk && ++chunks == 5 ? throw new IOException("cut") : frame;
        Assert.Equal(XferCode.SessionEnded, Send(path));
        receiver.Dispose();

        var part = PartPath("tampered.bin", data);
        File.Delete(part + PartSidecar.Extension);
        var held = File.ReadAllBytes(part);
        held[0] ^= 0xFF;
        File.WriteAllBytes(part, held);

        wire = frame => frame;
        receiver = NewReceiver(2 * Chunk);

        Assert.Equal(XferCode.BadHash, Send(path));
        Assert.False(File.Exists(Path.Combine(Destination, "tampered.bin")));
        Assert.Empty(Directory.GetFiles(Partial));
    }

    [Fact]
    public void BluetoothKeepsTheTwoGibCapWithBigFiles() =>
        Assert.Equal(TransferLimits.MaxBytes, TransferLimits.CapFor(bigFiles: true, bluetooth: true));

    [Fact]
    public void WithoutBigFilesTheCapIsTwoGib() =>
        Assert.Equal(TransferLimits.MaxBytes, TransferLimits.CapFor(bigFiles: false, bluetooth: false));

    [Fact]
    public void BigFilesLiftsTheCapOnANetworkLink()
    {
        receiver.Dispose();
        receiver = NewReceiver(2 * Chunk);

        receiver.Take(new XferBegin(1, 3UL * 1024 * 1024 * 1024, "big.iso"));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, 0), replies[^1]);
    }

    [Fact]
    public void BigFilesOverBluetoothRefusesAFileOverTwoGib()
    {
        receiver.Dispose();
        receiver = NewReceiver(2 * Chunk, bluetooth: true);

        receiver.Take(new XferBegin(1, TransferLimits.MaxBytes + 1, "big.iso"));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Rejected, 0), replies[^1]);
    }

    [Fact]
    public void BluetoothKeepsThePlainDigestOnBothEndsWithBigFilesNamed()
    {
        // The phone keeps the whole-file digest on Bluetooth whatever it names; both laptop ends must too.
        sender = NewSender(2 * Chunk, LinkKind.Bluetooth);
        receiver.Dispose();
        receiver = NewReceiver(2 * Chunk, bluetooth: true);
        var data = RandomNumberGenerator.GetBytes((5 * Chunk) + 17);

        Assert.Equal(XferCode.Saved, Send(Source("plain.bin", data)));

        Assert.Equal(SHA256.HashData(data), ends[^1].Sha256);
        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "plain.bin")));
        Assert.False(File.Exists(PartPath("plain.bin", data) + PartSidecar.Extension));
    }

    [Fact]
    public void AResumeNeedsRoomOnlyForWhatThePartDoesNotHold()
    {
        const ulong size = 10UL * 1024 * 1024;
        var part = Path.Combine(Partial, "resume.bin." + size.ToString(CultureInfo.InvariantCulture) + TransferLimits.PartialExtension);
        Directory.CreateDirectory(Partial);
        using (var held = File.Create(part))
        {
            held.SetLength(9L * 1024 * 1024);
        }

        receiver.Dispose();
        receiver = NewReceiver(2 * Chunk, freeSpace: (2L * 1024 * 1024) + TransferLimits.FreeSpaceMargin);

        receiver.Take(new XferBegin(1, size, "resume.bin"));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, 9UL * 1024 * 1024), replies[^1]);
    }

    [Fact]
    public void ATebibyteDeclaredOnASmallDiskIsRefused()
    {
        receiver.Dispose();
        receiver = NewReceiver(2 * Chunk, freeSpace: 10L * 1024 * 1024 * 1024);

        receiver.Take(new XferBegin(1, 1UL << 40, "huge.bin"));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Rejected, 0), replies[^1]);
    }

    [Fact]
    public void TwoFoldersShareAVolumeOnlyOnOneMount()
    {
        var s = Path.DirectorySeparatorChar;
        string[] roots = [$"{s}", $"{s}home"];

        Assert.True(TransferReceiver.SameVolume($"{s}home{s}a", $"{s}home{s}b", roots));
        Assert.False(TransferReceiver.SameVolume($"{s}home{s}a", $"{s}var{s}b", roots));
        Assert.False(TransferReceiver.SameVolume($"{s}home{s}a", $"{s}home{s}b", []));
    }

    [Fact]
    public void AFat32VolumeRefusesAFileOfFourGib()
    {
        receiver.Dispose();
        receiver = NewReceiver(2 * Chunk, format: "FAT32");

        receiver.Take(new XferBegin(1, TransferLimits.FatLimit, "big.iso"));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Rejected, 0), replies[^1]);
    }

    private static (int BlockBytes, byte[] Data, string Expected) Vector(string line)
    {
        var cut = line.IndexOf(" => ", StringComparison.Ordinal);
        var args = line["BLOCKDIGEST ".Length..cut].Split(' ');
        return (int.Parse(args[0], CultureInfo.InvariantCulture), args[1] == "-" ? [] : Convert.FromHexString(args[1]), line[(cut + 4)..]);
    }

    private static byte[] Digest(byte[] data, int blockBytes)
    {
        using var stream = new MemoryStream(data);
        return BlockDigest.Combine(BlockDigest.Of(stream, blockBytes));
    }

    private string PartPath(string name, byte[] data) =>
        Path.Combine(Partial, name + "." + data.Length.ToString(CultureInfo.InvariantCulture) + TransferLimits.PartialExtension);

    private TransferSender NewSender(int blockBytes, LinkKind link = LinkKind.Network) =>
        new(Deliver, link, () => 0, ended.Token, TimeSpan.FromMilliseconds(300), pause: _ => true, bigFiles: () => true,
            blockBytes: blockBytes);

    private TransferReceiver NewReceiver(int blockBytes, bool bluetooth = false, long freeSpace = Plenty, string format = "NTFS") =>
        new(
            Destination,
            Partial,
            status =>
            {
                replies.Add(status);
                sender.Take(status);
            },
            freeSpace: _ => freeSpace,
            bigFiles: () => true,
            bluetooth: bluetooth,
            blockBytes: blockBytes,
            volumeFormat: _ => format);

    private XferCode Send(string path) => sender.Send(path, 1, cancel: TestContext.Current.CancellationToken);

    private string Source(string name, byte[] data)
    {
        var folder = Path.Combine(dir, "source", Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(folder);
        var path = Path.Combine(folder, name);
        File.WriteAllBytes(path, data);
        return path;
    }

    private void Deliver(Frame sent)
    {
        var frame = wire(sent);
        if (frame is XferEnd end)
        {
            ends.Add(end);
        }

        receiver.Deliver(frame);
    }
}
