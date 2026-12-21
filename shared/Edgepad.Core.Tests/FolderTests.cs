using System.Globalization;
using System.Security.Cryptography;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Folders: the wire-path rules (held to the WIREPATH vectors of protocol/transfer-vectors.txt, every refused path among
/// them), the announcement, the walker that lists a folder to send, the queue that carries wire names, and the receiver
/// that builds the folder from a peer's untrusted names.
/// </summary>
public sealed class FolderTests : IDisposable
{
    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly CancellationTokenSource ended = new();
    private readonly List<XferStatus> replies = [];
    private readonly List<FolderAnnouncement> announced = [];
    private readonly TransferSender sender;
    private readonly TransferReceiver receiver;
    private bool foldersOn = true;

    public FolderTests()
    {
        sender = new TransferSender(Deliver, LinkKind.Network, () => 0, ended.Token, TimeSpan.FromMilliseconds(300), pause: _ => true);
        receiver = new TransferReceiver(
            Destination,
            Partial,
            status =>
            {
                replies.Add(status);
                sender.Take(status);
            },
            freeSpace: _ => long.MaxValue / 2,
            volumeFormat: _ => "NTFS",
            folders: () => foldersOn,
            folderAnnounced: announced.Add);
    }

    public static TheoryData<string> Vectors() =>
        [.. Fixtures.Lines("transfer-vectors.txt").Where(line => line.StartsWith("WIREPATH ", StringComparison.Ordinal))];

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
    public void TheWirePathMatchesTheVector(string line)
    {
        var cut = line.IndexOf(" => ", StringComparison.Ordinal);
        var input = MacroWireTests.Field(line["WIREPATH ".Length..cut]);
        var expected = line[(cut + 4)..];

        Assert.Equal(expected == "<none>" ? null : MacroWireTests.Field(expected), WirePath.Clean(input));
    }

    [Fact]
    public void ANullWirePathIsRefused() => Assert.Null(WirePath.Clean(null));

    [Fact]
    public void AnAnnouncementRoundTrips()
    {
        Assert.True(FolderAnnouncement.TryParse("12/3456/Holiday photos", out var parsed));

        Assert.Equal(new FolderAnnouncement(12, 3456, "Holiday photos"), parsed);
        Assert.Equal("12/3456/Holiday photos", parsed.Format());
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    [InlineData("12/3456")]
    [InlineData("x/3456/Top")]
    [InlineData("-1/3456/Top")]
    [InlineData("+1/3456/Top")]
    [InlineData("1/ 2/Top")]
    [InlineData("99999999999/2/Top")]
    [InlineData("1/-2/Top")]
    [InlineData("1/2/")]
    [InlineData("1/2/Top/sub")]
    [InlineData("1/2/..")]
    [InlineData("1/2/CON")]
    [InlineData("1/2/a:b")]
    public void AMalformedAnnouncementIsRefused(string? text) => Assert.False(FolderAnnouncement.TryParse(text, out _));

    [Fact]
    public void TheWalkerListsFilesInOrdinalOrderUnderTheTopFolderAndSkipsEmptyFolders()
    {
        var root = Tree("Top", "b.txt", "a.txt", "sub/c.txt", "empty/");

        var plan = FolderWalker.Walk(root);

        Assert.Equal(["Top/a.txt", "Top/b.txt", "Top/sub/c.txt"], plan.Items.Select(i => i.WireName));
        Assert.Equal([Path.Combine(root, "a.txt"), Path.Combine(root, "b.txt"), Path.Combine(root, "sub", "c.txt")], plan.Items.Select(i => i.Path));
        Assert.Equal(3UL * 4, plan.Bytes);
        Assert.Equal(new FolderAnnouncement(3, 12, "Top"), plan.Items[0].Announce);
        Assert.All(plan.Items, item => Assert.Same(plan.Items[0].Announce, item.Announce));
        Assert.Equal(0, plan.Skipped);
        Assert.False(plan.TooMany);
    }

    [Fact]
    public void TheWalkerSendsAFolderUnderTheNameItIsGiven()
    {
        var plan = FolderWalker.Walk(Tree("Top", "a.txt"), nameTop: top => top + " (1)");

        Assert.Equal(["Top (1)/a.txt"], plan.Items.Select(i => i.WireName));
        Assert.Equal("Top (1)", plan.Items[0].Announce?.Name);
    }

    [Fact]
    public void TheWalkerCleansANameOnlyThisSystemAllowsInsteadOfLeavingItOut()
    {
        if (OperatingSystem.IsWindows())
        {
            Assert.Skip("Windows has no file name with a colon.");
        }

        var plan = FolderWalker.Walk(Tree("Top", "notes 10:30.txt", "a:b/c.txt"));

        Assert.Equal(["Top/a_b/c.txt", "Top/notes 10_30.txt"], plan.Items.Select(i => i.WireName));
        Assert.Equal(0, plan.Skipped);
    }

    [Fact]
    public void TheWalkerSkipsSymbolicLinks()
    {
        var root = Tree("Top", "real.txt", "sub/c.txt");
        try
        {
            File.CreateSymbolicLink(Path.Combine(root, "link.txt"), Path.Combine(root, "real.txt"));
            Directory.CreateSymbolicLink(Path.Combine(root, "linkdir"), Path.Combine(root, "sub"));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Assert.Skip("This machine does not let a test create symbolic links.");
        }

        Assert.Equal(["Top/real.txt", "Top/sub/c.txt"], FolderWalker.Walk(root).Items.Select(i => i.WireName));
    }

    [Fact]
    public void TheWalkerStopsAtTheFileLimitAndSendsNothing()
    {
        var root = Tree("Top", "a.txt", "b.txt", "c.txt");

        var plan = FolderWalker.Walk(root, maxFiles: 2);

        Assert.True(plan.TooMany);
        Assert.Empty(plan.Items);
        Assert.Equal(0UL, plan.Bytes);
        Assert.False(FolderWalker.Walk(root, maxFiles: 3).TooMany);
    }

    [Fact]
    public void TheWalkerSkipsAFolderTooDeepForTheWire()
    {
        var deep = string.Join('/', Enumerable.Range(0, WirePath.MaxSegments).Select(n => "d" + n.ToString(CultureInfo.InvariantCulture)));
        var root = Tree("Top", "a.txt", deep + "/x.txt");

        var plan = FolderWalker.Walk(root);

        Assert.Equal(["Top/a.txt"], plan.Items.Select(i => i.WireName));
        Assert.True(plan.Skipped > 0);
    }

    [Fact]
    public async Task TheQueueCarriesEachItemsWireNameAndKeepsItsOrder()
    {
        var names = new List<string>();
        var feed = new TransferFeed();
        var queue = new SendQueue(
            (_, _, _) => Task.FromResult<XferCode?>(XferCode.Saved),
            feed,
            _ => 4,
            sendItem: (item, _, _) =>
            {
                names.Add(item.WireName);
                return Task.FromResult<XferCode?>(item.WireName == "Top/b.txt" ? XferCode.Rejected : XferCode.Saved);
            });

        queue.Enqueue([new SendItem("x/a.txt", "Top/a.txt"), new SendItem("x/b.txt", "Top/b.txt"), new SendItem("x/c.txt", "Top/c.txt")]);
        await queue.Completion.WaitAsync(TimeSpan.FromSeconds(10), TestContext.Current.CancellationToken);

        Assert.Equal(["Top/a.txt", "Top/b.txt", "Top/c.txt"], names);
        Assert.Equal([new SendItem("x/b.txt", "Top/b.txt")], queue.FailedItems);
        Assert.Equal(["x/b.txt"], queue.FailedPaths);
    }

    [Fact]
    public void ASingleFileIsAnItemNamedForItself()
    {
        var path = Path.Combine("x", "y", "a.txt");

        Assert.Equal(new SendItem(path, "a.txt"), SendItem.Of(path));
    }

    [Fact]
    public void AFolderArrivesAsTheSenderNamedItWithItsSubFolders()
    {
        Assert.True(receiver.TakeFolder("2/8/Pics"));

        Assert.Equal(XferCode.Saved, Put("Pics/a.txt", "aaaa"));
        Assert.Equal(XferCode.Saved, Put("Pics/sub/deeper/b.txt", "bbbb"));

        Assert.Equal("aaaa", File.ReadAllText(Path.Combine(Destination, "Pics", "a.txt")));
        Assert.Equal("bbbb", File.ReadAllText(Path.Combine(Destination, "Pics", "sub", "deeper", "b.txt")));
        Assert.Equal([new FolderAnnouncement(2, 8, "Pics")], announced);
        Assert.Empty(Directory.GetFiles(Partial));
    }

    [Fact]
    public void AFileSentThroughTheSenderWithAWireNameArrivesInItsFolder()
    {
        var source = Path.Combine(dir, "src", "local.bin");
        Directory.CreateDirectory(Path.GetDirectoryName(source) ?? dir);
        File.WriteAllText(source, "payload");

        Assert.Equal(XferCode.Saved, sender.Send(source, 1, cancel: TestContext.Current.CancellationToken, wireName: "Top/sub/f.bin"));

        Assert.Equal("payload", File.ReadAllText(Path.Combine(Destination, "Top", "sub", "f.bin")));
    }

    [Fact]
    public void ASecondFolderOfTheSameNameGetsANewName()
    {
        receiver.TakeFolder("1/4/Pics");
        Put("Pics/a.txt", "aaaa");
        receiver.TakeFolder("1/4/Pics");
        Assert.Equal(XferCode.Saved, Put("Pics/a.txt", "bbbb"));

        Assert.Equal("aaaa", File.ReadAllText(Path.Combine(Destination, "Pics", "a.txt")));
        Assert.Equal("bbbb", File.ReadAllText(Path.Combine(Destination, "Pics (1)", "a.txt")));
    }

    [Fact]
    public void AFileTriedAgainIsNotCountedTwiceAgainstTheFolderLimit()
    {
        var limited = new TransferReceiver(
            Destination,
            Partial,
            replies.Add,
            freeSpace: _ => long.MaxValue / 2,
            volumeFormat: _ => "NTFS",
            folders: () => foldersOn,
            maxFolderFiles: 2);
        limited.TakeFolder("2/8/Pics");
        limited.Take(new XferBegin(1, 4, "Pics/a.txt"));
        limited.Cancel();

        foreach (var name in new[] { "Pics/a.txt", "Pics/b.txt" })
        {
            var data = System.Text.Encoding.UTF8.GetBytes("data");
            replies.Clear();
            limited.Take(new XferBegin(1, 4, name));
            limited.Take(new XferChunk(1, 0, data));
            limited.Take(new XferEnd(1, SHA256.HashData(data)));
            Assert.Equal((byte)XferCode.Saved, replies[^1].Status);
        }
    }

    [Fact]
    public void AFileTriedAgainAfterALaterFolderStillJoinsItsOwn()
    {
        receiver.TakeFolder("2/8/Pics");
        Put("Pics/a.txt", "aaaa");
        receiver.TakeFolder("20001/10/Big");
        receiver.TakeFolder("1/4/Docs");
        Put("Docs/c.txt", "cccc");

        Assert.Equal(XferCode.Saved, Put("Pics/b.txt", "bbbb"));
        Assert.Equal(XferCode.Rejected, Put("Big/a.txt", "aaaa"));

        Assert.Equal("bbbb", File.ReadAllText(Path.Combine(Destination, "Pics", "b.txt")));
        Assert.Equal(2, Directory.GetDirectories(Destination).Length);
    }

    [Fact]
    public void TwoFilesOfOneNameInDifferentFoldersBothArrive()
    {
        Assert.Equal(XferCode.Saved, Put("T/a/x.txt", "1111"));
        Assert.Equal(XferCode.Saved, Put("T/b/x.txt", "2222"));

        Assert.Equal("1111", File.ReadAllText(Path.Combine(Destination, "T", "a", "x.txt")));
        Assert.Equal("2222", File.ReadAllText(Path.Combine(Destination, "T", "b", "x.txt")));
    }

    [Theory]
    [InlineData("Top/../escape.txt")]
    [InlineData("../escape.txt")]
    [InlineData("/abs.txt")]
    [InlineData("Top//x.txt")]
    [InlineData("Top/./x.txt")]
    [InlineData("C:/x.txt")]
    [InlineData("Top/C:x.txt")]
    [InlineData("Top/a\\b/x.txt")]
    [InlineData("Top/CON")]
    [InlineData("Top/nul.txt")]
    [InlineData("Top/a\u0007b.txt")]
    [InlineData("a/b/c/d/e/f/g/h/i/j/k/l/m/n/o/p/q.txt")]
    public void AnUnsafeFolderPathIsRefusedAndNothingIsWritten(string name)
    {
        Assert.Equal(XferCode.Rejected, Put(name, "evil"));

        Assert.False(Directory.Exists(Destination) && Directory.EnumerateFileSystemEntries(Destination).Any());
        Assert.False(File.Exists(Path.Combine(dir, "escape.txt")));
        Assert.False(File.Exists(Path.Combine(dir, "Downloads", "escape.txt")));
    }

    [Fact]
    public void APathOver247BytesIsRefused() => Assert.Equal(XferCode.Rejected, Put(new string('a', 100) + "/" + new string('b', 100) + "/" + new string('c', 48), "x"));

    [Fact]
    public void WithoutFoldersInForceANameWithASlashIsCutToItsLastSegmentAsBefore()
    {
        foldersOn = false;

        Assert.False(receiver.TakeFolder("1/4/Pics"));
        Assert.Equal(XferCode.Saved, Put("Pics/a.txt", "aaaa"));

        Assert.Equal("aaaa", File.ReadAllText(Path.Combine(Destination, "a.txt")));
        Assert.Empty(announced);
    }

    [Theory]
    [InlineData("20001/10/Big")]
    [InlineData("1/9223372036854775807/Big")]
    public void AFolderAnnouncedOverACapHasItsFilesRefused(string announcement)
    {
        Assert.True(receiver.TakeFolder(announcement));

        Assert.Equal(XferCode.Rejected, Put("Big/a.txt", "aaaa"));
        Assert.Empty(announced);
        Assert.Equal(XferCode.Saved, Put("Other/a.txt", "aaaa"));
    }

    [Fact]
    public void AMalformedAnnouncementIsDropped()
    {
        Assert.False(receiver.TakeFolder("x/1/Top"));
        Assert.False(receiver.TakeFolder("1/2/../x"));
        Assert.Empty(announced);
    }

    private XferCode Put(string name, string text)
    {
        var data = System.Text.Encoding.UTF8.GetBytes(text);
        replies.Clear();
        receiver.Take(new XferBegin(1, (ulong)data.Length, name));
        if (replies.Count > 0 && replies[^1].Status == (byte)XferCode.Ready)
        {
            receiver.Take(new XferChunk(1, 0, data));
            receiver.Take(new XferEnd(1, SHA256.HashData(data)));
        }

        return (XferCode)replies[^1].Status;
    }

    private string Tree(string top, params string[] entries)
    {
        var root = Path.Combine(dir, "source", Guid.NewGuid().ToString("N"), top);
        Directory.CreateDirectory(root);
        foreach (var entry in entries)
        {
            var path = Path.Combine(root, entry);
            if (entry.EndsWith('/'))
            {
                Directory.CreateDirectory(path);
                continue;
            }

            Directory.CreateDirectory(Path.GetDirectoryName(path) ?? dir);
            File.WriteAllText(path, "four");
        }

        return root;
    }

    private void Deliver(Frame sent)
    {
        switch (sent)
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
        }
    }
}
