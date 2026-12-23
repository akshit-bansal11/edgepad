using Edgepad.Security;
using Xunit;

namespace Edgepad.Tests;

public sealed class AutoLockMachineTests
{
    private const long Start = 1_000_000;

    private readonly AutoLockMachine machine = new() { Enabled = true };

    [Fact]
    public void ASilentPhoneIsWaitedForBeforeTheCountdown()
    {
        machine.OnSessionEnded(SessionEnd.Silent, Start);

        Assert.Equal(AutoLockState.Waiting, machine.State);
        Assert.Equal(AutoLockVerdict.None, machine.Poll(Start + AutoLockMachine.SilentWaitMs - 1));
        Assert.Equal(AutoLockState.Waiting, machine.State);
        var counting = Start + AutoLockMachine.SilentWaitMs;
        Assert.Equal(AutoLockVerdict.None, machine.Poll(counting));
        Assert.Equal(30, machine.SecondsLeft(counting));
        Assert.Equal(AutoLockVerdict.Lock, machine.Poll(counting + AutoLockMachine.CountdownMs));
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
