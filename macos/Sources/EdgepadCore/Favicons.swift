import CryptoKit
import Foundation

/// The site's own icon for a macro that opens a web link, the twin of the laptop core's `Favicons`. Fetched once per
/// site and kept beside `macros.txt`, so a second connection makes no request.
///
/// Only the owner's own macro links are ever fetched: `link(of:)` reads a macro from the store, and nothing the
/// phone sends names a URL. The page is read for its first 64 KB within 5 s; the best `apple-touch-icon` wins, then
/// `icon` or `shortcut icon`, then `/favicon.ico`. An icon on another site is taken only over https. Only PNG, ICO,
/// JPEG or GIF bytes up to 256 KB are kept. A site that gives nothing is not asked again for 7 days.
///
/// The macro's own host may be anywhere, a home server included: the owner chose it. An icon link or a redirect to
/// any other host must reach public addresses only, so a page cannot point this Mac at its router or a service on
/// loopback. Redirects are followed by hand, at most 3, so each hop is checked.
public final class Favicons {
    public static let pageBytes = 64 * 1024
    public static let maxIconBytes = 256 * 1024
    public static let timeout: TimeInterval = 5
    public static let retryAfter: TimeInterval = 7 * 24 * 60 * 60
    private static let extensions = ["png", "ico", "jpg", "gif"]
    private static let maxRedirects = 3
    private static let maxCandidates = 3

    private let folder: URL
    private let session: URLSession?
    private let now: () -> Date
    private let resolve: (String) -> [[UInt8]]?
    private let gate = NSLock()
    private var fetching: Set<String> = []

    /// `resolve` gives a host's addresses as raw bytes (4 or 16), nil when it cannot; a test passes its own. With no
    /// `session`, which is every real use, each request dials the checked address (`PinnedHTTP`).
    public init(
        folder: URL, session: URLSession? = nil, now: @escaping () -> Date = { Date() },
        resolve: @escaping (String) -> [[UInt8]]? = Favicons.addresses
    ) {
        self.folder = folder
        self.session = session
        self.now = now
        self.resolve = resolve
    }

    /// `icons/` beside `macros.txt`.
    public static func forCurrentUser() -> Favicons {
        let support =
            FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?.path
            ?? NSHomeDirectory() + "/Library/Application Support"
        return Favicons(folder: URL(fileURLWithPath: support + "/Edgepad/icons"))
    }

    /// No cookies, no cache, 5 s, no redirect followed by the system. `protocols` lets a test answer the requests
    /// itself.
    public static func makeSession(protocols: [AnyClass] = []) -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = timeout
        configuration.timeoutIntervalForResource = timeout
        configuration.httpCookieAcceptPolicy = .never
        configuration.httpShouldSetCookies = false
        configuration.urlCache = nil
        configuration.protocolClasses = protocols + (configuration.protocolClasses ?? [])
        return URLSession(configuration: configuration, delegate: NoRedirects(), delegateQueue: nil)
    }

    /// Hands every redirect back as the response, for `get` to check and follow itself.
    private final class NoRedirects: NSObject, URLSessionTaskDelegate {
        func urlSession(
            _ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
            newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void
        ) {
            completionHandler(nil)
        }
    }

    /// The link a macro's icon may come from: an open macro with no picture of its own whose target is an absolute
    /// http or https address. Nil for everything else, a `file:` or `javascript:` target included.
    public static func link(of macro: Macro) -> URL? {
        guard macro.kind == .open, macro.icon == nil, let url = URL(string: macro.target),
            let scheme = url.scheme?.lowercased(), scheme == "http" || scheme == "https",
            let host = url.host, !host.isEmpty
        else { return nil }
        return url
    }

    /// The icon kept for `url`'s site, or nil.
    public func cachedPath(for url: URL) -> String? {
        guard let stem = stem(url) else { return nil }
        return Self.extensions.map { stem.path + "." + $0 }.first { FileManager.default.fileExists(atPath: $0) }
    }

    /// Starts one fetch for `url`'s site and says whether it did: not when the icon is kept already, the site gave
    /// nothing in the last 7 days, or a fetch for it is running. `done` is told true once an icon is kept, on the
    /// session's own queue.
    @discardableResult
    public func ensure(_ url: URL, done: @escaping (Bool) -> Void) -> Bool {
        guard let stem = stem(url), cachedPath(for: url) == nil, !missedRecently(stem) else { return false }
        let key = stem.lastPathComponent
        let started = locked { fetching.insert(key).inserted }
        guard started else { return false }
        // Off the caller's thread: the first step resolves the macro's own host, which blocks.
        DispatchQueue.global(qos: .utility).async { [self] in
            fetchIcon(page: url) { [self] found in
                let kept = found.map { keep($0.bytes, ext: $0.ext, stem: stem) } ?? false
                if !kept {
                    markMissed(stem)
                }
                locked { _ = fetching.remove(key) }
                done(kept)
            }
        }
        return true
    }

    /// `icons/<sha1 of the lowercase host>`, without an extension.
    private func stem(_ url: URL) -> URL? {
        guard let host = url.host?.lowercased(), !host.isEmpty else { return nil }
        let hex = Insecure.SHA1.hash(data: Data(host.utf8)).map { String(format: "%02x", $0) }.joined()
        return folder.appendingPathComponent(hex)
    }

    private func missedRecently(_ stem: URL) -> Bool {
        let marker = stem.path + ".miss"
        guard let date = (try? FileManager.default.attributesOfItem(atPath: marker))?[.modificationDate] as? Date
        else { return false }
        return now().timeIntervalSince(date) < Self.retryAfter
    }

    private func markMissed(_ stem: URL) {
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let marker = stem.path + ".miss"
        try? FileManager.default.removeItem(atPath: marker)
        FileManager.default.createFile(atPath: marker, contents: Data(), attributes: [.modificationDate: now()])
    }

    private func keep(_ bytes: [UInt8], ext: String, stem: URL) -> Bool {
        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            try Data(bytes).write(to: URL(fileURLWithPath: stem.path + "." + ext), options: .atomic)
            return true
        } catch {
            Log.write("A site icon could not be kept: \(error.localizedDescription)")
            return false
        }
    }

    /// The page, then each icon it names in order of preference, then `/favicon.ico`, until one is a picture.
    /// The macro's own host is resolved once, here: when it is public, every later hop to that host is held to
    /// public addresses too, so it cannot answer the page and then turn into this Mac's router. A host that is
    /// private from the start, a home server say, the owner chose, so it stays allowed.
    private func fetchIcon(page url: URL, done: @escaping ((bytes: [UInt8], ext: String)?) -> Void) {
        let own = url.host.flatMap { resolve($0.lowercased()) } ?? []
        let page = Site(url: url, checked: !own.isEmpty && own.allSatisfy(Self.isPublic))
        get(url, site: page, limit: Self.pageBytes, cut: true, hop: 0) { [self] data, final in
            let base = final ?? url
            let html = data.map { String(decoding: $0, as: UTF8.self) } ?? ""
            var candidates = Self.iconLinks(html: html, base: base)
            if let fallback = URL(string: "/favicon.ico", relativeTo: base)?.absoluteURL {
                candidates.append(fallback)
            }
            var allowed: [URL] = []
            for candidate in candidates where Self.mayFetch(candidate, from: url) && !allowed.contains(candidate) {
                allowed.append(candidate)
            }
            tryIcons(Array(allowed.prefix(Self.maxCandidates)), site: page, at: 0, done: done)
        }
    }

    private func tryIcons(
        _ candidates: [URL], site: Site, at index: Int, done: @escaping ((bytes: [UInt8], ext: String)?) -> Void
    ) {
        guard index < candidates.count else {
            done(nil)
            return
        }
        get(candidates[index], site: site, limit: Self.maxIconBytes, cut: false, hop: 0) { [self] data, _ in
            if let data, let ext = Self.imageExtension([UInt8](data)) {
                done(([UInt8](data), ext))
            } else {
                tryIcons(candidates, site: site, at: index + 1, done: done)
            }
        }
    }

    /// One GET, following up to `maxRedirects` redirects by hand so each hop is checked (`reachable`). Nil for a
    /// refusal, a failure, a status that is not 2xx, or a body past `limit` when `cut` is false; with `cut` the body
    /// is kept to its first `limit` bytes. The URL handed back is the one the body came from.
    private func get(
        _ url: URL, site: Site, limit: Int, cut: Bool, hop: Int, done: @escaping (Data?, URL?) -> Void
    ) {
        guard hop <= Self.maxRedirects, Self.mayFetch(url, from: site.url), let pin = pin(url, site: site) else {
            done(nil, nil)
            return
        }
        let answer = { [self] (status: Int, location: String?, data: Data?) in
            if (300..<400).contains(status), let location,
                let next = URL(string: location, relativeTo: url)?.absoluteURL
            {
                get(next, site: site, limit: limit, cut: cut, hop: hop + 1, done: done)
                return
            }
            guard let data, (200..<300).contains(status) else {
                done(nil, nil)
                return
            }
            if data.count > limit && !cut {
                done(nil, nil)
                return
            }
            done(cut ? data.prefix(limit) : data, url)
        }
        if let session {
            // Only a test passes a session (a stub answers it); it never touches the network.
            session.dataTask(with: url) { data, response, _ in
                let http = response as? HTTPURLResponse
                answer(http?.statusCode ?? 0, http?.value(forHTTPHeaderField: "Location"), data)
            }.resume()
        } else if let address = pin.address {
            // The connection goes to the very address that passed the check; the name is not looked up again.
            PinnedHTTP.get(url, address: address, limit: limit, timeout: Self.timeout) { reply in
                answer(reply?.status ?? 0, reply?.location, reply?.body)
            }
        } else {
            done(nil, nil)
        }
    }

    /// The macro's site, and whether its own host is held to public addresses (see `fetchIcon`).
    private struct Site {
        let url: URL
        let checked: Bool
    }

    /// The address to dial for `url`, or nil to refuse it. The macro's own host is allowed anywhere unless it was
    /// public at the start; any other host only when every address it resolves to is public. The one lookup made
    /// here is the only one: `PinnedHTTP` connects to the address returned, never to the name. Never on the main
    /// thread.
    private func pin(_ url: URL, site: Site) -> Pin? {
        guard let host = url.host?.lowercased(), !host.isEmpty else { return nil }
        let addresses = resolve(host) ?? []
        if host == site.url.host?.lowercased() && !site.checked { return Pin(address: addresses.first) }
        guard !addresses.isEmpty, addresses.allSatisfy(Self.isPublic) else {
            Log.write("A site icon was not fetched: a link led to an address that is not public")
            return nil
        }
        return Pin(address: addresses.first)
    }

    /// `address` is nil only for the macro's own host when it did not resolve.
    private struct Pin {
        let address: [UInt8]?
    }

    /// A host's IPv4 and IPv6 addresses as raw bytes, from the system resolver; nil when it gives none.
    public static func addresses(_ host: String) -> [[UInt8]]? {
        var hints = addrinfo()
        hints.ai_socktype = SOCK_STREAM
        var head: UnsafeMutablePointer<addrinfo>?
        guard getaddrinfo(host, nil, &hints, &head) == 0, let first = head else { return nil }
        defer { freeaddrinfo(head) }
        var found: [[UInt8]] = []
        for entry in sequence(first: first, next: { $0.pointee.ai_next }) {
            guard let address = entry.pointee.ai_addr else { continue }
            switch Int32(address.pointee.sa_family) {
            case AF_INET:
                address.withMemoryRebound(to: sockaddr_in.self, capacity: 1) { v4 in
                    var bytes = v4.pointee.sin_addr
                    found.append(withUnsafeBytes(of: &bytes) { Array($0) })
                }
            case AF_INET6:
                address.withMemoryRebound(to: sockaddr_in6.self, capacity: 1) { v6 in
                    var bytes = v6.pointee.sin6_addr
                    found.append(withUnsafeBytes(of: &bytes) { Array($0) })
                }
            default:
                continue
            }
        }
        return found.isEmpty ? nil : found
    }

    /// False for loopback, unspecified, private, carrier-grade NAT, link-local, benchmark (198.18/15), IETF
    /// (192.0.0/24) and multicast IPv4; for IPv6 link-local, site-local, multicast and unique local; and for the
    /// IPv6 forms that carry an IPv4 inside (NAT64 64:ff9b, 6to4 2002::/16, Teredo 2001:0::/32, IPv4-compatible
    /// ::/96, loopback and unspecified among them). A v4-mapped IPv6 is checked as the IPv4 it carries. `address` is
    /// 4 or 16 raw bytes; anything else is not public. The twin of the laptop core's `Favicons.IsPublic`.
    public static func isPublic(_ address: [UInt8]) -> Bool {
        if address.count == 16, address.prefix(10).allSatisfy({ $0 == 0 }), address[10] == 0xFF, address[11] == 0xFF {
            return isPublic(Array(address.suffix(4)))
        }
        if address.count == 4 {
            let (a, b, c) = (address[0], address[1], address[2])
            return a != 0 && a != 10 && a != 127 && a < 224 && !(a == 100 && (64..<128).contains(b))
                && !(a == 169 && b == 254) && !(a == 172 && (16..<32).contains(b)) && !(a == 192 && b == 168)
                && !(a == 192 && b == 0 && c == 0) && !(a == 198 && (b == 18 || b == 19))
        }
        guard address.count == 16 else { return false }
        let embedsIpv4 =
            address.prefix(4) == [0x00, 0x64, 0xFF, 0x9B] || address.prefix(2) == [0x20, 0x02]
            || address.prefix(4) == [0x20, 0x01, 0x00, 0x00] || address.prefix(12).allSatisfy { $0 == 0 }
        let linkOrSiteLocal = address[0] == 0xFE && address[1] & 0x80 == 0x80
        let multicast = address[0] == 0xFF
        let uniqueLocal = address[0] & 0xFE == 0xFC
        return !(embedsIpv4 || linkOrSiteLocal || multicast || uniqueLocal)
    }

    /// http or https only, and https whenever the icon is on another site than the page.
    static func mayFetch(_ icon: URL, from page: URL) -> Bool {
        guard let scheme = icon.scheme?.lowercased(), scheme == "http" || scheme == "https" else { return false }
        let sameHost = icon.host?.lowercased() == page.host?.lowercased()
        return sameHost || scheme == "https"
    }

    /// The icons a page names, best first: every `apple-touch-icon`, then every `icon` or `shortcut icon`, each
    /// resolved against `base`.
    static func iconLinks(html: String, base: URL) -> [URL] {
        guard let tags = try? NSRegularExpression(pattern: #"<link\b[^>]*>"#, options: [.caseInsensitive]),
            let attributes = try? NSRegularExpression(
                pattern: #"([a-zA-Z-]+)\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)"#, options: [])
        else { return [] }
        var touch: [URL] = []
        var plain: [URL] = []
        let text = html as NSString
        for tag in tags.matches(in: html, range: NSRange(location: 0, length: text.length)) {
            let tagText = text.substring(with: tag.range)
            let tagString = tagText as NSString
            var values: [String: String] = [:]
            for attribute in attributes.matches(in: tagText, range: NSRange(location: 0, length: tagString.length)) {
                let key = tagString.substring(with: attribute.range(at: 1)).lowercased()
                let raw = tagString.substring(with: attribute.range(at: 2))
                values[key] = raw.trimmingCharacters(in: CharacterSet(charactersIn: "\"'"))
            }
            guard let rel = values["rel"]?.lowercased(), let href = values["href"], !href.isEmpty else { continue }
            let decoded = href.replacingOccurrences(of: "&amp;", with: "&")
            guard let url = URL(string: decoded, relativeTo: base)?.absoluteURL else { continue }
            let words = rel.split(separator: " ")
            if words.contains("apple-touch-icon") || words.contains("apple-touch-icon-precomposed") {
                touch.append(url)
            } else if words.contains("icon") {
                plain.append(url)
            }
        }
        return touch + plain
    }

    /// "png", "ico", "jpg" or "gif" for bytes that start like one, else nil: an SVG or a page is no icon here.
    static func imageExtension(_ bytes: [UInt8]) -> String? {
        if bytes.starts(with: [0x89, 0x50, 0x4E, 0x47]) { return "png" }
        if bytes.starts(with: [0x00, 0x00, 0x01, 0x00]) { return "ico" }
        if bytes.starts(with: [0xFF, 0xD8, 0xFF]) { return "jpg" }
        if bytes.starts(with: Array("GIF8".utf8)) { return "gif" }
        return nil
    }

    private func locked<T>(_ body: () -> T) -> T {
        gate.lock()
        defer { gate.unlock() }
        return body()
    }
}
