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

    /// <summary>
    /// True for <paramref name="remote"/> on this laptop's networks. Reads the adapter list on every call: a tether
    /// plugged in a moment ago counts at once. When the list cannot be read the connection is let through, logged
    /// once, as before this check existed: refusing every phone would be worse than the pairing spam it guards against.
    /// Any failure, not only the documented ones: this runs on the accept loop, which must never die of it.
    /// </summary>
    public static bool IsLocal(IPAddress remote)
    {
        List<(IPAddress Address, int PrefixLength)> local = [];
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

                foreach (var unicast in nic.GetIPProperties().UnicastAddresses)
                {
                    local.Add((unicast.Address, unicast.PrefixLength));
                }
            }
        }
        catch (Exception e)
        {
            if (Interlocked.Exchange(ref unreadableLogged, 1) == 0)
            {
                Log.Write($"The network adapters could not be read, so connections are not checked for coming from this laptop's networks: {e.Message}");
            }

            return true;
        }

        return IsLocal(remote, local);
    }

    /// <summary>The rule itself, over a given list of local addresses and their prefix lengths.</summary>
    public static bool IsLocal(IPAddress remote, IEnumerable<(IPAddress Address, int PrefixLength)> local)
    {
        var ip = remote.IsIPv4MappedToIPv6 ? remote.MapToIPv4() : remote;
        if (IPAddress.IsLoopback(ip) || ip.IsIPv6LinkLocal || IsIPv4LinkLocal(ip))
        {
            return true;
        }

        var target = ip.GetAddressBytes();
        foreach (var (address, prefixLength) in local)
        {
            var own = address.IsIPv4MappedToIPv6 ? address.MapToIPv4() : address;
            if (own.AddressFamily == ip.AddressFamily && prefixLength > 0 && SamePrefix(own.GetAddressBytes(), target, prefixLength))
            {
                return true;
            }
        }

        return false;
    }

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
