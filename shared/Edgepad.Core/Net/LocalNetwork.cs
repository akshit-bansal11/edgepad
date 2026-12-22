using System.Net;
using System.Net.NetworkInformation;

namespace Edgepad.Net;

/// <summary>Whether the laptop address a phone connected on is still on an interface that is up.</summary>
internal static class LocalNetwork
{
    /// <summary>
    /// False only when the interfaces could be listed and none that is up holds <paramref name="address"/>: Wi-Fi switched off
    /// while a cable is still up. True when the OS could not say, so a session is never ended on a guess.
    /// </summary>
    public static bool IsUp(IPAddress address)
    {
        try
        {
            return Holds(
                NetworkInterface.GetAllNetworkInterfaces()
                    .Where(nic => nic.OperationalStatus == OperationalStatus.Up)
                    .SelectMany(nic => nic.GetIPProperties().UnicastAddresses.Select(u => u.Address)),
                address);
        }
        catch (NetworkInformationException)
        {
            return true;
        }
    }

    /// <summary>Whether <paramref name="addresses"/> holds <paramref name="wanted"/>, an IPv4-mapped IPv6 address as its IPv4 four.</summary>
    internal static bool Holds(IEnumerable<IPAddress> addresses, IPAddress wanted)
    {
        var plain = wanted.IsIPv4MappedToIPv6 ? wanted.MapToIPv4() : wanted;
        return addresses.Any(address => address.Equals(plain));
    }
}
