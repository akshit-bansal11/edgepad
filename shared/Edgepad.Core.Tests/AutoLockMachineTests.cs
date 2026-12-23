using Edgepad.Security;
using Xunit;

namespace Edgepad.Tests;

public sealed class AutoLockMachineTests
{
    private const long Start = 1_000_000;

    private readonly AutoLockMachine machine = new(() => 0L) { Enabled = true };

    // A machine whose wait is run by hand: each armed timer, and whether it was cancelled.
    private sealed class Waits
    {
        private readonly List<(Action Run, bool[] Cancelled)> armed = [];

        public Waits()
        {
            Machine = new AutoLockMachine(
                () => Asleep,
                () => Now,
                (_, run) =>
                {
                    var cancelled = new bool[1];
                    armed.Add((run, cancelled));
                    return () => cancelled[0] = true;
                })
            { Enabled = true, WaitOver = () => Over++ };
        }

        public long Now { get; set; } = Start;

        public long? Asleep { get; set; } = 0;

        public int Over { get; private set; }

        public AutoLockMachine Machine { get; }

        public int Live => armed.Count(a => !a.Cancelled[0]);

        // Run even when cancelled: a timer can fire just as it is cancelled.
        public void Fire(int index) => armed[index].Run();
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public void ASleepDuringTheWaitStartsItAgainAndStillLocks(bool suspendEvent)
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        if (suspendEvent)
        {
            waits.Machine.OnSuspend(Start + 1000);
        }

        var woke = Start + 3_600_000;
        waits.Asleep = 5000;
        waits.Now = woke;
        waits.Fire(0);
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);
        Assert.Equal(0, waits.Over);
        Assert.Equal(1, waits.Live);

        waits.Now = woke + AutoLockMachine.SilentWaitMs;
        waits.Fire(1);
        Assert.Equal(1, waits.Over);
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    // A sleep too short for the clocks to show: the wait runs on to the countdown.
    [Fact]
    public void ASuspendWithNoTimeAsleepLeavesTheWaitRunning()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Machine.OnSuspend(Start + 1000);
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);

        waits.Now = Start + AutoLockMachine.SilentWaitMs;
        waits.Fire(0);
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void APhoneBackAfterASleepNeverLocks()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Machine.OnSuspend(Start + 1000);
        waits.Asleep = 5000;
        waits.Fire(0);
        waits.Machine.OnLinkBack();

        Assert.Equal(AutoLockState.Idle, waits.Machine.State);
        Assert.Equal(0, waits.Live);
    }

    [Fact]
    public void TwoSleepsInARowStillLock()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Asleep = 5000;
        waits.Fire(0);
        waits.Asleep = 10_000;
        waits.Fire(1);
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);

        waits.Now = Start + AutoLockMachine.SilentWaitMs;
        waits.Fire(2);
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void MovingTheMouseDuringTheWaitDoesNotCancelIt()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Machine.OnMouseMoved();
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);

        waits.Now = Start + AutoLockMachine.SilentWaitMs;
        waits.Fire(0);
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void CancelEndsAWait()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Machine.Cancel();

        Assert.Equal(AutoLockState.Idle, waits.Machine.State);
        Assert.Equal(0, waits.Live);
    }

    // The wall clock is no input: however late the timer is by the other clock, only time asleep ends the wait.
    [Fact]
    public void AClockJumpWithNoSleepStillEndsInALock()
    {
        var waits = new Waits { Asleep = 7000 };
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Now = Start + AutoLockMachine.SilentWaitMs + 3_600_000;
        waits.Fire(0);

        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Theory]
    [InlineData(null, 9000L)]
    [InlineData(9000L, null)]
    public void AClockThatCannotBeReadStillLocks(long? atWait, long? atEnd)
    {
        var waits = new Waits { Asleep = atWait };
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Asleep = atEnd;
        waits.Now = Start + AutoLockMachine.SilentWaitMs;
        waits.Fire(0);

        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void ASilentPhoneIsWaitedForBeforeTheCountdown()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);

        // Early: armed again, not forgotten.
        waits.Now = Start + AutoLockMachine.SilentWaitMs - 1;
        waits.Fire(0);
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);
        Assert.Equal(1, waits.Live);

        waits.Now++;
        waits.Fire(1);
        Assert.Equal(1, waits.Over);
        Assert.Equal(0, waits.Live);
        Assert.Equal(30, waits.Machine.SecondsLeft(waits.Now));
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void SilentThenHeardThenSilentStillLocks()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Machine.OnLinkBack();
        Assert.Equal(0, waits.Live);

        waits.Machine.Enabled = true;
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start + 1000);
        Assert.Equal(1, waits.Live);
        waits.Now = Start + 1000 + AutoLockMachine.SilentWaitMs;
        waits.Fire(1);

        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void AStaleTimerDuringTheCountdownDoesNotSwallowTheLock()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start);
        waits.Machine.OnLinkBack();
        waits.Machine.Enabled = true;
        waits.Machine.OnSessionEnded(SessionEnd.Lost, Start + 1000);
        waits.Now = Start + 1000 + AutoLockMachine.CountdownMs;

        waits.Fire(0);

        Assert.Equal(AutoLockState.Counting, waits.Machine.State);
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now));
    }

    [Fact]
    public void ASilentPhoneHeardAgainNeverLocks()
    {
        machine.OnSessionEnded(SessionEnd.Silent, Start);
        machine.OnLinkBack();

        Assert.Equal(AutoLockState.Idle, machine.State);
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.SilentWaitMs));
    }

    [Fact]
    public void ALinkThatBreaksWhileWaitingCountsAtOnce()
    {
        machine.OnSessionEnded(SessionEnd.Silent, Start);
        machine.OnSessionEnded(SessionEnd.Lost, Start + 1);

        Assert.Equal(AutoLockState.Counting, machine.State);
    }

    [Fact]
    public void GoodbyeNeverCounts()
    {
        machine.OnSessionEnded(SessionEnd.Goodbye, Start);

        Assert.Equal(AutoLockState.Idle, machine.State);
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void ALostLinkCountsThirtySecondsThenLocks()
    {
        machine.OnSessionEnded(SessionEnd.Lost, Start);

        Assert.Equal(AutoLockState.Counting, machine.State);
        Assert.Equal(30, machine.SecondsLeft(Start));
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.CountdownMs - 1));
        Assert.Equal(1, machine.SecondsLeft(Start + AutoLockMachine.CountdownMs - 1));
        Assert.Equal(AutoLockVerdict.Lock, machine.Poll(Start + AutoLockMachine.CountdownMs));
        Assert.Equal(AutoLockState.Locked, machine.State);
    }

    [Fact]
    public void MovingTheMouseCancels()
    {
        machine.OnSessionEnded(SessionEnd.Lost, Start);
        machine.OnMouseMoved();

        Assert.Equal(AutoLockState.Idle, machine.State);
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void TheLinkComingBackCancelsAndClearsTheSwitch()
    {
        machine.OnSessionEnded(SessionEnd.Lost, Start);
        machine.OnLinkBack();

        Assert.Equal(AutoLockState.Idle, machine.State);
        Assert.False(machine.Enabled);
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void ASuspendWithinTheLastMinuteSkips()
    {
        machine.OnSuspend(Start);
        machine.OnSessionEnded(SessionEnd.Lost, Start + AutoLockMachine.SuspendWindowMs - 1);

        Assert.Equal(AutoLockState.Idle, machine.State);

        machine.OnSessionEnded(SessionEnd.Lost, Start + AutoLockMachine.SuspendWindowMs);

        Assert.Equal(AutoLockState.Counting, machine.State);
    }

    [Fact]
    public void ReplacedRefusedAndNoHandshakeSkip()
    {
        machine.OnSessionEnded(SessionEnd.Replaced, Start);
        machine.OnSessionEnded(SessionEnd.Refused, Start);
        machine.OnSessionEnded(SessionEnd.NoHandshake, Start);

        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void SwitchedOffSkips()
    {
        machine.Enabled = false;
        machine.OnSessionEnded(SessionEnd.Lost, Start);

        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void PollAfterLockReturnsNone()
    {
        machine.OnSessionEnded(SessionEnd.Lost, Start);
        Assert.Equal(AutoLockVerdict.Lock, machine.Poll(Start + AutoLockMachine.CountdownMs));

        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.CountdownMs + 1));
    }

    [Fact]
    public void ALockedLaptopNeverCountsAgainUntilALinkIsAdmitted()
    {
        machine.OnSessionEnded(SessionEnd.Lost, Start);
        machine.Poll(Start + AutoLockMachine.CountdownMs);

        machine.OnSessionEnded(SessionEnd.Lost, Start + AutoLockMachine.CountdownMs);
        Assert.Equal(AutoLockState.Locked, machine.State);

        machine.OnLinkBack();
        machine.Enabled = true;
        machine.OnSessionEnded(SessionEnd.Lost, Start + AutoLockMachine.CountdownMs);
        Assert.Equal(AutoLockState.Counting, machine.State);
    }
}
