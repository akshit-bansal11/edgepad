using Edgepad.Platform;
using Edgepad.Security;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The Linux wiring of auto-lock: session ends and admitted phones, fed by hand into the core machine.</summary>
public sealed class LinuxAutoLockTests
{
    private const string Phone = "AA:BB:CC:DD:EE:FF";

    private readonly AutoLockMachine machine = new(() => 0L) { Enabled = true };
    private readonly LinuxAutoLock autoLock;
    private int shown;

    public LinuxAutoLockTests() => autoLock = new LinuxAutoLock(machine, () => shown++);

    [Fact]
    public void ALostLinkStartsTheCountdownAndShowsIt()
    {
        autoLock.Ended(SessionEnd.Lost, Phone);

        Assert.Equal(AutoLockState.Counting, machine.State);
        Assert.Equal(1, shown);
    }

    [Theory]
    [InlineData((int)SessionEnd.Goodbye)]
    [InlineData((int)SessionEnd.Refused)]
    [InlineData((int)SessionEnd.Replaced)]
    [InlineData((int)SessionEnd.NoHandshake)]
    public void NoOtherEndCounts(int cause)
    {
        autoLock.Ended((SessionEnd)cause, Phone);

        Assert.Equal(AutoLockState.Idle, machine.State);
        Assert.Equal(0, shown);
    }

    [Fact]
    public void TheSwitchOffNeverCounts()
    {
        autoLock.SetEnabled(false);
        autoLock.Ended(SessionEnd.Lost, Phone);

        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void TheSamePhoneBackCancels()
    {
        autoLock.Ended(SessionEnd.Lost, Phone);
        autoLock.Admitted(Phone.ToLowerInvariant());

        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void TheSamePhoneBackOverAnotherKindOfLinkCancels()
    {
        const string network = "link:00112233445566778899aabbccddeeff";

        // Bluetooth to Wi-Fi: it had said its network address.
        autoLock.Named(network);
        autoLock.Ended(SessionEnd.Lost, Phone);
        autoLock.Admitted(network);
        Assert.Equal(AutoLockState.Idle, machine.State);

        // Wi-Fi to Bluetooth: it says it once connected.
        autoLock.SetEnabled(true);
        autoLock.Ended(SessionEnd.Lost, network);
        autoLock.Admitted(Phone);
        Assert.Equal(AutoLockState.Counting, machine.State);
        autoLock.Named("link:ffffffffffffffffffffffffffffffff");
        Assert.Equal(AutoLockState.Counting, machine.State);
        autoLock.Named(network);
        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void OnlyInputAfterTheCountdownBeganCountsAsThePhoneInUse()
    {
        Assert.False(autoLock.PhoneUsedSince(100));
        var last = 100L;
        autoLock.Admitted("link:00112233445566778899aabbccddeeff", () => last);

        Assert.False(autoLock.PhoneUsedSince(100));
        last = 101;
        Assert.True(autoLock.PhoneUsedSince(100));
    }

    [Fact]
    public void AnotherPhoneDoesNotCancelAndStartsWithAutoLockOff()
    {
        autoLock.Ended(SessionEnd.Lost, Phone);
        autoLock.Admitted("11:22:33:44:55:66");

        Assert.Equal(AutoLockState.Counting, machine.State);
        Assert.False(machine.Enabled);
    }

    [Fact]
    public void AfterALockAnotherPhoneLetsTheNextLostLinkCount()
    {
        autoLock.Ended(SessionEnd.Lost, Phone);
        Assert.Equal(AutoLockVerdict.Lock, machine.Poll(long.MaxValue));

        autoLock.Admitted("11:22:33:44:55:66");
        autoLock.SetEnabled(true);
        autoLock.Ended(SessionEnd.Lost, "11:22:33:44:55:66");

        Assert.Equal(AutoLockState.Counting, machine.State);
        Assert.Equal(2, shown);
    }

    [Fact]
    public void ASuspendJustBeforeWaitsAndAnUnlockEndsIt()
    {
        autoLock.Suspending();
        autoLock.Ended(SessionEnd.Lost, Phone);
        Assert.Equal(AutoLockState.Waiting, machine.State);

        autoLock.ScreenLocked(false);
        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void WithoutSeeingInputASuspendStartsNothing()
    {
        var blind = new LinuxAutoLock(machine, () => shown++, () => false);
        blind.Suspending();
        blind.Ended(SessionEnd.Lost, Phone);

        Assert.Equal(AutoLockState.Idle, machine.State);
    }

    [Fact]
    public void ALockedScreenGetsNoCountdown()
    {
        autoLock.ScreenLocked(true);
        autoLock.Ended(SessionEnd.Lost, Phone);

        Assert.Equal(AutoLockState.Idle, machine.State);
        Assert.Equal(0, shown);
    }

    [Fact]
    public void TypingSinceTheCountdownOpenedCancels() => Assert.True(AutoLockOverlay.Touched(idleMs: 200, countingMs: 5_000, pointerMoved: false));

    [Fact]
    public void InputOnlyBeforeTheCountdownDoesNotCancel() => Assert.False(AutoLockOverlay.Touched(idleMs: 6_000, countingMs: 5_000, pointerMoved: true));

    [Fact]
    public void WithoutAnIdleSourceOnlyThePointerCancels()
    {
        Assert.True(AutoLockOverlay.Touched(idleMs: null, countingMs: 5_000, pointerMoved: true));
        Assert.False(AutoLockOverlay.Touched(idleMs: null, countingMs: 5_000, pointerMoved: false));
    }
}
