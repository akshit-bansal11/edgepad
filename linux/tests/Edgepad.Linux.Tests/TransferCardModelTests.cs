using Edgepad.Platform;
using Edgepad.Transfer;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>What the Linux transfer card says, and how a receive batch reaches the feed it reads.</summary>
public sealed class TransferCardModelTests
{
    private static TransferView Running(bool sending, int index, int total, long speed = 0, bool paused = false) =>
        new(TransferPhase.Running, sending, index, total, "a.txt", 10, 100, speed, 0, [], 0, false, paused);

    [Fact]
    public void AClosedCardComesBackOnlyForAFailure()
    {
        var lost = new TransferFailed("a.txt", TransferFailure.LinkLost);
        Assert.True(TransferCardText.ShowsAfterClose(new TransferView(TransferPhase.Finished, true, 1, 1, "a.txt", 0, 0, 0, 0, [lost], 0, false)));
        Assert.False(TransferCardText.ShowsAfterClose(new TransferView(TransferPhase.Finished, true, 1, 1, "a.txt", 0, 0, 0, 1, [], 0, false)));
        Assert.False(TransferCardText.ShowsAfterClose(Running(true, 1, 1)));
    }

    [Fact]
    public void TheReaderHearsTheDirectionTheFileAndThePhone()
    {
        Assert.Equal("Sending a.txt to Pixel", TransferCardText.Read(Running(true, 1, 1), "Pixel"));
        Assert.Equal("Receiving a.txt from Pixel", TransferCardText.Read(Running(false, 1, 0), "Pixel"));
    }

    [Fact]
    public void TheStatusShowsTheCountOnlyForMoreThanOneFileAndTheSpeedOnlyOnceKnown()
    {
        Assert.Equal("a.txt", TransferCardText.Name(Running(true, 2, 5)));
        Assert.StartsWith("Sending \u00B7 ", TransferCardText.Status(Running(true, 1, 1)));
        Assert.StartsWith("Sending 2 of 5 \u00B7 ", TransferCardText.Status(Running(true, 2, 5)));
        Assert.EndsWith("/s", TransferCardText.Status(Running(true, 2, 5, speed: 2048)));
        Assert.DoesNotContain("/s", TransferCardText.Status(Running(true, 2, 5, speed: 2048), speed: false));
        Assert.StartsWith("Receiving 3 of 3 ", TransferCardText.Status(Running(false, 3, 0)));
        Assert.StartsWith("Paused \u00B7 ", TransferCardText.Status(Running(true, 2, 5, speed: 2048, paused: true)));
        Assert.Equal("Receiving", TransferCardText.Status(Running(false, 1, 0) with { Sent = 0 }));
    }

    [Fact]
    public void AFailureNamesTheReasonInTheDirectionsWords()
    {
        var failed = new TransferView(TransferPhase.Finished, true, 1, 1, "a.txt", 10, 100, 0, 0, [new TransferFailed("a.txt", TransferFailure.Refused)], 0, false);
        Assert.Equal("Not sent: the phone could not take it", TransferCardText.Result(failed));
        Assert.Equal("Not received: this laptop could not take it", TransferCardText.Result(failed with { Sending = false }));
    }

    [Fact]
    public void APartlyFailedBatchNamesTheFileThatFailed()
    {
        var view = new TransferView(TransferPhase.Finished, true, 5, 5, "e.txt", 0, 0, 0, 4, [new TransferFailed("b.txt", TransferFailure.Damaged)], 0, false);
        Assert.Equal("b.txt", TransferCardText.Name(view));
    }

    [Fact]
    public void TheBarIsFullOnlyWhenTheBatchEndedWithNoFailure()
    {
        Assert.Equal(0.1, TransferCardText.Fraction(Running(true, 1, 1)));
        var done = Running(true, 1, 1) with { Phase = TransferPhase.Finished };
        Assert.Equal(1, TransferCardText.Fraction(done));
        Assert.Equal(0.1, TransferCardText.Fraction(done with { Failed = [new TransferFailed("a.txt", TransferFailure.Cancelled)] }));
    }

    [Fact]
    public void AReceiveBecomesOneBatchOfTheFilesThatArrived()
    {
        var feed = new TransferFeed();
        using var batch = new ReceiveBatch(feed);
        batch.Progress("a.txt", 10, 100);
        batch.Arrived("a.txt");
        batch.Progress("b.txt", 5, 50);

        var view = feed.View;
        Assert.Equal(TransferPhase.Running, view.Phase);
        Assert.False(view.Sending);
        Assert.Equal(2, view.Index);
        Assert.Equal(1, view.Done);
        Assert.Equal("b.txt", view.Name);
    }

    [Fact]
    public void AReceiveNeverTouchesASendThatIsShowing()
    {
        var feed = new TransferFeed();
        feed.BeginBatch(sending: true, 2);
        using var batch = new ReceiveBatch(feed);
        batch.Progress("a.txt", 10, 100);

        Assert.True(feed.View.Sending);
        Assert.Equal(0, feed.View.Index);
    }

    [Fact]
    public void APromiseForgottenWithItsLinkDoesNotCountIntoTheNextReceive()
    {
        var feed = new TransferFeed();
        using var batch = new ReceiveBatch(feed);
        batch.Expect(new FolderAnnouncement(3, 300, "Trip"));
        batch.Forget();
        batch.Progress("a.txt", 1, 10);

        Assert.Equal(0, feed.View.Total);
        Assert.Equal("", feed.View.Folder);
    }

    [Fact]
    public void AFailedReceiveIsListedWithItsReason()
    {
        var feed = new TransferFeed();
        using var batch = new ReceiveBatch(feed);
        batch.Failed("a.txt", XferCode.BadHash);

        Assert.Equal(TransferFailure.Damaged, Assert.Single(feed.View.Failed).Why);
    }
}
