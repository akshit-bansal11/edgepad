using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class SecondScreenRulesTests
{
    private sealed class Clock : TimeProvider
    {
        public long Ms { get; set; }

        public override long TimestampFrequency => 1000;

        public override long GetTimestamp() => Ms;
    }

    private readonly Clock clock = new();
    private readonly SecondScreenRules rules;

    public SecondScreenRulesTests() => rules = new(clock);

    private static SecondScreenAct Act(SecondScreenStep step, SecondScreenMode mode = default) => new(step, mode);

    // Time passes with the phone alive until the last moment.
    private void Pass(int ms)
    {
        clock.Ms += ms;
        rules.Alive();
    }

    private void Switched() => rules.Applied(SecondScreenMode.PhoneOnly, SecondScreenMode.PhoneOnly);

    [Fact]
    public void AKeepBeforeTheSwitchIsIgnored()
    {
        rules.Start(SecondScreenMode.Extend);
        rules.Choose(SecondScreenMode.PhoneOnly);
        Assert.False(rules.AwaitingKeep);

        rules.Keep();
        rules.Choose(SecondScreenMode.PhoneOnly);
        Switched();

        Assert.True(rules.AwaitingKeep);
        Pass(10_000);
        Assert.Equal(Act(SecondScreenStep.Apply, SecondScreenMode.Extend), rules.Tick());
    }

    [Fact]
    public void ASecondRefusalEndsInsteadOfGoingRound()
    {
        rules.Start(SecondScreenMode.Extend);
        Assert.Equal(Act(SecondScreenStep.Remove), rules.Applied(SecondScreenMode.Extend, SecondScreenMode.PhoneOnly));
        rules.Desktop(open: true);

        Assert.Equal(Act(SecondScreenStep.End), rules.Applied(SecondScreenMode.Extend, SecondScreenMode.PhoneOnly));
        Assert.Equal(SecondScreenPhase.Off, rules.Phase);
    }

    [Fact]
    public void NothingHappensBeforeTheStart()
    {
        Assert.Equal(default, rules.Choose(SecondScreenMode.Extend));
        Assert.Equal(default, rules.Observed(SecondScreenMode.PhoneOnly));
        Assert.Equal(default, rules.Applied(SecondScreenMode.Extend, SecondScreenMode.PhoneOnly));
        Assert.Equal(default, rules.Desktop(open: false));
        Assert.Equal(default, rules.Desktop(open: true));
        Assert.Equal(default, rules.Tick());
        Assert.Equal(default, rules.End());
        Assert.Equal(SecondScreenPhase.Off, rules.Phase);
    }

    [Theory]
    [InlineData((int)SecondScreenMode.Duplicate)]
    [InlineData((int)SecondScreenMode.LaptopOnly)]
    public void AStartThatWindowsRefusesEndsInsteadOfShowingSomethingElse(int shown)
    {
        var actual = (SecondScreenMode)shown;
        rules.Start(SecondScreenMode.Extend);

        Assert.Equal(Act(SecondScreenStep.End), rules.Applied(SecondScreenMode.Extend, actual));
        Assert.NotNull(rules.Failure);
        rules.Start(SecondScreenMode.Extend);
        Assert.Null(rules.Failure);
    }

    [Fact]
    public void DuplicateChosenByHandStays()
    {
        rules.Start(SecondScreenMode.Extend);
        rules.Choose(SecondScreenMode.Duplicate);

        Assert.Equal(default, rules.Applied(SecondScreenMode.Duplicate, SecondScreenMode.Duplicate));
        Assert.Null(rules.Failure);
    }

    [Fact]
    public void StartAddsOnce()
    {
        Assert.Equal(Act(SecondScreenStep.Add, SecondScreenMode.Extend), rules.Start(SecondScreenMode.Extend));
        Assert.Equal(default, rules.Start(SecondScreenMode.Duplicate));
        Assert.Equal(SecondScreenMode.Extend, rules.Mode);
    }

    [Theory]
    [InlineData((int)SecondScreenMode.LaptopOnly)]
    [InlineData((int)SecondScreenMode.Duplicate)]
    [InlineData((int)SecondScreenMode.Extend)]
    public void OtherModesAreNoTrial(int mode)
    {
        rules.Start(SecondScreenMode.Extend);

        Assert.Equal(Act(SecondScreenStep.Apply, (SecondScreenMode)mode), rules.Choose((SecondScreenMode)mode));
        Assert.Equal(SecondScreenPhase.On, rules.Phase);
    }

    [Fact]
    public void PhoneOnlyFallsBackToExtendAfterTenSeconds()
    {
        rules.Start(SecondScreenMode.Extend);
        rules.Choose(SecondScreenMode.PhoneOnly);
        Switched();

        Pass(9999);
        Assert.Equal(default, rules.Tick());
        Pass(1);

        Assert.Equal(Act(SecondScreenStep.Apply, SecondScreenMode.Extend), rules.Tick());
        Assert.Equal(SecondScreenPhase.On, rules.Phase);
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public void KeptPhoneOnlyStays(bool chosenAgain)
    {
        rules.Start(SecondScreenMode.PhoneOnly);
        Assert.Equal(SecondScreenPhase.Trial, rules.Phase);
        Switched();

        Assert.Equal(default, chosenAgain ? rules.Choose(SecondScreenMode.PhoneOnly) : rules.Keep());
        Pass(60_000);

        Assert.Equal(default, rules.Tick());
        Assert.Equal(SecondScreenMode.PhoneOnly, rules.Mode);
    }

    [Fact]
    public void WindowsOwnChoiceBecomesTheMode()
    {
        rules.Start(SecondScreenMode.Extend);

        rules.Observed(SecondScreenMode.Duplicate);
        Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Duplicate), (rules.Phase, rules.Mode));
        rules.Observed(SecondScreenMode.PhoneOnly);
        Assert.Equal((SecondScreenPhase.Trial, SecondScreenMode.PhoneOnly), (rules.Phase, rules.Mode));

        // Seeing it again does not start the ten seconds over.
        Pass(9999);
        rules.Observed(SecondScreenMode.PhoneOnly);
        Pass(1);
        Assert.Equal(Act(SecondScreenStep.Apply, SecondScreenMode.Extend), rules.Tick());
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public void ASecureDesktopTakesTheMonitorAwayInPhoneOnly(bool kept)
    {
        rules.Start(SecondScreenMode.PhoneOnly);
        if (kept)
        {
            Switched();
            rules.Keep();
        }

        Assert.Equal(Act(SecondScreenStep.Remove), rules.Desktop(open: false));
        Assert.Equal(default, rules.Desktop(open: false));
        Assert.Equal(default, rules.Observed(SecondScreenMode.LaptopOnly));
        Assert.Equal(default, rules.Choose(SecondScreenMode.PhoneOnly));
        Assert.Equal(Act(SecondScreenStep.Add, SecondScreenMode.Extend), rules.Desktop(open: true));
        Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Extend), (rules.Phase, rules.Mode));
    }

    [Fact]
    public void ASecureDesktopLeavesOtherModesAlone()
    {
        rules.Start(SecondScreenMode.Duplicate);

        Assert.Equal(default, rules.Desktop(open: false));
        Assert.Equal(default, rules.Desktop(open: true));
    }

    [Fact]
    public void AModeChosenWhileCoveredComesBack()
    {
        rules.Start(SecondScreenMode.PhoneOnly);
        rules.Desktop(open: false);
        rules.Choose(SecondScreenMode.LaptopOnly);

        Assert.Equal(Act(SecondScreenStep.Add, SecondScreenMode.LaptopOnly), rules.Desktop(open: true));
    }

    [Fact]
    public void ARefusedWayBackFromPhoneOnlyTakesTheMonitorAway()
    {
        rules.Start(SecondScreenMode.PhoneOnly);
        rules.Choose(SecondScreenMode.Extend);

        Assert.Equal(Act(SecondScreenStep.Remove), rules.Applied(SecondScreenMode.Extend, SecondScreenMode.PhoneOnly));
        Assert.Equal(SecondScreenPhase.Covered, rules.Phase);
    }

    [Fact]
    public void ARefusedModeIsReportedAsWhatIsThere()
    {
        rules.Start(SecondScreenMode.Extend);
        rules.Choose(SecondScreenMode.PhoneOnly);

        Assert.Equal(default, rules.Applied(SecondScreenMode.PhoneOnly, SecondScreenMode.Extend));
        Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Extend), (rules.Phase, rules.Mode));
    }

    [Theory]
    [InlineData((int)SecondScreenMode.Extend, false)]
    [InlineData((int)SecondScreenMode.PhoneOnly, false)]
    [InlineData((int)SecondScreenMode.PhoneOnly, true)]
    public void FiveSecondsWithoutThePhoneEnds(int mode, bool covered)
    {
        rules.Start((SecondScreenMode)mode);
        if (covered)
        {
            rules.Desktop(open: false);
        }

        clock.Ms += 4999;
        Assert.Equal(default, rules.Tick());
        clock.Ms += 1;

        Assert.Equal(Act(SecondScreenStep.End), rules.Tick());
        Assert.Equal(SecondScreenPhase.Off, rules.Phase);
    }

    [Fact]
    public void EndIsFinalUntilTheNextStart()
    {
        rules.Start(SecondScreenMode.PhoneOnly);
        rules.Desktop(open: false);

        Assert.Equal(Act(SecondScreenStep.End), rules.End());
        Assert.Equal(default, rules.Desktop(open: true));
        Assert.Equal(default, rules.Choose(SecondScreenMode.Extend));
        Assert.Equal(Act(SecondScreenStep.Add, SecondScreenMode.Extend), rules.Start(SecondScreenMode.Extend));
    }
}
