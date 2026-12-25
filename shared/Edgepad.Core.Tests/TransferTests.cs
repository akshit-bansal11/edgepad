using System.Security.Cryptography;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The transfer engine with its two ends wired straight together in memory: a frame the sender writes is handed to the
/// receiver on the spot and the receiver's reply goes straight back, so no socket, thread or timer is involved. A hook
/// sits on the wire to cut it, drop a frame or damage one.
/// </summary>
public sealed class TransferTests : IDisposable
{
    private const long Plenty = long.MaxValue / 2;

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly CancellationTokenSource ended = new();
    private readonly List<XferStatus> replies = [];
    private readonly List<string> arrived = [];
    private readonly List<(string Name, ulong Held, ulong Size)> progressed = [];
    private readonly List<(string Name, XferCode Code)> failed = [];
    private readonly TransferSender sender;
    private DateTimeOffset clockAt = DateTimeOffset.UtcNow;
    private TransferReceiver receiver;

    // Sees each frame on its way to the receiver and says what is delivered: the same frame, another, or null for none.
    private Func<Frame, Frame?> wire = frame => frame;

    // Whether the other end understands TEXT XFER_STOP, both ways.
    private bool tellsStop = true;
    private readonly List<byte> stops = [];

    public TransferTests()
    {
        sender = new TransferSender(Deliver, LinkKind.Network, () => 0, ended.Token, TimeSpan.FromMilliseconds(300), pause: _ => true, tellsStop: () => tellsStop);
        receiver = NewReceiver();
    }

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

    [Fact]
    public void AFileArrivesWholeAndTheReceiverReportsProgress()
    {
        var data = RandomNumberGenerator.GetBytes(300 * 1024);
        var path = Source("photo.bin", data);

        Assert.Equal(XferCode.Saved, Send(path));

        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "photo.bin")));
        Assert.Equal([Path.Combine(Destination, "photo.bin")], arrived);
        Assert.Empty(Directory.GetFiles(Partial));
        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, 0), replies[0]);
        Assert.Contains(replies, r => r.Status == (byte)XferCode.Progress);
        Assert.Equal(new XferStatus(1, (byte)XferCode.Saved, (ulong)data.Length), replies[^1]);
    }

    [Fact]
    public void ACopyToAnotherVolumeThatFailsLeavesNoNameAndKeepsThePart()
    {
        var data = RandomNumberGenerator.GetBytes(2000);
        receiver.Dispose();
        receiver = NewReceiver(
            rename: OtherVolume,
            copy: (_, to) =>
            {
                File.WriteAllBytes(to, new byte[10]);
                throw new IOException("cut");
            });

        Assert.Equal(XferCode.WriteFailed, Send(Source("big.bin", data)));

        Assert.Empty(Directory.GetFiles(Destination));
        Assert.Equal(data, File.ReadAllBytes(Assert.Single(Directory.GetFiles(Partial))));
    }

    [Fact]
    public void ACopyToAnotherVolumeNeverOverwritesAndRemovesThePart()
    {
        var data = RandomNumberGenerator.GetBytes(2000);
        Directory.CreateDirectory(Destination);
        File.WriteAllText(Path.Combine(Destination, "big.bin"), "mine");
        var saving = 0;
        receiver.Dispose();
        receiver = NewReceiver(rename: OtherVolume, savingStarted: () => saving = arrived.Count == 0 ? 1 : -1);

        Assert.Equal(XferCode.Saved, Send(Source("big.bin", data)));

        Assert.Equal(1, saving);
        Assert.Equal("mine", File.ReadAllText(Path.Combine(Destination, "big.bin")));
        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "big (1).bin")));
        Assert.Equal(2, Directory.GetFiles(Destination).Length);
        Assert.Empty(Directory.GetFiles(Partial));
    }

    [Fact]
    public void AnAnswerLostWithASocketIsSaidAgainToTheSenderThatAsks()
    {
        var data = RandomNumberGenerator.GetBytes(2000);
        Assert.Equal(XferCode.Saved, Send(Source("lost.bin", data)));
        var saved = replies[^1];
        replies.Clear();

        Assert.True(receiver.Take(new XferChunk(saved.Id, ulong.MaxValue, new byte[1])));

        Assert.Equal([saved], replies);
        Assert.False(receiver.Take(new XferChunk(saved.Id, 0, new byte[1])));
    }

    [Fact]
    public void ARenameNeverReplacesAFile()
    {
        var from = Source("from.txt", [1]);
        var to = Source("to.txt", [2]);

        Assert.Throws<IOException>(() => PartMove.Rename(from, to));

        Assert.Equal([2], File.ReadAllBytes(to));
        Assert.True(File.Exists(from));
    }

    [Fact]
    public void OnlyOurOwnStaleCopiesAreCleared()
    {
        // A destination of its own: the copies are cleared once per destination per app start.
        var destination = Path.Combine(dir, "left-over");
        Directory.CreateDirectory(Path.Combine(destination, "folder"));
        var stale = Path.Combine(destination, "folder", "a" + PartMove.TemporaryExtension);
        var fresh = Path.Combine(destination, "b" + PartMove.TemporaryExtension);
        var theirs = Path.Combine(destination, "c.part");
        foreach (var path in new[] { stale, fresh, theirs })
        {
            File.WriteAllText(path, "x");
        }

        var old = DateTime.UtcNow - TransferLimits.PartialKept - TimeSpan.FromHours(1);
        File.SetLastWriteTimeUtc(stale, old);
        File.SetLastWriteTimeUtc(theirs, old);
        var work = new List<Action>();
        TransferReceiver Start() => new(destination, Partial, replies.Add, background: work.Add);

        using var first = Start();
        Assert.True(File.Exists(stale));
        Assert.Single(work)();

        Assert.False(File.Exists(stale));
        Assert.True(File.Exists(fresh));
        Assert.True(File.Exists(theirs));

        using var second = Start();
        Assert.Single(work);
    }

    // The part is "on another volume" than the destination; the copy's own rename beside it is the real one.
    private bool OtherVolume(string from, string to) =>
        !from.StartsWith(Partial, StringComparison.Ordinal) && PartMove.Rename(from, to);

    [Fact]
    public void AnEmptyFileArrives()
    {
        Assert.Equal(XferCode.Saved, Send(Source("empty.txt", [])));
        Assert.Empty(File.ReadAllBytes(Path.Combine(Destination, "empty.txt")));
    }

    [Fact]
    public void ACutAtAChunkBoundaryResumesWhereTheReceiverStopped()
    {
        var data = RandomNumberGenerator.GetBytes(2000);
        var path = Source("cut.bin", data);
        var chunks = 0;
        wire = frame => frame is XferChunk && ++chunks == 4 ? throw new IOException("cut") : frame;

        Assert.Equal(XferCode.SessionEnded, Send(path));
        Assert.False(sender.Unanswered);
        receiver.Dispose();
        var held = 3 * FrameCodec.MaxXferChunkBytes;
        Assert.Equal(held, new FileInfo(Path.Combine(Partial, "cut.bin.2000.part")).Length);
        Assert.False(File.Exists(Path.Combine(Destination, "cut.bin")));

        wire = frame => frame;
        replies.Clear();
        receiver = NewReceiver();
        Assert.Equal(XferCode.Saved, Send(path));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, (ulong)held), replies[0]);
        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "cut.bin")));
    }

    [Fact]
    public void APartHeldMidChunkResumesFromItsLength()
    {
        var data = RandomNumberGenerator.GetBytes(1000);
        var path = Source("mid.bin", data);
        Directory.CreateDirectory(Partial);
        File.WriteAllBytes(Path.Combine(Partial, "mid.bin.1000.part"), data[..100]);

        Assert.Equal(XferCode.Saved, Send(path));

        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, 100), replies[0]);
        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "mid.bin")));
    }

    [Fact]
    public void APartLongerThanTheFileIsStartedOver()
    {
        var data = RandomNumberGenerator.GetBytes(500);
        var path = Source("long.bin", data);
        Directory.CreateDirectory(Partial);
        File.WriteAllBytes(Path.Combine(Partial, "long.bin.500.part"), new byte[900]);

        Assert.Equal(XferCode.Saved, Send(path));
        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, 0), replies[0]);
        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "long.bin")));
    }

    [Fact]
    public void AWrongHashSavesNothingAndDeletesThePart()
    {
        var path = Source("bad.bin", RandomNumberGenerator.GetBytes(1000));
        var first = true;
        wire = frame =>
        {
            if (frame is XferChunk chunk && first)
            {
                first = false;
                var damaged = chunk.Data.ToArray();
                damaged[0] ^= 0xFF;
                return chunk with { Data = damaged };
            }

            return frame;
        };

        Assert.Equal(XferCode.BadHash, Send(path));

        Assert.False(Directory.Exists(Destination) && Directory.GetFiles(Destination).Length > 0);
        Assert.Empty(Directory.GetFiles(Partial));
        Assert.Empty(arrived);
    }

    [Fact]
    public void AGapInOffsetsIsAnsweredWithTheBytesHeld()
    {
        receiver.Take(new XferBegin(1, 1000, "gap.bin"));
        receiver.Take(new XferChunk(1, 0, new byte[100]));
        replies.Clear();

        Assert.True(receiver.Take(new XferChunk(1, 150, new byte[10])));
        Assert.True(receiver.Take(new XferChunk(1, 50, new byte[10])));

        Assert.Equal([new XferStatus(1, (byte)XferCode.Progress, 100), new XferStatus(1, (byte)XferCode.Progress, 100)], replies);
        Assert.True(receiver.Busy);
    }

    [Fact]
    public void DataPastTheSizeRejectsAndDropsThePart()
    {
        receiver.Take(new XferBegin(1, 100, "over.bin"));
        replies.Clear();

        Assert.True(receiver.Take(new XferChunk(1, 0, new byte[101])));

        Assert.Equal([new XferStatus(1, (byte)XferCode.Rejected, 0)], replies);
        Assert.False(receiver.Busy);
        Assert.Empty(Directory.GetFiles(Partial));
    }

    [Fact]
    public void ASecondBeginWhileOneIsActiveIsBusyAndLeavesTheFirstAlone()
    {
        receiver.Take(new XferBegin(1, 100, "one.bin"));
        replies.Clear();

        Assert.True(receiver.Take(new XferBegin(2, 100, "two.bin")));

        Assert.Equal([new XferStatus(2, (byte)XferCode.Busy, 0)], replies);
        Assert.True(receiver.Take(new XferChunk(1, 0, new byte[10])));
        Assert.False(receiver.Take(new XferChunk(2, 0, new byte[10])));
    }

    [Fact]
    public void TheReceiverCancellingStopsTheSender()
    {
        var path = Source("rc.bin", RandomNumberGenerator.GetBytes(3000));
        var chunks = 0;
        wire = frame =>
        {
            if (frame is XferChunk && ++chunks == 3)
            {
                Assert.True(receiver.Cancel());
            }

            return frame;
        };

        Assert.Equal(XferCode.Stopped, Send(path));
        Assert.Equal([(byte)1], stops);
        Assert.False(receiver.Busy);
        Assert.Empty(Directory.GetFiles(Partial));
    }

    [Fact]
    public void AnOlderSenderHearsOnlyCancelled()
    {
        tellsStop = false;
        wire = frame =>
        {
            if (frame is XferChunk)
            {
                receiver.Cancel();
            }

            return frame;
        };

        Assert.Equal(XferCode.Cancelled, Send(Source("old.bin", new byte[3000])));
        Assert.Empty(stops);
    }

    [Theory]
    [InlineData(true, true, (int)XferCode.Stopped)]
    [InlineData(true, false, (int)XferCode.Cancelled)]
    [InlineData(false, true, (int)XferCode.Cancelled)]
    public void AStopIsSaidJustBeforeItsCancelledOnlyByTheOwnerToAPeerThatUnderstands(bool byOwner, bool understood, int reported)
    {
        tellsStop = understood;
        var path = Source("stop.bin", RandomNumberGenerator.GetBytes(3000));
        using var cancel = CancellationTokenSource.CreateLinkedTokenSource(TestContext.Current.CancellationToken);
        var sent = new List<Frame>();
        wire = frame =>
        {
            sent.Add(frame);
            if (frame is XferChunk && !cancel.IsCancellationRequested)
            {
                if (byOwner)
                {
                    sender.StopByOwner();
                }

                cancel.Cancel();
            }

            return frame;
        };

        Assert.Equal(XferCode.Cancelled, sender.Send(path, 1, cancel: cancel.Token));

        Assert.Equal([("stop.bin", (XferCode)reported)], failed);
        var at = sent.FindIndex(f => f is Text { Kind: (byte)TextKind.XferStop });
        Assert.Equal(byOwner && understood, at >= 0);
        if (at >= 0)
        {
            Assert.IsType<XferStatus>(sent[at + 1]);
        }
    }

    [Fact]
    public void AStopForAnotherTransferIsRefused()
    {
        Assert.False(receiver.TakeStop(1));
        receiver.Take(new XferBegin(1, 100, "s.bin"));
        Assert.False(receiver.TakeStop(2));
        Assert.True(receiver.TakeStop(1));
    }

    [Fact]
    public void AStopIsNotRememberedForTheNextTransfer()
    {
        receiver.Take(new XferBegin(1, 100, "a.bin"));
        receiver.TakeStop(1);
        receiver.Take(new XferStatus(1, (byte)XferCode.Cancelled, 0));
        receiver.Take(new XferBegin(1, 100, "b.bin"));
        receiver.Take(new XferStatus(1, (byte)XferCode.Cancelled, 0));

        Assert.Equal([("a.bin", XferCode.Stopped), ("b.bin", XferCode.Cancelled)], failed);
        Assert.False(sender.TakeStop(1));
    }

    [Theory]
    [InlineData("1", true)]
    [InlineData("255", true)]
    [InlineData("", false)]
    [InlineData("0", false)]
    [InlineData("256", false)]
    [InlineData("+1", false)]
    [InlineData(" 1", false)]
    [InlineData("a", false)]
    public void OnlyATransferIdIsReadFromAStop(string value, bool read) => Assert.Equal(read, TransferLimits.TryParseStop(value, out _));

    [Fact]
    public void AHeldSendSaysItIsHeld()
    {
        var path = Source("held.bin", RandomNumberGenerator.GetBytes(3000));
        using var cancel = CancellationTokenSource.CreateLinkedTokenSource(TestContext.Current.CancellationToken);
        var held = false;
        wire = frame =>
        {
            if (frame is XferChunk && !held)
            {
                sender.Pause();
                held = sender.Held;
                cancel.Cancel();
            }

            return frame;
        };

        sender.Send(path, 1, cancel: cancel.Token);

        Assert.True(held);
        Assert.False(sender.Held);
    }

    [Fact]
    public void ASendWaitingForTheSaveSaysItIsHeld()
    {
        var path = Source("saved.bin", RandomNumberGenerator.GetBytes(3000));
        var held = false;
        wire = frame =>
        {
            held |= frame is XferEnd && sender.Held;
            return frame;
        };

        Send(path);

        Assert.True(held);
        Assert.False(sender.Held);
    }

    [Fact]
    public void TheSenderCancellingStopsTheReceiver()
    {
        var path = Source("sc.bin", RandomNumberGenerator.GetBytes(3000));
        using var cancel = CancellationTokenSource.CreateLinkedTokenSource(TestContext.Current.CancellationToken);
        var chunks = 0;
        wire = frame =>
        {
            if (frame is XferChunk && ++chunks == 3)
            {
                cancel.Cancel();
            }

            return frame;
        };

        Assert.Equal(XferCode.Cancelled, sender.Send(path, 1, cancel: cancel.Token));

        Assert.False(receiver.Busy);
        Assert.Empty(Directory.GetFiles(Partial));
        Assert.False(File.Exists(Path.Combine(Destination, "sc.bin")));
    }

    [Fact]
    public void AFileOverTwoGiBIsRejected()
    {
        Assert.True(receiver.Take(new XferBegin(1, 3UL << 30, "big.bin")));
        Assert.Equal([new XferStatus(1, (byte)XferCode.Rejected, 0)], replies);
        Assert.False(receiver.Busy);
    }

    [Fact]
    public void TooLittleFreeSpaceRejectsAndTheMarginCounts()
    {
        receiver.Dispose();
        receiver = NewReceiver(_ => 10 + TransferLimits.FreeSpaceMargin - 1);
        receiver.Take(new XferBegin(1, 10, "full.bin"));
        Assert.Equal([new XferStatus(1, (byte)XferCode.Rejected, 0)], replies);

        replies.Clear();
        receiver = NewReceiver(_ => 10 + TransferLimits.FreeSpaceMargin);
        receiver.Take(new XferBegin(1, 10, "full.bin"));
        Assert.Equal([new XferStatus(1, (byte)XferCode.Ready, 0)], replies);
    }

    [Fact]
    public void ARoomyDestinationDoesNotSaveAFileWhosePartialVolumeIsFull()
    {
        receiver.Dispose();
        receiver = NewReceiver(folder => folder == Partial ? 10 : Plenty);
        receiver.Take(new XferBegin(1, 10, "split.bin"));
        Assert.Equal([new XferStatus(1, (byte)XferCode.Rejected, 0)], replies);
    }

    [Fact]
    public void FreeSpaceThatCannotBeReadRefusesTheFileAndTheSessionGoesOn()
    {
        receiver.Dispose();
        receiver = NewReceiver(_ => throw new ArgumentException("UNC"));
        Assert.True(receiver.Take(new XferBegin(1, 10, "share.bin")));
        Assert.Equal([new XferStatus(1, (byte)XferCode.Rejected, 0)], replies);
        Assert.False(receiver.Busy);

        replies.Clear();
        receiver = NewReceiver(_ => -1);
        receiver.Take(new XferBegin(2, 0, "unknown.bin"));
        Assert.Equal([new XferStatus(2, (byte)XferCode.Rejected, 0)], replies);
    }

    [Fact]
    public void TheVolumeThatHoldsTheFolderIsTheOneMeasured()
    {
        var s = Path.DirectorySeparatorChar;
        var root = Path.GetPathRoot(Path.GetFullPath(dir))!;
        var home = root + "home";
        var mounts = new List<(string Root, Func<long> Free)> { (root, () => 1), (home, () => 2) };
        Assert.Equal(2, TransferReceiver.FreeSpaceFor(home + s + "u" + s + "Downloads", mounts));
        Assert.Equal(2, TransferReceiver.FreeSpaceFor(home, mounts));
        Assert.Equal(1, TransferReceiver.FreeSpaceFor(home + "work", mounts));
        Assert.Equal(1, TransferReceiver.FreeSpaceFor(root + "srv", mounts));
        Assert.Equal(-1, TransferReceiver.FreeSpaceFor(root + "srv", []));
    }

    [Fact]
    public void AStaleMountThatThrowsWhenReadDoesNotRefuseAFolderOnAnother()
    {
        var root = Path.GetPathRoot(Path.GetFullPath(dir))!;
        var stale = root + "stale";
        var mounts = new List<(string Root, Func<long> Free)>
        {
            (stale, () => throw new IOException("stale FUSE mount")),
            (root, () => 7),
        };

        Assert.Equal(7, TransferReceiver.FreeSpaceFor(root + "srv", mounts));
    }

    [Theory]
    [InlineData("CON.txt")]
    [InlineData("..")]
    [InlineData("")]
    public void AnUnusableNameIsRejected(string name)
    {
        Assert.True(receiver.Take(new XferBegin(1, 10, name)));
        Assert.Equal([new XferStatus(1, (byte)XferCode.Rejected, 0)], replies);
        Assert.False(receiver.Busy);
    }

    [Fact]
    public void ASecondFileOfTheSameNameIsNumberedNeverOverwritten()
    {
        var first = RandomNumberGenerator.GetBytes(400);
        var second = RandomNumberGenerator.GetBytes(450);

        Assert.Equal(XferCode.Saved, Send(Source("same.bin", first)));
        Assert.Equal(XferCode.Saved, Send(Source("same.bin", second)));

        Assert.Equal(first, File.ReadAllBytes(Path.Combine(Destination, "same.bin")));
        Assert.Equal(second, File.ReadAllBytes(Path.Combine(Destination, "same (1).bin")));
    }

    [Fact]
    public void PartsOlderThanSevenDaysAreDeletedWhenTheReceiverIsMade()
    {
        Directory.CreateDirectory(Partial);
        var old = Path.Combine(Partial, "old.5.part");
        var recent = Path.Combine(Partial, "recent.5.part");
        File.WriteAllBytes(old, new byte[5]);
        File.WriteAllBytes(recent, new byte[5]);
        File.SetLastWriteTimeUtc(old, DateTime.UtcNow.AddDays(-8));
        File.SetLastWriteTimeUtc(recent, DateTime.UtcNow.AddDays(-6));

        receiver.Dispose();
        receiver = NewReceiver();

        Assert.False(File.Exists(old));
        Assert.True(File.Exists(recent));
    }

    [Fact]
    public void ALinkLostAfterEveryByteLeavesOnlyTheAnswerUnknownAndTheNextSendFinishesIt()
    {
        var data = RandomNumberGenerator.GetBytes(2000);
        var path = Source("end.bin", data);
        wire = frame => frame is XferEnd ? throw new IOException("cut") : frame;

        Assert.Equal(XferCode.SessionEnded, Send(path));
        Assert.True(sender.Unanswered);

        // The link went, so its receiver did too: the part is all that is left.
        receiver.Dispose();
        receiver = NewReceiver();
        tellsStop = false;
        Assert.Equal(XferCode.SessionEnded, Send(path));
        Assert.False(sender.Unanswered);

        receiver.Dispose();
        receiver = NewReceiver();
        wire = frame => frame;
        Assert.Equal(XferCode.Saved, Send(path));
        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "end.bin")));
    }

    [Fact]
    public void NoAnswerIsATimeoutAndAnEndedSessionStopsTheSend()
    {
        var path = Source("quiet.bin", RandomNumberGenerator.GetBytes(100));
        wire = _ => null;
        Assert.Equal(XferCode.TimedOut, Send(path));

        ended.Cancel();
        Assert.Equal(XferCode.SessionEnded, Send(path));
    }

    [Fact]
    public void TheFileIsMarkedWhileStillAPartBeforeItEntersTheDestination()
    {
        receiver.Dispose();
        var seen = new List<(string Path, bool InPartial, bool InDestination)>();
        receiver = new TransferReceiver(
            Destination,
            Partial,
            status =>
            {
                replies.Add(status);
                sender.Take(status);
            },
            arrived.Add,
            _ => Plenty,
            () => clockAt,
            part => seen.Add((part, File.Exists(part), File.Exists(Path.Combine(Destination, "mark.bin")))));

        Assert.Equal(XferCode.Saved, Send(Source("mark.bin", [1, 2, 3])));

        Assert.Equal([(Path.Combine(Partial, "mark.bin.3.part"), true, false)], seen);
        Assert.True(File.Exists(Path.Combine(Destination, "mark.bin")));
    }

    [Fact]
    public void ALostChunkIsResentFromWhatTheReceiverHolds()
    {
        var data = RandomNumberGenerator.GetBytes(8 * FrameCodec.MaxXferChunkBytes);
        var path = Source("lost.bin", data);
        var chunks = 0;
        wire = frame => frame is XferChunk && ++chunks == 3 ? null : frame;

        Assert.Equal(XferCode.Saved, Send(path));

        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "lost.bin")));
    }

    [Fact]
    public void ALostLastChunkIsResentAfterEnd()
    {
        var data = RandomNumberGenerator.GetBytes(3 * FrameCodec.MaxXferChunkBytes);
        var path = Source("tail.bin", data);
        var chunks = 0;
        wire = frame => frame is XferChunk && ++chunks == 3 ? null : frame;

        Assert.Equal(XferCode.Saved, Send(path));

        Assert.Equal(data, File.ReadAllBytes(Path.Combine(Destination, "tail.bin")));
    }

    [Fact]
    public void ATimeoutTellsTheReceiverCancelled()
    {
        var sent = new List<Frame>();
        wire = frame =>
        {
            sent.Add(frame);
            return null;
        };

        Assert.Equal(XferCode.TimedOut, Send(Source("quiet2.bin", new byte[10])));

        Assert.Contains(sent, f => f is XferStatus { Status: (byte)XferCode.Cancelled });
        Assert.DoesNotContain(sent, f => f is Text);
    }

    [Fact]
    public void ATransferWithNoChunkFor30SecondsIsDroppedAndItsPartKept()
    {
        receiver.Take(new XferBegin(1, 100, "idle.bin"));
        receiver.Take(new XferChunk(1, 0, new byte[10]));
        replies.Clear();

        clockAt += TransferLimits.IdleDrop - TimeSpan.FromSeconds(1);
        receiver.Take(new XferBegin(2, 100, "next.bin"));
        Assert.Equal([new XferStatus(2, (byte)XferCode.Busy, 0)], replies);

        replies.Clear();
        clockAt += TimeSpan.FromSeconds(2);
        Assert.False(receiver.Busy);
        Assert.Equal([new XferStatus(1, (byte)XferCode.Cancelled, 0)], replies);
        replies.Clear();
        receiver.Take(new XferBegin(2, 100, "next.bin"));
        Assert.Equal([new XferStatus(2, (byte)XferCode.Ready, 0)], replies);
        Assert.True(File.Exists(Path.Combine(Partial, "idle.bin.100.part")));
    }

    [Fact]
    public void AChunkLostMidTransferIsResentBeforeEndIsSent()
    {
        var path = Source("lost.bin", RandomNumberGenerator.GetBytes(FrameCodec.MaxXferChunkBytes * 6));
        var lostAt = (ulong)FrameCodec.MaxXferChunkBytes;
        var seen = new List<Frame>();
        var dropped = false;
        wire = frame =>
        {
            seen.Add(frame);
            if (!dropped && frame is XferChunk { Offset: var at } && at == lostAt)
            {
                dropped = true;
                return null;
            }

            return frame;
        };

        Assert.Equal(XferCode.Saved, Send(path));

        var firstEnd = seen.FindIndex(f => f is XferEnd);
        Assert.Equal(2, seen.Take(firstEnd).OfType<XferChunk>().Count(c => c.Offset == lostAt));
    }

    [Fact]
    public void StaleProgressAfterARewindDoesNotRewindAgain()
    {
        var path = Source("stale.bin", RandomNumberGenerator.GetBytes(FrameCodec.MaxXferChunkBytes * 6));
        var lostAt = (ulong)FrameCodec.MaxXferChunkBytes;
        var stale = new XferStatus(1, (byte)XferCode.Progress, lostAt);
        var atLostOffset = 0;
        wire = frame =>
        {
            if (frame is XferChunk { Offset: var at } && at == lostAt)
            {
                atLostOffset++;
                if (atLostOffset == 1)
                {
                    return null;
                }

                if (atLostOffset == 2)
                {
                    Assert.True(sender.Take(stale));
                    Assert.True(sender.Take(stale));
                }
            }

            return frame;
        };

        Assert.Equal(XferCode.Saved, Send(path));

        Assert.Equal(2, atLostOffset);
    }

    [Fact]
    public void AStatusItDoesNotKnowOrAnotherIdIsNotTaken()
    {
        Assert.False(sender.Take(new XferStatus(1, (byte)XferCode.Ready, 0)));
        Assert.False(receiver.Take(new XferStatus(1, (byte)XferCode.Cancelled, 0)));
        Assert.False(receiver.Take(new XferChunk(9, 0, new byte[1])));
        Assert.False(receiver.Take(new XferEnd(9, new byte[SHA256.HashSizeInBytes])));
    }

    [Fact]
    public void TheSenderReportsRisingOffsetsEndingAtTheSize()
    {
        var size = 1024 * 1024;
        var path = Source("prog.bin", RandomNumberGenerator.GetBytes(size));
        var seen = new List<ulong>();

        Assert.Equal(XferCode.Saved, sender.Send(path, 1, seen.Add, cancel: TestContext.Current.CancellationToken));

        Assert.NotEmpty(seen);
        Assert.Equal(seen.Order(), seen);
        Assert.Equal((ulong)size, seen[^1]);
    }

    [Fact]
    public void TheReceiverReportsProgressAndNoFailureOnACleanSave()
    {
        var size = 300 * 1024;

        Assert.Equal(XferCode.Saved, Send(Source("p.bin", RandomNumberGenerator.GetBytes(size))));

        Assert.Equal(progressed.Select(h => h.Held).Order(), progressed.Select(h => h.Held));
        Assert.Equal(((ulong)size, (ulong)size), (progressed[^1].Held, progressed[^1].Size));
        Assert.All(progressed, h => Assert.Equal("p.bin", h.Name));
        Assert.Empty(failed);
    }

    [Fact]
    public void AWrongHashIsReportedOnceAsBadHash()
    {
        var first = true;
        wire = frame =>
        {
            if (frame is XferChunk chunk && first)
            {
                first = false;
                var damaged = chunk.Data.ToArray();
                damaged[0] ^= 0xFF;
                return chunk with { Data = damaged };
            }

            return frame;
        };

        Assert.Equal(XferCode.BadHash, Send(Source("bh.bin", RandomNumberGenerator.GetBytes(1000))));

        Assert.Equal([("bh.bin", XferCode.BadHash)], failed);
    }

    [Fact]
    public void ARefusedBeginIsReportedAsRejected()
    {
        receiver.Take(new XferBegin(1, 3UL << 30, "big.bin"));

        Assert.Equal([("big.bin", XferCode.Rejected)], failed);
    }

    [Fact]
    public void AnUnusableNameIsReportedByTheStandInNeverTheRawName()
    {
        receiver.Take(new XferBegin(1, 10, "CON.txt"));

        Assert.Equal([(TransferReceiver.UnnamedFile, XferCode.Rejected)], failed);
    }

    [Fact]
    public void AnIdleDropIsReportedAsTimedOut()
    {
        receiver.Take(new XferBegin(1, 100, "idle.bin"));
        receiver.Take(new XferChunk(1, 0, new byte[10]));

        clockAt += TransferLimits.IdleDrop + TimeSpan.FromSeconds(1);

        Assert.False(receiver.Busy);
        Assert.Equal([("idle.bin", XferCode.TimedOut)], failed);
    }

    [Fact]
    public void ASessionEndingMidFileIsReportedOnceAsSessionEnded()
    {
        receiver.Take(new XferBegin(1, 100, "open.bin"));
        receiver.Take(new XferChunk(1, 0, new byte[10]));

        receiver.Dispose();
        receiver.Dispose();

        Assert.Equal([("open.bin", XferCode.SessionEnded)], failed);
        Assert.True(File.Exists(Path.Combine(Partial, "open.bin.100.part")));
    }

    [Fact]
    public void ASessionEndingWithNoFileOpenReportsNothing()
    {
        receiver.Dispose();

        Assert.Empty(failed);
    }

    [Fact]
    public void CancelIsReportedAsCancelled()
    {
        receiver.Take(new XferBegin(1, 100, "c.bin"));

        Assert.True(receiver.Cancel());

        Assert.Equal([("c.bin", XferCode.Cancelled)], failed);
    }

    [Fact]
    public void ABigPartIsReadOffTheReadThreadWithTheSenderHeld()
    {
        var work = new List<Action>();
        using var slow = SlowReceiver(work);

        slow.Take(new XferBegin(1, 1000, "big.bin"));

        Assert.Equal([new XferStatus(1, (byte)XferCode.Paused, 100)], replies);
        Assert.True(slow.Held);
        work.ForEach(run => run());
        Assert.False(slow.Held);
        Assert.Equal(
            [new XferStatus(1, (byte)XferCode.Resume, 100), new XferStatus(1, (byte)XferCode.Ready, 100)],
            replies.Skip(1));
    }

    [Fact]
    public void ACancelWhileThePartIsReadEndsIt()
    {
        var work = new List<Action>();
        using var slow = SlowReceiver(work);
        slow.Take(new XferBegin(1, 1000, "big.bin"));

        slow.Take(new XferStatus(1, (byte)XferCode.Cancelled, 0));
        work.ForEach(run => run());

        Assert.Single(replies);
        Assert.False(slow.Busy);
    }

    [Fact]
    public void AChunkWhileThePartIsReadIsNotTaken()
    {
        var work = new List<Action>();
        using var slow = SlowReceiver(work);
        slow.Take(new XferBegin(1, 1000, "big.bin"));

        slow.Take(new XferChunk(1, 100, new byte[10]));
        work.ForEach(run => run());

        Assert.Equal(new XferStatus(1, (byte)XferCode.Ready, 100), replies[^1]);
        Assert.Equal(3, replies.Count);
    }

    [Fact]
    public void AFailureWhilePreparingEndsTheTransfer()
    {
        var work = new List<Action>();
        using var slow = SlowReceiver(work, status =>
        {
            replies.Add(status);
            if (status.Status == (byte)XferCode.Resume)
            {
                throw new InvalidOperationException();
            }
        });
        slow.Take(new XferBegin(1, 1000, "big.bin"));

        work.ForEach(run => run());

        Assert.Equal(new XferStatus(1, (byte)XferCode.WriteFailed, 0), replies[^1]);
        Assert.False(slow.Held);
        Assert.False(slow.Busy);
    }

    [Fact]
    public void ABigFileIsSavedOffTheReadThreadAndNothingStopsItThere()
    {
        var work = new List<Action>();
        using var slow = SlowReceiver(work);
        slow.Take(new XferBegin(1, 1000, "big.bin"));
        work[0]();
        var rest = RandomNumberGenerator.GetBytes(900);
        slow.Take(new XferChunk(1, 100, rest));
        replies.Clear();

        slow.Take(new XferEnd(1, SHA256.HashData([.. new byte[100], .. rest])));

        Assert.True(slow.Held);
        Assert.True(slow.Busy);
        Assert.False(slow.Cancel());
        Assert.False(slow.Pause());
        slow.Take(new XferBegin(2, 1000, "big.bin"));
        slow.Dispose();
        Assert.Equal([new XferStatus(2, (byte)XferCode.Busy, 0)], replies);

        work[1]();

        Assert.Equal(new XferStatus(1, (byte)XferCode.Saved, 1000), replies[^1]);
        Assert.False(slow.Busy);
        Assert.Equal(1000, new FileInfo(Path.Combine(Destination, "big.bin")).Length);
    }

    [Theory]
    [InlineData(false, false)]
    [InlineData(true, false)]
    [InlineData(true, true)]
    public void ACancelDuringTheSaveKeepsTheFileAndTheNextBeginWaitsForItsEnd(bool begin, bool linkEnds)
    {
        var work = new List<Action>();
        using var slow = SlowReceiver(work);
        slow.Take(new XferBegin(1, 1000, "big.bin"));
        work[0]();
        var rest = RandomNumberGenerator.GetBytes(900);
        slow.Take(new XferChunk(1, 100, rest));
        slow.Take(new XferEnd(1, SHA256.HashData([.. new byte[100], .. rest])));
        replies.Clear();

        slow.Take(new XferStatus(1, (byte)XferCode.Cancelled, 0));
        if (begin)
        {
            slow.Take(new XferBegin(2, 10, "next.bin"));
            Assert.Equal([new XferStatus(2, (byte)XferCode.Paused, 0)], replies);
        }

        if (linkEnds)
        {
            slow.Dispose();
        }

        replies.Clear();
        work[1]();

        Assert.True(File.Exists(Path.Combine(Destination, "big.bin")));
        var saved = new XferStatus(1, (byte)XferCode.Saved, 1000);
        XferStatus[] expected = begin && !linkEnds
            ? [saved, new XferStatus(2, (byte)XferCode.Resume, 0), new XferStatus(2, (byte)XferCode.Ready, 0)]
            : [saved];
        Assert.Equal(expected, replies);
        if (begin && !linkEnds)
        {
            var next = RandomNumberGenerator.GetBytes(10);
            slow.Take(new XferChunk(2, 0, next));
            slow.Take(new XferEnd(2, SHA256.HashData(next)));
            foreach (var more in work.Skip(2).ToList())
            {
                more();
            }

            Assert.True(File.Exists(Path.Combine(Destination, "next.bin")));
        }
    }

    [Fact]
    public void ACancelOfTheHeldBeginDropsIt()
    {
        var work = new List<Action>();
        using var slow = SlowReceiver(work);
        slow.Take(new XferBegin(1, 1000, "big.bin"));
        work[0]();
        var rest = RandomNumberGenerator.GetBytes(900);
        slow.Take(new XferChunk(1, 100, rest));
        slow.Take(new XferEnd(1, SHA256.HashData([.. new byte[100], .. rest])));
        slow.Take(new XferStatus(1, (byte)XferCode.Cancelled, 0));
        slow.Take(new XferBegin(2, 10, "next.bin"));
        slow.Take(new XferStatus(2, (byte)XferCode.Cancelled, 0));
        replies.Clear();

        work[1]();

        Assert.Equal([new XferStatus(1, (byte)XferCode.Saved, 1000)], replies);
        Assert.False(slow.Busy);
    }

    // Every part counts as big, and its read waits in the list.
    private TransferReceiver SlowReceiver(List<Action> work, Action<XferStatus>? reply = null)
    {
        Directory.CreateDirectory(Partial);
        File.WriteAllBytes(Path.Combine(Partial, "big.bin.1000.part"), new byte[100]);
        return new TransferReceiver(Destination, Partial, reply ?? replies.Add, freeSpace: _ => Plenty, inlineHashBytes: 0, background: work.Add);
    }

    private TransferReceiver NewReceiver(
        Func<string, long>? freeSpace = null,
        Func<string, string, bool>? rename = null,
        Action<string, string>? copy = null,
        Action? savingStarted = null) =>
        new(
            Destination,
            Partial,
            status =>
            {
                replies.Add(status);
                sender.Take(status);
            },
            arrived.Add,
            freeSpace ?? (_ => Plenty),
            () => clockAt,
            progress: (name, held, size) => progressed.Add((name, held, size)),
            failed: (name, code) => failed.Add((name, code)),
            savingStarted: savingStarted,
            rename: rename,
            copy: copy,
            tellStop: id =>
            {
                if (tellsStop)
                {
                    stops.Add(id);
                    sender.TakeStop(id);
                }
            });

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
        switch (wire(sent))
        {
            case XferBegin f:
                receiver.Take(f);
                break;
            case XferChunk f:
                receiver.Take(f);
                break;
            case XferEnd f:
                receiver.Take(f);
                break;
            case XferStatus f:
                receiver.Take(f);
                break;
            case Text { Kind: (byte)TextKind.XferStop } f:
                Assert.True(TransferLimits.TryParseStop(f.Value, out var id));
                receiver.TakeStop(id);
                break;
            default:
                break;
        }
    }
}
