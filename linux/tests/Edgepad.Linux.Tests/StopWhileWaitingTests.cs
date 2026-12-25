using Edgepad.Bluetooth;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class StopWhileWaitingTests
{
    // The old session has ended and the phone is not back: no session is live when Stop is pressed.
    [Fact]
    public async Task StopWithNoLiveSessionEndsTheWaitAndNothingGoesAgain()
    {
        using var waiting = new ManualResetEventSlim();
        object? back = null;
        var sends = 0;
        var feed = new TransferFeed();
        var queue = new SendQueue(
            (_, _, cancel) => Task.Run(() => (XferCode?)SendAgain.Run(
                new object(),
                _ =>
                {
                    Interlocked.Increment(ref sends);
                    return (XferCode.SessionEnded, true);
                },
                _ =>
                {
                    waiting.Set();
                    return Volatile.Read(ref back);
                },
                cancel)),
            feed,
            _ => 5);
        LinuxSession.Waiting = queue;

        queue.Enqueue(["a.bin"]);
        Assert.True(waiting.Wait(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken));
        LinuxSession.Stop(null, sending: true);
        Volatile.Write(ref back, new object());

        // Well inside the minute it would have waited.
        await queue.Completion.WaitAsync(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken);
        Assert.Equal(1, sends);
        Assert.Equal(TransferPhase.Finished, feed.View.Phase);
        LinuxSession.Waiting = null;
    }
}
