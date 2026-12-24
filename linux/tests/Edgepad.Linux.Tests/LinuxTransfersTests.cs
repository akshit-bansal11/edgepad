using Edgepad.Platform;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class LinuxTransfersTests
{
    private static readonly string[] AbsolutePaths = ["/tmp/a b.txt", "/tmp/c.txt"];

    [Fact]
    public void FilesLandInAnEdgepadFolder() =>
        Assert.Equal("Edgepad", Path.GetFileName(LinuxTransfers.Destination()));

    [Fact]
    public void ARestrictedFileIsOwnerReadWriteOnly()
    {
        if (OperatingSystem.IsWindows())
        {
            return;
        }

        var file = Path.GetTempFileName();
        try
        {
            File.SetUnixFileMode(file, UnixFileMode.UserRead | UnixFileMode.UserWrite | UnixFileMode.UserExecute | UnixFileMode.OtherRead | UnixFileMode.GroupRead);
            LinuxTransfers.Restrict(file);
            Assert.Equal(UnixFileMode.UserRead | UnixFileMode.UserWrite, File.GetUnixFileMode(file));
        }
        finally
        {
            File.Delete(file);
        }
    }

    [Theory]
    [InlineData(0, 0, true)]
    [InlineData(3, 1, true)]
    [InlineData(32, 0, false)]
    [InlineData(2, 2, false)]
    public void SocketsWaitingToIdentifyThemselvesShareTheUnauthenticatedCaps(int total, int fromAddress, bool allowed) =>
        Assert.Equal(allowed, SessionHost.CanAwait(total, fromAddress));

    [Fact]
    public void OnlyAbsolutePathsAreTakenFromTheSendSocket() =>
        Assert.Equal(AbsolutePaths, SendSocket.ParsePaths("/tmp/a b.txt\n\nrelative.txt\n /tmp/c.txt \n"));

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public void ASaveThatEndsAfterASendCameAndWentIsShownAsAReceive(bool dismissed)
    {
        var feed = new TransferFeed();
        using var batch = new ReceiveBatch(feed);
        batch.Progress("in.bin", 1, 1);
        batch.Saving();
        feed.BeginBatch(sending: true, 1);
        feed.StartFile("out.bin", 1);
        feed.FileDone("out.bin", null);
        feed.EndBatch();
        if (dismissed)
        {
            feed.Dismiss();
        }

        Assert.True(batch.Failed("in.bin", XferCode.WriteFailed));
        Assert.False(feed.View.Sending);
        Assert.Equal("in.bin", feed.View.Name);
        Assert.Single(feed.View.Failed);
    }

    [Fact]
    public void ASaveThatEndsDuringASendIsLeftToANotification()
    {
        var feed = new TransferFeed();
        using var batch = new ReceiveBatch(feed);
        batch.Progress("in.bin", 1, 1);
        feed.BeginBatch(sending: true, 1);

        Assert.False(batch.Arrived("in.bin"));
        Assert.True(feed.View.Sending);
    }
}
