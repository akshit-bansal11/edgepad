using Edgepad.Protocol;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>
/// Everything between a phone's first byte and HELLO_ACK, in the one order that keeps it safe: the version, the
/// locked-out check, the owner's trust (asked through askTrust about a phone not trusted yet), the PIN at levels 2
/// and 3, the server's word that this phone may take over (onAdmitted), and only then HELLO_ACK. It blocks on the
/// session's read thread, and ends a silent wait through <c>giveUp</c>, which must close the link so the blocked
/// read ends. <c>ended</c> is cancelled when the session ends under the handshake (a hold, a hang-up, quitting):
/// the trust question is then never put, or is withdrawn if it is open.
///
/// <see cref="HandshakeOutcome.Live"/> means HELLO_ACK went out and the session is live; <see cref="HandshakeOutcome.Bulk"/> that a
/// transfer socket was answered (see <see cref="Attach"/>), <see cref="HandshakeOutcome.Media"/> a media socket. Refused, or any exception, means the caller closes the
/// link: nothing that comes after HELLO_ACK is reachable without it.
/// </summary>
internal static class Handshake
{
    /// <summary>
    /// How long an open socket may go without a HELLO. The read has no timeout of its own, so a paired device
    /// that connects and says nothing held this thread, and its socket, for as long as the link stayed up.
    /// </summary>
    public static readonly TimeSpan HelloTimeout = TimeSpan.FromSeconds(10);

    public static HandshakeOutcome Open(
        FrameStream frames,
        string address,
        TrustStore trust,
        PinStore pin,
        Func<string, CancellationToken, bool> askTrust,
        Func<bool> onAdmitted,
        Action<LaptopStatus> onStatus,
        Action<string> log,
        Action giveUp,
        CancellationToken ended,
        TimeSpan? helloTimeout = null,
        TimeSpan? pinTimeout = null,
        Func<bool>? hasLiveSession = null,
        LinkKind linkKind = LinkKind.Bluetooth,
        Func<byte, bool>? attachMedia = null,
        bool remote = false)
    {
        var helloWait = helloTimeout ?? HelloTimeout;

        // A HELLO landing right at the deadline is not used: going on would ask the owner to trust a dead link, and at
        // level 1 swap the live session for it. Closing the socket is what ends the blocked read; the read loop then
        // finishes the session as usual.
        if (!ReadDeadline.TryRead(frames.ReadFrame, helloWait, $"Refused {address}: no HELLO within {(int)helloWait.TotalSeconds} s", log, giveUp, out var first))
        {
            return HandshakeOutcome.Refused;
        }

        if (first is BulkHello bulk)
        {
            return Attach(frames, address, bulk, hasLiveSession, linkKind, log);
        }

        if (first is MediaHello media)
        {
            return AttachMedia(frames, address, media, attachMedia, linkKind, log);
        }

        if (first is not Hello hello)
        {
            log($"Refused {address}: no valid HELLO");
            return HandshakeOutcome.Refused;
        }

        if (hello.Version != ProtocolConstants.Version)
        {
            // Answered with this laptop's version, so the phone can say which side needs updating.
            frames.Send(new HelloAck(ProtocolConstants.Version));
            log($"Refused {address}: it speaks protocol {hello.Version}, this laptop {ProtocolConstants.Version}");
            onStatus(LaptopStatus.RefusedProtocol(hello.Version, ProtocolConstants.Version));
            return HandshakeOutcome.Refused;
        }

        // From away, only a trusted full-control phone may enter, and never via a trust question.
        if (remote && (trust.IsPlayerTwoOnly(address) || !trust.TrustedPhones.Contains(address, StringComparer.OrdinalIgnoreCase)))
        {
            log($"Refused {address}: only a trusted phone may connect from away");
            onStatus(LaptopStatus.RefusedUntrusted);
            return HandshakeOutcome.Refused;
        }

        // A phone locked out by wrong PINs is told so and closed before the owner is asked anything, so
        // guessing cannot also be a way to keep the trust question on the owner's screen.
        if (PinGate.LockedOut(address, pin, frames.Send, log, always: remote))
        {
            onStatus(LaptopStatus.RefusedLockedOut);
            return HandshakeOutcome.Refused;
        }

        // HELLO_ACK waits on the owner's answer, and a refusal closes the socket without one: the same
        // bytes a phone it did not trust has always been sent, so no phone needs to learn anything new.
        //
        // A session ended between HELLO and here (an owner's Security window holding phones off, a hang-up) is
        // never asked about: the question would sit over that window, and its asking would refuse every phone
        // after Resume. Ended while the question is open, the answer is not read, a yes included. Both throw
        // rather than answer no, so the owner is not recorded as having declined a phone they were never asked
        // about; the caller closes the link on the exception, as on any other.
        if (!trust.Admit(
            address,
            () =>
            {
                if (remote)
                {
                    return false;
                }

                ended.ThrowIfCancellationRequested();
                var yes = askTrust(address, ended);
                ended.ThrowIfCancellationRequested();
                return yes;
            }))
        {
            var trusted = string.Join(", ", trust.TrustedPhones);
            log($"Refused {address}: this laptop trusts {(trusted.Length > 0 ? trusted : "no phone yet")}");
            onStatus(LaptopStatus.RefusedUntrusted);
            return HandshakeOutcome.Refused;
        }

        // The PIN at levels 2 and 3, and on every remote session, still before onAdmitted: a phone that has not
        // given it must never be able to end the connected phone's session. Level 1 local sends nothing here.
        var pinOutcome = PinGate.Run(address, pin, frames.ReadFrame, frames.Send, log, giveUp, pinTimeout, always: remote);
        if (pinOutcome != PinOutcome.Passed)
        {
            onStatus(pinOutcome == PinOutcome.LockedOut ? LaptopStatus.RefusedLockedOut : LaptopStatus.RefusedPin);
            return HandshakeOutcome.Refused;
        }

        // Only now may this phone take over from one already connected: before trust said yes, any bonded
        // device that merely connected could end the owner's session at will.
        if (!onAdmitted())
        {
            log($"Refused {address}: trusted, but not taken now: phones are being forgotten, Edgepad is quitting, or another phone just took over");
            return HandshakeOutcome.Refused;
        }

        // Once per connection, and a failed write is logged inside and never stops it.
        trust.Connections.Record(address, DateTimeOffset.UtcNow);
        frames.Send(new HelloAck(ProtocolConstants.Version));
        log($"Connected {address}");
        onStatus(LaptopStatus.Connected(address, PhoneWay.Bluetooth));
        return HandshakeOutcome.Live;
    }

    /// <summary>
    /// How long a transfer socket may go without a frame once attached; the host holds it to this, as to <see cref="HelloTimeout"/>
    /// before, because a transfer is paced by the sender and a stalled one is a dead one.
    /// </summary>
    public static readonly TimeSpan BulkSilenceLimit = TimeSpan.FromSeconds(30);

    /// <summary>
    /// <see cref="Open"/> for a host that has no transfer socket: true only for a live phone session. A BULK_HELLO is refused,
    /// because no <c>hasLiveSession</c> is passed and a transfer socket attaches to nothing.
    /// </summary>
    public static bool Run(
        FrameStream frames,
        string address,
        TrustStore trust,
        PinStore pin,
        Func<string, CancellationToken, bool> askTrust,
        Func<bool> onAdmitted,
        Action<LaptopStatus> onStatus,
        Action<string> log,
        Action giveUp,
        CancellationToken ended,
        TimeSpan? helloTimeout = null,
        TimeSpan? pinTimeout = null) =>
        Open(frames, address, trust, pin, askTrust, onAdmitted, onStatus, log, giveUp, ended, helloTimeout, pinTimeout) == HandshakeOutcome.Live;

    /// <summary>
    /// The only frames a transfer socket may carry once attached: the four XFER frames, TEXT 50 XFER_FOLDER so a folder's
    /// announcement is ordered ahead of its first file by the same stream, and TEXT 61 XFER_STOP, ahead of its CANCELLED the
    /// same way. Anything else, and a BULK_HELLO again, closes it.
    /// </summary>
    public static bool IsLegalOnBulk(Frame frame) =>
        frame is XferBegin or XferChunk or XferEnd or XferStatus || frame is Text { Kind: (byte)TextKind.XferFolder or (byte)TextKind.XferStop };

    /// <summary>
    /// A transfer socket's whole handshake, and nothing else of the real one. It asks no trust question, asks for no PIN, never
    /// calls <c>onAdmitted</c>, never changes the status line and never touches the connected session: the phone proved its key
    /// on this socket as on the first, and trust and the PIN were passed by the session it attaches to. It only answers
    /// HELLO_ACK, and only when that session is live right now, so a transfer socket can never be a way in.
    /// </summary>
    private static HandshakeOutcome Attach(FrameStream frames, string address, BulkHello hello, Func<bool>? hasLiveSession, LinkKind linkKind, Action<string> log)
    {
        if (hello.Version != ProtocolConstants.Version)
        {
            log($"Refused {address}: its transfer socket speaks protocol {hello.Version}, this laptop {ProtocolConstants.Version}");
            return HandshakeOutcome.Refused;
        }

        if (linkKind != LinkKind.Network)
        {
            log($"Refused {address}: a transfer socket only attaches over the network");
            return HandshakeOutcome.Refused;
        }

        if (hasLiveSession?.Invoke() != true)
        {
            log($"Refused {address}: a transfer socket with no connected phone to attach to");
            return HandshakeOutcome.Refused;
        }

        frames.Send(new HelloAck(ProtocolConstants.Version));
        return HandshakeOutcome.Bulk;
    }

    /// <summary>
    /// A media socket's whole handshake, held to a transfer socket's rules: this version, the network, and no trust or PIN
    /// question. <c>attachMedia</c> is the live-session test: true only when a connected phone of this address holds a place
    /// for this stream, which this laptop offers.
    /// </summary>
    private static HandshakeOutcome AttachMedia(FrameStream frames, string address, MediaHello hello, Func<byte, bool>? attachMedia, LinkKind linkKind, Action<string> log)
    {
        if (hello.Version != ProtocolConstants.Version)
        {
            log($"Refused {address}: its media socket speaks protocol {hello.Version}, this laptop {ProtocolConstants.Version}");
            return HandshakeOutcome.Refused;
        }

        if (linkKind != LinkKind.Network)
        {
            log($"Refused {address}: a media socket only attaches over the network");
            return HandshakeOutcome.Refused;
        }

        if (attachMedia?.Invoke(hello.Kind) != true)
        {
            log($"Refused {address}: no connected phone or no such stream for its media socket");
            return HandshakeOutcome.Refused;
        }

        frames.Send(new HelloAck(ProtocolConstants.Version));
        return HandshakeOutcome.Media;
    }
}

/// <summary>How <see cref="Handshake.Open"/> ended. Only <see cref="Live"/> is a phone connected; the caller closes the link on <see cref="Refused"/>.</summary>
internal enum HandshakeOutcome
{
    Refused,

    /// <summary>HELLO_ACK went out and the session is live.</summary>
    Live,

    /// <summary>
    /// HELLO_ACK went out to a transfer socket. The host hands it to the live session of the same address, and closes it
    /// when there is none or that session already holds one; it is never a session of its own.
    /// </summary>
    Bulk,

    /// <summary>HELLO_ACK went out to a media socket; from here it carries media records, not frames.</summary>
    Media,
}
