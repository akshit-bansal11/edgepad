using Edgepad.Transfer;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>The transfer card's buttons and the pause a send or receive reports.</summary>
internal sealed partial class TrayContext
{
    // Methods, not lambdas over the field: the toast is built in the constructor before the queue is assigned.
    // Only a send's failures, kept as items so a folder's files keep their names; none is an empty batch. A folder is not
    // announced again: the phone starts a new one at each announcement, and the missing files belong in the first.
    private void Retry()
    {
        if (queue.FailedItems is { Count: > 0 } failed && !NoPhone())
        {
            List<SendItem> again = [.. failed.Select(item => item with { Announce = null })];
            queue.Enqueue(again);
        }
    }

    // The card's buttons. A send is held and stopped through the queue, which owns the batch; a receive has no queue, so the
    // receiver is asked directly and the card is told it is stopping, since the sender's answer can take a moment.
    // Methods, not lambdas over the fields: both are assigned after the lambdas that reach them are made.
    private void RevealTransfers() => toast.Reveal();

    private void EndPausedBatch()
    {
        if (queue.IsPaused)
        {
            queue.Cancel();
        }
    }

    private void PauseTransfer(bool sending) => _ = sending ? queue.Pause() : host.PauseTransfer(sending: false);

    private void ResumeTransfer(bool sending) => _ = sending ? queue.Resume() : host.ResumeTransfer(sending: false);

    private void StopTransfer(bool sending)
    {
        if (sending)
        {
            queue.Cancel();
            return;
        }

        feed.RequestCancel();
        _ = host.StopReceive();
    }

    // Session or pool thread. The sender reports the batch going out and the receiver the one coming in; the one that is
    // hidden behind the other, or a release that comes while the queue still holds the batch between files, is not shown.
    private void OnTransferPaused(bool sending, bool held)
    {
        if (sending ? queue.IsRunning && (held || !queue.IsPaused) : !ReceiveHidden())
        {
            feed.SetPaused(held);
            if (!sending && !held)
            {
                PostToUi(() =>
                {
                    if (receiving)
                    {
                        RestartReceiveEnd();
                    }
                });
            }
        }
    }
}
