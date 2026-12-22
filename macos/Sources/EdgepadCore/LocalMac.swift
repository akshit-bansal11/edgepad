import Darwin
import Foundation

/// The hardware address of the interface a phone reached this Mac through, as TEXT 51 MAC_ADDRESS carries it, so the
/// phone can wake the Mac later (Wake-on-LAN). Sent only over an admitted network link while the wake switch is on;
/// never logged.
public enum LocalMac {
    /// One interface as `pick` sees it.
    public struct Adapter: Equatable {
        public let mac: [UInt8]
        /// The interface's own addresses as raw bytes, IPv4 as 4, IPv6 as 16.
        public let addresses: [[UInt8]]
        public let loopback: Bool

        public init(mac: [UInt8], addresses: [[UInt8]], loopback: Bool) {
            self.mac = mac
            self.addresses = addresses
            self.loopback = loopback
        }
    }

    /// 12 lowercase hex digits, or nil for anything but a 6-byte address that is not all zero.
    public static func format(_ mac: [UInt8]) -> String? {
        guard mac.count == 6, mac.contains(where: { $0 != 0 }) else { return nil }
        return mac.map { String(format: "%02x", $0) }.joined()
    }

    /// The MAC of the interface that owns `local`; nil when none does, or it is loopback or has no hardware.
    public static func pick(_ adapters: [Adapter], local: [UInt8]) -> String? {
        adapters.lazy
            .filter { !$0.loopback && $0.addresses.contains(local) }
            .compactMap { format($0.mac) }
            .first
    }


    /// Whether a non-loopback interface in `adapters` still holds `local`: false once its interface is gone, as with Wi-Fi
    /// switched off while a cable is up.
    public static func holds(_ adapters: [Adapter], local: [UInt8]) -> Bool {
        adapters.contains { !$0.loopback && $0.addresses.contains(local) }
    }

    /// `holds` for this Mac's interfaces now.
    public static func isHeld(local: [UInt8]) -> Bool {
        holds(current(), local: local)
    }
    /// The MAC for a link whose local end is `local` (raw bytes, an IPv4-mapped address as its IPv4 four).
    public static func forLocal(_ local: [UInt8]) -> String? {
        pick(current(), local: local)
    }

    /// This Mac's interfaces now, from getifaddrs: each name's link-layer address and IP addresses together.
    static func current() -> [Adapter] {
        var head: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&head) == 0, let first = head else { return [] }
        defer { freeifaddrs(head) }
        var macs: [String: [UInt8]] = [:]
        var addresses: [String: [[UInt8]]] = [:]
        var loopbacks: Set<String> = []
        for entry in sequence(first: first, next: { $0.pointee.ifa_next }) {
            guard let address = entry.pointee.ifa_addr else { continue }
            let name = String(cString: entry.pointee.ifa_name)
            if entry.pointee.ifa_flags & UInt32(IFF_LOOPBACK) != 0 {
                loopbacks.insert(name)
            }
            switch Int32(address.pointee.sa_family) {
            case AF_LINK:
                // A sockaddr_dl: sdl_nlen at byte 5, sdl_alen at 6, sdl_data from byte 8, the name before the address.
                let raw = UnsafeRawPointer(address)
                let nameLength = Int(raw.load(fromByteOffset: 5, as: UInt8.self))
                let addressLength = Int(raw.load(fromByteOffset: 6, as: UInt8.self))
                if addressLength == 6 {
                    macs[name] = LocalNetwork.field(address, at: 8 + nameLength, count: 6)
                }
            case AF_INET:
                addresses[name, default: []].append(LocalNetwork.field(address, at: 4, count: 4))
            case AF_INET6:
                addresses[name, default: []].append(LocalNetwork.field(address, at: 8, count: 16))
            default:
                continue
            }
        }
        return addresses.map { name, own in
            Adapter(mac: macs[name] ?? [], addresses: own, loopback: loopbacks.contains(name))
        }
    }
}

/// The menu's "Let your phone wake this Mac from sleep" switch. Off when unset: it shares this Mac's hardware address
/// with the phone. While it is on, TEXT 9 names wake and a network link sends TEXT 51. It changes nothing on the Mac:
/// "Wake for network access" in System Settings is the owner's to turn on.
public enum WakeSetting {
    static let key = "wakeFromPhone"

    public static func isOn(_ defaults: UserDefaults = .standard) -> Bool {
        defaults.bool(forKey: Self.key)
    }

    public static func set(_ on: Bool, _ defaults: UserDefaults = .standard) {
        defaults.set(on, forKey: Self.key)
    }
}
