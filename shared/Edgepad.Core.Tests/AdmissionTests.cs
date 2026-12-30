using Edgepad.Net;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The hand-off rules, on a clock moved by hand: one connected phone, candidates that touch it only once admitted,
/// and 30 s of refusal for the phone another one took over from.
/// </summary>
public sealed class AdmissionTests
{
    private const string PhoneA = "AA:AA:AA:AA:AA:AA";
    private const string PhoneB = "BB:BB:BB:BB:BB:BB";
    private const string PhoneC = "CC:CC:CC:CC:CC:CC";
    private const long Quiet = 30_000;

    private readonly Admission<Session> admission;
    private long time = 1_000;

    public AdmissionTests() => admission = new Admission<Session>(() => time);

    [Fact]
    public void IsRefusingWhileHeldOffOrQuiet()
    {
        Assert.False(admission.IsRefusing);
        _ = admission.HoldOff();
        Assert.True(admission.IsRefusing);
        admission.Resume();
        Assert.False(admission.IsRefusing);

        _ = admission.HangUp(TimeSpan.FromSeconds(5));
        Assert.True(admission.IsRefusing);
        time += 5_000;
        Assert.False(admission.IsRefusing);
    }

    [Fact]
    public void ACandidateLeavesTheConnectedPhoneAloneUntilAdmitted()
    {
        var a = Connect(PhoneA);
        var b = new Session();
        Assert.Null(admission.Refusal(PhoneB));
        Assert.True(admission.AddCandidate(b, PhoneB));
        Assert.Equal(PhoneA, admission.CurrentAddress);

        Assert.True(admission.Admit(b, out var replaced, out _));
        Assert.Equal([a], replaced);
        Assert.Equal(PhoneB, admission.CurrentAddress);
    }

    [Fact]
    public void TheDisplacedPhoneIsRefusedFor30Seconds()
    {
        Connect(PhoneA);
        Connect(PhoneB);

        Assert.NotNull(admission.Refusal(PhoneA));
        time += Quiet - 1;
        Assert.NotNull(admission.Refusal(PhoneA));
        time += 1;
        Assert.Null(admission.Refusal(PhoneA));
    }

    [Fact]
    public void TheRefusalIgnoresCase()
    {
        Connect(PhoneA);
        Connect(PhoneB);

        Assert.NotNull(admission.Refusal(PhoneA.ToLowerInvariant()));
    }

    [Fact]
    public void TheSamePhoneReconnectingIsNotAHandOff()
    {
        var first = Connect(PhoneA);
        var second = new Session();
        admission.AddCandidate(second, PhoneA);

        Assert.True(admission.Admit(second, out var replaced, out _));
        Assert.Equal([first], replaced);
        Assert.Null(admission.Refusal(PhoneA));
    }

    [Fact]
    public void AConnectionTheDisplacedPhoneOpenedBeforeIsNotAdmitted()
    {
        Connect(PhoneA);
        var late = new Session();
        Assert.True(admission.AddCandidate(late, PhoneA));
        Connect(PhoneB);

        Assert.False(admission.Admit(late, out var replaced, out var refusal));
        Assert.Empty(replaced);
        Assert.Contains("took over", refusal, StringComparison.Ordinal);
        Assert.Equal(PhoneB, admission.CurrentAddress);
    }

    [Fact]
    public void EveryDisplacedPhoneIsRememberedNotOnlyTheLast()
    {
        Connect(PhoneA);
        Connect(PhoneB);
        Connect(PhoneC);

        Assert.NotNull(admission.Refusal(PhoneA));
        Assert.NotNull(admission.Refusal(PhoneB));
    }

    [Fact]
    public void ACandidateThatEndedIsNotAdmitted()
    {
        var a = new Session();
        admission.AddCandidate(a, PhoneA);
        Assert.False(admission.Ended(a));

        Assert.False(admission.Admit(a, out _, out _));
        Assert.Null(admission.CurrentAddress);
    }

    [Fact]
    public void OnlyTheConnectedPhoneEndingClearsIt()
    {
        var a = Connect(PhoneA);
        var stale = new Session();
        admission.AddCandidate(stale, PhoneB);

        Assert.False(admission.Ended(stale));
        Assert.Equal(PhoneA, admission.CurrentAddress);
        Assert.True(admission.Ended(a));
        Assert.Null(admission.CurrentAddress);
    }

    [Fact]
    public void SessionsFindsTheConnectedPhoneAndItsCandidates()
    {
        var a = Connect(PhoneA);
        var again = new Session();
        var other = new Session();
        admission.AddCandidate(again, PhoneA);
        admission.AddCandidate(other, PhoneB);

        var found = admission.Sessions(PhoneA);
        Assert.Equal(2, found.Count);
        Assert.Contains(a, found);
        Assert.Contains(again, found);
    }

    [Fact]
    public void CloseHandsBackEveryoneAndAdmitsNoOne()
    {
        var a = Connect(PhoneA);
        var b = new Session();
        admission.AddCandidate(b, PhoneB);

        var all = admission.Close();
        Assert.Equal(2, all.Count);
        Assert.Contains(a, all);
        Assert.Contains(b, all);
        Assert.False(admission.Admit(b, out _, out _));
        Assert.False(admission.AddCandidate(new Session(), PhoneC));
        Assert.NotNull(admission.Refusal(PhoneC));
    }

    [Fact]
    public void HoldOffHandsBackEveryoneAndRefusesUntilTheLastResume()
    {
        var a = Connect(PhoneA);
        var b = new Session();
        admission.AddCandidate(b, PhoneB);

        var ending = admission.HoldOff();
        Assert.Equal(2, ending.Count);
        Assert.Contains(a, ending);
        Assert.Contains(b, ending);
        Assert.False(admission.Admit(b, out _, out _));

        admission.HoldOff();
        Assert.NotNull(admission.Refusal(PhoneC));
        admission.Resume();
        Assert.NotNull(admission.Refusal(PhoneC));
        admission.Resume();
        Assert.Null(admission.Refusal(PhoneC));
    }

    [Fact]
    public void ExtraResumesNeverGoBelowZero()
    {
        admission.Resume();
        admission.HoldOff();
        Assert.NotNull(admission.Refusal(PhoneA));
        admission.Resume();
        Assert.Null(admission.Refusal(PhoneA));
    }

    [Fact]
    public void HangUpRefusesForTheQuietPeriodAndNeverShortensIt()
    {
        Connect(PhoneA);
        admission.HangUp(TimeSpan.FromSeconds(30));
        admission.HangUp(TimeSpan.FromSeconds(1));

        time += Quiet - 1;
        Assert.NotNull(admission.Refusal(PhoneB));
        time += 1;
        Assert.Null(admission.Refusal(PhoneB));
    }

    [Fact]
    public void ResumeDoesNotEndAQuietPeriod()
    {
        admission.HoldOff();
        admission.HangUp(TimeSpan.FromSeconds(30));
        admission.Resume();

        Assert.NotNull(admission.Refusal(PhoneB));
    }

    [Fact]
    public void AConnectionAcceptedJustBeforeAHoldIsNotAddedDuringIt()
    {
        Assert.Null(admission.Refusal(PhoneB));
        admission.HoldOff();

        Assert.False(admission.AddCandidate(new Session(), PhoneB));
        admission.Resume();
        Assert.True(admission.AddCandidate(new Session(), PhoneB));
    }

    [Fact]
    public void WithTheSwitchOffASecondPhoneStillReplacesTheFirst()
    {
        var a = Connect(PhoneA);
        var b = new Session();
        admission.AddCandidate(b, PhoneB);

        Assert.True(admission.Admit(b, out var replaced, out _));
        Assert.Equal([a], replaced);
        Assert.False(admission.IsGuest(b));
        Assert.NotNull(admission.Refusal(PhoneA));
    }

    [Fact]
    public void WithTheSwitchOnASecondPhoneIsAGuestAndNothingIsHandedOff()
    {
        admission.TakesGuest = () => true;
        var a = Connect(PhoneA);
        var b = new Session();
        admission.AddCandidate(b, PhoneB);

        Assert.True(admission.Admit(b, out var replaced, out _));
        Assert.Empty(replaced);
        Assert.True(admission.IsGuest(b));
        Assert.False(admission.IsGuest(a));
        Assert.Equal(PhoneA, admission.CurrentAddress);
        Assert.Null(admission.Refusal(PhoneA));
        Assert.Null(admission.Refusal(PhoneB));
    }

    [Fact]
    public void TheFirstPhoneReconnectingReplacesItselfAndLeavesTheGuest()
    {
        var (a, b) = Pair();
        var again = new Session();
        admission.AddCandidate(again, PhoneA.ToLowerInvariant());

        Assert.True(admission.Admit(again, out var replaced, out _));
        Assert.Equal([a], replaced);
        Assert.False(admission.IsGuest(again));
        Assert.True(admission.IsGuest(b));
    }

    [Fact]
    public void TheGuestsAddressReplacesTheGuest()
    {
        var (_, b) = Pair();
        var again = new Session();
        admission.AddCandidate(again, PhoneB);

        Assert.True(admission.Admit(again, out var replaced, out _));
        Assert.Equal([b], replaced);
        Assert.True(admission.IsGuest(again));
        Assert.False(admission.Ended(b));
        Assert.True(admission.IsGuest(again));
    }

    [Fact]
    public void AThirdPhoneIsRefused()
    {
        var (_, b) = Pair();
        var c = new Session();
        admission.AddCandidate(c, PhoneC);

        Assert.False(admission.Admit(c, out var replaced, out var refusal));
        Assert.Empty(replaced);
        Assert.Contains("player 2", refusal, StringComparison.Ordinal);
        Assert.True(admission.IsGuest(b));
        Assert.Equal(PhoneA, admission.CurrentAddress);
    }

    [Fact]
    public void WhenTheFirstPhoneLeavesTheGuestStaysAndTheNextPhoneIsTheFirst()
    {
        var (a, b) = Pair();
        Assert.True(admission.Ended(a));
        Assert.True(admission.IsGuest(b));
        Assert.Null(admission.CurrentAddress);

        var c = Connect(PhoneC);
        Assert.False(admission.IsGuest(c));
        Assert.True(admission.IsGuest(b));
        Assert.Equal(PhoneC, admission.CurrentAddress);
        Assert.Null(admission.Refusal(PhoneB));
    }

    [Fact]
    public void After30SecondsWithNoFirstPhoneTheGuestsAddressBecomesTheFirstAndEndsTheGuestSession()
    {
        var (a, b) = Pair();
        admission.Ended(a);
        time += Quiet;
        var again = new Session();
        admission.AddCandidate(again, PhoneB);

        Assert.True(admission.Admit(again, out var replaced, out _));
        Assert.Equal([b], replaced);
        Assert.False(admission.IsGuest(again));
        Assert.False(admission.IsGuest(b));
        Assert.Equal(PhoneB, admission.CurrentAddress);
    }

    [Fact]
    public void TheGuestEndingIsNotTheConnectedPhoneEnding()
    {
        var (_, b) = Pair();

        Assert.False(admission.Ended(b));
        Assert.False(admission.IsGuest(b));
        Assert.Equal(PhoneA, admission.CurrentAddress);
    }

    [Fact]
    public void HoldOffHangUpCloseAndForgetReachBothPhones()
    {
        var (a, b) = Pair();
        Assert.Equal([b], admission.Sessions(PhoneB));
        Assert.Equal([a, b], admission.HoldOff());
        admission.Resume();
        Assert.Equal([a, b], admission.HangUp(TimeSpan.Zero));
        Assert.Equal([a, b], admission.Close());
    }

    [Fact]
    public void TurningTheSwitchOffHandsBackTheGuestAndKeepsItUntilItEnded()
    {
        var (_, b) = Pair();

        Assert.Same(b, admission.GuestToEnd());
        // Still reachable until it has ended.
        Assert.Equal([b], admission.Sessions(PhoneB));
        Assert.False(admission.Ended(b));
    }

    [Fact]
    public void WithTheSwitchOffTheGuestsPhoneReconnectingEndsBothOldSessions()
    {
        var (a, b) = Pair();
        admission.TakesGuest = () => false;
        var again = new Session();
        admission.AddCandidate(again, PhoneB);

        Assert.True(admission.Admit(again, out var replaced, out _));
        Assert.Equal([a, b], replaced);
        Assert.False(admission.IsGuest(b));
        Assert.Equal(PhoneB, admission.CurrentAddress);
    }

    [Fact]
    public void ADisplacedSessionEndingLateClearsNothingNewer()
    {
        var (a, b) = Pair();
        admission.TakesGuest = () => false;
        var again = Connect(PhoneB);

        Assert.False(admission.Ended(a));
        Assert.False(admission.Ended(b));
        Assert.Equal([again], admission.Sessions(PhoneB));
        Assert.True(admission.Ended(again));
    }

    [Fact]
    public void HangingUpTwiceBeforeAnySessionEndedStillHandsBackBothPhones()
    {
        var (a, b) = Pair();
        admission.HangUp(TimeSpan.Zero);

        Assert.Equal([a, b], admission.HoldOff());
        Assert.Equal([a, b], admission.Close());
    }

    [Fact]
    public void AGuestAdmittedAsTheSwitchGoesOffIsHandedBackByTheSwitch()
    {
        // The switch is set before the guest is asked for, so an admission either ran first and is found here, or
        // reads the switch off and takes over as before.
        var (_, b) = Pair();
        admission.TakesGuest = () => false;

        Assert.Same(b, admission.GuestToEnd());
    }

    [Fact]
    public void AdmissionsAtOnceLoseNoSession()
    {
        var on = 0;
        admission.TakesGuest = () => Interlocked.Increment(ref on) % 3 != 0;
        string[] phones = [PhoneA, PhoneB, PhoneC];
        Session[] sessions = [.. Enumerable.Range(0, 300).Select(_ => new Session())];
        System.Collections.Concurrent.ConcurrentBag<Session> handedBack = [];

        Parallel.For(0, sessions.Length, i =>
        {
            var phone = phones[i % phones.Length];
            if (!admission.AddCandidate(sessions[i], phone))
            {
                handedBack.Add(sessions[i]);
                return;
            }

            // A refused session is ended by its own handshake.
            if (!admission.Admit(sessions[i], out var replaced, out _))
            {
                handedBack.Add(sessions[i]);
            }

            foreach (var old in replaced)
            {
                handedBack.Add(old);
            }
        });

        var kept = admission.Close();
        Assert.InRange(kept.Count, 1, 2);
        Assert.Equal(sessions.Length, handedBack.Count + kept.Count);
        Assert.Equal(sessions.Length, handedBack.Concat(kept).Distinct().Count());
    }

    [Fact]
    public void TheGuestGetsNoTransferOrMediaSocket()
    {
        var (a, _) = Pair();
        Assert.Same(a, admission.Primary(PhoneA.ToLowerInvariant()));
        Assert.Null(admission.Primary(PhoneB));

        // Not even once the first phone has left and the guest is the only one here.
        admission.Ended(a);
        Assert.Null(admission.Primary(PhoneB));
    }

    // What a file whose answer was lost is asked for on again (SendAgain) is what Primary names for its phone.
    [Fact]
    public void APhoneBackFromALostLinkIsPrimaryOnlyWhileItIsNotTheGuest()
    {
        var (a, b) = Pair();
        admission.Ended(a);
        Assert.Null(admission.Primary(PhoneA));
        Assert.Null(admission.Primary(PhoneB));

        var back = Connect(PhoneA);
        Assert.Same(back, admission.Primary(PhoneA));
        Assert.True(admission.IsGuest(b));
        Assert.Null(admission.Primary(PhoneB));
    }

    [Fact]
    public void SwitchingTheGuestOffHoldsItsPhoneOutSoTheFirstOneStays()
    {
        var (a, b) = Pair();
        admission.TakesGuest = () => false;
        Assert.Same(b, admission.GuestToEnd());
        admission.Ended(b);

        // Its own retry, about 2 s later, and every one up to 30 s.
        time += 2_000;
        Assert.NotNull(admission.Refusal(PhoneB));
        var retry = new Session();
        Assert.True(admission.AddCandidate(retry, PhoneB));
        Assert.False(admission.Admit(retry, out var replaced, out _));
        Assert.Empty(replaced);
        Assert.Same(a, admission.Primary(PhoneA));

        // Switched back on, it stays held, although a phone taken over from could now join as player 2.
        admission.TakesGuest = () => true;
        time += Quiet - 2_001;
        Assert.NotNull(admission.Refusal(PhoneB));
        time += 1;
        Assert.Null(admission.Refusal(PhoneB));
        Assert.Null(admission.Refusal(PhoneA));
    }

    [Fact]
    public void SwitchingTheGuestOffWithNoFirstPhoneHoldsNobody()
    {
        var (a, b) = Pair();
        admission.Ended(a);
        admission.TakesGuest = () => false;
        Assert.Same(b, admission.GuestToEnd());
        admission.Ended(b);

        Assert.Null(admission.Refusal(PhoneB));
    }

    [Fact]
    public void WhenBothDropPlayer2ReturningFirstStaysPlayer2For30Seconds()
    {
        var (a, b) = Pair();
        admission.Ended(a);
        admission.Ended(b);

        time += Quiet - 1;
        var back = Connect(PhoneB);
        Assert.True(admission.IsGuest(back));
        Assert.Null(admission.CurrentAddress);

        var first = Connect(PhoneA);
        Assert.False(admission.IsGuest(first));
        Assert.True(admission.IsGuest(back));
    }

    [Fact]
    public void APlayer2ThatDroppedIsAnOrdinaryPhoneAfter30Seconds()
    {
        var (a, b) = Pair();
        admission.Ended(a);
        admission.Ended(b);

        time += Quiet;
        Assert.False(admission.IsGuest(Connect(PhoneB)));
        Assert.Equal(PhoneB, admission.CurrentAddress);
    }

    [Fact]
    public void APhoneThatChangedTransportLeavesAsPlayer2AndReturnsAsTheFirst()
    {
        // One phone: PhoneA is its old Bluetooth address, whose session this laptop has not yet seen die; PhoneB is
        // the same phone over Wi-Fi.
        admission.TakesGuest = () => true;
        var stale = Connect(PhoneA);
        var wifi = Connect(PhoneB);
        Assert.True(admission.IsGuest(wifi));

        // Told it is the guest, the phone says goodbye. The old session ends within 35 s of its last frame, and the
        // phone comes back once, 36 s after leaving: past that and past the 30 s it is held as player 2.
        admission.Ended(wifi);
        time += 35_000;
        admission.Ended(stale);
        time += 1_000;
        var back = Connect(PhoneB);
        Assert.False(admission.IsGuest(back));
        Assert.Equal(PhoneB, admission.CurrentAddress);
    }

    [Fact]
    public void APhoneTakenOverFromMayJoinAsPlayer2AtOnce()
    {
        Connect(PhoneA);
        Connect(PhoneB);
        Assert.NotNull(admission.Refusal(PhoneA));

        admission.TakesGuest = () => true;
        Assert.Null(admission.Refusal(PhoneA));
        Assert.True(admission.IsGuest(Connect(PhoneA)));
        Assert.Equal(PhoneB, admission.CurrentAddress);
        Assert.Equal(PhoneA, admission.GuestAddress);
    }

    [Fact]
    public void APhoneTakenOverFromIsStillRefusedAsTheFirstPhone()
    {
        Connect(PhoneA);
        var b = Connect(PhoneB);
        admission.Ended(b);
        admission.TakesGuest = () => true;

        Assert.NotNull(admission.Refusal(PhoneA));
    }

    [Fact]
    public void ASeatedPlayer2CannotBecomeTheFirstByLeavingAndReturning()
    {
        var (a, b) = Pair();

        // Player 2 has been playing for minutes. The first phone drops; player 2 presses Back and taps again.
        time += 300_000;
        admission.Ended(a);
        admission.Ended(b);
        time += 2_000;

        Assert.True(admission.IsGuest(Connect(PhoneB)));
        Assert.Null(admission.CurrentAddress);
    }

    [Fact]
    public void APlayer2ThatLeavesRightAfterReconnectingIsStillPlayer2()
    {
        var (a, b) = Pair();
        time += 300_000;
        admission.Ended(b);
        time += 60_000;
        admission.Ended(Connect(PhoneB));
        admission.Ended(a);

        Assert.True(admission.IsGuest(Connect(PhoneB)));
    }

    private (Session First, Session Guest) Pair()
    {
        admission.TakesGuest = () => true;
        var a = Connect(PhoneA);
        var b = Connect(PhoneB);
        Assert.True(admission.IsGuest(b));
        return (a, b);
    }

    private void MarkB(bool switchOn = true)
    {
        admission.TakesGuest = () => switchOn;
        admission.PlayerTwoOnly = address => address == PhoneB;
    }

    [Fact]
    public void AMarkedPhoneJoinsBesideTheConnectedOneAsTheGuest()
    {
        MarkB();
        Connect(PhoneA);
        var b = Connect(PhoneB);

        Assert.True(admission.IsGuest(b));
        Assert.Equal(PhoneA, admission.CurrentAddress);
        Assert.Null(admission.Primary(PhoneB));
    }

    [Theory]
    [InlineData(0)]
    [InlineData(31_000)]
    public void AMarkedPhoneIsOnlyEverTheGuestWithNoConnectedPhone(long afterTheFirstLeft)
    {
        MarkB();
        var a = Connect(PhoneA);
        Assert.True(admission.Ended(a));
        time += afterTheFirstLeft;

        var b = Connect(PhoneB);

        Assert.True(admission.IsGuest(b));
        Assert.Null(admission.CurrentAddress);
    }

    [Fact]
    public void WithTheSwitchOffAMarkedPhoneIsRefused()
    {
        MarkB(switchOn: false);
        var b = new Session();
        Assert.NotNull(admission.Refusal(PhoneB));
        Assert.True(admission.AddCandidate(b, PhoneB));

        Assert.False(admission.Admit(b, out var replaced, out var refusal));
        Assert.Empty(replaced);
        Assert.NotEqual("", refusal);
        Assert.Null(admission.CurrentAddress);
        Assert.False(admission.IsGuest(b));
    }

    [Fact]
    public void TheOwnersPhoneArrivingAfterALoneGuestIsTheConnectedOne()
    {
        MarkB();
        var b = Connect(PhoneB);
        var a = new Session();
        Assert.True(admission.AddCandidate(a, PhoneA));

        Assert.True(admission.Admit(a, out var replaced, out _));
        Assert.Empty(replaced);
        Assert.False(admission.IsGuest(a));
        Assert.True(admission.IsGuest(b));
        Assert.Equal(PhoneA, admission.CurrentAddress);
    }

    [Fact]
    public void APhoneTrustedWhileAnotherIsConnectedWouldBeThePlayerTwo()
    {
        Assert.False(admission.JoinsAsPlayerTwo(PhoneB));
        admission.TakesGuest = () => true;
        Assert.False(admission.JoinsAsPlayerTwo(PhoneB));
        Connect(PhoneA);
        Assert.True(admission.JoinsAsPlayerTwo(PhoneB));
        Assert.True(admission.JoinsAsPlayerTwo(null));
        Assert.False(admission.JoinsAsPlayerTwo(PhoneA));
    }

    [Fact]
    public void MakingTheConnectedPhonePlayerTwoEndsItsSession()
    {
        var dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
        try
        {
            var trust = new TrustStore(Path.Combine(dir, "trusted-phone.txt"));
            var ended = new List<Session>();
            var rules = Admission<Session>.For(trust, () => true, ended.Add);
            Assert.True(trust.Grant(PhoneA));
            var a = new Session();
            Assert.True(rules.AddCandidate(a, PhoneA));
            Assert.True(rules.Admit(a, out _, out _));
            Assert.True(trust.JoinsAsPlayerTwo(PhoneB));
            Assert.False(rules.PlayerTwoOnly(PhoneA));

            Assert.True(trust.SetPlayerTwoOnly(PhoneA, true));

            Assert.Equal([a], ended);
            Assert.True(rules.PlayerTwoOnly(PhoneA));
        }
        finally
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void TheGuestMayBecomeTheFirstAtOnceWhenTheFirstPhoneLeavesOnPurpose()
    {
        var (a, b) = Pair();
        Assert.False(admission.MayPromote(b));
        admission.Ended(a, lost: false);
        Assert.True(admission.MayPromote(b));

        var again = new Session();
        Assert.True(admission.AddCandidate(again, PhoneB));
        Assert.True(admission.Admit(again, out var replaced, out _));
        Assert.Equal([b], replaced);
        Assert.False(admission.IsGuest(again));
        Assert.Equal(PhoneB, admission.CurrentAddress);
    }

    [Fact]
    public void ALostFirstPhoneKeepsItsPlaceFor30Seconds()
    {
        var (a, b) = Pair();
        admission.Ended(a);

        time += Quiet - 1;
        Assert.False(admission.MayPromote(b));
        time += 1;
        Assert.True(admission.MayPromote(b));
    }

    [Fact]
    public void TheGuestStaysWhenTheFirstPhoneIsBackInTime()
    {
        var (a, b) = Pair();
        admission.Ended(a);
        Connect(PhoneA);
        time += Quiet;

        Assert.False(admission.MayPromote(b));
    }

    [Fact]
    public void Player2ReopeningAfterTheFirstPhoneLeftIsTheFirst()
    {
        var (a, b) = Pair();
        admission.Ended(a, lost: false);
        admission.Ended(b, lost: false);

        Assert.False(admission.IsGuest(Connect(PhoneB)));
    }

    [Fact]
    public void ReopeningDoesNotRenewTheGuestMemory()
    {
        var (a, b) = Pair();
        admission.Ended(a);
        admission.Ended(b);
        time += 20_000;
        var back = Connect(PhoneB);
        Assert.True(admission.IsGuest(back));
        admission.Ended(back);
        time += 10_000;

        Assert.False(admission.IsGuest(Connect(PhoneB)));
    }

    [Fact]
    public void AMarkedPhoneIsNeverOfferedTheFirstPlace()
    {
        MarkB();
        Connect(PhoneA);
        var b = Connect(PhoneB);
        admission.Ended(admission.Primary(PhoneA)!, lost: false);

        Assert.False(admission.MayPromote(b));
    }

    private Session Connect(string address)
    {
        var session = new Session();
        Assert.True(admission.AddCandidate(session, address));
        Assert.True(admission.Admit(session, out _, out _));
        return session;
    }

    /// <summary>A stand-in session: the table only ever compares them by reference.</summary>
    private sealed class Session;
}
