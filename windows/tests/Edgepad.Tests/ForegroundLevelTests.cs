using Edgepad.Injection;
using Xunit;

namespace Edgepad.Tests;

public sealed class ForegroundLevelTests
{
    private const int Medium = 0x2000;
    private const int High = 0x3000;
    private const uint Other = 4;

    private readonly uint me = (uint)Environment.ProcessId;
    private int? mine = Medium;
    private int? theirs = High;
    private nint window = 1;
    private int looked;

    private ForegroundLevel Front() => new(
        () => (window, Other),
        process =>
        {
            if (process == me)
            {
                return mine;
            }

            looked++;
            return theirs;
        });

    [Theory]
    [InlineData(Medium, High, false)]
    [InlineData(Medium, Medium, true)]
    [InlineData(Medium, null, true)]
    [InlineData(null, High, true)]
    [InlineData(High, High, true)]
    public void InputGetsThroughUnlessTheWindowInFrontIsHigher(int? own, int? front, bool taken)
    {
        (mine, theirs) = (own, front);

        Assert.Equal(taken, InputInjector.Taken([], _ => true, Front()));
    }

    [Fact]
    public void WhatSendInputRefusesIsStillRefused()
    {
        theirs = Medium;

        Assert.False(InputInjector.Taken([], _ => false, Front()));
    }

    [Fact]
    public void TheWindowInFrontIsLookedAtOnce()
    {
        var front = Front();

        Assert.True(front.Higher());
        Assert.True(front.Higher());
        Assert.Equal(1, looked);

        (window, theirs) = (2, Medium);
        Assert.False(front.Higher());
        Assert.Equal(2, looked);
    }

    [Fact]
    public void NoWindowInFrontIsNotHigher()
    {
        window = 0;

        Assert.False(Front().Higher());
    }

    [Fact]
    public void AReleaseSwallowedByAnElevatedWindowIsSentAgain()
    {
        var front = Front();
        var sent = 0;
        bool Send(NativeInput[] batch) => InputInjector.Taken(
            batch,
            _ =>
            {
                sent++;
                return true;
            },
            front);
        var owed = new OwedReleases(Send, timed: false);
        using var injector = new InputInjector(Send, owed);
        theirs = Medium;
        injector.Key(0x41, true);

        (window, theirs) = (2, High);
        injector.Key(0x41, false);
        Assert.Equal(1, injector.RefusedBatches);

        (window, theirs) = (3, Medium);
        owed.Retry();
        owed.Retry();
        Assert.Equal(3, sent);
    }

    [Fact]
    public void ThisProcesssOwnLevelCanBeRead() => Assert.NotNull(ForegroundLevel.Read((uint)Environment.ProcessId));
}
