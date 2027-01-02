using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The handshake as a laptop runs it, over in-memory streams: what the phone says is written out beforehand, what
/// the laptop sends is read back as frames, the owner's answer and the server's word are flags, and the lockout's
/// clock is moved by hand. A phone stream that runs dry ends the read the way a closed socket does, so a handshake
/// that reads when it should not fails the test.
/// </summary>
public sealed class HandshakeTests : IDisposable
{
    private const string Phone = "(AA:BB:CC:DD:EE:FF)";

    private static readonly Hello CurrentHello = new(ProtocolConstants.Version);
    private static readonly HelloAck Ack = new(ProtocolConstants.Version);
    private static readonly PinAnswer Right = new(new Pin("123456"));
    private static readonly PinAnswer Wrong = new(new Pin("654321"));

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly MemoryStream output = new();
    private readonly List<string> logs = [];
    private readonly List<LaptopStatus> statuses = [];
    private readonly TrustStore trust;

    // Milliseconds on the PIN store's clock, moved by hand.
    private long time;

    private bool ownerSaysYes = true;
    private bool serverTakesIt = true;

    // The session's own end: a hold or a hang-up cancels it, and run by the owner's question while it is open.
    private readonly CancellationTokenSource ended = new();
    private Action? whileAsking;
    private int asked;
    private int admitted;

    // What the phone had been sent when the server was asked to let it take over.
    private List<Frame> sentBeforeAdmitted = [];

    public HandshakeTests() => trust = new TrustStore(Path.Combine(dir, "trusted-phone.txt"));

    // One iteration, as in PinStoreTests: the real work factor would take most of a second per answer. A new store
    // is at level 1 with no PIN, as a fresh install is.
    private PinStore PinAtLevel(int level)
    {
        var store = new PinStore(dir, () => time, 1);
        if (level > 1)
        {
            Assert.True(store.SetPin("123456"));
            Assert.True(store.SetLevel(level));
        }

        return store;
    }

    private void TrustThePhone() => Assert.True(trust.Admit(Phone, () => true));

    private bool Connect(PinStore pin, params Frame[] phone)
    {
        using var said = new MemoryStream();
        foreach (var frame in phone)
        {
            said.Write(FrameCodec.Encode(frame));
        }

        return Connect(pin, said.ToArray());
    }

    // Giving up is a no-op here: these phones never go silent, they run dry, and the timers fire a minute in.
    private bool Connect(PinStore pin, byte[] said)
    {
        output.SetLength(0);
        using var input = new MemoryStream(said);
        var live = Run(new FrameStream(input, output), pin, () => { });
        Assert.Equal(input.Length, input.Position);
        return live;
    }

    private bool Run(FrameStream frames, PinStore pin, Action giveUp, TimeSpan? helloTimeout = null, TimeSpan? pinTimeout = null) =>
        Handshake.Run(
            frames,
            Phone,
            trust,
            pin,
            (address, cancel) =>
            {
                Assert.Equal(Phone, address);
                Assert.Equal(ended.Token, cancel);
                asked++;
                whileAsking?.Invoke();
                return ownerSaysYes;
            },
            () =>
            {
                admitted++;
                sentBeforeAdmitted = Sent();
                return serverTakesIt;
            },
            statuses.Add,
            logs.Add,
            giveUp,
            ended.Token,
            helloTimeout,
            pinTimeout);

    private List<Frame> Sent()
    {
        using var sent = new MemoryStream(output.ToArray());
        var reader = new FrameStream(sent, Stream.Null);
        List<Frame> frames = [];
        while (sent.Position < sent.Length)
        {
            frames.Add(reader.ReadFrame());
        }

        return frames;
    }

    [Fact]
    public void AFirstFrameThatIsNotHelloClosesWithNothingSent()
    {
        Assert.False(Connect(PinAtLevel(1), new Ping(1)));
        Assert.Empty(Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
    }

    [Fact]
    public void ABulkHelloDecodesWithItsVersion()
    {
        var bytes = FrameCodec.Encode(new BulkHello(ProtocolConstants.Version));
        Assert.Equal(new BulkHello(ProtocolConstants.Version), FrameCodec.Decode(bytes[0], bytes.AsSpan(1)));
        Assert.Throws<InvalidDataException>(() => FrameCodec.Decode(0x05, [0, 0, 0, 0, 1]));
    }

    // The transfer socket's side of the handshake: the same call, with the host's word on whether a phone is connected.
    private HandshakeOutcome Attach(PinStore pin, Func<bool> hasLiveSession, params Frame[] phone) =>
        Attach(pin, hasLiveSession, LinkKind.Network, phone);

    private HandshakeOutcome Attach(PinStore pin, Func<bool> hasLiveSession, LinkKind kind, params Frame[] phone) =>
        Open(pin, hasLiveSession, null, kind, phone);

    private HandshakeOutcome AttachMedia(PinStore pin, LinkKind kind, MediaHello hello, Func<byte, bool> attachMedia) =>
        Open(pin, null, attachMedia, kind, hello);

    private HandshakeOutcome Open(PinStore pin, Func<bool>? hasLiveSession, Func<byte, bool>? attachMedia, LinkKind kind, params Frame[] phone) =>
        Open(pin, hasLiveSession, attachMedia, kind, remote: false, phone);

    private HandshakeOutcome Open(PinStore pin, Func<bool>? hasLiveSession, Func<byte, bool>? attachMedia, LinkKind kind, bool remote, params Frame[] phone)
    {
        output.SetLength(0);
        using var said = new MemoryStream();
        foreach (var frame in phone)
        {
            said.Write(FrameCodec.Encode(frame));
        }

        said.Position = 0;
        var outcome = Handshake.Open(
            new FrameStream(said, output),
            Phone,
            trust,
            pin,
            (_, _) =>
            {
                asked++;
                return ownerSaysYes;
            },
            () =>
            {
                admitted++;
                sentBeforeAdmitted = Sent();
                return serverTakesIt;
            },
            statuses.Add,
            logs.Add,
            () => { },
            ended.Token,
            hasLiveSession: hasLiveSession,
            linkKind: kind,
            attachMedia: attachMedia,
            remote: remote);
        Assert.Equal(said.Length, said.Position);
        return outcome;
    }

    private HandshakeOutcome ConnectRemote(PinStore pin, params Frame[] phone) =>
        Open(pin, null, null, LinkKind.Network, remote: true, phone);

    private void AssertNothingWasDecidedAboutTheOwner()
    {
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
        Assert.Empty(statuses);
        Assert.Empty(trust.TrustedPhones);
    }

    [Fact]
    public void ABulkHelloOverBluetoothIsRefusedWithoutAskingTheHost()
    {
        var outcome = Attach(
            PinAtLevel(1),
            () => throw new InvalidOperationException("asked"),
            LinkKind.Bluetooth,
            new BulkHello(ProtocolConstants.Version));

        Assert.Equal(HandshakeOutcome.Refused, outcome);
        Assert.Empty(Sent());
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Fact]
    public void ABulkHelloWithNoConnectedPhoneIsRefusedAndSentNothing()
    {
        var consulted = 0;
        var outcome = Attach(
            PinAtLevel(1),
            () =>
            {
                consulted++;
                return false;
            },
            new BulkHello(ProtocolConstants.Version));

        Assert.Equal(HandshakeOutcome.Refused, outcome);
        Assert.Equal(1, consulted);
        Assert.Empty(Sent());
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Fact]
    public void ABulkHelloAttachesWithoutTrustPinOrAdmissionAtTheStrictestLevel()
    {
        // Not trusted, PIN level 3, and still no question, no PIN frame, no take-over and no status line.
        var outcome = Attach(PinAtLevel(3), () => true, new BulkHello(ProtocolConstants.Version));

        Assert.Equal(HandshakeOutcome.Bulk, outcome);
        Assert.Equal([Ack], Sent());
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Fact]
    public void ABulkHelloOfAnotherVersionIsRefusedWithoutAskingTheHost()
    {
        var outcome = Attach(PinAtLevel(1), () => throw new InvalidOperationException("asked"), new BulkHello((byte)(ProtocolConstants.Version + 1)));

        Assert.Equal(HandshakeOutcome.Refused, outcome);
        Assert.Empty(Sent());
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Fact]
    public void AHostThatSaysNoLiveSessionRefusesEachBulkItIsAsked()
    {
        // The host answers false for the second socket of a session that already holds one.
        var answers = new Queue<bool>([true, false]);
        Assert.Equal(HandshakeOutcome.Bulk, Attach(PinAtLevel(1), answers.Dequeue, new BulkHello(ProtocolConstants.Version)));
        Assert.Equal(HandshakeOutcome.Refused, Attach(PinAtLevel(1), answers.Dequeue, new BulkHello(ProtocolConstants.Version)));
        Assert.Empty(Sent());
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Fact]
    public void ARunThatKnowsNoTransferSocketRefusesABulkHello()
    {
        TrustThePhone();
        Assert.False(Connect(PinAtLevel(1), new BulkHello(ProtocolConstants.Version)));
        Assert.Empty(Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
    }

    [Fact]
    public void ABulkSocketThatFailsBeforeAnyFrameDecidesNothing()
    {
        Assert.Throws<EndOfStreamException>(() => Attach(PinAtLevel(1), () => true));
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Fact]
    public void AMediaHelloAttachesWithoutTrustPinOrAdmissionWhenTheHostSaysSo()
    {
        var outcome = AttachMedia(PinAtLevel(3), LinkKind.Network, new MediaHello(ProtocolConstants.Version, 1), stream => stream == 1);

        Assert.Equal(HandshakeOutcome.Media, outcome);
        Assert.Equal([Ack], Sent());
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Theory]
    [InlineData(1, false, false)]
    [InlineData(1, true, true)]
    [InlineData(0, false, true)]
    public void AMediaHelloIsRefusedAndSentNothing(int versionOffset, bool bluetooth, bool hostSaysYes)
    {
        // Offset 1 is this version; 0 is the one before it.
        var hello = new MediaHello((byte)(ProtocolConstants.Version - 1 + versionOffset), 1);

        var outcome = AttachMedia(PinAtLevel(1), bluetooth ? LinkKind.Bluetooth : LinkKind.Network, hello, _ => hostSaysYes);

        Assert.Equal(HandshakeOutcome.Refused, outcome);
        Assert.Empty(Sent());
        AssertNothingWasDecidedAboutTheOwner();
    }

    [Theory]
    [InlineData(true, (byte)0x57)]
    [InlineData(true, (byte)0x58)]
    [InlineData(true, (byte)0x59)]
    [InlineData(true, (byte)0x5A)]
    [InlineData(true, (byte)0x32)]
    [InlineData(true, (byte)0x3D)]
    [InlineData(false, (byte)0x00)]
    [InlineData(false, (byte)0x05)]
    [InlineData(false, (byte)0x01)]
    public void OnlyTransferFramesAreLegalOnABulkSocket(bool legal, byte kind)
    {
        Frame frame = kind switch
        {
            0x32 => new Text((byte)TextKind.XferFolder, "1/1/a"),
            0x3D => new Text((byte)TextKind.XferStop, "1"),
            0x57 => new XferBegin(1, 10, "a"),
            0x58 => new XferChunk(1, 0, new byte[1]),
            0x59 => new XferEnd(1, new byte[32]),
            0x5A => new XferStatus(1, 0, 0),
            0x00 => new Hello(ProtocolConstants.Version),
            0x05 => new BulkHello(ProtocolConstants.Version),
            _ => new Ping(1),
        };
        Assert.Equal(legal, Handshake.IsLegalOnBulk(frame));
    }

    [Fact]
    public void AnotherVersionIsToldThisOneAndClosedBeforeTheOwnerIsAsked()
    {
        Assert.False(Connect(PinAtLevel(1), new Hello(ProtocolConstants.Version - 1)));
        Assert.Equal([Ack], Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
        Assert.Single(statuses, LaptopStatus.RefusedProtocol(ProtocolConstants.Version - 1, ProtocolConstants.Version));
    }

    [Fact]
    public void ARefusedPhoneIsClosedWithoutHelloAck()
    {
        ownerSaysYes = false;

        Assert.False(Connect(PinAtLevel(3), CurrentHello));
        Assert.Empty(Sent());
        Assert.Equal(1, asked);
        Assert.Equal(0, admitted);
    }

    [Fact]
    public void ATrustedPhoneAtLevelOneIsAdmittedWithNoPinFrames()
    {
        TrustThePhone();

        Assert.True(Connect(PinAtLevel(1), CurrentHello));
        Assert.Equal([Ack], Sent());
        Assert.Equal(0, asked);
        Assert.Equal(1, admitted);
        Assert.Empty(sentBeforeAdmitted);
    }

    [Fact]
    public void ARefusedConnectionDoesNotStampWhenThePhoneLastConnected()
    {
        ownerSaysYes = false;
        Assert.False(Connect(PinAtLevel(1), CurrentHello));
        Assert.Null(trust.Connections.Get(Phone));
    }

    // Its own test: a decline starts a 30 s quiet period, so a yes straight after it would be refused unasked.
    [Fact]
    public void AVerifiedConnectionStampsWhenThePhoneLastConnected()
    {
        var before = DateTimeOffset.UtcNow.AddSeconds(-1);
        Assert.True(Connect(PinAtLevel(1), CurrentHello));
        Assert.True(trust.Connections.Get(Phone) >= before);
    }

    [Fact]
    public void AnUnknownPhoneIsAskedAboutBeforeThePinAndAdmittedOnlyAfterIt()
    {
        Assert.True(Connect(PinAtLevel(3), CurrentHello, Right));
        Assert.Equal(1, asked);
        Assert.Equal([new PinRequest(5, 0)], sentBeforeAdmitted);
        Assert.Equal([new PinRequest(5, 0), Ack], Sent());
    }

    [Fact]
    public void LevelTwoAsksAnUnknownPhoneOnceThenRemembersIt()
    {
        var pin = PinAtLevel(2);

        Assert.True(Connect(pin, CurrentHello, Right));
        Assert.Equal([new PinRequest(5, 0), Ack], Sent());

        Assert.True(Connect(pin, CurrentHello));
        Assert.Equal([Ack], Sent());
        Assert.Equal(1, asked);
        Assert.Equal(2, admitted);
    }

    [Fact]
    public void LevelThreeAsksEveryTime()
    {
        TrustThePhone();
        var pin = PinAtLevel(3);

        Assert.True(Connect(pin, CurrentHello, Right));
        Assert.Equal([new PinRequest(5, 0), Ack], Sent());

        Assert.True(Connect(pin, CurrentHello, Right));
        Assert.Equal([new PinRequest(5, 0), Ack], Sent());
        Assert.Equal(2, admitted);
    }

    [Fact]
    public void LevelOneRemoteAsksPinWhenSet()
    {
        TrustThePhone();
        var pin = PinAtLevel(1);
        Assert.True(pin.SetPin("123456"));

        Assert.Equal(HandshakeOutcome.Live, ConnectRemote(pin, CurrentHello, Right));
        Assert.Equal([new PinRequest(5, 0), Ack], Sent());
        Assert.Equal(0, asked);
        Assert.Equal(1, admitted);
    }

    [Fact]
    public void LevelOneLanDoesNotAskPinEvenWhenSet()
    {
        TrustThePhone();
        var pin = PinAtLevel(1);
        Assert.True(pin.SetPin("123456"));

        Assert.True(Connect(pin, CurrentHello));
        Assert.Equal([Ack], Sent());
        Assert.Equal(0, asked);
        Assert.Equal(1, admitted);
    }

    [Fact]
    public void LevelOneRemoteWithNoPinSetRefuses()
    {
        TrustThePhone();
        var pin = PinAtLevel(1);

        Assert.Equal(HandshakeOutcome.Refused, ConnectRemote(pin, CurrentHello, Right));
        Assert.Equal([new PinRequest(5, 0)], Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
    }

    [Fact]
    public void LevelTwoVerifiedRemoteStillAsksPin()
    {
        TrustThePhone();
        var pin = PinAtLevel(2);
        Assert.True(Connect(pin, CurrentHello, Right));
        Assert.True(Connect(pin, CurrentHello));
        Assert.Equal([Ack], Sent());

        Assert.Equal(HandshakeOutcome.Live, ConnectRemote(pin, CurrentHello, Right));
        Assert.Equal([new PinRequest(5, 0), Ack], Sent());
        Assert.Equal(3, admitted);
    }

    [Fact]
    public void LevelOneRemoteLockedOutIsRefused()
    {
        TrustThePhone();
        var pin = PinAtLevel(3);
        Assert.False(Connect(pin, CurrentHello, Wrong, Wrong, Wrong, Wrong, Wrong));
        Assert.True(pin.SetLevel(1));

        Assert.Equal(HandshakeOutcome.Refused, ConnectRemote(pin, CurrentHello));
        Assert.Equal([new PinRequest(0, 30)], Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
    }

    [Fact]
    public void UntrustedRemoteIsRefusedWithoutAskingTrust()
    {
        var pin = PinAtLevel(1);
        Assert.True(pin.SetPin("123456"));

        Assert.Equal(HandshakeOutcome.Refused, ConnectRemote(pin, CurrentHello));
        Assert.Empty(Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
        Assert.False(trust.Refuses(Phone));
    }

    [Fact]
    public void PlayerTwoOnlyRemoteIsRefusedWithoutAskingTrust()
    {
        Assert.True(trust.Grant(Phone, playerTwoOnly: true));
        var pin = PinAtLevel(1);
        Assert.True(pin.SetPin("123456"));

        Assert.Equal(HandshakeOutcome.Refused, ConnectRemote(pin, CurrentHello));
        Assert.Empty(Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
    }

    [Fact]
    public void WrongPinsCountDownThenLockOutAfterFiveWithoutEverAdmitting()
    {
        TrustThePhone();
        var pin = PinAtLevel(3);

        Assert.False(Connect(pin, CurrentHello, Wrong, Wrong, Wrong, Wrong, Wrong));
        Assert.Equal(
            [new PinRequest(5, 0), new PinRequest(4, 0), new PinRequest(3, 0), new PinRequest(2, 0), new PinRequest(1, 0), new PinRequest(0, 30)],
            Sent());
        Assert.Equal(0, admitted);
        // The fifth wrong PIN reached the lock-out, and the phone is told that, not merely that the PIN was wrong.
        Assert.Contains(LaptopStatus.RefusedLockedOut, statuses);
        Assert.DoesNotContain(LaptopStatus.RefusedPin, statuses);
    }

    [Fact]
    public void ALockedOutPhoneIsToldSoAndClosedBeforeTheOwnerIsAsked()
    {
        var pin = PinAtLevel(3);
        TrustThePhone();
        Assert.False(Connect(pin, CurrentHello, Wrong, Wrong, Wrong, Wrong, Wrong));

        // Forgotten since, so a question would be asked if the lock-out did not come first.
        Assert.True(trust.Forget());
        time += 10_000;

        Assert.False(Connect(pin, CurrentHello));
        Assert.Equal([new PinRequest(0, 20)], Sent());
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
        Assert.Contains(LaptopStatus.RefusedLockedOut, statuses);
    }

    [Fact]
    public void AnotherFrameWhileWaitingForThePinCloses()
    {
        TrustThePhone();
        var pin = PinAtLevel(3);

        Assert.Throws<InvalidDataException>(() => Connect(pin, CurrentHello, new Ping(1)));
        Assert.Equal([new PinRequest(5, 0)], Sent());
        Assert.Equal(0, admitted);
        Assert.Equal(5, pin.AttemptsLeft(Phone));
    }

    [Fact]
    public void ADigitAboveNineClosesWithoutCountingAsAnAttempt()
    {
        TrustThePhone();
        var pin = PinAtLevel(3);
        byte[] said = [.. FrameCodec.Encode(CurrentHello), 0x04, 1, 2, 3, 4, 5, 10];

        // A protocol error, as docs/PROTOCOL.md puts it: it tests no PIN, so it costs the phone no try.
        Assert.Throws<InvalidDataException>(() => Connect(pin, said));
        Assert.Equal([new PinRequest(5, 0)], Sent());
        Assert.Equal(0, admitted);
        Assert.Equal(5, pin.AttemptsLeft(Phone));
    }

    [Fact]
    public void AServerThatWillNotTakeThePhoneGetsNoHelloAck()
    {
        TrustThePhone();
        serverTakesIt = false;

        Assert.False(Connect(PinAtLevel(1), CurrentHello));
        Assert.Empty(Sent());
        Assert.Equal(1, admitted);
    }

    [Fact]
    public void ASilentPhoneIsGivenUpOn()
    {
        using var closed = new ManualResetEventSlim();
        using var input = new SilentAfter([], closed);

        Assert.Throws<EndOfStreamException>(() => Run(new FrameStream(input, output), PinAtLevel(1), closed.Set, TimeSpan.FromMilliseconds(50)));
        Assert.True(closed.IsSet);
        Assert.Contains(logs, line => line.Contains("no HELLO", StringComparison.Ordinal));
        Assert.Empty(Sent());
    }

    [Fact]
    public void AHelloThatArrivesAsTheTimerGivesUpGoesNoFurther()
    {
        // The race at the deadline, made certain: the HELLO comes in only once giveUp has closed the link. Going on
        // would put a dead link to the owner, and at level 1 hand it the live session.
        using var closed = new ManualResetEventSlim();
        using var input = new SilentAfter([], closed, FrameCodec.Encode(CurrentHello));

        Assert.False(Run(new FrameStream(input, output), PinAtLevel(1), closed.Set, TimeSpan.FromMilliseconds(1)));
        Assert.True(closed.IsSet);
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
        Assert.Empty(Sent());
    }

    [Fact]
    public void APhoneThatNeverAnswersThePinIsGivenUpOn()
    {
        TrustThePhone();
        using var closed = new ManualResetEventSlim();
        using var input = new SilentAfter(FrameCodec.Encode(CurrentHello), closed);

        Assert.Throws<EndOfStreamException>(() => Run(new FrameStream(input, output), PinAtLevel(3), closed.Set, pinTimeout: TimeSpan.FromMilliseconds(50)));
        Assert.True(closed.IsSet);
        Assert.Contains(logs, line => line.Contains("no PIN", StringComparison.Ordinal));
        Assert.Equal([new PinRequest(5, 0)], Sent());
        Assert.Equal(0, admitted);
    }

    [Fact]
    public void NoLogOrStatusLineHoldsTheDigits()
    {
        var pin = PinAtLevel(3);
        Connect(pin, CurrentHello, Wrong, Right);
        Connect(pin, CurrentHello, Wrong, Wrong, Wrong, Wrong, Wrong);
        Connect(pin, CurrentHello);

        Assert.NotEmpty(logs);
        Assert.NotEmpty(statuses);
        Assert.DoesNotContain(
            logs.Concat(statuses.Select(status => status.Text)),
            line => line.Contains("123456", StringComparison.Ordinal) || line.Contains("654321", StringComparison.Ordinal));
    }

    [Fact]
    public void ASessionEndedBetweenHelloAndTheQuestionIsNeverAsked()
    {
        ended.Cancel();

        Assert.Throws<OperationCanceledException>(() => Connect(PinAtLevel(1), CurrentHello));
        Assert.Equal(0, asked);
        Assert.Equal(0, admitted);
        Assert.Empty(Sent());

        // Not taken as the owner declining it, and not left asking: the next phone is asked as usual.
        Assert.False(trust.Refuses(Phone));
    }

    [Fact]
    public void ASessionEndedUnderAnOpenQuestionIsRefusedEvenOnAYes()
    {
        whileAsking = ended.Cancel;

        Assert.Throws<OperationCanceledException>(() => Connect(PinAtLevel(1), CurrentHello));
        Assert.Equal(1, asked);
        Assert.Equal(0, admitted);
        Assert.Empty(Sent());
        Assert.Empty(trust.TrustedPhones);
        Assert.False(trust.Refuses(Phone));
    }

    public void Dispose()
    {
        ended.Dispose();
        output.Dispose();
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    /// <summary>
    /// A phone that says <paramref name="said"/> and then nothing: the read blocks until the link is closed, and then
    /// ends, which is what closing a socket does to a blocked read. Bytes in <paramref name="late"/> are read after
    /// the close and before the end, as a frame already on its way when the link was closed would be.
    /// </summary>
    private sealed class SilentAfter(byte[] said, ManualResetEventSlim closed, byte[]? late = null) : Stream
    {
        private readonly byte[] afterClose = late ?? [];
        private int position;
        private bool waited;

        public override bool CanRead => true;

        public override bool CanSeek => false;

        public override bool CanWrite => false;

        public override long Length => throw new NotSupportedException();

        public override long Position
        {
            get => throw new NotSupportedException();
            set => throw new NotSupportedException();
        }

        public override int Read(byte[] buffer, int offset, int count)
        {
            var source = waited ? afterClose : said;
            if (position < source.Length)
            {
                var n = Math.Min(count, source.Length - position);
                Array.Copy(source, position, buffer, offset, n);
                position += n;
                return n;
            }

            if (waited)
            {
                return 0;
            }

            closed.Wait(TimeSpan.FromSeconds(10));
            waited = true;
            position = 0;
            return Read(buffer, offset, count);
        }

        public override void Flush()
        {
        }

        public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();

        public override void SetLength(long value) => throw new NotSupportedException();

        public override void Write(byte[] buffer, int offset, int count) => throw new NotSupportedException();
    }
}
