import Darwin
import Foundation

/// The one-time secret behind the QR code the "Pair a phone" panel shows, the twin of the C# `QrPairing`: 16 random
/// bytes, good for two minutes and for one pairing. A phone that scanned the code proves it with
/// `LinkCrypto.qrPhoneProof` inside a QR pairing (`LinkWire.modeQrPair`); `take(ifProves:)` checks a proof against the
/// secret and hands it out, forgetting it, only when the proof is right, so a code is never good twice. A wrong proof
/// leaves the code showing: the secret is 128 bits, so a guess spends nothing a guesser could use, and spending the
/// code on one would let any device on the network close the owner's panel with a single bad proof. Wrong proofs still
/// count against the pairing lock. At most one secret lives at a time: showing a new code kills the old one. Every copy
/// handed out is the caller's to zero. Main thread only, as `LinkResponder` and the panel are.
public final class QrPairing {
    public static let secretLength = 16
    public static let lifetimeSeconds: TimeInterval = 120

    private let now: () -> TimeInterval
    private var secret: [UInt8]?
    private var expires: TimeInterval = 0

    /// A phone spent the showing code with a right proof: the phone's name when it paired, nil when the pairing did not
    /// finish after that. The panel closes on it.
    public var onSpent: ((String?) -> Void)?

    /// `now` is a monotonic clock in seconds; a test passes its own.
    public init(now: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime }) {
        self.now = now
    }

    /// The owner's "Pair with a QR code" switch, off until set. While off no code counts as showing and none is
    /// taken, so every QR pairing is refused whatever a panel shows; turning it off kills the code.
    public var allowed = false {
        didSet {
            if !allowed { clear() }
        }
    }

    /// The switch's name, for the menu and the question.
    public static var settingName: String { tr("Qr_Setting", "Pair with a QR code") }

    /// What turning the switch on risks, asked once before it goes on.
    public static var risks: String {
        tr(
            "Qr_Risks",
            "Before you turn this on:\n"
                + "• Whoever scans the code first pairs, with no question on this laptop.\n"
                + "• Anyone who can see the code can scan it: someone behind you, a screen share, "
                + "a call, a recording, a photo.\n"
                + "• A paired phone controls this laptop (mouse, keyboard, clipboard, files, macros) "
                + "until you forget it.\n"
                + "• The code shows this laptop's name and network addresses.\n"
                + "Only scan a code you watched appear on your own laptop.")
    }

    /// True while QR pairing is allowed and a code is showing that has neither run out nor been used.
    public var showing: Bool {
        expire()
        return allowed && secret != nil
    }

    /// A new secret, replacing any before it; the copy returned goes into the QR text, then is zeroed.
    public func issue() -> [UInt8] {
        clear()
        let fresh = Hex.random(Self.secretLength)
        secret = fresh
        expires = now() + Self.lifetimeSeconds
        return fresh
    }

    /// The panel closed: the code on it is dead.
    public func withdraw() {
        clear()
    }

    /// The secret, for this Mac's proof back, and gone from here, when `proves` passes on it. Nil when no code is
    /// showing, it ran out, or the proof is wrong; `showing` tells the first two from the last. The caller zeroes what
    /// it gets.
    func take(ifProves proves: ([UInt8]) -> Bool) -> (secret: [UInt8]?, showing: Bool) {
        expire()
        // QR pairing switched off: whatever code there was is dead, and nothing is taken.
        guard allowed else {
            clear()
            return (nil, false)
        }
        guard let held = secret else { return (nil, false) }
        guard proves(held) else { return (nil, true) }
        secret = nil
        return (held, true)
    }

    /// Tells the panel how the code it showed was spent (`onSpent`).
    func report(_ pairedName: String?) {
        onSpent?(pairedName)
    }

    /// Overwrites `bytes` with zeros in place.
    public static func zero(_ bytes: inout [UInt8]) {
        // ponytail: an Array may have been copied before this; the copies are the holders' to zero.
        bytes.withUnsafeMutableBytes { raw in
            if let base = raw.baseAddress {
                memset_s(base, raw.count, 0, raw.count)
            }
        }
    }

    private func expire() {
        if secret != nil && now() >= expires {
            clear()
        }
    }

    private func clear() {
        if var old = secret {
            secret = nil
            Self.zero(&old)
        }
    }
}

/// What a pairing QR code says: `edgepad://pair?v=1&i=<id>&s=<secret>&p=<port>&h=<hosts>&n=<name>`, the twin of the C#
/// `QrText`. `i` is the laptop's 16-byte link id and `s` the 16-byte one-time secret, both base64url without padding;
/// `p` the link port in decimal; `h` one to eight IP literals, comma-joined, no zone; `n` the laptop's name, UTF-8 in
/// base64url, optional. A reader ignores keys it does not know and refuses a repeated key, any other version, or a
/// field out of shape. Pinned by protocol/qr-vectors.txt.
public struct QrText: Equatable {
    public static let prefix = "edgepad://pair?"
    public static let maxHosts = 8

    public let laptopId: [UInt8]
    public let secret: [UInt8]
    public let port: Int
    /// IP literals as text: dotted-quad IPv4 or IPv6.
    public let hosts: [String]
    public let name: String

    public init(laptopId: [UInt8], secret: [UInt8], port: Int, hosts: [String], name: String) {
        self.laptopId = laptopId
        self.secret = secret
        self.port = port
        self.hosts = hosts
        self.name = name
    }

    /// The text the QR code carries. It holds the secret: show it, never log it.
    public func write() -> String {
        let joined = hosts.prefix(Self.maxHosts).joined(separator: ",")
        let utf8 = Array(LinkWire.nameField(name).dropFirst())
        return Self.prefix + "v=1&i=\(Self.base64Url(laptopId))&s=\(Self.base64Url(secret))&p=\(port)&h=\(joined)"
            + "&n=\(Self.base64Url(utf8))"
    }

    /// The fields of `text`, or nil when it is not a pairing code this version reads.
    static func read(_ text: String) -> QrText? {
        guard text.hasPrefix(prefix) else { return nil }
        var fields: [String: String] = [:]
        for part in text.dropFirst(prefix.count).split(separator: "&", omittingEmptySubsequences: false) {
            guard let equals = part.firstIndex(of: "="), equals != part.startIndex else { return nil }
            let key = String(part[..<equals])
            guard fields[key] == nil else { return nil }
            fields[key] = String(part[part.index(after: equals)...])
        }
        guard fields["v"] == "1",
            let id = bytes(fields["i"]), id.count == LinkWire.idLength,
            let secret = bytes(fields["s"]), secret.count == QrPairing.secretLength,
            let port = portOf(fields["p"]),
            let hosts = hostsOf(fields["h"])
        else { return nil }
        var name = ""
        if let n = fields["n"] {
            guard let utf8 = bytes(n), utf8.count <= LinkWire.maxNameBytes else { return nil }
            name = String(decoding: utf8, as: UTF8.self)
        }
        return QrText(laptopId: id, secret: secret, port: port, hosts: hosts, name: name)
    }

    static func base64Url(_ bytes: [UInt8]) -> String {
        Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    private static func bytes(_ field: String?) -> [UInt8]? {
        guard let field,
            field.utf8.allSatisfy({ isAsciiLetterOrDigit($0) || $0 == UInt8(ascii: "-") || $0 == UInt8(ascii: "_") })
        else { return nil }
        var standard = field.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        standard += String(repeating: "=", count: (4 - standard.utf8.count % 4) % 4)
        return Data(base64Encoded: standard).map { Array($0) }
    }

    private static func portOf(_ field: String?) -> Int? {
        guard let field, (1...5).contains(field.utf8.count), field.utf8.allSatisfy(isAsciiDigit),
            let port = Int(field), (1...65535).contains(port)
        else { return nil }
        return port
    }

    private static func hostsOf(_ field: String?) -> [String]? {
        guard let field, !field.isEmpty else { return nil }
        let parts = field.split(separator: ",", omittingEmptySubsequences: false)
        guard parts.count <= maxHosts else { return nil }
        var hosts: [String] = []
        for part in parts {
            guard let literal = literal(String(part)) else { return nil }
            hosts.append(literal)
        }
        return hosts
    }

    /// A dotted-quad IPv4 or an IPv6 literal, in its usual form; nothing a resolver would look up and no zone.
    private static func literal(_ text: String) -> String? {
        if text.contains(":") {
            guard text.utf8.count <= 39,
                text.utf8.allSatisfy({ isAsciiHexDigit($0) || $0 == UInt8(ascii: ":") })
            else { return nil }
            var v6 = in6_addr()
            guard inet_pton(AF_INET6, text, &v6) == 1 else { return nil }
            var out = [CChar](repeating: 0, count: Int(INET6_ADDRSTRLEN))
            guard inet_ntop(AF_INET6, &v6, &out, socklen_t(out.count)) != nil else { return nil }
            return String(decoding: out.prefix { $0 != 0 }.map { UInt8(bitPattern: $0) }, as: UTF8.self)
        }
        let octets = text.split(separator: ".", omittingEmptySubsequences: false)
        guard octets.count == 4 else { return nil }
        var values: [Int] = []
        for octet in octets {
            guard (1...3).contains(octet.utf8.count), octet.utf8.allSatisfy(isAsciiDigit), let value = Int(octet),
                value <= 255
            else { return nil }
            values.append(value)
        }
        return values.map { String($0) }.joined(separator: ".")
    }

    private static func isAsciiDigit(_ byte: UInt8) -> Bool {
        (48...57).contains(byte)
    }

    private static func isAsciiLetterOrDigit(_ byte: UInt8) -> Bool {
        isAsciiDigit(byte) || (65...90).contains(byte) || (97...122).contains(byte)
    }

    private static func isAsciiHexDigit(_ byte: UInt8) -> Bool {
        Hex.isDigit(byte)
    }
}
