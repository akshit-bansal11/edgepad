using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using Edgepad.Net;
using Edgepad.Trust;

namespace Edgepad.Network;

/// <summary>
/// Takes Wi-Fi and USB phones: a <see cref="TcpLinkListener"/> for their connections and an <see cref="MdnsAdvertiser"/>
/// so they can find this laptop. Every connection runs <see cref="LinkResponder"/> on the listener's thread for it, and
/// only a link it lets through, a phone paired here or pairing now with the owner typing its code, is handed to
/// <paramref name="accept"/>. Everything else is closed. The tray decides when this runs, from <c>network.txt</c>.
/// Shared by the Windows and Linux apps; the Mac app has its own in Swift.
/// </summary>
/// <param name="accept">Takes a link the phone has proved itself on; <c>SessionHost.Accept</c> in the app.</param>
/// <param name="onPaired">Told the phone's name when a pairing has just succeeded, before that link is handed on.</param>
/// <param name="refusing">True while the owner holds phones off (a Forget, the Security window): no pairing may start then.</param>
internal sealed class NetworkServer(
    LinkIdentity identity,
    PairedLinks paired,
    TrustStore trust,
    IPairingPrompt prompt,
    Action<IPhoneLink> accept,
    Action<string> onPaired,
    Func<bool> refusing) : IDisposable
{
    // Outlives a stop and a start, so turning the listener off and on again does not lift a pairing lock.
    private readonly PairingLimiter limiter = new();

    // Taken around starting, stopping and handing a link on, so a link let through as the listener stops is either
    // closed by the stop or refused here, never handed on afterwards.
    private readonly Lock gate = new();

    // Links handed on, so stopping closes them too: the owner turning Wi-Fi and USB off means those phones as well.
    private readonly List<NetworkLink> live = [];

    private TcpLinkListener? listener;
    private MdnsAdvertiser? advertiser;
    private bool announced;

    // Cancelled by a stop, which withdraws a pairing question still open and refuses a link let through after it.
    // ponytail: never disposed, it has no timer or wait handle; one per start.
    private CancellationTokenSource? running;

    // Cancelled by DropPending, when the owner holds phones off or forgets them: every pairing question still open
    // is withdrawn, uncounted, so no pairing begun before can finish after. Replaced each time.
    private CancellationTokenSource pending = new();

    /// <summary>The port listened on, or null when not listening.</summary>
    public int? Port
    {
        get
        {
            lock (gate)
            {
                return listener?.Port;
            }
        }
    }

    /// <summary>The one-time secret of the QR code the "Pair a phone" window shows; that window closes on its <c>Spent</c>.</summary>
    public QrPairing Qr { get; } = new();

    /// <summary>
    /// A new pairing QR code's text (<see cref="QrText"/>), killing any code before it; null when QR pairing is off, when not listening or no
    /// network address is up. The text carries the secret: show it, never log it.
    /// </summary>
    public string? NewQrText()
    {
        if (!Qr.Allowed)
        {
            return null;
        }

        int port;
        lock (gate)
        {
            if (listener is null)
            {
                return null;
            }

            port = listener.Port;
        }

        var hosts = MdnsAdvertiser.LocalAddresses().Select(a => a.Address).ToList();
        if (hosts.Count == 0)
        {
            return null;
        }

        // What a phone scanning this code gets is settled as it goes up: the window says it.
        var secret = Qr.Issue(trust.JoinsAsPlayerTwo(null));
        try
        {
            // ponytail: the text is a managed string and cannot be zeroed; it dies with the window's QR picture.
            return new QrText(identity.Id, secret, port, hosts, identity.Name).Write();
        }
        finally
        {
            CryptographicOperations.ZeroMemory(secret);
        }
    }

    /// <summary>True while the laptop is announced; when listening without it, a phone must already know the address.</summary>
    public bool IsAnnounced
    {
        get
        {
            lock (gate)
            {
                return announced;
            }
        }
    }

    /// <summary>
    /// Listens on <paramref name="port"/>, or on a free one when that is taken, and announces the laptop; whatever ran
    /// before is stopped first. False, logged, when no port would open.
    /// </summary>
    public bool Start(int port)
    {
        lock (gate)
        {
            StopLocked();
            var stopping = new CancellationTokenSource();
            var opened = new TcpLinkListener(port, (socket, done) => Serve(socket, done, stopping.Token));
            if (!opened.Start())
            {
                opened.Dispose();
                stopping.Dispose();
                return false;
            }

            if (opened.Port != port)
            {
                // mDNS carries the real port, so Wi-Fi still finds it; the USB probe only tries the usual one.
                Log.Write($"Listening for Wi-Fi and USB phones on port {opened.Port}, not {port}: a phone looking over USB tethering will not find this laptop");
            }
            else
            {
                Log.Write($"Listening for Wi-Fi and USB phones on port {port}");
            }

            // False is logged by the advertiser: the laptop is then not announced, and a phone can still reach it by address.
            var announcing = new MdnsAdvertiser(identity, (ushort)opened.Port);
            announced = announcing.Start();
            listener = opened;
            advertiser = announcing;
            running = stopping;
        }

        // Outside the lock: a first sweep may move pairings.txt and ask the keyring, which can hang a while, and Port,
        // IsAnnounced and every connection take that lock.
        Sweep();
        return true;
    }

    /// <summary>Stops listening and announcing, and closes the links it handed on.</summary>
    public void Stop()
    {
        lock (gate)
        {
            StopLocked();
        }
    }

    public void Dispose()
    {
        Stop();
        lock (gate)
        {
            pending.Dispose();
        }
    }

    /// <summary>
    /// Ends every pairing still waiting on the owner, without counting it against the lock: the owner is holding
    /// phones off or forgetting them. Called beside <c>SessionHost.HoldOff</c>; harmless when nothing is pairing.
    /// </summary>
    public void DropPending()
    {
        CancellationTokenSource dropped;
        lock (gate)
        {
            dropped = pending;
            pending = new CancellationTokenSource();
        }

        // ponytail: not disposed, as `running` is not: a connection may be linking to its token right now, and a
        // cancelled source with no timer holds nothing.
        dropped.Cancel();
    }

    private void StopLocked()
    {
        if (listener is null)
        {
            return;
        }

        running?.Cancel();
        listener.Dispose();
        advertiser?.Dispose();
        foreach (var link in live)
        {
            link.Close();
        }

        live.Clear();
        listener = null;
        advertiser = null;
        announced = false;
        running = null;
        Log.Write("Stopped listening for Wi-Fi and USB phones");
    }

    /// <summary>
    /// One connection, on the listener's thread for it. An exception goes back to the listener, which logs it and
    /// closes the socket; LinkResponder never puts a code or a key in one.
    /// </summary>
    private void Serve(Socket socket, Action done, CancellationToken stopping)
    {
        CancellationToken dropped;
        lock (gate)
        {
            dropped = pending.Token;
        }

        using var ended = CancellationTokenSource.CreateLinkedTokenSource(stopping, dropped);
        var raw = new NetworkStream(socket, ownsSocket: true);
        LinkResult? result = null;
        try
        {
            result = LinkResponder.Accept(raw, identity, paired, limiter, prompt, trust, Log.Write, socket.Dispose, ended.Token, refusing: refusing, remote: (socket.RemoteEndPoint as IPEndPoint)?.Address, peerGone: () => LinkResponder.HungUp(socket), qr: Qr);
        }
        finally
        {
            if (result is null)
            {
                raw.Dispose();
            }
        }

        if (result is null)
        {
            return;
        }

        // Proved: the listener's read and write deadlines no longer apply; the session keeps its own.
        done();

        // The phone's TEXT 43 device id is the link's business, not the session's: only here is its pairing known.
        var address = result.Address;
        var link = new NetworkLink(socket, result with { Secure = new DeviceIdTap(result.Secure, deviceId => OnDeviceId(address, deviceId)) });
        lock (gate)
        {
            if (stopping.IsCancellationRequested)
            {
                Log.Write($"Refused {result.Address}: Wi-Fi and USB connections were turned off");
                link.Release();
                return;
            }

            _ = live.RemoveAll(ended => ended.Closed);
            live.Add(link);
        }

        // When it last connected, which the 30-day sweep and the Security window go by: a resume counts, not only a pairing.
        trust.Connections.Record(result.Address, DateTimeOffset.UtcNow);

        // Once a day at most, a clock check otherwise. After the handshake, with this link live, so a sweep cannot take
        // the pairing the phone has just proved.
        Sweep();

        if (result.JustPaired)
        {
            onPaired(result.PhoneName);
        }

        // The Windows SessionHost.Accept catches everything itself. The Linux one refuses by returning false, releasing
        // the link, but throws if a session cannot be built; the link is then ours to close, and nothing may escape to
        // the listener but what it already logs.
        try
        {
            accept(link);
        }
        catch (Exception e)
        {
            Log.Write($"A Wi-Fi or USB phone could not be served: {e.Message}");
            link.Release();
        }
    }

    /// <summary>
    /// Removes pairings with no device id that have not connected for 30 days (<see cref="PairedLinks.SweepIfDue"/>),
    /// and their trust entries. Runs when listening starts and, at most once a day, as connections come in.
    /// </summary>
    private void Sweep()
    {
        // The clock first: reading the last-connected times on every connection would cost a file read for each.
        if (!paired.SweepDue)
        {
            return;
        }

        // Times that cannot be read would make every phone look unused: no sweep until they can (Read logs why), and no
        // new try for a day, or every connection would read the file again.
        if (trust.Connections.TrySnapshot() is not { } lastConnected)
        {
            paired.SweepSkipped();
            return;
        }

        // A phone connected now is in use, however old its handshake record: a pre-5.3 phone has no device id to spare it.
        HashSet<string> liveNow;
        lock (gate)
        {
            liveNow = new HashSet<string>(live.Where(link => !link.Closed).Select(link => link.Address), StringComparer.OrdinalIgnoreCase);
        }

        foreach (var (id, _) in paired.SweepIfDue(address => liveNow.Contains(address) ? DateTimeOffset.UtcNow : lastConnected(address)))
        {
            _ = trust.ForgetOne(PairedLinks.AddressOf(id), closeQuestions: false);
        }
    }

    /// <summary>
    /// TEXT 43 on the live link of <paramref name="address"/>: the device id is kept beside its pairing, and an older
    /// pairing of the same phone goes, out of the trust file too, so the Security window does not list it twice.
    /// </summary>
    private void OnDeviceId(string address, string deviceId)
    {
        if (PairedLinks.IdOf(address) is not { } id)
        {
            return;
        }

        // A phone that was player 2 only stays that under its new pairing.
        var marked = false;
        foreach (var (older, _) in paired.SetDeviceId(id, deviceId))
        {
            var gone = PairedLinks.AddressOf(older);
            marked |= trust.IsPlayerTwoOnly(gone);
            _ = trust.ForgetOne(gone, closeQuestions: false);
        }

        if (marked)
        {
            _ = trust.SetPlayerTwoOnly(address, true);
        }
    }
}
