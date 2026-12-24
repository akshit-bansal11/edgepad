using System.Net.NetworkInformation;
using System.Net.Sockets;
using Edgepad.Net;
using Windows.Devices.WiFiDirect;
using Windows.Security.Credentials;

namespace Edgepad.Network;

/// <summary>
/// A Wi-Fi Direct group this laptop owns, joinable by name and passphrase, beside its ordinary Wi-Fi. It needs no
/// administrator right. Nothing here logs the name or the passphrase.
/// </summary>
internal sealed class WindowsDirectRadio : IDirectRadio
{
    private static readonly TimeSpan StartLimit = TimeSpan.FromMilliseconds(2500);

    private readonly Lock gate = new();
    private readonly List<WiFiDirectDevice> peers = [];
    private WiFiDirectAdvertisementPublisher? publisher;
    private WiFiDirectConnectionListener? listener;

    public string? Start(string ssid, string passphrase)
    {
        var deadline = Environment.TickCount64 + (long)StartLimit.TotalMilliseconds;
        try
        {
            // A group already up is someone else's (Mobile hotspot): leave it alone.
            if (GroupAddress() is not null)
            {
                return null;
            }

            var started = new TaskCompletionSource();
            var made = new WiFiDirectAdvertisementPublisher();
            made.Advertisement.IsAutonomousGroupOwnerEnabled = true;
            var legacy = made.Advertisement.LegacySettings;
            legacy.IsEnabled = true;
            legacy.Ssid = ssid;
            legacy.Passphrase = new PasswordCredential { Password = passphrase };
            made.StatusChanged += (sender, change) =>
            {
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
                return null;
            }

            // The adapter gets its address a moment after the group starts.
            string? ip;
            while ((ip = GroupAddress()) is null && Environment.TickCount64 < deadline)
            {
                Thread.Sleep(100);
            }

            return ip;
        }
        catch (Exception e)
        {
            // A radio that is off, a driver without Wi-Fi Direct: whatever it throws, the answer is "cannot".
            Log.Write($"The direct link could not start: {e.GetType().Name}");
            return null;
        }
    }

    // The group goes on the channel the laptop's own Wi-Fi is on.
    public (int Mhz, string Why) Frequency() => StationChannel.Read();

    public void Stop()
    {
        WiFiDirectAdvertisementPublisher? stopping;
        List<WiFiDirectDevice> leaving;
        lock (gate)
        {
            stopping = publisher;
            publisher = null;
            if (listener is not null)
            {
                listener.ConnectionRequested -= Accept;
                listener = null;
            }

            leaving = [.. peers];
            peers.Clear();
        }

        // Each on its own: a peer that throws must not leave the group up.
        foreach (var peer in leaving)
        {
            Quietly(peer.Dispose);
        }

        Quietly(() => stopping?.Stop());
    }

    public bool Up
    {
        get
        {
            lock (gate)
            {
                return publisher?.Status == WiFiDirectAdvertisementPublisherStatus.Started;
            }
        }
    }

    private static void Quietly(Action step)
    {
        try
        {
            step();
        }
        catch (Exception e)
        {
            Log.Write($"The direct link did not stop cleanly: {e.GetType().Name}");
        }
    }

    private async void Accept(WiFiDirectConnectionListener from, WiFiDirectConnectionRequestedEventArgs args)
    {
        try
        {
            using var request = args.GetConnectionRequest();
            var peer = await WiFiDirectDevice.FromIdAsync(request.DeviceInformation.Id);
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
            Log.Write($"A direct link peer was not accepted: {e.GetType().Name}");
        }
    }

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
