using Edgepad.Ui;

namespace Edgepad;

/// <summary>The transfer card's buttons and the pause a send or receive reports.</summary>
internal sealed partial class TrayContext
{
    // Methods, not lambdas over the field: the toast is built in the constructor before the queue is assigned.
    // Only a send's failures, kept as items so a folder's files keep their names; none is an empty batch.
    private void Retry()
    {
        if (queue.FailedItems is not { Count: > 0 } failed)
        {
            return;
        }

        if (NoPhone())
        {
            feed.RetryRefused();
            return;
        }

        queue.Enqueue(failed);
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

    private void PauseTransfer(bool sending)
    {
        // Said first: the hold shows as the card is redrawn.
        feed.SetHeldHere(true);
        if (!(sending ? queue.Pause() : host.PauseTransfer(sending: false)))
        {
            feed.SetHeldHere(false);
        }
    }

    private void ResumeTransfer(bool sending)
    {
        feed.SetHeldHere(false);
        _ = sending ? queue.Resume() : host.ResumeTransfer(sending: false);
    }

    private void StopTransfer(bool sending)
    {
        if (sending)
        {
            host.StopSend();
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
