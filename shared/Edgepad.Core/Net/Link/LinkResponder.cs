using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Security.Cryptography;
using Edgepad.Protocol;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>A network link that came through: the encrypted stream to read frames from, and who is on the other end.</summary>
internal sealed record LinkResult(Stream Secure, string Address, string PhoneName, bool JustPaired);

/// <summary>
/// The laptop's half of pairing: a window that names the phone and asks the owner to type the code the phone shows.
/// It must not block. Exactly one of the callbacks may be called, from any thread: the digits typed, or the owner
/// cancelling. The question it returns is then told how the typed code went.
/// </summary>
internal interface IPairingPrompt
{
    IPairingQuestion Show(string phoneName, Action<string> onTyped, Action onOwnerCancelled);

    /// <summary>
    /// As above, with where the request came from (<see cref="PairingText.SourceOf"/>) for a prompt that shows it. A
    /// prompt that does not just ignores it.
    /// </summary>
    IPairingQuestion Show(string phoneName, string? source, Action<string> onTyped, Action onOwnerCancelled) =>
        Show(phoneName, onTyped, onOwnerCancelled);
}

/// <summary>
/// One pairing question on screen. After the owner types a code it is told either <see cref="Mismatched"/>, or
/// <see cref="Finished"/> (with <see cref="Matched"/> before it when the code matched), each at most once, from any
/// thread, never blocking. Disposing it takes down a question still asking for the code; once it has been told an
/// outcome, the window stays up to show it.
/// </summary>
internal interface IPairingQuestion : IDisposable
{
    /// <summary>The code matched and the phone was told so; now the phone's owner confirms on the phone.</summary>
    void Matched();

    /// <summary>One sentence on what the phone will be able to do, told once, right after the question is shown.</summary>
    void Allows(string sentence)
    {
    }

    /// <summary>The code matched and the pairing is refused all the same, for the reason given.</summary>
    void Refused(string reason)
    {
    }

    /// <summary>The code typed is not the one the phone shows; nothing was paired.</summary>
    void Mismatched();

    /// <summary>The pairing ended after the code was typed: paired, or not (no confirmation, or a Forget).</summary>
    void Finished(bool paired);
}

/// <summary>What the pairing window says once the code is typed, the same on Windows and Linux.</summary>
internal static class PairingText
{
    /// <summary>What a phone being trusted will be able to do, for the trust question and the pairing windows.</summary>
    public static string Access(bool playerTwoOnly) => playerTwoOnly ? CoreStrings.Access_PlayerTwo : CoreStrings.Access_Full;

    public static string Mismatched => CoreStrings.Pairing_Mismatched;

    public static string TimedOut => CoreStrings.Pairing_TimedOut;

    public static string Warning => CoreStrings.Pairing_Warning;

    public static string NotFinished => CoreStrings.Pairing_NotFinished;

    public static string FullControl => CoreStrings.Pairing_FullControl;

    /// <summary>Says that the pairing takes the place of one already there, under its name when it has one.</summary>
    public static string Replaces(string name) =>
        name.Length > 0 ? CoreStrings.Pairing_ReplacesNamed.Fill(name) : CoreStrings.Pairing_Replaces;

    public static string Matched(string phoneName) => CoreStrings.Pairing_Matched.Fill(phoneName);

    public static string Paired(string phoneName) => CoreStrings.Pairing_Paired.Fill(phoneName);

    /// <summary>
    /// "from 192.168.1.23, over Wi-Fi", "over USB" or "on your network", by the local adapter whose subnet holds the
    /// address; null when there is no address. A tethered phone connects from its own address on the tether subnet,
    /// not the loopback, so the adapter is what tells USB apart. Looked up once per pairing request, never per frame.
    /// </summary>
    public static string? SourceOf(IPAddress? address)
    {
        if (address is null) return null;
        var ip = HostAddress.Unmapped(address);
        return Describe(ip, AdapterFor(ip) is { } nic ? WayOf(nic.Name, nic.Description, nic.NetworkInterfaceType) : null);
    }

    /// <summary>The source line for an address and how it arrived (<see cref="WayOf"/>); null way reads "on your network".</summary>
    public static string Describe(IPAddress ip, string? way) => CoreStrings.Source_From.Fill(ip, way ?? CoreStrings.Source_OnNetwork);

    /// <summary>
    /// "over USB" for a USB tether adapter (RNDIS or NCM; Linux names them usb0 or rndis0), "over Wi-Fi" for a wireless
    /// one, otherwise null.
    /// </summary>
    public static string? WayOf(string name, string description, NetworkInterfaceType type)
    {
        if (description.Contains("NDIS", StringComparison.OrdinalIgnoreCase)
            || description.Contains("NCM", StringComparison.Ordinal)
            || name.StartsWith("usb", StringComparison.OrdinalIgnoreCase)
            || name.StartsWith("rndis", StringComparison.OrdinalIgnoreCase))
        {
            return CoreStrings.Source_OverUsb;
        }

        return type == NetworkInterfaceType.Wireless80211 ? CoreStrings.Source_OverWifi : null;
    }

    private static NetworkInterface? AdapterFor(IPAddress ip)
    {
        if (ip.AddressFamily != AddressFamily.InterNetwork) return null;
        var target = BitConverter.ToUInt32(ip.GetAddressBytes());
        try
        {
            foreach (var nic in NetworkInterface.GetAllNetworkInterfaces())
            {
                foreach (var unicast in nic.GetIPProperties().UnicastAddresses)
                {
                    if (unicast.Address.AddressFamily != AddressFamily.InterNetwork) continue;
                    var mask = BitConverter.ToUInt32(unicast.IPv4Mask.GetAddressBytes());
                    if (mask != 0 && (BitConverter.ToUInt32(unicast.Address.GetAddressBytes()) & mask) == (target & mask)) return nic;
                }
            }
        }
        catch (NetworkInformationException)
        {
            // No adapter list: the line falls back to "on your network".
        }

        return null;
    }
}

/// <summary>
/// Everything a laptop does with a network connection before its first frame: EDGL1, in the cleartext messages of
/// <see cref="LinkWire"/>, ending in an encrypted <see cref="SecureStream"/> or in nothing.
///
/// INFO answers who this laptop is and closes. PAIR runs an ephemeral P-256 exchange in which the phone commits to
/// its key before it sees the laptop's, so a relay in the middle cannot steer both legs to one code; the phone then
/// shows six digits from the transcript, and the owner types them here. The laptop proves it matched before the
/// phone proves anything, and only after the phone's own proof is the phone trusted and its pairing key kept.
/// Nothing in a pairing is decided by the phone alone: any device on the network can run the exchange and work out
/// its own code, but only the owner at this laptop can type it. RESUME mixes that key into a fresh exchange,
/// and both ends prove they hold it.
///
/// Every wait for the phone ends through <c>giveUp</c>, which must close the link so the blocked read ends, as in
/// <see cref="Handshake"/>. Null, or any exception, means the caller closes <c>raw</c>. Nothing secret is logged:
/// not the code, not a key, only the phone's link address.
/// </summary>
internal static class LinkResponder
{
    /// <summary>How long the phone may take over each message.</summary>
    public static readonly TimeSpan MessageTimeout = TimeSpan.FromSeconds(10);

    /// <summary>How long the owner has to type the code.</summary>
    public static readonly TimeSpan OwnerTimeout = TimeSpan.FromSeconds(60);

    private enum OwnerAnswer
    {
        Typed,
        Cancelled,
        TimedOut,
        Ended,
        PeerGone,
    }

    // How often a pairing prompt checks that the phone is still there.
    private static readonly TimeSpan PeerPoll = TimeSpan.FromMilliseconds(250);

    // The phone's own wait for the confirmation starts before the owner types the code here, so ours runs this much
    // longer: a yes at the end of the phone's minute must not land after the laptop gave up.
    private static readonly TimeSpan ConfirmGrace = TimeSpan.FromSeconds(5);

    /// <summary>The address a network phone goes by in the trust file, the PIN gate and the log.</summary>
    public static string AddressOf(byte[] phoneId) => "link:" + Convert.ToHexStringLower(phoneId);

    /// <summary>
    /// Whether the phone at the other end of <paramref name="socket"/> has hung up, for <c>peerGone</c>. Reads no
    /// byte, so the confirmation that may follow is not stolen: readable with nothing to read is an orderly close.
    /// </summary>
    public static bool HungUp(Socket socket)
    {
        try
        {
            return socket.Poll(0, SelectMode.SelectRead) && socket.Available == 0;
        }
        catch (Exception e) when (e is SocketException or ObjectDisposedException)
        {
            return true;
        }
    }

    public static LinkResult? Accept(
        Stream raw,
        LinkIdentity self,
        PairedLinks paired,
        PairingLimiter limiter,
        IPairingPrompt prompt,
        TrustStore trust,
        Action<string> log,
        Action giveUp,
        CancellationToken ended,
        TimeSpan? messageTimeout = null,
        TimeSpan? ownerTimeout = null,
        Func<bool>? refusing = null,
        IPAddress? remote = null,
        Func<bool>? peerGone = null,
        QrPairing? qr = null)
    {
        var wait = messageTimeout ?? MessageTimeout;
        var body = ReadWithin(raw, wait, "request", log, giveUp);
        if (body is null)
        {
            return null;
        }

        switch (LinkWire.DecodeRequest(body))
        {
            case UnsupportedRequest unsupported:
                LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusUnsupported));
                log($"Refused a network phone on link version {unsupported.Version}; this laptop speaks {LinkWire.LinkVersion}");
                return null;

            case InfoRequest:
                LinkWire.Write(raw, LinkWire.InfoReply(self.Id, ProtocolConstants.Version, self.Name));
                return null;

            case PairRequest pair:
                // While the owner holds phones off (a Forget, the Security window), no pairing may even start.
                if (refusing?.Invoke() == true)
                {
                    LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusBusy));
                    log($"Refused to pair {AddressOf(pair.PhoneId)}: the owner is changing security settings, or this laptop is forgetting its phones");
                    return null;
                }

                // The owner left "Pair with a QR code" off: no QR pairing at all, whatever the phone holds.
                if (pair.Qr && qr?.Allowed != true)
                {
                    LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusQrGone));
                    log($"Refused to pair {AddressOf(pair.PhoneId)} by QR code: pairing with a QR code is off on this laptop");
                    return null;
                }

                // A QR pairing needs a QR code showing here now: an old one, or none, is refused before any key moves.
                if (pair.Qr && qr?.Showing != true)
                {
                    LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusQrGone));
                    log($"Refused to pair {AddressOf(pair.PhoneId)} by QR code: no QR code is showing on this laptop");
                    return null;
                }

                return Pair(raw, pair, self, paired, limiter, prompt, trust, log, giveUp, wait, ownerTimeout ?? OwnerTimeout, remote, peerGone ?? (() => false), qr, ended);

            case ResumeRequest resume:
                return Resume(raw, resume, self, paired, log, giveUp, wait);

            default:
                return null;
        }
    }

    /// <summary>
    /// <see cref="Accept"/> for a connection from the relay: a RESUME of a pairing already made, and nothing else.
    /// INFO and PAIR, by code or by QR, are refused here without ever reaching the code that would answer them, so no
    /// one can pair or ask who this laptop is from away.
    /// </summary>
    public static LinkResult? AcceptResume(Stream raw, LinkIdentity self, PairedLinks paired, string expected, Action<string> log, Action giveUp, TimeSpan? messageTimeout = null)
    {
        var wait = messageTimeout ?? MessageTimeout;
        var body = ReadWithin(raw, wait, "request", log, giveUp);
        if (body is null)
        {
            return null;
        }

        var request = LinkWire.DecodeRequest(body);
        if (request is ResumeRequest resume)
        {
            // Not a byte back: an answer to any other phone id would tell the relay's operator which ids are paired.
            if (!string.Equals(AddressOf(resume.PhoneId), expected, StringComparison.Ordinal))
            {
                log("Remote access: dropped a phone that is not the one this connection waited for");
                return null;
            }

            return Resume(raw, resume, self, paired, log, giveUp, wait);
        }

        LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusUnsupported));
        log("Refused a phone from away that asked for something else than to resume its pairing");
        return null;
    }

    private static LinkResult? Pair(
        Stream raw,
        PairRequest request,
        LinkIdentity self,
        PairedLinks paired,
        PairingLimiter limiter,
        IPairingPrompt prompt,
        TrustStore trust,
        Action<string> log,
        Action giveUp,
        TimeSpan wait,
        TimeSpan ownerWait,
        IPAddress? remote,
        Func<bool> peerGone,
        QrPairing? qr,
        CancellationToken ended)
    {
        var address = AddressOf(request.PhoneId);

        // Keyed by address, never by phone id or name: those are the phone's to choose. An IPv4 phone reaches a
        // dual-stack socket as ::ffff:a.b.c.d, the same host as a.b.c.d, and fe80::1%3 is the same host as fe80::1.
        // Never keyed by /64: a LAN shares one, so a refusal earned by one device would hit the owner's phone.
        var host = remote is null ? null : HostAddress.Key(remote).ToString();
        if (!limiter.TryBegin(host))
        {
            LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusBusy));
            log($"Refused to pair {address}: another pairing is under way, or pairing is held off after failed or unanswered attempts");
            return null;
        }

        // Read before anything else: a Forget moves them, and a pairing that outlives one keeps and trusts nothing.
        var trustGeneration = trust.Generation;
        var pairedGeneration = paired.Generation;

        // What the phone gets is settled before anything is shown; a QR pairing takes what its code was shown with.
        int? promised = request.Qr ? null : trust.Restrictions;
        var playerTwoOnly = !request.Qr && trust.WouldBePlayerTwoOnly(address);

        // Only a wrong code, a commitment that does not open, a bad confirmation or an invalid key counts against the
        // lock. A cancel or an unanswered wait holds this host off instead; only one after the prompt is shown spends
        // the hour's prompts. Anything else before the prompt, an exception too, is not counted.
        var outcome = PairingOutcome.Abandoned;
        byte[]? prk = null;
        IPairingQuestion? question = null;

        // Set once a QR pairing has taken the code's secret: the window is then told how the code was spent.
        var spent = false;

        // Set once the window has said the code matched: from then on it is told how the pairing ended, whatever ends it.
        var matched = false;
        var name = PhoneLabel.Shown(request.Name);

        // Set once the trust store has promised this pairing that the address gets no full control meanwhile.
        var reserved = false;

        // Asked before anything is sent that makes the phone keep a key: refused later, the phone would hold a key this
        // laptop does not, and its old one would be gone.
        bool MayKeep()
        {
            if (!playerTwoOnly)
            {
                return true;
            }

            reserved = trust.TryReservePlayerTwo(address);
            if (!reserved)
            {
                outcome = PairingOutcome.Abandoned;
                log($"Refused to pair {address} as player 2: it is already trusted with full control, or the trusted phones cannot be read");
                // Not marked means it is the full control, not the file, that stands in the way.
                if (!trust.IsPlayerTwoOnly(address))
                {
                    question?.Refused(PairingText.FullControl);
                }
            }

            return reserved;
        }

        bool ForgottenSince() => trust.Generation != trustGeneration || paired.Generation != pairedGeneration;

        LinkResult? Forgotten()
        {
            outcome = PairingOutcome.Abandoned;
            log($"Did not pair {address}: the trusted phones were forgotten while it was pairing");
            return null;
        }

        try
        {
            using var own = LinkCrypto.NewKeyPair();
            var nonce = RandomNumberGenerator.GetBytes(LinkWire.NonceLength);
            LinkWire.Write(raw, LinkWire.PairOffer(self.Id, self.Name, own.PublicKey, nonce));

            var revealed = ReadWithin(raw, wait, "key", log, giveUp);
            if (revealed is null)
            {
                outcome = PairingOutcome.Silent;
                return null;
            }

            var (phonePublic, phoneNonce) = LinkWire.DecodeReveal(revealed);
            if (!LinkCrypto.TagsEqual(LinkCrypto.Commit(phonePublic, phoneNonce), request.Commit))
            {
                outcome = PairingOutcome.Failed;
                log($"Refused to pair {address}: its key is not the one it committed to");
                return null;
            }

            var mode = request.Qr ? LinkWire.ModeQrPair : LinkWire.ModePair;
            var transcript = LinkCrypto.PairTranscript(request.PhoneId, self.Id, request.NameField, LinkWire.NameField(self.Name), phonePublic, phoneNonce, own.PublicKey, nonce, mode);
            var shared = LinkCrypto.Agree(own, phonePublic);
            try
            {
                prk = LinkCrypto.PairPrk(transcript, shared);
            }
            finally
            {
                CryptographicOperations.ZeroMemory(shared);
            }

            if (request.Qr)
            {
                // The QR code on this screen stands in for the owner typing a code: the phone proves it read the
                // code's secret, for this transcript only, and the laptop proves the same back. Only a right proof
                // spends the code: a wrong one leaves it showing for the owner's phone, and counts as a failure.
                var proof = ReadWithin(raw, wait, "QR proof", log, giveUp);
                if (proof is null)
                {
                    outcome = PairingOutcome.Silent;
                    return null;
                }

                // A malformed proof is a wrong proof: it counts as a failure, rather than throwing past the lockout.
                byte[]? tag;
                try
                {
                    tag = LinkWire.DecodeTag(proof);
                }
                catch (InvalidDataException)
                {
                    tag = null;
                }

                var showing = false;
                var secret = qr?.TakeIf(
                    s =>
                    {
                        // Under the code's lock, so it is this code's answer and not a newer one's.
                        playerTwoOnly = qr.PlayerTwoOnly;
                        promised = qr.Promised;
                        return tag is not null && LinkCrypto.TagsEqual(tag, LinkCrypto.QrPhoneProof(s, transcript));
                    },
                    out showing);
                if (secret is null)
                {
                    if (!showing)
                    {
                        log($"Did not pair {address}: the QR code ran out or was closed while it was pairing");
                        return null;
                    }

                    outcome = PairingOutcome.Failed;
                    log($"Refused to pair {address}: its proof is not from the QR code on this laptop's screen");
                    return null;
                }

                spent = true;
                try
                {
                    if (ForgottenSince())
                    {
                        return Forgotten();
                    }

                    if (!MayKeep())
                    {
                        return null;
                    }

                    LinkWire.Write(raw, LinkWire.Tag(LinkCrypto.QrLaptopProof(secret, transcript)));
                }
                finally
                {
                    CryptographicOperations.ZeroMemory(secret);
                }

                return Keep(prk);
            }

            var asked = new TaskCompletionSource<string?>(TaskCreationOptions.RunContinuationsAsynchronously);
            question = prompt.Show(name, PairingText.SourceOf(remote), digits => asked.TrySetResult(digits), () => asked.TrySetResult(null));
            // The id is one already paired: pairing again takes that entry's place, and the owner is told before typing.
            var idPairing = Convert.ToHexStringLower(request.PhoneId);
            var old = paired.List().Where(pairing => string.Equals(pairing.Id, idPairing, StringComparison.OrdinalIgnoreCase)).ToList();
            var access = PairingText.Access(playerTwoOnly);
            question.Allows(old.Count == 0 ? access : $"{access}\n{PairingText.Replaces(PhoneLabel.Clean(old[0].Name))}");

            // From here the prompt is up: any end not named below (a read that fails or times out after the code) is an
            // unanswered prompt and holds this host off, or a phone could raise the prompt, drop out and raise it again.
            outcome = PairingOutcome.TimedOut;
            var (answer, typed) = AwaitOwner(asked, ownerWait, peerGone, ended);
            switch (answer)
            {
                case OwnerAnswer.Cancelled:
                    outcome = PairingOutcome.Cancelled;
                    log($"The owner cancelled pairing {address}");
                    return null;
                case OwnerAnswer.PeerGone:
                    // The phone cancelled or dropped out: the prompt is withdrawn at once (the finally below), not
                    // left up for the owner's whole wait. Not counted toward the lock, but the host is held off as for
                    // an unanswered prompt: otherwise a phone could raise the prompt, hang up and raise it again at once.
                    outcome = PairingOutcome.TimedOut;
                    log($"Stopped pairing {address}: the phone hung up");
                    return null;
                case OwnerAnswer.Ended:
                    // Only the owner ends this wait (DropPending: Forget, holding phones off) or the app stopping;
                    // a phone hanging up does not, so this is not counted and holds no host off.
                    outcome = PairingOutcome.Abandoned;
                    log($"Stopped pairing {address}: the network link was closed");
                    return null;
                case OwnerAnswer.TimedOut:
                    outcome = PairingOutcome.TimedOut;
                    log($"Refused to pair {address}: no code was typed within {(int)ownerWait.TotalSeconds} s");
                    return null;
                default:
                    break;
            }

            // The owner forgot the trusted phones while this one was pairing: the later word, and the owner's, so
            // it does not count against the lock.
            if (ForgottenSince())
            {
                question.Finished(paired: false);
                return Forgotten();
            }

            // The one check that needs the owner. Until it passes, nothing that depends on it is sent.
            if (!LinkCrypto.CodeMatches(typed, LinkCrypto.Sas(transcript)))
            {
                outcome = PairingOutcome.Failed;
                question.Mismatched();
                log($"Refused to pair {address}: the code typed on this laptop is not the one that phone shows");
                return null;
            }

            if (!MayKeep())
            {
                return null;
            }

            matched = true;
            LinkWire.Write(raw, LinkWire.Tag(LinkCrypto.LaptopTag(prk, transcript, pairing: true)));
            question.Matched();

            // The phone's owner confirms too, on the phone, that this laptop said the code matched: the only check
            // that tells the phone it reached this laptop and not something in between. That takes a person, so the
            // wait is the owner's, not a message's, and the listener's per-message read deadline must not cut it short.
            var confirmed = ReadOwnerLength(raw, ownerWait + ConfirmGrace, log, giveUp);
            if (confirmed is null)
            {
                outcome = PairingOutcome.TimedOut;
                return null;
            }

            // A malformed confirmation is a wrong one, as a malformed QR proof is: it counts as a failure, rather than
            // throwing past the lockout as an unanswered prompt.
            byte[]? phoneTag;
            try
            {
                phoneTag = LinkWire.DecodeTag(confirmed);
            }
            catch (InvalidDataException)
            {
                phoneTag = null;
            }

            if (phoneTag is null || !LinkCrypto.TagsEqual(phoneTag, LinkCrypto.PhoneTag(prk, transcript, pairing: true)))
            {
                outcome = PairingOutcome.Failed;
                log($"Refused to pair {address}: it did not confirm the same keys");
                return null;
            }

            return Keep(prk);
        }
        catch (CryptographicException)
        {
            outcome = PairingOutcome.Failed;
            log($"Refused to pair {address}: its key is not a valid P-256 point");
            return null;
        }
        finally
        {
            if (prk is not null)
            {
                CryptographicOperations.ZeroMemory(prk);
            }

            if (reserved)
            {
                trust.Release(address);
            }

            if (matched)
            {
                question?.Finished(outcome == PairingOutcome.Paired);
            }

            question?.Dispose();
            limiter.End(outcome, host);
            if (spent)
            {
                qr?.Report(outcome == PairingOutcome.Paired ? name : null);
            }
        }

        // The phone proved itself, by the owner's code or by the QR code: keep its pairing key and trust it.
        LinkResult? Keep(byte[] keys)
        {
            if (ForgottenSince())
            {
                return Forgotten();
            }

            // Before the stored key is touched: the id is the phone's own choice, so a player 2 naming a full-control
            // phone's must not replace that phone's key or take its trust.
            if (playerTwoOnly && !trust.CanPairAsPlayerTwo(address))
            {
                outcome = PairingOutcome.Abandoned;
                log($"Refused to pair {address} as player 2: it is already trusted with full control, or the trusted phones cannot be read");
                return null;
            }

            var idHex = Convert.ToHexStringLower(request.PhoneId);
            var key = LinkCrypto.PairingKey(keys);
            var added = false;
            try
            {
                added = paired.Add(idHex, key, request.Name, pairedGeneration);
                if (!added)
                {
                    if (paired.Generation != pairedGeneration)
                    {
                        return Forgotten();
                    }

                    log($"Paired {address} for this connection only: the pairing could not be saved, so it will pair again next time");
                }
            }
            finally
            {
                CryptographicOperations.ZeroMemory(key);
            }

            if (!trust.Grant(address, trustGeneration, playerTwoOnly, promised))
            {
                // The key was kept a step ago: take it back, or the phone would resume with a pairing this laptop
                // never trusted it for.
                if (added && !paired.ForgetOne(idHex))
                {
                    log($"The pairing of {address} could not be removed after it could not be trusted");
                }

                if (trust.Generation != trustGeneration)
                {
                    return Forgotten();
                }

                // An unreadable disk is not the phone's fault: not counted against it.
                outcome = PairingOutcome.Abandoned;
                log($"Did not pair {address}: the trusted phones cannot be read, or it is already trusted with full control");
                return null;
            }

            outcome = PairingOutcome.Paired;
            log($"Paired {address}");
            return new LinkResult(new SecureStream(raw, keys, isPhone: false), address, name, JustPaired: true);
        }
    }

    private static LinkResult? Resume(
        Stream raw,
        ResumeRequest request,
        LinkIdentity self,
        PairedLinks paired,
        Action<string> log,
        Action giveUp,
        TimeSpan wait)
    {
        var address = AddressOf(request.PhoneId);
        if (!paired.TryGet(Convert.ToHexStringLower(request.PhoneId), out var key, out var name, out var later))
        {
            // Busy, not unknown: the phone keeps its key and says to try again, instead of dropping the pairing.
            if (later)
            {
                LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusBusy));
                log($"Refused {address} for now: its pairing key is in the keyring, which is locked or not answering");
                return null;
            }

            LinkWire.Write(raw, LinkWire.Status(LinkWire.StatusUnknownPhone));
            log($"Refused {address}: it is not paired with this laptop, or the pairings cannot be read");
            return null;
        }

        byte[]? prk = null;
        try
        {
            using var own = LinkCrypto.NewKeyPair();
            var nonce = RandomNumberGenerator.GetBytes(LinkWire.NonceLength);
            var transcript = LinkCrypto.ResumeTranscript(request.PhoneId, self.Id, request.PublicKey, request.Nonce, own.PublicKey, nonce);
            var shared = LinkCrypto.Agree(own, request.PublicKey);
            try
            {
                prk = LinkCrypto.ResumePrk(transcript, shared, key);
            }
            finally
            {
                CryptographicOperations.ZeroMemory(shared);
            }

            LinkWire.Write(raw, LinkWire.ResumeReply(own.PublicKey, nonce, LinkCrypto.LaptopTag(prk, transcript, pairing: false)));
            var confirmed = ReadWithin(raw, wait, "confirmation", log, giveUp);
            if (confirmed is null)
            {
                return null;
            }

            if (!LinkCrypto.TagsEqual(LinkWire.DecodeTag(confirmed), LinkCrypto.PhoneTag(prk, transcript, pairing: false)))
            {
                log($"Refused {address}: it does not hold the key this laptop paired it with");
                return null;
            }

            return new LinkResult(new SecureStream(raw, prk, isPhone: false), address, PhoneLabel.Shown(name), JustPaired: false);
        }
        catch (CryptographicException)
        {
            log($"Refused {address}: its key is not a valid P-256 point");
            return null;
        }
        finally
        {
            CryptographicOperations.ZeroMemory(key);
            if (prk is not null)
            {
                CryptographicOperations.ZeroMemory(prk);
            }
        }
    }

    /// <summary>
    /// Waits for whichever answer to the code question comes first: the digits, a cancel, the timer, or the link
    /// ending, or the phone hanging up (<paramref name="peerGone"/>, checked every <see cref="PeerPoll"/>). The answer
    /// is claimed once, so a click landing with the timer is either taken or ignored, never both.
    /// </summary>
    private static (OwnerAnswer Answer, string Typed) AwaitOwner(
        TaskCompletionSource<string?> answer, TimeSpan wait, Func<bool> peerGone, CancellationToken ended)
    {
        var gone = false;
        var deadline = Environment.TickCount64 + (long)wait.TotalMilliseconds;
        try
        {
            while (!answer.Task.Wait(TimeSpan.FromMilliseconds(Math.Clamp(deadline - Environment.TickCount64, 0, (long)PeerPoll.TotalMilliseconds)), ended))
            {
                if (peerGone())
                {
                    gone = true;
                    break;
                }

                if (Environment.TickCount64 >= deadline)
                {
                    break;
                }
            }
        }
        catch (OperationCanceledException)
        {
            // The link ended under the question; settled below.
        }

        _ = answer.TrySetCanceled(CancellationToken.None);

        if (ended.IsCancellationRequested)
        {
            return (OwnerAnswer.Ended, "");
        }

        if (answer.Task.IsCanceled)
        {
            return (gone ? OwnerAnswer.PeerGone : OwnerAnswer.TimedOut, "");
        }

        return answer.Task.Result is { } digits ? (OwnerAnswer.Typed, digits) : (OwnerAnswer.Cancelled, "");
    }

    /// <summary>
    /// The phone's confirmation, read as <see cref="ReadWithin"/> does over the owner's wait, which is longer than
    /// the listener's per-message read timeout on the socket: that is lifted for this read, so only
    /// <paramref name="wait"/> bounds it, and put back after.
    /// </summary>
    private static byte[]? ReadOwnerLength(Stream raw, TimeSpan wait, Action<string> log, Action giveUp)
    {
        if (!raw.CanTimeout)
        {
            return ReadWithin(raw, wait, "confirmation", log, giveUp);
        }

        var bounded = raw.ReadTimeout;
        raw.ReadTimeout = Timeout.Infinite;
        try
        {
            return ReadWithin(raw, wait, "confirmation", log, giveUp);
        }
        finally
        {
            try
            {
                raw.ReadTimeout = bounded;
            }
            catch (ObjectDisposedException)
            {
                // Given up on and closed: nothing left to bound.
            }
        }
    }

    /// <summary>
    /// The phone's next message, or null when <paramref name="wait"/> ran out first and <paramref name="giveUp"/> was
    /// called, closing the link under the read. A message landing right at the deadline is not used.
    /// </summary>
    private static byte[]? ReadWithin(Stream raw, TimeSpan wait, string what, Action<string> log, Action giveUp) =>
        ReadDeadline.TryRead(() => LinkWire.Read(raw), wait, $"Gave up on a network phone: no {what} within {(int)wait.TotalSeconds} s", log, giveUp, out var body, quietOnceGivenUp: true) ? body : null;
}
