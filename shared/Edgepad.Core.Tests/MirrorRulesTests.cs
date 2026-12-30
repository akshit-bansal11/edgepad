using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class MirrorRulesTests
{
    private sealed class Clock : TimeProvider
    {
        public long Ms { get; set; }

        public override long TimestampFrequency => 1000;

        public override long GetTimestamp() => Ms;
    }

    private readonly Clock clock = new();
    private readonly MirrorRules rules;

    public MirrorRulesTests() => rules = new(clock);

    private static MirrorAct Act(MirrorStep step, MirrorMode mode = default) => new(step, mode);

    // Time passes with the phone alive until the last moment.
    private void Pass(int ms)
    {
        clock.Ms += ms;
        rules.Alive();
    }

    [Fact]
    public void NothingHappensBeforeTheStart()
    {
        Assert.Equal(default, rules.Choose(MirrorMode.Extend));
        Assert.Equal(default, rules.Observed(MirrorMode.PhoneOnly));
        Assert.Equal(default, rules.Applied(MirrorMode.Extend, MirrorMode.PhoneOnly));
        Assert.Equal(default, rules.Desktop(open: false));
        Assert.Equal(default, rules.Desktop(open: true));
        Assert.Equal(default, rules.Tick());
        Assert.Equal(default, rules.End());
        Assert.Equal(MirrorPhase.Off, rules.Phase);
    }

    [Fact]
    public void StartAddsOnce()
    {
        Assert.Equal(Act(MirrorStep.Add, MirrorMode.Extend), rules.Start(MirrorMode.Extend));
        Assert.Equal(default, rules.Start(MirrorMode.Duplicate));
        Assert.Equal(MirrorMode.Extend, rules.Mode);
    }

    [Theory]
    [InlineData((int)MirrorMode.LaptopOnly)]
    [InlineData((int)MirrorMode.Duplicate)]
    [InlineData((int)MirrorMode.Extend)]
    public void OtherModesAreNoTrial(int mode)
    {
        rules.Start(MirrorMode.Extend);

        Assert.Equal(Act(MirrorStep.Apply, (MirrorMode)mode), rules.Choose((MirrorMode)mode));
        Assert.Equal(MirrorPhase.On, rules.Phase);
    }

    [Fact]
    public void PhoneOnlyFallsBackToExtendAfterTenSeconds()
    {
        rules.Start(MirrorMode.Extend);
        rules.Choose(MirrorMode.PhoneOnly);

        Pass(9999);
        Assert.Equal(default, rules.Tick());
        Pass(1);

        Assert.Equal(Act(MirrorStep.Apply, MirrorMode.Extend), rules.Tick());
        Assert.Equal(MirrorPhase.On, rules.Phase);
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public void KeptPhoneOnlyStays(bool chosenAgain)
    {
        rules.Start(MirrorMode.PhoneOnly);
        Assert.Equal(MirrorPhase.Trial, rules.Phase);

        Assert.Equal(default, chosenAgain ? rules.Choose(MirrorMode.PhoneOnly) : rules.Keep());
        Pass(60_000);

        Assert.Equal(default, rules.Tick());
        Assert.Equal(MirrorMode.PhoneOnly, rules.Mode);
    }

    [Fact]
    public void WindowsOwnChoiceBecomesTheMode()
    {
        rules.Start(MirrorMode.Extend);

        rules.Observed(MirrorMode.Duplicate);
        Assert.Equal((MirrorPhase.On, MirrorMode.Duplicate), (rules.Phase, rules.Mode));
        rules.Observed(MirrorMode.PhoneOnly);
        Assert.Equal((MirrorPhase.Trial, MirrorMode.PhoneOnly), (rules.Phase, rules.Mode));

        // Seeing it again does not start the ten seconds over.
        Pass(9999);
        rules.Observed(MirrorMode.PhoneOnly);
        Pass(1);
        Assert.Equal(Act(MirrorStep.Apply, MirrorMode.Extend), rules.Tick());
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public void ASecureDesktopTakesTheMonitorAwayInPhoneOnly(bool kept)
    {
        rules.Start(MirrorMode.PhoneOnly);
        if (kept)
        {
            rules.Keep();
        }

        Assert.Equal(Act(MirrorStep.Remove), rules.Desktop(open: false));
        Assert.Equal(default, rules.Desktop(open: false));
        Assert.Equal(default, rules.Observed(MirrorMode.LaptopOnly));
        Assert.Equal(default, rules.Choose(MirrorMode.PhoneOnly));
        Assert.Equal(Act(MirrorStep.Add, MirrorMode.Extend), rules.Desktop(open: true));
        Assert.Equal((MirrorPhase.On, MirrorMode.Extend), (rules.Phase, rules.Mode));
    }

    [Fact]
    public void ASecureDesktopLeavesOtherModesAlone()
    {
        rules.Start(MirrorMode.Duplicate);

        Assert.Equal(default, rules.Desktop(open: false));
        Assert.Equal(default, rules.Desktop(open: true));
    }

    [Fact]
    public void AModeChosenWhileCoveredComesBack()
    {
        rules.Start(MirrorMode.PhoneOnly);
        rules.Desktop(open: false);
        rules.Choose(MirrorMode.LaptopOnly);

        Assert.Equal(Act(MirrorStep.Add, MirrorMode.LaptopOnly), rules.Desktop(open: true));
    }

    [Fact]
    public void ARefusedWayBackFromPhoneOnlyTakesTheMonitorAway()
    {
        rules.Start(MirrorMode.PhoneOnly);
        rules.Choose(MirrorMode.Extend);

        Assert.Equal(Act(MirrorStep.Remove), rules.Applied(MirrorMode.Extend, MirrorMode.PhoneOnly));
        Assert.Equal(MirrorPhase.Covered, rules.Phase);
    }

    [Fact]
    public void ARefusedModeIsReportedAsWhatIsThere()
    {
        rules.Start(MirrorMode.Extend);
        rules.Choose(MirrorMode.PhoneOnly);

        Assert.Equal(default, rules.Applied(MirrorMode.PhoneOnly, MirrorMode.Extend));
        Assert.Equal((MirrorPhase.On, MirrorMode.Extend), (rules.Phase, rules.Mode));
    }

    [Theory]
    [InlineData((int)MirrorMode.Extend, false)]
    [InlineData((int)MirrorMode.PhoneOnly, false)]
    [InlineData((int)MirrorMode.PhoneOnly, true)]
    public void FiveSecondsWithoutThePhoneEnds(int mode, bool covered)
    {
        rules.Start((MirrorMode)mode);
        if (covered)
        {
            rules.Desktop(open: false);
        }

        clock.Ms += 4999;
        Assert.Equal(default, rules.Tick());
        clock.Ms += 1;

        Assert.Equal(Act(MirrorStep.End), rules.Tick());
        Assert.Equal(MirrorPhase.Off, rules.Phase);
    }

    [Fact]
    public void EndIsFinalUntilTheNextStart()
    {
        rules.Start(MirrorMode.PhoneOnly);
        rules.Desktop(open: false);

        Assert.Equal(Act(MirrorStep.End), rules.End());
        Assert.Equal(default, rules.Desktop(open: true));
        Assert.Equal(default, rules.Choose(MirrorMode.Extend));
        Assert.Equal(Act(MirrorStep.Add, MirrorMode.Extend), rules.Start(MirrorMode.Extend));
    }
}
