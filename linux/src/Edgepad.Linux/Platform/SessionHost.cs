using System.Collections.Concurrent;
using Edgepad.Bluetooth;
using Edgepad.Dispatch;
using Edgepad.Net;
using Edgepad.Security;
using Edgepad.Trust;

namespace Edgepad.Platform;

/// <summary>
/// Serves one phone at a time over whatever link it arrived on, with the Windows hand-off rules
/// (<see cref="Admission{T}"/>). <paramref name="onEnded"/> is told after each session has ended, so the caller can
/// say what is true now.
/// </summary>
internal sealed partial class SessionHost(
    TrustStore trust,
    PinStore pin,
    Func<string, CancellationToken, bool> askTrust,
    LinkIdentity identity,
    Action<LaptopStatus> onStatus,
    Action onEnded,
    Func<bool> takesGuest) : IDisposable
{
    // Joined at exit so each session's own cleanup, which releases held keys and buttons, gets to run.
    private static readonly TimeSpan ExitGrace = TimeSpan.FromSeconds(2);

    private readonly Admission<LinuxSession> admission = Admission<LinuxSession>.For(trust, takesGuest, session => session.End(SessionEnd.Goodbye));

    private readonly Lock gate = new();

    // The admitted session, set under gate in the same step as the admission itself. A transfer socket attaches to this and
    // to nothing else: never to a candidate, which Admission.Sessions would also list.
    private LinuxSession? connected;

    // Network sockets that have not yet said which they are (a phone's HELLO or a transfer socket's BULK_HELLO), with their
    // phone's address. Bounded like TcpLinkListener's unauthenticated sockets, whose count ends once the link layer has
    // proved the phone's key, before this host sees the socket.
    private readonly Dictionary<LinuxSession, string> awaiting = [];

    /// <summary>The connected phone's address, or null.</summary>
    public string? CurrentAddress => admission.CurrentAddress;

    /// <summary>Whether a hold or a quiet period refuses new connections right now; no pairing may start then.</summary>
    public bool IsRefusing => admission.IsRefusing;

    // How the owner reads each phone: its name and the way it came (a Wi-Fi or USB phone's address is a string of hex),
    // as the connected status that names it. Only phones a pairing or a resume let through get here, so it grows with
    // this laptop's own phones, not with whoever opens a socket.
    private readonly ConcurrentDictionary<string, LaptopStatus> shown = new(StringComparer.OrdinalIgnoreCase);

    /// <summary>What the owner reads for <paramref name="address"/>: the phone's name and the way it came; an address as it is until the phone has reported once.</summary>
    public string Shown(string address) => shown.TryGetValue(address, out var phone) ? phone.PhoneLine : address;

    /// <summary>The connected status for <paramref name="address"/>, "Connected to Pixel · Bluetooth".</summary>
    public LaptopStatus Connected(string address) =>
        shown.TryGetValue(address, out var phone) ? phone : LaptopStatus.Connected(address, PhoneWay.Bluetooth);

    /// <summary>The status line for <paramref name="link"/>'s session, naming the phone as <see cref="Shown"/> does.</summary>
    private Action<LaptopStatus> StatusFor(IPhoneLink link)
    {
        var address = link.Address;
        if (link.Kind == LinkKind.Network)
        {
            // The link does not say Wi-Fi or USB, so neither is claimed.
            PhoneName.Remember(address, link.Label);
            shown[address] = LaptopStatus.Connected(link.Label, PhoneWay.WifiOrUsb);
            return status => onStatus(status.For(link.Label, PhoneWay.WifiOrUsb));
        }

        // The phone's own name, asked here on the session's thread: the D-Bus thread that accepts the link must not wait.
        return status =>
        {
            var name = PhoneName.Of(address) ?? address;
            shown[address] = LaptopStatus.Connected(name, PhoneWay.Bluetooth);
            onStatus(status.For(name, PhoneWay.Bluetooth));
        };
    }

    /// <summary>
    /// Must not block: the session runs on a thread of its own. True when the link was taken; false when it was
    /// refused, and the link is then already released.
    /// </summary>
    public bool Accept(IPhoneLink link)
    {
        var address = link.Address;

        // A device this laptop already knows it will refuse is turned away before it costs a thread. Nothing that
        // gets past this touches the connected phone yet: that waits for the handshake's onAdmitted.
        var refusal = admission.Refusal(address);
        if (refusal is null && trust.Refuses(address))
        {
            refusal = $"Refused {address} without disturbing the connected phone: the owner is being asked about a phone "
                + "or just declined this one, or the trust file cannot be read";
        }

        if (refusal is not null)
        {
            Log.Write(refusal);
            link.Release();
            return false;
        }

        // Input state belongs to one connection: its own virtual keyboard and pad, destroyed when the session ends.
        // The keyboard is made only once the handshake admits the phone, so a refused one never shows a device.
        // Until the session starts, nothing else disposes the platform: a session that never runs never reaches
        // the finally that releases its input, so its worker thread is this method's to end.
        var platform = new LinuxPlatform();
        LinuxSession session;
        try
        {
            var dispatcher = new Dispatcher(platform, platform) { MediaSwitch = platform.SwitchMedia, Annotating = () => platform.Annotating };
            session = new LinuxSession(
                link,
                trust,
                pin,
                askTrust,
                dispatcher,
                platform.Dispose,
                platform.ProbePad,
                platform.StartReporting,
                () => LinuxPlatform.Shared,
                identity,
                StatusFor(link),
                admitted =>
                {
                    if (!OnAdmitted(admitted))
                    {
                        return false;
                    }

                    // A guest drives its pad only, so it gets no virtual keyboard or mouse.
                    if (!admitted.Guest)
                    {
                        platform.Open();
                    }

                    return true;
                },
                OnSessionEnded,
                LiveFor);
            session.Primary = admission.Primary;
            var seated = session;
            session.PlaceFree = () => admission.MayPromote(seated);

            // CONTROL 15, only where this laptop can lock, and only from the connected phone: never from a candidate or a
            // replaced one still unwinding.
            if (LinuxAutoLock.Available)
            {
                var own = session;
                dispatcher.AutoLock = on =>
                {
                    if (ReferenceEquals(Live(), own))
                    {
                        LinuxAutoLock.Shared.SetEnabled(on);
                    }
                };
                dispatcher.PhoneNamed = address =>
                {
                    if (ReferenceEquals(Live(), own))
                    {
                        LinuxAutoLock.Shared.Named(address);
                    }
                };
            }
        }
        catch
        {
            platform.Dispose();
            throw;
        }

        platform.NotifyRequested = session.SetNotify;
        var tooMany = link.Kind == LinkKind.Network && !TryAwait(session, address);
        if (tooMany || !admission.AddCandidate(session, address))
        {
            Log.Write(tooMany ? $"Refused {address}: too many sockets from it are waiting to say what they are" : $"Refused {address}: Edgepad is quitting, or the owner is changing security settings");
            Forget(session);
            session.Dispose();
            platform.Dispose();
            return false;
        }

        session.LiveForMedia = LiveForMedia;
        session.Start();
        return true;
    }

    // Counted and added under one lock, so two sockets arriving together cannot both take the last place.
    private bool TryAwait(LinuxSession session, string address)
    {
        lock (gate)
        {
            var fromAddress = awaiting.Values.Count(a => string.Equals(a, address, StringComparison.OrdinalIgnoreCase));
            if (!CanAwait(awaiting.Count, fromAddress))
            {
                return false;
            }

            awaiting[session] = address;
            return true;
        }
    }

    private void Forget(LinuxSession session)
    {
        lock (gate)
        {
            _ = awaiting.Remove(session);
        }
    }

    /// <summary>Whether another socket may wait for its first frame: the same limits as the link listener's unauthenticated ones.</summary>
    internal static bool CanAwait(int total, int fromAddress) =>
        total < TcpLinkListener.MaxUnauthenticated && fromAddress < TcpLinkListener.MaxUnauthenticatedPerHost;

    /// <summary>
    /// The session a transfer socket may attach to (<c>hasLiveSession</c>, D-BULK): the one admitted for exactly this socket's
    /// address, still running, and holding no transfer socket yet. Reserved for the caller on the way out. Null otherwise.
    /// This never creates, replaces or admits a session and never calls <see cref="OnAdmitted"/>, and it never reads
    /// <c>Admission.Sessions</c>, which lists candidates too. The socket has said it is a transfer socket, so it stops
    /// counting against the sockets still to identify themselves.
    /// </summary>
    private LinuxSession? LiveFor(LinuxSession bulk)
    {
        LinuxSession? live;
        lock (gate)
        {
            _ = awaiting.Remove(bulk);
            live = connected;
            // Primary, so a socket from the guest's phone attaches to nothing.
            if (live is null || !ReferenceEquals(admission.Primary(bulk.Address), live))
            {
                return null;
            }
        }

        // A session that ended is disposed before it is cleared here, and a disposed one refuses.
        return live.ReserveBulk(bulk) ? live : null;
    }

    private LinuxSession? Live()
    {
        lock (gate)
        {
            return connected;
        }
    }

    /// <summary>Queues files for the connected phone; false when none is connected. The batch shows on <see cref="LinuxTransfers.Feed"/>.</summary>
    public bool Enqueue(IReadOnlyList<string> paths) => Live()?.Enqueue(paths) == true;

    /// <summary>The connected phone's own notification switches are off, as far as it has said.</summary>
    public bool NotifyOffOnPhone => Live()?.NotifyOffOnPhone == true;

    public bool PhoneNotifyOffOnPhone => Live()?.PhoneNotifyOffOnPhone == true;

    /// <summary>Holds the file moving in this direction; false when none moves or it is held.</summary>
    public bool PauseTransfer(bool sending) => Live()?.PauseTransfer(sending) == true;

    /// <summary>Releases this end's hold on the file moving in this direction.</summary>
    public bool ResumeTransfer(bool sending) => Live()?.ResumeTransfer(sending) == true;

    /// <summary>Stops what moves in this direction.</summary>
    public void StopTransfer(bool sending) => LinuxSession.Stop(Live(), sending);

    /// <summary>The connected phone's name as the owner knows it, or empty.</summary>
    public string ConnectedPhone => admission.CurrentAddress is { } address ? Connected(address).Detail : "";

    /// <summary>
    /// Ends every session of the phone at <paramref name="address"/>, the connected one and its candidates. Only bluetoothd
    /// asks, and this laptop's owner may not have, so it counts as a lost link for auto-lock.
    /// </summary>
    public void Disconnect(string address) => End(admission.Sessions(address), SessionEnd.Lost);

    /// <summary>
    /// Called by a session once trust and the PIN have said yes, just before it answers HELLO_ACK: the moment a
    /// new phone may replace the connected one.
    /// </summary>
    private bool OnAdmitted(LinuxSession session)
    {
        Forget(session);
        bool admitted;
        List<LinuxSession> replaced;
        string refusal;
        lock (gate)
        {
            admitted = admission.Admit(session, out replaced, out refusal);
            session.Guest = admitted && admission.IsGuest(session);
            // A guest is never the connected phone: no transfer socket, no auto-lock, nothing the owner sends.
            if (admitted && !session.Guest)
            {
                connected = session;
                WatchNetwork();
                // With the admission, so no other session's end can come between the two.
                LinuxAutoLock.Shared.Admitted(session.Address, () => session.LastUsedMs);
            }
        }

        if (!admitted)
        {
            Log.Write($"Refused {session.Address}: {refusal}");
            return false;
        }

        // Outside the admission lock: the replaced session's exit calls OnSessionEnded.
        foreach (var previous in replaced)
        {
            Log.Write($"{session.Address} replaced the connection with {previous.Address}");
            previous.Dispose();
        }

        return true;
    }

    /// <summary>Ends the guest, if there is one: the second-player switch was turned off.</summary>
    public void EndGuest() => admission.GuestToEnd()?.End(SessionEnd.Goodbye);

    /// <summary>
    /// Hangs up on every phone and refuses new connections until <see cref="Resume"/>. For an owner dialog that
    /// changes security: a connected phone is a keyboard, and a trusted one reconnects within seconds.
    /// </summary>
    public void HoldOff() => End(admission.HoldOff(), SessionEnd.Goodbye);

    /// <summary>Ends one <see cref="HoldOff"/>.</summary>
    public void Resume() => admission.Resume();

    /// <summary>Hangs up on every phone and refuses new connections for <paramref name="quiet"/>.</summary>
    public void HangUp(TimeSpan quiet) => End(admission.HangUp(quiet), SessionEnd.Goodbye);

    // Subscribed on the first admission, under gate. The OS says the laptop's own network went down (Wi-Fi switched off in the
    // desktop's menu, a cable out): the phone's network link then drops with no GOODBYE, and auto-lock must not take that for a
    // lost phone, as it does not for the tray's own switch (HangUpNetwork).
    private bool watchingNetwork;

    private void WatchNetwork()
    {
        if (watchingNetwork)
        {
            return;
        }

        watchingNetwork = true;
        System.Net.NetworkInformation.NetworkChange.NetworkAvailabilityChanged += (_, e) =>
        {
            if (!e.IsAvailable)
            {
                HangUpForNetworkChange();
            }
        };
        System.Net.NetworkInformation.NetworkChange.NetworkAddressChanged += (_, _) => HangUpIfAddressGone();
    }

    // With a wired network still up, switching Wi-Fi off is no "network down": the phone's own address is what has to be gone.
    private void HangUpIfAddressGone()
    {
        if (Live() is { OnNetwork: true, LocalAddress: { } address } && !UpAddresses.IsUp(address))
        {
            HangUpForNetworkChange();
        }
    }

    // Around a sleep the network goes down by itself: the phone is left to the silence watch, so auto-lock still waits for it.
    private void HangUpForNetworkChange()
    {
        if (!LinuxAutoLock.Shared.AroundSleep())
        {
            HangUpNetwork();
        }
    }

    /// <summary>
    /// Hangs up on the connected phone if Wi-Fi or USB carries it. Called before the network server stops or starts again, which
    /// closes those links: the owner is at this laptop, and auto-lock must not take it for a lost phone.
    /// </summary>
    public void HangUpNetwork()
    {
        if (Live() is { OnNetwork: true } session)
        {
            session.End(SessionEnd.Goodbye);
        }
    }

    // Outside the admission lock: each session's exit calls OnSessionEnded. A hang-up the owner made here is a
    // goodbye for auto-lock: the owner is at this laptop.
    private static void End(List<LinuxSession> sessions, SessionEnd cause)
    {
        foreach (var session in sessions)
        {
            session.End(cause);
        }
    }

    private void OnSessionEnded(LinuxSession session)
    {
        Forget(session);
        bool wasConnected;
        lock (gate)
        {
            wasConnected = ReferenceEquals(connected, session);
            if (wasConnected)
            {
                connected = null;
                // Only the admitted phone's end counts: a refused, replaced or never-admitted session is never connected
                // here. Under the lock, so the next phone's admission cannot change whose end this is.
                LinuxAutoLock.Shared.Ended(session.EndedAs, session.Address);
            }
        }

        admission.Ended(session, lost: session.EndedAs is SessionEnd.Lost or SessionEnd.Silent);
        onEnded();
    }

    public void Dispose()
    {
        // Outside any lock, because each session's exit calls OnSessionEnded. Held keys and buttons are released
        // in the session's own finally on its thread, and the process can exit before that runs. Quitting is a goodbye.
        var ending = admission.Close();
        End(ending, SessionEnd.Goodbye);
        foreach (var session in ending)
        {
            session.Join(ExitGrace);
        }
    }
}
