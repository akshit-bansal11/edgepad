using System.Net.NetworkInformation;
using System.Net.Sockets;
using Edgepad.Net;
using Windows.Devices.Enumeration;
using Windows.Devices.WiFiDirect;
using Windows.Security.Credentials;

namespace Edgepad.Network;

/// <summary>
/// The lab's direct link, beside this laptop's ordinary Wi-Fi and with no administrator right. Ways 1 and 3 host a
/// group joinable by name and passphrase, way 2 hosts one a phone pairs into, way 4 pairs into the phone's group.
/// Nothing here logs a name, an address, a device id or the passphrase.
/// </summary>
internal sealed class WindowsDirectRadio : IDirectRadio
{
    private const int Pair = 2;
    private const int Reverse = 4;

    // The address Windows gives a group's owner, for a group whose adapter waits for its first peer.
    private const string OwnerAddress = "192.168.137.1";

    private static readonly TimeSpan StartLimit = TimeSpan.FromMilliseconds(2500);
    private static readonly TimeSpan FindLimit = TimeSpan.FromSeconds(20);
    private static readonly TimeSpan PairLimit = TimeSpan.FromSeconds(40);

    private readonly Lock gate = new();
    private readonly List<WiFiDirectDevice> peers = [];
    private readonly List<string> paired = [];
    private WiFiDirectAdvertisementPublisher? publisher;
    private WiFiDirectConnectionListener? listener;
    private int way;
    private string phone = "";
    private int requests;

    public string? Start(string ssid, string passphrase, int way, string peer)
    {
        lock (gate)
        {
            this.way = way;
            phone = peer;
            requests = 0;
        }

        try
        {
            return way == Reverse ? Join() : Host(ssid, passphrase);
        }
        catch (Exception e)
        {
            // A radio that is off, a driver without Wi-Fi Direct: whatever it throws, the answer is "cannot".
            Say($"could not start: {Reason(e)}");
            return null;
        }
    }

    private string? Host(string ssid, string passphrase)
    {
        var deadline = Environment.TickCount64 + (long)StartLimit.TotalMilliseconds;

        // A group already up is someone else's (Mobile hotspot): leave it alone.
        if (GroupAddress() is not null)
        {
            Say("another group is up, not started");
            return null;
        }

        var started = new TaskCompletionSource();
        var made = new WiFiDirectAdvertisementPublisher();
        made.Advertisement.IsAutonomousGroupOwnerEnabled = true;
        if (way == Pair)
        {
            // True Wi-Fi Direct: no legacy settings, and findable.
            made.Advertisement.ListenStateDiscoverability = WiFiDirectAdvertisementListenStateDiscoverability.Normal;
        }
        else
        {
            var legacy = made.Advertisement.LegacySettings;
            legacy.IsEnabled = true;
            legacy.Ssid = ssid;
            legacy.Passphrase = new PasswordCredential { Password = passphrase };
        }

        made.StatusChanged += (sender, change) =>
        {
            Say($"publisher {change.Status}, error {change.Error}");
            if (change.Status is WiFiDirectAdvertisementPublisherStatus.Started or WiFiDirectAdvertisementPublisherStatus.Aborted)
            {
                _ = started.TrySetResult();
            }
        };
        var accepting = new WiFiDirectConnectionListener();
        accepting.ConnectionRequested += Accept;
        lock (gate)
        {
            publisher = made;
            listener = accepting;
        }

        made.Start();
        if (!started.Task.Wait(StartLimit) || made.Status != WiFiDirectAdvertisementPublisherStatus.Started)
        {
            Say($"publisher not started, status {made.Status}");
            return null;
        }

        // The adapter gets its address a moment after the group starts.
        string? ip;
        while ((ip = GroupAddress()) is null && Environment.TickCount64 < deadline)
        {
            Thread.Sleep(100);
        }

        Say(ip is null ? "group started, adapter has no address yet" : "group started, adapter has its address");
        return ip ?? (way == Pair ? OwnerAddress : null);
    }

    // Way 4: the phone owns the group and is found by its name; this laptop pairs into it.
    private string? Join()
    {
        var found = new TaskCompletionSource<DeviceInformation>();
        var seen = 0;
        var watcher = DeviceInformation.CreateWatcher(
            WiFiDirectDevice.GetDeviceSelector(WiFiDirectDeviceSelectorType.AssociationEndpoint),
            null,
            DeviceInformationKind.AssociationEndpoint);
        watcher.Added += (sender, info) =>
        {
            seen++;
            if (string.Equals(info.Name, phone, StringComparison.Ordinal))
            {
                _ = found.TrySetResult(info);
            }
        };
        watcher.Updated += (sender, update) => { };
        watcher.Start();
        var there = found.Task.Wait(FindLimit);
        watcher.Stop();
        if (!there)
        {
            Say($"the phone was not found among {seen} peers");
            return null;
        }

        Say("the phone was found, pairing; accept on the phone");
        var joining = Connect(found.Task.Result, goIntent: 0);
        if (!joining.Wait(PairLimit))
        {
            Say("pairing did not end in time");
            return null;
        }

        if (joining.Result is not { } device)
        {
            return null;
        }

        lock (gate)
        {
            peers.Add(device);
        }

        var pairs = device.GetConnectionEndpointPairs();
        var local = pairs.Count > 0 ? pairs[0].LocalHostName.CanonicalName : null;
        Say(local is null ? "connected with no address" : "connected, address received");
        return local;
    }

    // The group goes on the channel the laptop's own Wi-Fi is on.
    public (int Mhz, string Why) Frequency() => way == Reverse ? (0, "the phone hosts") : StationChannel.Read();

    public void Stop()
    {
        WiFiDirectAdvertisementPublisher? stopping;
        List<WiFiDirectDevice> leaving;
        List<string> forgetting;
        lock (gate)
        {
            stopping = publisher;
            publisher = null;
            if (listener is not null)
            {
                listener.ConnectionRequested -= Accept;
                listener = null;
                Say($"stopping, {requests} connection requests seen");
            }

            leaving = [.. peers];
            peers.Clear();
            forgetting = [.. paired];
            paired.Clear();
        }

        // Each on its own: a peer that throws must not leave the group up.
        foreach (var peer in leaving)
        {
            Quietly(peer.Dispose);
        }

        Quietly(() => stopping?.Stop());

        // No pairing outlives its round.
        foreach (var id in forgetting)
        {
            Quietly(() => Say($"unpaired: {Unpair(id).Result}"));
        }
    }

    public bool Up
    {
        get
        {
            lock (gate)
            {
                return way == Reverse ? peers.Count > 0 : publisher?.Status == WiFiDirectAdvertisementPublisherStatus.Started;
            }
        }
    }

    private static async Task<DeviceUnpairingResultStatus> Unpair(string id)
    {
        var info = await DeviceInformation.CreateFromIdAsync(id);
        return (await info.Pairing.UnpairAsync()).Status;
    }

    private void Quietly(Action step)
    {
        try
        {
            step();
        }
        catch (Exception e)
        {
            Say($"did not stop cleanly: {Reason(e)}");
        }
    }

    private async void Accept(WiFiDirectConnectionListener from, WiFiDirectConnectionRequestedEventArgs args)
    {
        try
        {
            // Held until the device is made: disposing it first declines the peer.
            using var request = args.GetConnectionRequest();
            var info = request.DeviceInformation;
            int current;
            bool ours;
            lock (gate)
            {
                requests++;
                current = way;
                ours = string.Equals(info.Name, phone, StringComparison.Ordinal);
            }

            Say($"ConnectionRequested: kind {info.Kind}, paired {info.Pairing.IsPaired}, can pair {info.Pairing.CanPair}");
            if (current == Pair && !ours)
            {
                Say("declined: not the linked phone");
                return;
            }

            var peer = current == Pair
                ? await Connect(info, goIntent: 14)
                : await WiFiDirectDevice.FromIdAsync(info.Id);
            if (peer is null)
            {
                return;
            }

            Say($"accepted, connection {peer.ConnectionStatus}");
            peer.ConnectionStatusChanged += (device, _) => Say($"peer connection {device.ConnectionStatus}");
            lock (gate)
            {
                if (ReferenceEquals(from, listener))
                {
                    peers.Add(peer);
                    return;
                }
            }

            peer.Dispose();
        }
        catch (Exception e)
        {
            // An event handler has nobody to throw to; a peer not accepted only means no direct link.
            Say($"peer not accepted: {Reason(e)}");
        }
    }

    // Pairs with push button and no Windows prompt, then makes the device; null when the pairing failed.
    private async Task<WiFiDirectDevice?> Connect(DeviceInformation info, short goIntent)
    {
        var settings = new WiFiDirectConnectionParameters { GroupOwnerIntent = goIntent };
        settings.PreferenceOrderedConfigurationMethods.Add(WiFiDirectConfigurationMethod.PushButton);
        if (!info.Pairing.IsPaired)
        {
            var custom = info.Pairing.Custom;
            custom.PairingRequested += Confirm;
            try
            {
                var result = await custom.PairAsync(DevicePairingKinds.ConfirmOnly, DevicePairingProtectionLevel.Default, settings);
                Say($"pairing: {result.Status}");
                if (result.Status is not (DevicePairingResultStatus.Paired or DevicePairingResultStatus.AlreadyPaired))
                {
                    return null;
                }
            }
            finally
            {
                custom.PairingRequested -= Confirm;
            }
        }

        lock (gate)
        {
            paired.Add(info.Id);
        }

        return await WiFiDirectDevice.FromIdAsync(info.Id, settings);
    }

    private void Confirm(DeviceInformationCustomPairing sender, DevicePairingRequestedEventArgs args)
    {
        Say($"pairing asks for {args.PairingKind}");
        if (args.PairingKind == DevicePairingKinds.ConfirmOnly)
        {
            args.Accept();
        }
    }

    private void Say(string what) => Log.Write($"Direct lab way {way}: {what}");

    // Never the message: it can carry a device id, which holds a MAC address.
    private static string Reason(Exception e) => $"{e.GetType().Name} 0x{e.HResult:X8}";

    // The IPv4 address of a Wi-Fi Direct adapter that is up, which is where a group's owner answers.
    private static string? GroupAddress() =>
        NetworkInterface.GetAllNetworkInterfaces()
            .Where(nic => nic.OperationalStatus == OperationalStatus.Up
                && nic.Description.Contains("Wi-Fi Direct", StringComparison.OrdinalIgnoreCase))
            .SelectMany(nic => nic.GetIPProperties().UnicastAddresses)
            .Select(unicast => unicast.Address)
            .Where(address => address.AddressFamily == AddressFamily.InterNetwork
                && address.GetAddressBytes() is not [169, 254, ..])
            .Select(address => address.ToString())
            .FirstOrDefault();
}
