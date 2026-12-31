using Edgepad.Transfer;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The toast's words and sizes. The window needs a desktop, so painting is not covered.</summary>
public sealed class TransferToastTests
{
    private static TransferView Running(bool sending = true, int index = 1, int total = 1, bool cancelling = false, bool paused = false) =>
        new(TransferPhase.Running, sending, index, total, "a.pdf", 37, 100, 4096, 1, [], 0, cancelling, paused);

    private static TransferView Finished(int done, params TransferFailed[] failed) =>
        new(TransferPhase.Finished, true, done + failed.Length, done + failed.Length, "a.pdf", 0, 0, 0, done, failed, 0, false);

    [Fact]
    public void RunningTitleNamesTheDirection()
    {
        Assert.Equal(Strings.Xfer_ReadSending.Fill("a.pdf", "Pixel"), ToastText.Title(Running(), "Pixel"));
        Assert.Equal(Strings.Xfer_ReadReceiving.Fill("a.pdf", "Pixel"), ToastText.Title(Running(sending: false), "Pixel"));
        Assert.Equal(Strings.Xfer_Cancelling, ToastText.Title(Running(cancelling: true), "Pixel"));
    }

    [Fact]
    public void TheStatusCountsOnlyWhenThereIsMoreThanOneFile()
    {
        var figures = Strings.Xfer_BytesSpeed.Fill(ByteSize.Format(37), ByteSize.Format(100), ByteSize.Format(4096));
        var alone = Strings.Xfer_Bytes.Fill(ByteSize.Format(37), ByteSize.Format(100));
        Assert.Equal($"{Strings.Xfer_Sending} · {figures}", ToastText.Status(Running()));
        Assert.Equal($"{Strings.Xfer_ReceivingAt.Fill("2", "5")} · {figures}", ToastText.Status(Running(sending: false, index: 2, total: 5)));
        Assert.Equal($"{Strings.Xfer_Sending} · {alone}", ToastText.Status(Running(), speed: false));
        Assert.Equal(Strings.Xfer_Receiving, ToastText.Status(Running(sending: false) with { Sent = 0 }));
        Assert.Equal(Strings.Xfer_BytesPaused.Fill(ByteSize.Format(37), ByteSize.Format(100)), ToastText.Status(Running(paused: true)));
    }

    [Fact]
    public void AFailureSaysNotSentOrNotReceivedAndWhy()
    {
        var lost = new TransferFailed("b.pdf", TransferFailure.LinkLost);
        Assert.Equal(Strings.Xfer_NotSent.Fill(ToastText.Reason(TransferFailure.LinkLost)), ToastText.Subtitle(Finished(0, lost)));
        Assert.Equal(
            Strings.Xfer_NotReceived.Fill(ToastText.Reason(TransferFailure.LinkLost)),
            ToastText.Subtitle(Finished(0, lost) with { Sending = false }));
    }

    // Pause and Stop only while a batch runs and is not already stopping, for sends and receives alike; Close always.
    [Theory]
    [InlineData(true, false, false, true)]
    [InlineData(true, true, false, true)]
    [InlineData(false, false, false, true)]
    [InlineData(false, true, false, true)]
    [InlineData(true, false, true, false)]
    [InlineData(false, true, true, false)]
    public void ButtonsFollowThePhase(bool sending, bool paused, bool cancelling, bool actions)
    {
        var offered = ToastButtons.Of(Running(sending, paused: paused, cancelling: cancelling));
        Assert.Equal(new ToastButtons(actions && !paused, actions, true), offered);
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public void AHoldMadeHereOffersResume(bool sending) =>
        Assert.True(ToastButtons.Of(Running(sending, paused: true) with { HeldHere = true }).Pause);

    [Fact]
    public void AFinishedBatchOffersOnlyClose()
    {
        Assert.Equal(new ToastButtons(false, false, true), ToastButtons.Of(Finished(2)));
        Assert.Equal(new ToastButtons(false, false, true), ToastButtons.Of(Finished(0, new TransferFailed("b.pdf", TransferFailure.LinkLost))));
        Assert.Equal(new ToastButtons(false, false, false), ToastButtons.Of(TransferView.Idle));
    }

    [Fact]
    public void FinishedTitlesCoverEveryOutcome()
    {
        var lost = new TransferFailed("b.pdf", TransferFailure.LinkLost);
        Assert.Equal(Strings.Xfer_SentOne.Fill("a.pdf"), ToastText.Title(Finished(1), "Pixel"));
        Assert.Equal(Strings.Xfer_SentMany.Fill(5), ToastText.Title(Finished(5), "Pixel"));
        Assert.Equal(Strings.Xfer_SentSome.Fill(3, 5), ToastText.Title(Finished(3, lost, lost), "Pixel"));
        Assert.Equal(Strings.Xfer_FailedOne.Fill("b.pdf"), ToastText.Title(Finished(0, lost), "Pixel"));
        Assert.Equal(Strings.Xfer_FailedMany.Fill(2), ToastText.Title(Finished(0, lost, lost), "Pixel"));
    }

    [Fact]
    public void TheFirstLineIsTheFileAndTheSecondWhatBecameOfIt()
    {
        var lost = new TransferFailed("b.pdf", TransferFailure.LinkLost);
        Assert.Equal("a.pdf", ToastText.Name(Running(index: 2, total: 5)));
        Assert.Equal("a.pdf", ToastText.Name(Finished(1)));
        Assert.Equal(Strings.Xfer_Sent, ToastText.Status(Finished(1)));
        Assert.Equal(Strings.Xfer_Received, ToastText.Status(Finished(1) with { Sending = false }));
        Assert.Equal("b.pdf", ToastText.Name(Finished(0, lost)));
        Assert.Equal("b.pdf", ToastText.Name(Finished(3, lost)));
        Assert.Equal(Strings.Xfer_NotSent.Fill(Strings.Xfer_WhyLost), ToastText.Status(Finished(0, lost)));
        Assert.Equal(Strings.Xfer_Files.Fill("3"), ToastText.Name(Finished(3)));
    }

    [Fact]
    public void APartialReceiveUsesTheReceiveWords()
    {
        var lost = new TransferFailed("b.pdf", TransferFailure.LinkLost);
        var received = Finished(3, lost, lost) with { Sending = false };

        Assert.Equal(Strings.Xfer_ReceivedSome.Fill(3, 5), ToastText.Title(received, "Pixel"));
        Assert.NotEqual(Strings.Xfer_SentSome.Fill(3, 5), ToastText.Title(received, "Pixel"));
    }

    [Theory]
    [InlineData((int)TransferFailure.Refused)]
    [InlineData((int)TransferFailure.Damaged)]
    [InlineData((int)TransferFailure.WriteFailed)]
    [InlineData((int)TransferFailure.Busy)]
    [InlineData((int)TransferFailure.TimedOut)]
    [InlineData((int)TransferFailure.LinkLost)]
    [InlineData((int)TransferFailure.Unreadable)]
    [InlineData((int)TransferFailure.Cancelled)]
    [InlineData((int)TransferFailure.NotSent)]
    public void EveryFailureHasItsOwnWords(int failure)
    {
        var why = (TransferFailure)failure;
        Assert.False(string.IsNullOrWhiteSpace(ToastText.Reason(why)));
        Assert.Equal(Strings.Xfer_NotSent.Fill(ToastText.Reason(why)), ToastText.Subtitle(Finished(0, new TransferFailed("b.pdf", why))));
    }

    [Fact]
    public void ReasonsAreDistinct()
    {
        // A stop made on the phone reads as any cancel does, on purpose.
        var all = Enum.GetValues<TransferFailure>().Where(why => why != TransferFailure.Stopped).Select(ToastText.Reason).ToArray();
        Assert.Equal(all.Length, all.Distinct().Count());
    }

    [Fact]
    public void PercentIsClampedAndSafeForAnEmptySize()
    {
        Assert.Equal(37, ToastText.Percent(Running()));
        Assert.Equal(0, ToastText.Percent(Running() with { Size = 0 }));
        Assert.Equal(100, ToastText.Percent(Running() with { Sent = 500 }));
    }

    [Fact]
    public void SizingConstantsAreSet()
    {
        Assert.True(TransferToast.CardWidth > 0);
        Assert.True(TransferToast.BarHeight > 0);
    }

    // A pointer that only rests where the card appeared holds nothing; one that moved there holds for 30 s.
    [Theory]
    [InlineData(true, null, false, false, (int)ToastHeld.No)]
    [InlineData(true, 100_000L, false, false, (int)ToastHeld.Pointer)]
    [InlineData(true, 70_000L, false, false, (int)ToastHeld.Pointer)]
    [InlineData(true, 69_999L, false, false, (int)ToastHeld.No)]
    [InlineData(false, 100_000L, false, false, (int)ToastHeld.No)]
    [InlineData(false, null, true, true, (int)ToastHeld.Focus)]
    // Active without being asked for, and asked for but left.
    [InlineData(false, null, true, false, (int)ToastHeld.No)]
    [InlineData(false, null, false, true, (int)ToastHeld.No)]
    public void OnlyAPointerThatMovedOrAKeyboardAskedForHoldsAResult(bool inside, long? movedAt, bool active, bool asked, int held)
    {
        var (hideAt, by) = ToastHold.Step(100_000, 100_500, inside, movedAt, active, asked, 4000);

        Assert.Equal((ToastHeld)held, by);
        Assert.Equal(by == ToastHeld.No ? 100_500 : 104_000, hideAt);
    }

    // Seven pixels a character at 96 dpi stands in for the font; 344 px is the running card's name line.
    [Theory]
    [InlineData(96)]
    [InlineData(144)]
    public void EveryLineIsWholeInTwoRowsOrFewer(int dpi)
    {
        int S(int v) => Theme.Scale(v, dpi);
        int Measure(string text) => text.Length * S(7);
        foreach (var name in new[] { "a.pdf", "edgepad-test-2mb.bin", new string('a', 56) + ".pdf" })
        {
            var view = Running(sending: false, index: 2, total: 5) with { Name = name };
            var rows = ToastLayout.Fit(max => ToastText.Name(view, max), name.Length, S(344), Measure);

            Assert.InRange(rows.Count, 1, 2);
            Assert.All(rows, row => Assert.True(Measure(row) <= S(344)));
        }

        var lost = Finished(0, new TransferFailed("b.pdf", TransferFailure.LinkLost));
        var reason = ToastLayout.Fit(_ => ToastText.Status(lost), 5, S(120), Measure);
        Assert.Equal(ToastText.Status(lost).Replace(" ", ""), string.Concat(reason).Replace(" ", ""));
    }

    [Fact]
    public void ANameTooLongForTwoRowsIsCutInTheMiddleAndKeepsItsExtension()
    {
        var view = Running() with { Name = new string('a', 200) + ".pdf" };
        var rows = ToastLayout.Fit(max => ToastText.Name(view, max), view.Name.Length, 344, text => text.Length * 7);

        Assert.Equal(2, rows.Count);
        Assert.Contains("\u2026", string.Concat(rows));
        Assert.Contains(".pdf", string.Concat(rows));
    }

    [Theory]
    [InlineData(96)]
    [InlineData(144)]
    public void TheCardGrowsByItsExtraRows(int dpi)
    {
        int S(int v) => Theme.Scale(v, dpi);
        var one = ToastLayout.Of(dpi, running: true, links: false, ownRow: false, 1, S(20), 1, S(16));
        var two = ToastLayout.Of(dpi, running: true, links: false, ownRow: false, 2, S(20), 1, S(16));

        Assert.Equal(one.SubtitleTop + S(16) + S(4), one.BarTop);
        Assert.Equal(one.Height + S(20), two.Height);
    }

    // The name starts at the same place running and over, and the padding below matches the padding above it.
    [Theory]
    [InlineData(96, 1, 1, false)]
    [InlineData(96, 1, 1, true)]
    [InlineData(96, 2, 1, false)]
    [InlineData(144, 1, 2, true)]
    public void AResultIsAsTallAsItsRows(int dpi, int titleRows, int lineRows, bool links)
    {
        int S(int v) => Theme.Scale(v, dpi);
        var card = ToastLayout.Of(dpi, running: false, links, ownRow: false, titleRows, S(20), lineRows, S(16));
        var row = links && lineRows == 1 ? S(ToastLayout.LinkHeight) : S(16);

        Assert.Equal(ToastLayout.Of(dpi, running: true, links: false, ownRow: false, titleRows, S(20), 1, S(16)).TitleTop, card.TitleTop);
        Assert.Equal(card.TitleTop + (titleRows * S(20)), card.SubtitleTop);
        Assert.Equal(card.SubtitleTop + (lineRows * row) + card.TitleTop, card.Height);

        var under = ToastLayout.Of(dpi, running: false, links: true, ownRow: true, titleRows, S(20), lineRows, S(16));
        Assert.Equal(under.SubtitleTop + (lineRows * S(16)), under.LinkTop);
    }
}
