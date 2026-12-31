using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class SecondScreenPulseTests
{
    private sealed class Clock : TimeProvider
    {
        private long now;

        public override long TimestampFrequency => TimeSpan.TicksPerSecond;

        public override long GetTimestamp() => Interlocked.Read(ref now);

        public void Pass(TimeSpan time) => Interlocked.Add(ref now, time.Ticks);
    }

    [Fact]
    public void AWorkerThatNeverReturnsGoesStaleAndASlowLayoutDoesNot()
    {
        var clock = new Clock();
        var pulse = new SecondScreenPulse(clock);
        using var entered = new ManualResetEventSlim();
        using var never = new ManualResetEventSlim();
        var worker = new Thread(() =>
        {
            pulse.Beat();
            entered.Set();
            never.Wait();
            pulse.Beat();
        })
        { IsBackground = true };
        worker.Start();
        entered.Wait(TestContext.Current.CancellationToken);

        clock.Pass(TimeSpan.FromSeconds(7));
        Assert.True(pulse.Fresh);
        clock.Pass(TimeSpan.FromSeconds(3));
        Assert.False(pulse.Fresh);

        never.Set();
        worker.Join();
        Assert.True(pulse.Fresh);
    }
}
