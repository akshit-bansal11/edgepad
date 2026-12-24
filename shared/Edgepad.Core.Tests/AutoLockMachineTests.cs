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

    [Fact]
    public void ANetworkDropIsTheSleepsForAMinuteAfterASuspendOrAWakeOnlyTheClocksShow()
    {
        var waits = new Waits();
        Assert.False(waits.Machine.AroundSleep(Start));

        waits.Machine.OnSuspend(Start);
        Assert.True(waits.Machine.AroundSleep(Start + AutoLockMachine.SuspendWindowMs - 1));
        Assert.False(waits.Machine.AroundSleep(Start + AutoLockMachine.SuspendWindowMs));

        var woke = Start + 3_600_000;
        waits.Asleep = 3_000_000;
        Assert.True(waits.Machine.AroundSleep(woke));
        Assert.False(waits.Machine.AroundSleep(woke + AutoLockMachine.SuspendWindowMs));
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
        waits.Machine.Admitted("");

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

    [Theory]
    [InlineData((int)SessionEnd.Lost)]
    [InlineData((int)SessionEnd.Silent)]
    public void ASuspendDuringTheCountdownWaitsAgainThenLocks(int end)
    {
        var cause = (SessionEnd)end;
        var waits = new Waits();
        waits.Machine.OnSessionEnded(cause, Start);
        if (cause == SessionEnd.Silent)
        {
            waits.Now = Start + AutoLockMachine.SilentWaitMs;
            waits.Fire(0);
        }

        waits.Machine.OnSuspend(waits.Now);
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);
        Assert.Equal(AutoLockVerdict.None, waits.Machine.Poll(waits.Now + 3_600_000));

        waits.Now += 3_600_000;
        waits.Asleep = 3_600_000;
        var armed = cause == SessionEnd.Silent ? 1 : 0;
        waits.Fire(armed);
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);

        // A second sleep, during the new wait, starts it once more.
        waits.Machine.OnSuspend(waits.Now);
        waits.Now += 3_600_000;
        waits.Asleep = 7_200_000;
        waits.Fire(armed + 1);
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);

        waits.Now += AutoLockMachine.SilentWaitMs;
        waits.Fire(armed + 2);
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public void ALossBeforeTheReconnectedPhoneSpeaksGoesByWhatItLastSaid(bool stillOn)
    {
        var waits = new Waits();
        waits.Machine.Admitted("A");
        waits.Machine.SetEnabled(true);
        waits.Machine.SetEnabled(stillOn);
        waits.Machine.Admitted("a");

        Assert.Equal(stillOn, waits.Machine.OnSessionEnded(SessionEnd.Lost, Start, "a"));
        Assert.Equal(stillOn ? AutoLockState.Counting : AutoLockState.Idle, waits.Machine.State);
    }

    [Fact]
    public void AnotherPhoneInAndOutLeavesTheWaitForTheLostOne()
    {
        var waits = new Waits();
        waits.Machine.Admitted("A");
        waits.Machine.SetEnabled(true);
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start, "A");

        waits.Machine.Admitted("B");
        waits.Machine.SetEnabled(false);
        Assert.False(waits.Machine.OnSessionEnded(SessionEnd.Lost, Start + 1, "B"));
        waits.Machine.Admitted("B");
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);

        waits.Now = Start + AutoLockMachine.SilentWaitMs;
        waits.Fire(0);
        Assert.Equal(AutoLockState.Counting, waits.Machine.State);

        waits.Machine.Admitted("A");
        Assert.Equal(AutoLockState.Idle, waits.Machine.State);
        Assert.True(waits.Machine.Enabled);
        Assert.Equal(AutoLockVerdict.None, waits.Machine.Poll(waits.Now + 3_600_000));
    }

    [Fact]
    public void TwoLostPhonesMustBothComeBack()
    {
        var waits = new Waits();
        waits.Machine.Admitted("A");
        waits.Machine.SetEnabled(true);
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start, "A");
        waits.Machine.Admitted("B");
        waits.Machine.SetEnabled(true);
        waits.Machine.OnSessionEnded(SessionEnd.Lost, Start + 1, "B");

        waits.Machine.Admitted("B");
        Assert.Equal(AutoLockState.Counting, waits.Machine.State);
        waits.Machine.Admitted("A");
        Assert.Equal(AutoLockState.Idle, waits.Machine.State);
    }

    [Fact]
    public void BackOverAnotherLinkThenLostBeforeItSpeaksStillCounts()
    {
        var waits = new Waits();
        waits.Machine.Admitted("net");
        waits.Machine.SetEnabled(true);
        waits.Machine.OnSessionEnded(SessionEnd.Silent, Start, "net");

        waits.Machine.Admitted("bt");
        waits.Machine.Named("net");
        Assert.Equal(AutoLockState.Idle, waits.Machine.State);
        Assert.True(waits.Machine.OnSessionEnded(SessionEnd.Lost, Start + 1, "bt"));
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
        waits.Machine.Admitted("");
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
        waits.Machine.Admitted("");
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
        machine.Admitted("");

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
        machine.Admitted("");

        Assert.Equal(AutoLockState.Idle, machine.State);
        Assert.False(machine.Enabled);
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.CountdownMs));
    }

    [Fact]
    public void ALinkLostJustAfterAWakeLocksAfterTheWaitAndTheCountdown()
    {
        var waits = new Waits();
        waits.Machine.OnSuspend(Start);

        Assert.True(waits.Machine.OnSessionEnded(SessionEnd.Lost, Start + 1000, "a"));
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);

        waits.Now = Start + 1000 + AutoLockMachine.SilentWaitMs;
        waits.Fire(0);
        Assert.Equal(AutoLockState.Counting, waits.Machine.State);
        Assert.Equal(AutoLockVerdict.Lock, waits.Machine.Poll(waits.Now + AutoLockMachine.CountdownMs));
    }

    // Cancel is what an unlock, or the system locking the screen, calls.
    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public void AWaitAfterAWakeEndsWithThePhoneBackOrAnUnlock(bool unlock)
    {
        var waits = new Waits();
        waits.Machine.OnSuspend(Start);
        waits.Machine.OnSessionEnded(SessionEnd.Lost, Start + 1000, "a");

        if (unlock)
        {
            waits.Machine.Cancel();
        }
        else
        {
            waits.Machine.Admitted("a");
        }

        Assert.Equal(AutoLockState.Idle, waits.Machine.State);
        Assert.Equal(0, waits.Live);
    }

    [Fact]
    public void WithoutSeeingInputALinkLostJustAfterAWakeStartsNothing()
    {
        machine.SeesInput = false;
        machine.OnSuspend(Start);

        Assert.False(machine.OnSessionEnded(SessionEnd.Lost, Start + AutoLockMachine.SuspendWindowMs - 1));
        Assert.Equal(AutoLockState.Idle, machine.State);

        Assert.True(machine.OnSessionEnded(SessionEnd.Lost, Start + AutoLockMachine.SuspendWindowMs));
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
    public void ALockedLaptopCountsAgainOnlyWhenAnAdmittedPhoneIsLost()
    {
        machine.OnSessionEnded(SessionEnd.Lost, Start, "a");
        machine.Admitted("b");
        machine.SetEnabled(true);
        Assert.Equal(AutoLockVerdict.Lock, machine.Poll(Start + AutoLockMachine.CountdownMs));

        // No phone's link lost: no new count.
        Assert.False(machine.OnSessionEnded(SessionEnd.Goodbye, Start + AutoLockMachine.CountdownMs, "b"));
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + (2 * AutoLockMachine.CountdownMs)));
        Assert.Equal(AutoLockState.Locked, machine.State);

        // Unlocked without "a", and "b" is lost: it counts, and only "b" coming back ends it.
        Assert.True(machine.OnSessionEnded(SessionEnd.Lost, Start + (2 * AutoLockMachine.CountdownMs), "b"));
        Assert.Equal(AutoLockState.Counting, machine.State);
        machine.Admitted("b");
        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void ASilentPhoneOnALockedLaptopWaits()
    {
        var waits = new Waits();
        waits.Machine.OnSessionEnded(SessionEnd.Lost, Start);
        waits.Machine.Poll(Start + AutoLockMachine.CountdownMs);

        Assert.True(waits.Machine.OnSessionEnded(SessionEnd.Silent, Start + AutoLockMachine.CountdownMs));
        Assert.Equal(AutoLockState.Waiting, waits.Machine.State);
    }

    [Fact]
    public void APhoneLostBeforeItNamesItselfIsKnownByItsLastNetworkAddress()
    {
        machine.Admitted("bt");
        machine.Named("net");
        machine.SetEnabled(true);
        machine.Admitted("bt");
        machine.OnSessionEnded(SessionEnd.Lost, Start, "bt");

        machine.Admitted("net");
        Assert.Equal(AutoLockState.Idle, machine.State);
    }
}
