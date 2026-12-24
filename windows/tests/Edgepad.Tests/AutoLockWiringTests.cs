using Edgepad.Dispatch;
using Edgepad.Security;
using Xunit;

namespace Edgepad.Tests;

/// <summary>How the session host reads a session's end, fed into the Core auto-lock machine: only a lost link counts.</summary>
public sealed class AutoLockWiringTests
{
    private static AutoLockState After(bool admitted, bool wasConnected, bool saidGoodbye, bool hungUp)
    {
        var machine = new AutoLockMachine(() => 0L) { Enabled = true };
        machine.OnSessionEnded(SessionHost.EndOf(admitted, wasConnected, saidGoodbye, hungUp), 0);
        return machine.State;
    }

    [Fact]
    public void TheConnectedPhonesLinkDroppingCounts()
    {
        Assert.Equal(AutoLockState.Counting, After(admitted: true, wasConnected: true, saidGoodbye: false, hungUp: false));
    }

    [Fact]
    public void ASilentPhoneIsWaitedForAndABrokenLinkIsNot()
    {
        var silent = SessionHost.EndOf(admitted: true, wasConnected: true, saidGoodbye: false, hungUp: false, silent: true);

        Assert.Equal(SessionEnd.Silent, silent);
        Assert.Equal(SessionEnd.Lost, SessionHost.EndOf(admitted: true, wasConnected: true, saidGoodbye: false, hungUp: false));
    }

    [Fact]
    public void AGoodbyeNeverCounts()
    {
        Assert.Equal(SessionEnd.Goodbye, SessionHost.EndOf(admitted: true, wasConnected: true, saidGoodbye: true, hungUp: false));
        Assert.Equal(AutoLockState.Idle, After(admitted: true, wasConnected: true, saidGoodbye: true, hungUp: false));
    }

    [Fact]
    public void AHangUpFromThisLaptopNeverCounts()
    {
        Assert.Equal(AutoLockState.Idle, After(admitted: true, wasConnected: true, saidGoodbye: false, hungUp: true));
    }

    [Fact]
    public void AReplacedPhoneNeverCounts()
    {
        Assert.Equal(SessionEnd.Replaced, SessionHost.EndOf(admitted: true, wasConnected: false, saidGoodbye: false, hungUp: false));
        Assert.Equal(AutoLockState.Idle, After(admitted: true, wasConnected: false, saidGoodbye: false, hungUp: false));
    }

    [Fact]
    public void ASessionNeverAdmittedNeverCounts()
    {
        Assert.Equal(AutoLockState.Idle, After(admitted: false, wasConnected: false, saidGoodbye: false, hungUp: false));
    }
}
