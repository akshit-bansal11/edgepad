import Darwin
import Foundation

/// Whether a connection comes from one of this Mac's own networks: the subnet of any local interface, a link-local
/// address, or the loopback. The same rule as the Windows firewall's `localsubnet` and the Linux listener, so a Mac
/// with a routable address does not expose the pairing port beyond its own networks.
public enum LocalNetwork {
    /// One of this Mac's addresses and its netmask, as raw bytes of the same length (4 or 16).
    public struct Subnet: Equatable {
        public let address: [UInt8]
        public let mask: [UInt8]

        public init(address: [UInt8], mask: [UInt8]) {
            self.address = address
            self.mask = mask
        }
    }

    /// True for `remote` (an IPv4 or IPv6 address as text, without a `%scope`) on one of `own`'s subnets, link-local,
    /// or the loopback. `own` nil means the interface list could not be read: the connection is let through, as
    /// before this check existed, since refusing every phone would be worse than the pairing spam it guards against.
    public static func isLocal(_ remote: String, among own: [Subnet]?) -> Bool {
        guard let own else { return true }
        guard let ip = bytes(remote) else { return false }
        if ip.count == 4 {
            if ip[0] == 127 || (ip[0] == 169 && ip[1] == 254) { return true }
        } else if ip == loopback6 || (ip[0] == 0xFE && ip[1] & 0xC0 == 0x80) {
            return true
        }
        return own.contains { subnet in
            let single = subnet.mask.allSatisfy { $0 == 0xFF }
            let mask = single ? tailnetMask(subnet.address) ?? subnet.mask : subnet.mask
            return subnet.address.count == ip.count && mask.count == ip.count && mask.contains { $0 != 0 }
                && (0..<ip.count).allSatisfy { subnet.address[$0] & mask[$0] == ip[$0] & mask[$0] }
        }
    }

    /// This Mac's addresses and netmasks now, or nil when they cannot be read. Read per connection, so a network
    /// joined a moment ago counts at once.
    public static func current() -> [Subnet]? {
        var head: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&head) == 0, let first = head else { return nil }
        defer { freeifaddrs(head) }
        var subnets: [Subnet] = []
        for entry in sequence(first: first, next: { $0.pointee.ifa_next }) {
            // A switched-off interface's old subnet is not this Mac's network; a tunnel (utun) that is up counts.
            guard entry.pointee.ifa_flags & UInt32(IFF_UP) != 0 else { continue }
            guard let address = entry.pointee.ifa_addr, let mask = entry.pointee.ifa_netmask else { continue }
            switch Int32(address.pointee.sa_family) {
            case AF_INET:
                // sin_addr sits 4 bytes into a sockaddr_in, sin6_addr 8 bytes into a sockaddr_in6.
                subnets.append(Subnet(address: field(address, at: 4, count: 4), mask: field(mask, at: 4, count: 4)))
            case AF_INET6:
                subnets.append(
                    Subnet(address: field(address, at: 8, count: 16), mask: field(mask, at: 8, count: 16)))
            default:
                continue
            }
        }
        return subnets
    }

    /// Tailscale gives this Mac a /32 (IPv4) or /128 (IPv6) on its utun, which matches no peer. Its peers share
    /// 100.64.0.0/10 and fd7a:115c:a1e0::/48, so a single address of ours in either range stands for the whole range.
    /// Only a single address: a carrier-grade NAT link also hands out 100.64.0.0/10, with a real prefix, and its other
    /// customers are not this Mac's network.
    static func tailnetMask(_ own: [UInt8]) -> [UInt8]? {
        if own.count == 4, own[0] == 100, own[1] & 0xC0 == 0x40 {
            return [0xFF, 0xC0, 0, 0]
        }
        if own.count == 16, own[0..<6].elementsEqual([0xFD, 0x7A, 0x11, 0x5C, 0xA1, 0xE0]) {
            return Array(repeating: 0xFF, count: 6) + Array(repeating: 0, count: 10)
        }
        return nil
    }

    private static let loopback6: [UInt8] = Array(repeating: 0, count: 15) + [1]

    /// The address bytes of `text`, an IPv4-mapped IPv6 address as its IPv4 four; nil when it is neither.
    static func bytes(_ text: String) -> [UInt8]? {
        var v4 = in_addr()
        if inet_pton(AF_INET, text, &v4) == 1 {
            return withUnsafeBytes(of: &v4) { Array($0) }
        }
        var v6 = in6_addr()
        guard inet_pton(AF_INET6, text, &v6) == 1 else { return nil }
        let all = withUnsafeBytes(of: &v6) { Array($0) }
        if all[0..<10].allSatisfy({ $0 == 0 }) && all[10] == 0xFF && all[11] == 0xFF {
            return Array(all[12..<16])
        }
        return all
    }

    /// `count` bytes from `offset` into a sockaddr. A netmask's sockaddr may be cut short after its last non-zero byte
    /// (its `sa_len` says how long it is), so bytes past that read as zero rather than past its end.
    private static func field(_ socketAddress: UnsafeMutablePointer<sockaddr>, at offset: Int, count: Int) -> [UInt8] {
        let length = Int(socketAddress.pointee.sa_len)
        let raw = UnsafeRawPointer(socketAddress)
        return (0..<count).map { index in
            offset + index < length ? raw.load(fromByteOffset: offset + index, as: UInt8.self) : 0
        }
    }
}
