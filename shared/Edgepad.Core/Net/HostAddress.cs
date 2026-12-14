using System.Net;

namespace Edgepad.Net;

/// <summary>
/// One way to read a phone's address wherever it is compared, counted or shown, so the listener's per-host cap, the
/// pairing lock and the local-network checks all see the same host.
/// </summary>
internal static class HostAddress
{
    /// <summary>
    /// <paramref name="address"/> as IPv4 when it is an IPv4-mapped IPv6 address: an IPv4 phone reaches a dual-stack
    /// socket as ::ffff:a.b.c.d, the same host as a.b.c.d.
    /// </summary>
    public static IPAddress Unmapped(IPAddress address) =>
        address.IsIPv4MappedToIPv6 ? address.MapToIPv4() : address;

    /// <summary>
    /// The address one host is counted under: <see cref="Unmapped"/>, without an IPv6 scope id. The scope id names the
    /// adapter on this laptop that the packet came in on, not the phone, and <see cref="IPAddress.Equals(object?)"/>
    /// compares it.
    /// </summary>
    public static IPAddress Key(IPAddress address) => new(Unmapped(address).GetAddressBytes());
}
