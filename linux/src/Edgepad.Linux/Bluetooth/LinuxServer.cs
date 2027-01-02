using Edgepad.Net;
using Edgepad.Platform;
using Edgepad.Trust;
using Microsoft.Win32.SafeHandles;
using Tmds.DBus.Protocol;

namespace Edgepad.Bluetooth;

/// <summary>
/// Serves the Edgepad RFCOMM service through BlueZ, handing each connection to a <see cref="SessionHost"/>, which
/// serves one phone at a time. It registers the profile with whichever bluetoothd owns <c>org.bluez</c> and
/// registers it again each time that name changes hands, since a restarted bluetoothd has forgotten every
/// profile. A start that fails (no system bus, bluetoothd not running, the call refused) is tried again every
/// 30 s for as long as it takes, as on Windows: all of them are states to wait out, not an end.
/// </summary>
internal sealed class LinuxServer : IDisposable
{
    // How long Dispose waits for the service's own loop to stop.
    private static readonly TimeSpan ExitGrace = TimeSpan.FromSeconds(2);

    private static readonly TimeSpan RetryStartEvery = TimeSpan.FromSeconds(30);

    private readonly Action<LaptopStatus> onStatus;
    private readonly SessionHost host;

    // "Second phone joins as player 2", off by default.
    private readonly GuestSetting guest = GuestSetting.In(Xdg.ConfigFolder);
    private readonly CancellationTokenSource stopping = new();

    // The unique bus name (":1.42") of the bluetoothd the profile is registered with; null while there is none.
    // Read on the D-Bus dispatch thread to check who is calling the profile.
    private volatile string? bluetoothd;

    // An adapter reported Powered false and has not reported true since: not listening, whatever bluetoothd says.
    private volatile bool unpowered;
    private Task? serving;

    public LinuxServer(TrustStore trust, PinStore pin, Func<string, CancellationToken, bool> askTrust, LinkIdentity identity, Action<LaptopStatus> onStatus)
    {
        this.onStatus = onStatus;
        host = new SessionHost(trust, pin, askTrust, identity, onStatus, OnSessionEnded, () => guest.Enabled);
    }

    public void Start() => serving = Task.Run(() => ServeAsync(stopping.Token));

    private async Task ServeAsync(CancellationToken stop)
    {
        string? lastFailure = null;
        while (!stop.IsCancellationRequested)
        {
            try
            {
                await ServeOnceAsync(stop);
            }
            catch (Exception e) when (!stop.IsCancellationRequested)
            {
                bluetoothd = null;

                // Logged once per distinct reason, so a laptop with Bluetooth off is not reported every 30 s.
                if (e.Message != lastFailure)
                {
                    lastFailure = e.Message;
                    Log.Write($"The Bluetooth service failed to start; trying again every {(int)RetryStartEvery.TotalSeconds} s: {e}");
                }

                onStatus(LaptopStatus.BluetoothRetrying);
                try
                {
                    await Task.Delay(RetryStartEvery, stop);
                }
                catch (OperationCanceledException)
                {
                    return;
                }
            }
            catch (Exception)
            {
                // Quitting: the bus was disposed under a call. Nothing to report.
                return;
            }
        }
    }

    /// <summary>
    /// One connection to the system bus, for as long as it lasts: export the profile, then register it with
    /// each bluetoothd that comes along. Returns when quitting; throws when anything fails, which the caller
    /// waits out. Disposing the connection is also what unregisters the profile: bluetoothd drops the profiles
    /// of a client that leaves the bus.
    /// </summary>
    private async Task ServeOnceAsync(CancellationToken stop)
    {
        using var bus = new DBusConnection(DBusAddress.System ?? throw new IOException("The system bus address is unknown"));
        await bus.ConnectAsync();
        bus.AddMethodHandler(new BluezProfile(() => bluetoothd, OnNewConnection, OnRequestDisconnection));
        var disconnected = bus.DisconnectedAsync();
        using var owner = await bus.WatchNameOwnerAsync(BluezProfile.ServiceName);

        // Told when the profile may have been lost without bluetoothd restarting: the laptop woke from sleep, or an
        // adapter was powered on again. Each release means "register again".
        using var nudge = new SemaphoreSlim(0);
        using var woke = await bus.AddMatchAsync(
            new MatchRule { Type = MessageType.Signal, Sender = "org.freedesktop.login1", Interface = "org.freedesktop.login1.Manager", Member = "PrepareForSleep" },
            static (Message m, object? _) => m.GetBodyReader().ReadBool(),
            (Notification<bool> sleeping) =>
            {
                // Going to sleep: the lock screen is already coming, so the link it drops must not start auto-lock.
                if (sleeping is { HasValue: true, Value: true })
                {
                    LinuxAutoLock.Shared.Suspending();
                }

                if (sleeping is { HasValue: true, Value: false })
                {
                    LinuxAutoLock.Shared.Suspending();
                    Log.Write("The laptop woke from sleep; checking the Bluetooth profile");
                    nudge.Release();
                }
            },
            emitOnCapturedContext: false);
        using var powered = await bus.AddMatchAsync(
            new MatchRule { Type = MessageType.Signal, Sender = BluezProfile.ServiceName, Interface = "org.freedesktop.DBus.Properties", Member = "PropertiesChanged", PathNamespace = "/org/bluez", Arg0 = "org.bluez.Adapter1" },
            static (Message m, object? _) => PoweredIn(m.GetBodyReader()),
            (Notification<bool?> on) =>
            {
                if (!on.HasValue || on.Value is not { } now)
                {
                    return;
                }

                unpowered = !now;
                if (now)
                {
                    Log.Write("A Bluetooth adapter was powered on; checking the Bluetooth profile");
                    nudge.Release();
                }
                else if (host.CurrentAddress is null)
                {
                    Log.Write("A Bluetooth adapter was powered off");
                    onStatus(LaptopStatus.BluetoothRetrying);
                }
            },
            emitOnCapturedContext: false);
        while (true)
        {
            if (owner.GetCurrentOwner() is null)
            {
                bluetoothd = null;
                Log.Write("Waiting for bluetoothd to start");
                onStatus(LaptopStatus.BluetoothRetrying);
            }

            // An owner identifier, not the plain name: a call addressed to it fails rather than reaching a
            // bluetoothd that replaced this one meanwhile.
            var id = await owner.WaitForOwnerAsync(stop);
            var changed = owner.GetOwnerChangedCancellationToken(id);
            bluetoothd = NameOwnerWatcher.GetOwnerBusName(id);
            await RegisterAsync(bus, id);

            using var until = CancellationTokenSource.CreateLinkedTokenSource(stop, changed);
            while (true)
            {
                var again = nudge.WaitAsync(until.Token);
                await Task.WhenAny(Task.Delay(Timeout.Infinite, until.Token), disconnected, again);
                if (stop.IsCancellationRequested)
                {
                    return;
                }

                if (disconnected.IsCompleted)
                {
                    throw new IOException("The system bus connection was lost", await disconnected);
                }

                if (!again.IsCompletedSuccessfully)
                {
                    break;
                }

                // An error other than "already registered" ends this connection; the caller waits and starts over.
                await RegisterAsync(bus, id);
            }

            // Connections already handed over are the app's own sockets and live on; only new ones need this.
            Log.Write("bluetoothd restarted; registering the profile again");
        }
    }

    // Registers the profile; "already registered" is the answer when nothing was lost. The status says Waiting only now.
    private async Task RegisterAsync(DBusConnection bus, string id)
    {
        try
        {
            await bus.CallMethodAsync(BluezProfile.RegisterMessage(bus, id));
            Log.Write($"RFCOMM profile registered with bluetoothd ({bluetoothd})");
        }
        catch (DBusErrorReplyException e) when (e.ErrorName == "org.bluez.Error.AlreadyExists")
        {
            Log.Write("The RFCOMM profile is still registered with bluetoothd");
        }

        await ReadPoweredAsync(bus, id);
        onStatus(host.CurrentAddress is { } live ? host.Connected(live) : unpowered ? LaptopStatus.BluetoothRetrying : LaptopStatus.Waiting);
    }

    /// <summary>
    /// Reads an <c>Adapter1</c> PropertiesChanged body: whether Powered changed, and to what; null when it did not.
    /// </summary>
    private static bool? PoweredIn(Reader reader)
    {
        _ = reader.ReadString();
        return PoweredOf(reader.ReadDictionaryOfStringToVariantValue());
    }

    /// <summary>Powered in an <c>Adapter1</c> property set; null when it is not there.</summary>
    internal static bool? PoweredOf(Dictionary<string, VariantValue> properties) =>
        properties.TryGetValue("Powered", out var value) && value.Type == VariantValueType.Bool ? value.GetBool() : null;

    /// <summary>
    /// The GetAll call for hci0's <c>Adapter1</c> properties. Built outside the async method: a MessageWriter cannot
    /// live across an await (CS4007).
    /// </summary>
    private static MessageBuffer AdapterPropertiesMessage(DBusConnection bus, string id)
    {
        using var writer = bus.GetMessageWriter();
        writer.WriteMethodCallHeader(
            destination: id,
            path: "/org/bluez/hci0",
            @interface: "org.freedesktop.DBus.Properties",
            member: "GetAll",
            signature: "s");
        writer.WriteString("org.bluez.Adapter1");
        return writer.CreateMessage();
    }

    /// <summary>
    /// Reads whether the adapter is on, once, since PropertiesChanged only tells of a change: an adapter already off at
    /// launch would otherwise show Waiting. The first adapter, hci0, as nearly every laptop has one. A failed read
    /// leaves the last known answer.
    /// </summary>
    private async Task ReadPoweredAsync(DBusConnection bus, string id)
    {
        try
        {
            var powered = await bus.CallMethodAsync(AdapterPropertiesMessage(bus, id), static (Message m, object? _) => PoweredOf(m.GetBodyReader().ReadDictionaryOfStringToVariantValue()));
            if (powered is { } on)
            {
                unpowered = !on;
            }
        }
        catch (DBusErrorReplyException e)
        {
            Log.Write($"Whether the Bluetooth adapter is on could not be read: {e.ErrorName}");
        }
    }

    /// <summary>
    /// Called on the D-Bus thread, which must not block: the session runs on a thread of its own. True when the
    /// socket was taken; false when it was refused, and the profile then closes it.
    /// </summary>
    private bool OnNewConnection(string address, SafeFileHandle socket) => host.Accept(new BluezLink(socket, address));

    /// <summary>Takes a Wi-Fi or USB phone's link, as <see cref="SessionHost.Accept"/> does; <c>NetworkServer</c> calls it.</summary>
    public bool Accept(IPhoneLink link) => host.Accept(link);

    /// <summary>What the owner reads for <paramref name="address"/>: a network phone's name, else the address itself.</summary>
    public string Shown(string address) => host.Shown(address);

    private void OnRequestDisconnection(string address) => host.Disconnect(address);

    /// <summary>
    /// Hangs up on every phone and refuses new connections until <see cref="Resume"/>. For an owner dialog that
    /// changes security: a connected phone is a keyboard, and a trusted one reconnects within seconds.
    /// </summary>
    public void HoldOff() => host.HoldOff();

    /// <summary>Hangs up on the connected phone if it is on Wi-Fi or USB, before the network server closes its link.</summary>
    public void HangUpNetwork() => host.HangUpNetwork();

    /// <summary>Whether a hold or a quiet period refuses new connections right now; no pairing may start then.</summary>
    public bool IsRefusing => host.IsRefusing;

    /// <summary>Ends one <see cref="HoldOff"/>.</summary>
    public void Resume() => host.Resume();

    /// <summary>Queues files for the connected phone; false with none connected. The batch shows on the transfer card.</summary>
    public bool Enqueue(IReadOnlyList<string> paths) => host.Enqueue(paths);

    /// <summary>Holds the file moving in this direction.</summary>
    public bool PauseTransfer(bool sending) => host.PauseTransfer(sending);

    /// <summary>Releases this end's hold on the file moving in this direction.</summary>
    public bool ResumeTransfer(bool sending) => host.ResumeTransfer(sending);

    /// <summary>Stops what moves in this direction.</summary>
    public void StopTransfer(bool sending) => host.StopTransfer(sending);

    public bool NotifyOffOnPhone => host.NotifyOffOnPhone;

    public bool PhoneNotifyOffOnPhone => host.PhoneNotifyOffOnPhone;

    /// <summary>The connected phone's name, or empty.</summary>
    public string ConnectedPhone => host.ConnectedPhone;

    /// <summary>Whether a second phone joins as player 2.</summary>
    public bool GuestOn => guest.Enabled;

    /// <summary>Turns the second-player switch over; off ends the guest. False means only that it will not survive a restart.</summary>
    public bool FlipGuest()
    {
        // The setting first: an admission that ran before it is found by EndGuest, one after it reads it.
        var saved = guest.Set(!guest.Enabled);
        if (!guest.Enabled)
        {
            host.EndGuest();
        }

        return saved;
    }

    /// <summary>Hangs up on every phone and refuses new connections for <paramref name="quiet"/>.</summary>
    public void HangUp(TimeSpan quiet) => host.HangUp(quiet);

    private void OnSessionEnded() => PostStatus();

    /// <summary>
    /// Says again what the laptop is doing now that nothing else is: after a session ends, a pairing question closes
    /// (paired, cancelled, timed out, mismatched or its link dropped), or a paired link is refused. Any thread.
    /// </summary>
    public void PostStatus()
    {
        if (!stopping.IsCancellationRequested)
        {
            onStatus(Idle(host.CurrentAddress is { } live ? host.Connected(live) : null, bluetoothd is null || unpowered));
        }
    }

    /// <summary>The status when no question is open: the connected phone, else Bluetooth retrying, else Waiting.</summary>
    internal static LaptopStatus Idle(LaptopStatus? connected, bool retrying) =>
        connected ?? (retrying ? LaptopStatus.BluetoothRetrying : LaptopStatus.Waiting);

    public void Dispose()
    {
        stopping.Cancel();

        // Ends every session and waits for each one's cleanup, which releases held keys and buttons.
        host.Dispose();

        try
        {
            serving?.Wait(ExitGrace);
        }
        catch (AggregateException e)
        {
            Log.Write($"The Bluetooth service stopped with an error: {e.InnerException?.Message}");
        }

        stopping.Dispose();
    }
}
