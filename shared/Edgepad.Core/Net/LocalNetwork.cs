using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;

namespace Edgepad.Net;

/// <summary>
/// Whether a connection comes from one of this laptop's own networks: the subnet of any local adapter (Wi-Fi, Ethernet,
/// a USB tether), a link-local address, or the loopback. The same rule as the Windows firewall's <c>localsubnet</c>,
/// so a laptop with a routable address does not expose the pairing port beyond its own networks on Linux and macOS
/// either.
/// </summary>
internal static class LocalNetwork
{
    private static int unreadableLogged;
    private static int adapterSkippedLogged;

    /// <summary>
    /// True for <paramref name="remote"/> on this laptop's networks. Reads the adapter list on every call: a tether
    /// plugged in a moment ago counts at once. When the list cannot be read the connection is refused, logged once:
    /// "local networks only" holds even then, and phones connect again once the list reads.
    /// Any failure, not only the documented ones: this runs on the accept loop, which must never die of it.
    /// </summary>
    public static bool IsLocal(IPAddress remote)
    {
        List<(IPAddress Address, int PrefixLength, bool Tailscale)> local = [];
        try
        {
            foreach (var nic in NetworkInterface.GetAllNetworkInterfaces())
            {
                // A switched-off adapter's old subnet is not this laptop's network. Unknown stays: Linux reports a tunnel
                // (Tailscale) and the loopback that way, and a tunnel's peers count as local.
                if (nic.OperationalStatus is not (OperationalStatus.Up or OperationalStatus.Unknown))
                {
                    continue;
                }

                // One adapter that cannot be read is skipped, not the whole list: one bad virtual adapter must not
                // refuse every phone.
                try
                {
                    var tailscale = IsTailscale(nic);
                    foreach (var unicast in nic.GetIPProperties().UnicastAddresses)
                    {
                        local.Add((unicast.Address, unicast.PrefixLength, tailscale));
                    }
                }
                catch (Exception e)
                {
                    if (Interlocked.Exchange(ref adapterSkippedLogged, 1) == 0)
                    {
                        Log.Write($"The network adapter {nic.Name} could not be read, so it does not count as local: {e.Message}");
                    }
                }
            }
        }
        catch (Exception e)
        {
            if (Interlocked.Exchange(ref unreadableLogged, 1) == 0)
            {
                Log.Write($"The network adapters could not be read, so Wi-Fi and USB connections are refused until they can be: {e.Message}");
            }

            // Closed, not open: "local networks only" must hold even when the adapters cannot be read.
            return false;
        }

        return IsLocal(remote, local);
    }

    /// <summary>
    /// The rule itself, over a given list of local addresses, their prefix lengths, and whether each sits on the Tailscale
    /// adapter.
    /// </summary>
    public static bool IsLocal(IPAddress remote, IEnumerable<(IPAddress Address, int PrefixLength, bool Tailscale)> local)
    {
        var ip = remote.IsIPv4MappedToIPv6 ? remote.MapToIPv4() : remote;
        if (IPAddress.IsLoopback(ip) || ip.IsIPv6LinkLocal || IsIPv4LinkLocal(ip))
        {
            return true;
        }

        var target = ip.GetAddressBytes();
        foreach (var (address, prefixLength, tailscale) in local)
        {
            var own = address.IsIPv4MappedToIPv6 ? address.MapToIPv4() : address;
            var bytes = own.GetAddressBytes();
            var bits = tailscale && prefixLength == bytes.Length * 8 && TailnetBits(bytes) is { } tailnet ? tailnet : prefixLength;
            if (own.AddressFamily == ip.AddressFamily && bits > 0 && SamePrefix(bytes, target, bits))
            {
                return true;
            }
        }

        return false;
    }

    // Tailscale gives this laptop a /32 (IPv4) or /128 (IPv6) on its tunnel, which matches no peer. Its peers share
    // 100.64.0.0/10 and fd7a:115c:a1e0::/48, so a single address of ours in either range stands for the whole range.
    // Only on the Tailscale adapter itself, found by name: a carrier-grade NAT link also hands out an address in
    // 100.64.0.0/10, and its other customers are not this laptop's network.
    private static int? TailnetBits(byte[] own) =>
        own switch
        {
            [100, var b, _, _] when (b & 0xC0) == 0x40 => 10,
            [0xFD, 0x7A, 0x11, 0x5C, 0xA1, 0xE0, ..] => 48,
            _ => null,
        };

    // Tailscale's adapter is tailscale0 on Linux and "Tailscale Tunnel" on Windows.
    private static bool IsTailscale(NetworkInterface nic) =>
        nic.Name.Contains("tailscale", StringComparison.OrdinalIgnoreCase)
        || nic.Description.Contains("tailscale", StringComparison.OrdinalIgnoreCase);

    // 169.254.0.0/16: on the link by definition, as fe80::/10 is.
    private static bool IsIPv4LinkLocal(IPAddress ip) =>
        ip.AddressFamily == AddressFamily.InterNetwork && ip.GetAddressBytes() is [169, 254, _, _];

    private static bool SamePrefix(byte[] a, byte[] b, int bits)
    {
        bits = Math.Min(bits, a.Length * 8);
        var whole = bits / 8;
        for (var i = 0; i < whole; i++)
        {
            if (a[i] != b[i])
            {
                return false;
            }
        }

        var rest = bits % 8;
        if (rest == 0)
        {
            return true;
        }

        var mask = (byte)(0xFF << (8 - rest));
        return (a[whole] & mask) == (b[whole] & mask);
    }
}
