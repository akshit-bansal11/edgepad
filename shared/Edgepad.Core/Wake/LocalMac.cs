using System.Net;
using System.Net.NetworkInformation;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Protocol;

namespace Edgepad.Wake;

/// <summary>One network adapter as <see cref="LocalMac"/> sees it.</summary>
/// <param name="Mac">The hardware address, as the OS gives it.</param>
/// <param name="Addresses">The adapter's own IP addresses.</param>
/// <param name="Loopback">The loopback adapter, which has no hardware.</param>
internal sealed record Adapter(IReadOnlyList<byte> Mac, IReadOnlyList<IPAddress> Addresses, bool Loopback);

/// <summary>
/// The hardware address of the adapter a phone reached this laptop through, as TEXT 51 MAC_ADDRESS carries it, so the
/// phone can wake the laptop later (Wake-on-LAN). Sent only over an admitted network link while the wake option is on;
/// never logged.
/// </summary>
internal static class LocalMac
{
    /// <summary>12 lowercase hex digits, or null for anything but a 6-byte address that is not all zero.</summary>
    public static string? Format(IReadOnlyList<byte> mac) =>
        mac.Count == 6 && mac.Any(b => b != 0) ? Convert.ToHexStringLower(mac.ToArray()) : null;

    /// <summary>The MAC of the adapter that owns <paramref name="local"/>; null when none does, or it is loopback or has no hardware.</summary>
    public static string? Pick(IEnumerable<Adapter> adapters, IPAddress local)
    {
        var wanted = Plain(local);
        return adapters
            .Where(a => !a.Loopback && a.Addresses.Any(address => Plain(address).SequenceEqual(wanted)))
            .Select(a => Format(a.Mac))
            .FirstOrDefault(mac => mac is not null);
    }

    /// <summary>The TEXT 51 for this link, or null: wake off, a Bluetooth link, or no adapter found.</summary>
    public static Text? Announce(IPhoneLink link, bool wakeOn) =>
        wakeOn && link is NetworkLink network && network.LocalAddress is { } local && Pick(Adapters(), local) is { } mac
            ? new Text((byte)TextKind.MacAddress, mac)
            : null;

    // Listed whole here, not lazily: the OS can fail midway (an adapter vanishing, no network stack), and that is "no MAC found".
    private static List<Adapter> Adapters()
    {
        try
        {
            return
            [
                .. NetworkInterface.GetAllNetworkInterfaces().Select(nic => new Adapter(
                    nic.GetPhysicalAddress().GetAddressBytes(),
                    [.. nic.GetIPProperties().UnicastAddresses.Select(u => u.Address)],
                    nic.NetworkInterfaceType == NetworkInterfaceType.Loopback)),
            ];
        }
        catch (Exception e) when (e is NetworkInformationException or InvalidOperationException or PlatformNotSupportedException)
        {
            return [];
        }
    }

    // The bytes without the scope id; an IPv4-mapped IPv6 address (a dual-mode listener's) as its IPv4 four.
    private static byte[] Plain(IPAddress address) =>
        (address.IsIPv4MappedToIPv6 ? address.MapToIPv4() : address).GetAddressBytes();
}
