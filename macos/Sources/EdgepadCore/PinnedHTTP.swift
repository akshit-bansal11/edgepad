import Foundation
import Network

/// One HTTP/1.1 GET over a connection to an IP address that was already checked, so the host name is never looked up
/// a second time (DNS rebinding). For https the certificate is still validated for the host name: the TLS server name
/// is set on the connection, which sends it as SNI and judges the certificate against it.
final class PinnedHTTP: @unchecked Sendable {
    struct Reply: Equatable {
        let status: Int
        let location: String?
        /// At most `limit + 1` bytes: one past the limit tells the caller the body was longer.
        let body: Data
    }

    /// Headers and chunk framing may add this much on top of the body limit.
    private static let overhead = 32 * 1024

    /// `address` is 4 or 16 raw bytes. `done` is called once, on a private queue: nil for any failure or timeout.
    static func get(
        _ url: URL, address: [UInt8], limit: Int, timeout: TimeInterval, done: @escaping (Reply?) -> Void
    ) {
        guard let connection = Self.connection(url, address: address),
            let request = Self.request(url)
        else {
            done(nil)
            return
        }
        PinnedHTTP(connection: connection, request: request, limit: limit, done: done).start(timeout: timeout)
    }

    private let connection: NWConnection
    private let request: Data
    private let limit: Int
    private let done: (Reply?) -> Void
    private let queue = DispatchQueue(label: "edgepad.pinned-http")
    private var raw = Data()
    private var finished = false

    private init(connection: NWConnection, request: Data, limit: Int, done: @escaping (Reply?) -> Void) {
        self.connection = connection
        self.request = request
        self.limit = limit
        self.done = done
    }

    private func start(timeout: TimeInterval) {
        connection.stateUpdateHandler = { [self] state in
            switch state {
            case .ready:
                connection.send(
                    content: request,
                    completion: .contentProcessed { [self] error in
                        if error != nil { finish(nil) } else { receive() }
                    })
            case .failed, .cancelled:
                finish(nil)
            default:
                break
            }
        }
        queue.asyncAfter(deadline: .now() + timeout) { [self] in finish(nil) }
        connection.start(queue: queue)
    }

    private func receive() {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 16 * 1024) { [self] data, _, closed, error in
            if let data { raw.append(data) }
            let atEnd = closed || error != nil
            let parsed = Self.parse([UInt8](raw), limit: limit, atEnd: atEnd)
            if parsed.finished || raw.count > limit + Self.overhead {
                finish(parsed.finished ? parsed.reply : nil)
            } else if atEnd {
                finish(nil)
            } else {
                receive()
            }
        }
    }

    private func finish(_ reply: Reply?) {
        guard !finished else { return }
        finished = true
        connection.cancel()
        done(reply)
    }

    /// A TCP connection to the raw address on the URL's port, with TLS for https.
    private static func connection(_ url: URL, address: [UInt8]) -> NWConnection? {
        guard let scheme = url.scheme?.lowercased(), scheme == "http" || scheme == "https",
            let host = url.host, !host.isEmpty,
            let port = NWEndpoint.Port(rawValue: UInt16(clamping: url.port ?? (scheme == "https" ? 443 : 80)))
        else { return nil }
        let endpoint: NWEndpoint.Host
        if address.count == 4, let v4 = IPv4Address(Data(address)) {
            endpoint = .ipv4(v4)
        } else if address.count == 16, let v6 = IPv6Address(Data(address)) {
            endpoint = .ipv6(v6)
        } else {
            return nil
        }
        let parameters: NWParameters
        if scheme == "https" {
            let tls = NWProtocolTLS.Options()
            sec_protocol_options_set_tls_server_name(tls.securityProtocolOptions, host)
            parameters = NWParameters(tls: tls, tcp: NWProtocolTCP.Options())
        } else {
            parameters = .tcp
        }
        return NWConnection(host: endpoint, port: port, using: parameters)
    }

    private static func request(_ url: URL) -> Data? {
        guard let parts = URLComponents(url: url, resolvingAgainstBaseURL: false), let host = url.host else {
            return nil
        }
        let path = parts.percentEncodedPath.isEmpty ? "/" : parts.percentEncodedPath
        let target = parts.percentEncodedQuery.map { path + "?" + $0 } ?? path
        let named = url.port.map { host + ":" + String($0) } ?? host
        let lines = [
            "GET \(target) HTTP/1.1", "Host: \(named)", "User-Agent: Edgepad", "Accept: */*",
            "Accept-Encoding: identity", "Connection: close", "", "",
        ]
        return Data(lines.joined(separator: "\r\n").utf8)
    }

    /// Reads what has arrived. `finished` is true once the reply is whole, or once the body is past `limit`; `reply`
    /// is nil while the headers are incomplete, or for a reply that ended short of its declared length.
    static func parse(_ raw: [UInt8], limit: Int, atEnd: Bool) -> (reply: Reply?, finished: Bool) {
        let gap: [UInt8] = [13, 10, 13, 10]
        guard let split = raw.indices.dropLast(3).first(where: { raw[$0..<($0 + 4)].elementsEqual(gap) }) else {
            return (nil, false)
        }
        let head = String(decoding: raw[..<split], as: UTF8.self).components(separatedBy: "\r\n")
        let status = head.first.flatMap { $0.split(separator: " ").dropFirst().first }.flatMap { Int($0) }
        guard let status else { return (nil, true) }
        var headers: [String: String] = [:]
        for line in head.dropFirst() {
            guard let colon = line.firstIndex(of: ":") else { continue }
            let key = line[..<colon].lowercased()
            headers[key] = line[line.index(after: colon)...].trimmingCharacters(in: .whitespaces)
        }
        let rest = Array(raw[(split + 4)...])
        let chunked = headers["transfer-encoding"]?.lowercased().contains("chunked") == true
        let decoded = chunked ? dechunk(rest, limit: limit) : (rest, false)
        let body = decoded.0
        let declared = headers["content-length"].flatMap { Int($0) }
        let complete = chunked ? decoded.1 : (declared.map { rest.count >= $0 } ?? false)
        let whole = complete || body.count > limit
        guard whole || atEnd else { return (nil, false) }
        if !whole, chunked || declared.map({ body.count < $0 }) == true { return (nil, true) }
        let kept = body.prefix(limit + 1)
        return (Reply(status: status, location: headers["location"], body: Data(kept)), true)
    }

    /// The bytes of a chunked body, and whether its last chunk has arrived (or the body is past `limit`).
    private static func dechunk(_ bytes: [UInt8], limit: Int) -> ([UInt8], Bool) {
        var out: [UInt8] = []
        var at = 0
        while at < bytes.count {
            guard let eol = (at..<max(at, bytes.count - 1)).first(where: { bytes[$0] == 13 && bytes[$0 + 1] == 10 })
            else { return (out, false) }
            let sizeText = String(decoding: bytes[at..<eol], as: UTF8.self).split(separator: ";").first ?? ""
            // A negative or absurd size from a hostile server ends the body instead of trapping on a range or an add.
            guard let size = Int(sizeText.trimmingCharacters(in: .whitespaces), radix: 16), size >= 0 else {
                return (out, true)
            }
            if size == 0 { return (out, true) }
            let start = eol + 2
            let left = bytes.count - start
            out.append(contentsOf: bytes[start..<(start + min(size, left))])
            if out.count > limit { return (out, true) }
            if size > left - 2 { return (out, false) }
            at = start + size + 2
        }
        return (out, false)
    }
}
