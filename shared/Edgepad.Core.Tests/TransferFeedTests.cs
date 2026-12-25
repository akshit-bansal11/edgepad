using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The batch progress model and its speed meter, on a fake clock, so nothing here sleeps.</summary>
public sealed class TransferFeedTests
{
    private readonly List<TransferView> raised = [];
    private readonly TransferFeed feed;
    private long now = 1_000_000;

    public TransferFeedTests()
    {
        feed = new TransferFeed(() => now);
        feed.Changed += raised.Add;
    }

    [Theory]
    [InlineData(100UL, 50UL, 25UL, 50UL, 2, 2, 75)]
    [InlineData(100UL, 90UL, 50UL, 50UL, 3, 2, 100)]
    [InlineData(0UL, 0UL, 5UL, 10UL, 2, 4, 37)]
    [InlineData(0UL, 0UL, 0UL, 0UL, 1, 1, 0)]
    [InlineData(0UL, 0UL, 5UL, 10UL, 7, 0, 50)]
    [InlineData(ulong.MaxValue, ulong.MaxValue, 0UL, 0UL, 1, 1, 100)]
    public void OnePercentForTheWholeBatch(ulong batch, ulong done, ulong sent, ulong size, int index, int count, int percent) =>
        Assert.Equal(percent, BatchProgress.Percent(batch, done, sent, size, index, count));

    [Fact]
    public void AFoldersBarNeverGoesBackAndCountsWhatIsPassedOver()
    {
        feed.BeginBatch(sending: true, total: 3, bytes: 100, folder: "Trip");
        feed.StartFile("a", 40);
        feed.Bytes(40);
        feed.FileDone("a", TransferFailure.Refused);
        Assert.Equal(40, feed.View.Percent);
        feed.StartFile("b", 0);
        Assert.Equal(40, feed.View.Percent);
        feed.FileDone("b", null);
        feed.StartFile("c", 60);
        Assert.Equal(40, feed.View.Percent);
        feed.FileDone("c", null);
        Assert.Equal(100, feed.View.Percent);
        feed.AddToBatch(1, bytes: 100);
        Assert.Equal(50, feed.View.Percent);
        Assert.Equal("", feed.View.Folder);
    }

    [Fact]
    public void AFolderAnnouncedAfterAnotherReachedItsEndMovesTheBarAgain()
    {
        feed.BeginBatch(sending: false, total: 0);
        feed.Expect(1, 100, "A");
        feed.StartFile("a", 100);
        feed.FileDone("a", null);
        Assert.Equal(100, feed.View.Percent);
        feed.Expect(1, 900, "B");
        Assert.Equal(10, feed.View.Percent);
        feed.StartFile("b", 900);
        feed.Bytes(450);
        Assert.Equal(55, feed.View.Percent);
    }

    [Fact]
    public void AFolderAddedMidSendLowersTheBarToTheNewShare()
    {
        feed.BeginBatch(sending: true, total: 1, bytes: 100);
        feed.StartFile("a", 100);
        feed.Bytes(90);
        Assert.Equal(90, feed.View.Percent);
        feed.AddToBatch(2, bytes: 900, folder: "B");
        Assert.Equal(9, feed.View.Percent);
    }

    [Fact]
    public void AReceivedFolderTakesItsTotalsFromThePromise()
    {
        feed.BeginBatch(sending: false, total: 0);
        feed.Expect(2, 100, "Trip");
        feed.StartFile("a", 25);
        feed.FileDone("a", null);
        Assert.Equal(25, feed.View.Percent);
        Assert.Equal(2, feed.View.Total);
        Assert.Equal("Trip", feed.View.Folder);
    }

    [Fact]
    public void AFolderAfterALooseFileDoesNotStartAtThatFilesPercent()
    {
        feed.BeginBatch(sending: false, total: 0);
        feed.StartFile("a", 10);
        feed.Bytes(10);
        feed.FileDone("a", null);
        feed.Expect(1, 990, "Trip");
        Assert.Equal(1, feed.View.Percent);
    }

    [Fact]
    public void IdleUntilABatchBegins()
    {
        Assert.Same(TransferView.Idle, feed.View);
        Assert.Equal(TransferPhase.Idle, feed.View.Phase);
    }

    [Fact]
    public void ThreeFilesStepIndexAgainstTotal()
    {
        feed.BeginBatch(sending: true, total: 3, skipped: 1);
        foreach (var (name, i) in new[] { ("a.txt", 1), ("b.txt", 2), ("c.txt", 3) })
        {
            feed.StartFile(name, 100);
            Assert.Equal(i, feed.View.Index);
            Assert.Equal(3, feed.View.Total);
            Assert.Equal(name, feed.View.Name);
            Assert.Equal(0UL, feed.View.Sent);
            feed.FileDone(name, null);
            Assert.Equal(100UL, feed.View.Sent);
        }

        feed.EndBatch();
        var view = feed.View;
        Assert.Equal(TransferPhase.Finished, view.Phase);
        Assert.True(view.Sending);
        Assert.Equal(3, view.Done);
        Assert.Empty(view.Failed);
        Assert.Equal(1, view.Skipped);
    }

    [Fact]
    public void FailuresAreListedByName()
    {
        feed.BeginBatch(sending: true, total: 2);
        feed.StartFile("a.txt", 10);
        feed.FileDone("a.txt", TransferFailure.Refused);
        feed.FileDone("b.txt", TransferFailure.NotSent);

        TransferFailed[] expected =
            [new("a.txt", TransferFailure.Refused), new("b.txt", TransferFailure.NotSent)];
        Assert.Equal(0, feed.View.Done);
        Assert.Equal(expected, feed.View.Failed);
    }

    [Fact]
    public void ReceivingHasNoTotal()
    {
        feed.BeginBatch(sending: false, total: 0);
        feed.StartFile("a.txt", 10);
        feed.StartFile("b.txt", 10);

        Assert.False(feed.View.Sending);
        Assert.Equal(0, feed.View.Total);
        Assert.Equal(2, feed.View.Index);
    }

    [Fact]
    public void AddToBatchGrowsTheTotalOnlyWhileRunning()
    {
        feed.AddToBatch(5);
        Assert.Equal(TransferPhase.Idle, feed.View.Phase);

        feed.BeginBatch(sending: true, total: 2);
        feed.AddToBatch(3, skipped: 2);
        Assert.Equal(5, feed.View.Total);
        Assert.Equal(2, feed.View.Skipped);

        feed.EndBatch();
        feed.AddToBatch(1);
        Assert.Equal(5, feed.View.Total);
    }

    [Fact]
    public void BytesAreThrottledButStateChangesAreNot()
    {
        feed.BeginBatch(sending: true, total: 1);
        feed.StartFile("a.txt", 1_000_000);
        var before = raised.Count;

        for (var i = 1; i <= 1000; i++)
        {
            if (i % 10 == 0)
            {
                now++;
            }

            feed.Bytes((ulong)i * 1000);
        }

        Assert.True(raised.Count - before <= 1);
        Assert.Equal(1_000_000UL, feed.View.Sent);

        var mid = raised.Count;
        feed.FileDone("a.txt", null);
        Assert.Equal(mid + 1, raised.Count);
        Assert.Equal(1, raised[^1].Done);
    }

    [Fact]
    public void BytesRaiseAgainOnceTheThrottleHasPassed()
    {
        feed.BeginBatch(sending: true, total: 1);
        feed.StartFile("a.txt", 1000);
        var before = raised.Count;

        now += TransferFeed.ThrottleMs;
        feed.Bytes(500);

        Assert.Equal(before + 1, raised.Count);
        Assert.Equal(500UL, raised[^1].Sent);
    }

    [Fact]
    public void PausedIsShownOnlyWhileABatchRunsAndEndsWithTheFile()
    {
        feed.SetPaused(true);
        Assert.False(feed.View.Paused);

        feed.BeginBatch(sending: false, total: 0);
        feed.StartFile("a.txt", 1000);
        var count = raised.Count;
        feed.SetPaused(true);
        Assert.True(feed.View.Paused);
        Assert.Equal(count + 1, raised.Count);
        feed.SetPaused(true);
        Assert.Equal(count + 1, raised.Count);

        feed.FileDone("a.txt", TransferFailure.Cancelled);
        Assert.False(feed.View.Paused);

        feed.SetPaused(true);
        feed.Dismiss();
        feed.BeginBatch(sending: true, total: 1);
        Assert.False(feed.View.Paused);
    }

    [Theory]
    [InlineData((int)XferCode.Paused)]
    [InlineData((int)XferCode.Resume)]
    public void AHoldIsNeverAFinalAnswerSoItReadsAsTheLinkGone(int code)
    {
        Assert.Equal(TransferFailure.LinkLost, TransferOutcome.Of((XferCode)code));
    }

    [Fact]
    public void CancelIsShownAndKeptToTheEnd()
    {
        feed.RequestCancel();
        Assert.False(feed.View.Cancelling);

        feed.BeginBatch(sending: true, total: 2);
        feed.RequestCancel();
        var count = raised.Count;
        feed.RequestCancel();
        Assert.Equal(count, raised.Count);
        feed.EndBatch();

        Assert.True(feed.View.Cancelling);
        Assert.Equal(TransferPhase.Finished, feed.View.Phase);
    }

    [Fact]
    public void DismissReturnsToIdleAndANewBatchStartsClean()
    {
        feed.BeginBatch(sending: true, total: 1);
        feed.FileDone("a.txt", TransferFailure.Busy);
        feed.EndBatch();
        feed.Dismiss();
        Assert.Same(TransferView.Idle, feed.View);

        feed.BeginBatch(sending: true, total: 1);
        Assert.Empty(feed.View.Failed);
        Assert.Equal(0, feed.View.Index);
    }

    [Fact]
    public void ASpeedGoesWhenNothingMovesAndComesBack()
    {
        feed.BeginBatch(sending: true, 1);
        feed.StartFile("a.bin", 10_000_000);
        now += 1000;
        feed.Bytes(1_000_000);

        now += TransferFeed.StallMs - 1;
        feed.Stall();
        Assert.True(feed.View.BytesPerSecond > 0);

        now += 1;
        feed.Stall();
        Assert.Equal(0, feed.View.BytesPerSecond);

        now += 60_000;
        feed.Bytes(2_000_000);
        now += 1000;
        feed.Bytes(3_000_000);
        Assert.Equal(1_000_000, feed.View.BytesPerSecond);
    }

    [Fact]
    public void ATryAgainWithNoPhoneSaysSo()
    {
        feed.BeginBatch(sending: true, 1);
        feed.StartFile("a.bin", 10);
        feed.FileDone("a.bin", TransferFailure.LinkLost);
        feed.EndBatch();

        feed.RetryRefused();

        Assert.Equal(TransferFailure.NoPhone, Assert.Single(feed.View.Failed).Why);
        Assert.Equal(TransferPhase.Finished, feed.View.Phase);
    }

    [Fact]
    public void SpeedMeterReadsASteadyRate()
    {
        var meter = new SpeedMeter(() => now);
        meter.Add(0);
        for (var step = 1; step <= 30; step++)
        {
            now += 100;
            meter.Add((ulong)step * 100_000);
        }

        Assert.InRange(meter.BytesPerSecond, 990_000, 1_010_000);
    }

    [Fact]
    public void SpeedMeterIgnoresSamplesTooCloseTogether()
    {
        var meter = new SpeedMeter(() => now);
        meter.Add(0);
        now += SpeedMeter.MinSampleMs - 1;
        meter.Add(1_000_000);

        Assert.Equal(0, meter.BytesPerSecond);

        now += 1;
        meter.Add(1_000_000);
        Assert.Equal(4_000_000, meter.BytesPerSecond);
    }

    [Fact]
    public void SpeedMeterResets()
    {
        var meter = new SpeedMeter(() => now);
        meter.Add(0);
        now += 1000;
        meter.Add(1000);
        Assert.Equal(1000, meter.BytesPerSecond);

        meter.Reset();
        Assert.Equal(0, meter.BytesPerSecond);
    }

    [Theory]
    [InlineData((int)XferCode.Rejected, (int)TransferFailure.Refused)]
    [InlineData((int)XferCode.BadHash, (int)TransferFailure.Damaged)]
    [InlineData((int)XferCode.WriteFailed, (int)TransferFailure.WriteFailed)]
    [InlineData((int)XferCode.Busy, (int)TransferFailure.Busy)]
    [InlineData((int)XferCode.TimedOut, (int)TransferFailure.TimedOut)]
    [InlineData((int)XferCode.Cancelled, (int)TransferFailure.Cancelled)]
    [InlineData((int)XferCode.SessionEnded, (int)TransferFailure.LinkLost)]
    [InlineData((int)XferCode.Ready, (int)TransferFailure.LinkLost)]
    [InlineData((int)XferCode.Progress, (int)TransferFailure.LinkLost)]
    public void EachCodeReadsAsAFailure(int code, int expected) =>
        Assert.Equal((TransferFailure)expected, TransferOutcome.Of((XferCode)code));

    [Fact]
    public void SavedIsNoFailureAndEveryCodeIsMapped()
    {
        Assert.Null(TransferOutcome.Of(XferCode.Saved));
        foreach (var code in Enum.GetValues<XferCode>())
        {
            Assert.Equal(code == XferCode.Saved, TransferOutcome.Of(code) is null);
        }
    }

    [Theory]
    [InlineData((int)TransferFailure.Refused, true)]
    [InlineData((int)TransferFailure.Damaged, true)]
    [InlineData((int)TransferFailure.WriteFailed, true)]
    [InlineData((int)TransferFailure.Unreadable, true)]
    [InlineData((int)TransferFailure.Busy, false)]
    [InlineData((int)TransferFailure.TimedOut, false)]
    [InlineData((int)TransferFailure.LinkLost, false)]
    [InlineData((int)TransferFailure.Cancelled, false)]
    [InlineData((int)TransferFailure.NotSent, false)]
    public void OnlyAFileFaultLetsTheBatchGoOn(int failure, bool goesOn) =>
        Assert.Equal(goesOn, TransferOutcome.ContinuesAfter((TransferFailure)failure));

    [Theory]
    [InlineData((int)TransferPhase.Running, null, false, true, true)]
    [InlineData((int)TransferPhase.Running, null, false, false, false)]
    [InlineData((int)TransferPhase.Finished, null, false, true, true)]
    [InlineData((int)TransferPhase.Finished, null, false, false, false)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.LinkLost, false, true, true)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.LinkLost, false, false, true)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.Cancelled, false, false, true)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.Cancelled, true, true, false)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.Cancelled, true, false, false)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.NotSent, true, true, false)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.LinkLost, true, false, true)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.Stopped, false, true, false)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.Stopped, false, false, false)]
    [InlineData((int)TransferPhase.Finished, (int)TransferFailure.TimedOut, true, false, true)]
    public void TheCardShowsFailuresWhateverTheSwitchSaysAndNothingForAStopAPersonMade(int phase, int? why, bool stoppedHere, bool on, bool shows)
    {
        TransferFailed[] failed = why is { } reason ? [new TransferFailed("a.txt", (TransferFailure)reason)] : [];
        var view = TransferView.Idle with { Phase = (TransferPhase)phase, Failed = failed };

        Assert.Equal(shows, TransferNotice.Shows(view, on, stoppedHere));
    }

    [Fact]
    public void ASuccessThatLeftFilesOutShowsWithTheSwitchOff() =>
        Assert.True(TransferNotice.Shows(TransferView.Idle with { Phase = TransferPhase.Finished, Skipped = 1 }, on: false, stoppedHere: false));

    [Fact]
    public void APhoneStopDoesNotHideAnotherFilesFailure()
    {
        var view = TransferView.Idle with
        {
            Phase = TransferPhase.Finished,
            Failed = [new TransferFailed("a", TransferFailure.Damaged), new TransferFailed("b", TransferFailure.Stopped)],
        };

        Assert.True(TransferNotice.Shows(view, on: false, stoppedHere: false));
    }
}
