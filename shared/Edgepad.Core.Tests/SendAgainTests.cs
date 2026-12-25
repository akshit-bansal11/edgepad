using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class SendAgainTests
{
    private readonly List<string> sent = [];
    private int asked;

    private XferCode Run(Func<string, (XferCode, bool)> send, Func<string, string?> next, CancellationToken cancel = default) =>
        SendAgain.Run(
            "first",
            link =>
            {
                sent.Add(link);
                return send(link);
            },
            next,
            cancel,
            TimeSpan.FromSeconds(2));

    [Fact]
    public void AnUnansweredFileGoesAgainOnTheNextLinkAndSaysWhatThatOneSays()
    {
        var code = Run(
            link => link == "first" ? (XferCode.SessionEnded, true) : (XferCode.Saved, false),
            _ => ++asked < 2 ? null : "second",
            TestContext.Current.CancellationToken);

        Assert.Equal(XferCode.Saved, code);
        Assert.Equal(["first", "second"], sent);
    }

    [Fact]
    public void ASecondCutBeforeAnyByteStillWaitsForTheTruth()
    {
        var code = Run(
            link => link switch
            {
                "first" => (XferCode.SessionEnded, true),
                "second" => (XferCode.SessionEnded, false),
                _ => (XferCode.Saved, false),
            },
            link => link == "first" ? "second" : "third",
            TestContext.Current.CancellationToken);

        Assert.Equal(XferCode.Saved, code);
        Assert.Equal(["first", "second", "third"], sent);
    }

    [Fact]
    public void WithNoNextLinkItFailsAsBefore() =>
        Assert.Equal(XferCode.SessionEnded, Run(_ => (XferCode.SessionEnded, true), _ => null, TestContext.Current.CancellationToken));

    [Fact]
    public void AStopEndsTheWait()
    {
        using var stop = new CancellationTokenSource();
        stop.Cancel();

        Assert.Equal(XferCode.Cancelled, Run(_ => (XferCode.SessionEnded, true), _ => null, stop.Token));
    }

    [Fact]
    public void AStopAsTheLinkComesBackSendsNothingMore()
    {
        using var stop = new CancellationTokenSource();
        var code = Run(
            _ => (XferCode.SessionEnded, true),
            _ =>
            {
                stop.Cancel();
                return "second";
            },
            stop.Token);

        Assert.Equal(XferCode.Cancelled, code);
        Assert.Equal(["first"], sent);
    }

    [Fact]
    public void AnAnsweredFileNeverWaits()
    {
        Assert.Equal(XferCode.SessionEnded, Run(_ => (XferCode.SessionEnded, false), _ => "second", TestContext.Current.CancellationToken));
        Assert.Equal(["first"], sent);
    }
}
