import XCTest

@testable import EdgepadCore

/// Answers every request from a table the test fills, and counts what was asked. No network.
final class FaviconStub: URLProtocol {
    private static let gate = NSLock()
    private static var answers: [String: (status: Int, body: [UInt8])] = [:]
    private static var asked: [String] = []

    static func reset(_ table: [String: (status: Int, body: [UInt8])]) {
        gate.lock()
        defer { gate.unlock() }
        answers = table
        asked = []
    }

    static var requests: [String] {
        gate.lock()
        defer { gate.unlock() }
        return asked
    }

    override class func canInit(with request: URLRequest) -> Bool { true }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        guard let url = request.url else { return }
        let answer = Self.take(url.absoluteString)
        let response = HTTPURLResponse(url: url, statusCode: answer.status, httpVersion: nil, headerFields: nil)
        if let response {
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        }
        client?.urlProtocol(self, didLoad: Data(answer.body))
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}

    private static func take(_ url: String) -> (status: Int, body: [UInt8]) {
        gate.lock()
        defer { gate.unlock() }
        asked.append(url)
        return answers[url] ?? (404, [])
    }
}

final class FaviconsTests: XCTestCase {
    private let folder = URL(fileURLWithPath: NSTemporaryDirectory())
        .appendingPathComponent("edgepad-favicons-" + UUID().uuidString)
    private let png: [UInt8] = [0x89, 0x50, 0x4E, 0x47, 1, 2, 3]
    private var now = Date(timeIntervalSince1970: 1_000_000)

    override func tearDown() {
        try? FileManager.default.removeItem(at: folder)
        super.tearDown()
    }

    /// What each host other than the macro's own resolves to; a host not here resolves to nothing.
    private var hosts: [String: [[UInt8]]] = [:]

    private func favicons() -> Favicons {
        Favicons(
            folder: folder, session: Favicons.makeSession(protocols: [FaviconStub.self]),
            now: { [unowned self] in self.now }, resolve: { [unowned self] host in self.hosts[host] })
    }

    /// An IP literal as raw bytes.
    private static func bytes(_ text: String) -> [UInt8] {
        var v4 = in_addr()
        if inet_pton(AF_INET, text, &v4) == 1 {
            return withUnsafeBytes(of: &v4) { Array($0) }
        }
        var v6 = in6_addr()
        XCTAssertEqual(inet_pton(AF_INET6, text, &v6), 1, text)
        return withUnsafeBytes(of: &v6) { Array($0) }
    }

    func testOnlyPublicAddressesCountAsPublic() {
        let cases: [(String, Bool)] = [
            ("93.184.216.34", true), ("2606:2800:220:1::248", true), ("127.0.0.1", false), ("10.1.2.3", false),
            ("172.16.0.1", false), ("172.32.0.1", true), ("192.168.1.1", false), ("169.254.169.254", false),
            ("100.64.0.1", false), ("0.0.0.0", false), ("224.0.0.1", false), ("::1", false), ("fe80::1", false),
            ("fd00::1", false), ("::ffff:192.168.1.1", false), ("198.18.0.1", false), ("192.0.0.8", false),
            ("64:ff9b::a00:1", false), ("2002:c0a8:101::1", false), ("2001:0:4136:e378::1", false),
            ("::10.0.0.1", false),
        ]
        for (address, expected) in cases {
            XCTAssertEqual(Favicons.isPublic(Self.bytes(address)), expected, address)
        }
    }

    func testAnIconOffTheSiteAtAPrivateAddressIsNeverAsked() {
        let page = #"<link rel="apple-touch-icon" href="https://router.test/i.png">"#
        FaviconStub.reset([
            "https://site.test/": (200, Array(page.utf8)),
            "https://router.test/i.png": (200, png),
            "https://site.test/favicon.ico": (200, [0, 0, 1, 0, 9]),
        ])
        hosts = ["router.test": [Self.bytes("192.168.1.1")]]

        XCTAssertEqual(ensure(favicons(), "https://site.test/"), true)

        XCTAssertEqual(FaviconStub.requests, ["https://site.test/", "https://site.test/favicon.ico"])
    }

    func testAnOwnHostThatWasPrivateFromTheStartStaysAllowed() {
        FaviconStub.reset([
            "https://nas.test/": (200, []),
            "https://nas.test/favicon.ico": (200, png),
        ])
        hosts = ["nas.test": [Self.bytes("192.168.1.20")]]

        XCTAssertEqual(ensure(favicons(), "https://nas.test/"), true)
    }

    func testAnOwnHostThatWasPublicMayNotTurnPrivateLater() {
        FaviconStub.reset([
            "https://site.test/": (200, []),
            "https://site.test/favicon.ico": (200, png),
        ])
        // Public when the fetch starts, the router's address on every answer after that.
        var answers = 0
        let icons = Favicons(
            folder: folder, session: Favicons.makeSession(protocols: [FaviconStub.self]),
            now: { [unowned self] in self.now },
            resolve: { _ in
                answers += 1
                return [FaviconsTests.bytes(answers == 1 ? "93.184.216.34" : "192.168.1.1")]
            })

        XCTAssertEqual(ensure(icons, "https://site.test/"), false)

        XCTAssertEqual(FaviconStub.requests, [])
    }

    func testAnIconOffTheSiteAtAPublicAddressIsAsked() {
        let page = #"<link rel="apple-touch-icon" href="https://cdn.test/i.png">"#
        FaviconStub.reset([
            "https://site.test/": (200, Array(page.utf8)),
            "https://cdn.test/i.png": (200, png),
        ])
        hosts = ["cdn.test": [Self.bytes("93.184.216.34")]]

        XCTAssertEqual(ensure(favicons(), "https://site.test/"), true)

        XCTAssertEqual(FaviconStub.requests, ["https://site.test/", "https://cdn.test/i.png"])
    }

    /// Runs one fetch to its end.
    private func ensure(_ icons: Favicons, _ link: String) -> Bool? {
        let finished = expectation(description: "fetch")
        var kept: Bool?
        let started = icons.ensure(URL(string: link)!) { result in
            kept = result
            finished.fulfill()
        }
        guard started else {
            // No fetch began, so `done` never comes; the expectation is still waited on, as XCTest requires.
            finished.fulfill()
            wait(for: [finished], timeout: 1)
            return nil
        }
        wait(for: [finished], timeout: 10)
        return kept
    }

    func testTheTouchIconWinsAndIsKept() throws {
        let page = #"<link rel="icon" href="/small.png"><link rel="apple-touch-icon" href="/big.png">"#
        FaviconStub.reset([
            "https://site.test/new": (200, Array(page.utf8)),
            "https://site.test/big.png": (200, png),
        ])
        let icons = favicons()

        XCTAssertEqual(ensure(icons, "https://site.test/new"), true)

        let path = try XCTUnwrap(icons.cachedPath(for: URL(string: "https://SITE.test/other")!))
        XCTAssertTrue(path.hasSuffix(".png"))
        XCTAssertEqual(FaviconStub.requests, ["https://site.test/new", "https://site.test/big.png"])
    }

    func testFaviconIcoIsTheFallback() {
        FaviconStub.reset([
            "https://plain.test/": (200, Array("<html></html>".utf8)),
            "https://plain.test/favicon.ico": (200, [0, 0, 1, 0, 9]),
        ])
        let icons = favicons()

        XCTAssertEqual(ensure(icons, "https://plain.test/"), true)
        XCTAssertTrue(icons.cachedPath(for: URL(string: "https://plain.test/")!)?.hasSuffix(".ico") == true)
    }

    func testRelativeLinksResolveAgainstThePage() {
        let links = Favicons.iconLinks(
            html: "<LINK REL='shortcut icon' HREF='img/f.gif?a=1&amp;b=2'>",
            base: URL(string: "https://x.test/dir/page")!)

        XCTAssertEqual(links.map { $0.absoluteString }, ["https://x.test/dir/img/f.gif?a=1&b=2"])
    }

    func testAnIconOnAnotherSiteNeedsHttps() {
        let page = URL(string: "http://a.test/")!
        XCTAssertTrue(Favicons.mayFetch(URL(string: "http://a.test/f.png")!, from: page))
        XCTAssertFalse(Favicons.mayFetch(URL(string: "http://cdn.test/f.png")!, from: page))
        XCTAssertTrue(Favicons.mayFetch(URL(string: "https://cdn.test/f.png")!, from: page))
        XCTAssertFalse(Favicons.mayFetch(URL(string: "file:///etc/passwd")!, from: page))
    }

    func testAnIconPast256KbOrNotAPictureIsRefused() {
        FaviconStub.reset([
            "https://big.test/": (200, []),
            "https://big.test/favicon.ico": (200, png + [UInt8](repeating: 0, count: Favicons.maxIconBytes)),
        ])
        XCTAssertEqual(ensure(favicons(), "https://big.test/"), false)

        FaviconStub.reset([
            "https://svg.test/": (200, []),
            "https://svg.test/favicon.ico": (200, Array("<svg></svg>".utf8)),
        ])
        XCTAssertEqual(ensure(favicons(), "https://svg.test/"), false)
    }

    func testOnlyAnOpenMacroLinkWithNoIconOfItsOwnIsFetched() {
        XCTAssertNotNil(Favicons.link(of: Macro(name: "C", target: "https://claude.ai/new")))
        XCTAssertNil(Favicons.link(of: Macro(name: "F", target: "file:///Applications/Mail.app")))
        XCTAssertNil(Favicons.link(of: Macro(name: "J", target: "javascript:alert(1)")))
        XCTAssertNil(Favicons.link(of: Macro(name: "T", target: "https://x.test", kind: .text)))
        XCTAssertNil(Favicons.link(of: Macro(name: "O", target: "https://x.test", icon: "/own.png")))
        XCTAssertNil(Favicons.link(of: Macro(name: "A", target: "/Applications/Mail.app")))
    }

    func testAKeptIconMakesNoRequest() {
        FaviconStub.reset([
            "https://site.test/": (200, []),
            "https://site.test/favicon.ico": (200, png),
        ])
        let icons = favicons()
        XCTAssertEqual(ensure(icons, "https://site.test/"), true)
        FaviconStub.reset([:])

        XCTAssertNil(ensure(icons, "https://site.test/again"))
        XCTAssertEqual(FaviconStub.requests, [])
    }

    func testASiteThatGaveNothingWaitsSevenDays() {
        FaviconStub.reset([:])
        let icons = favicons()
        XCTAssertEqual(ensure(icons, "https://gone.test/"), false)

        now += Favicons.retryAfter - 60
        XCTAssertNil(ensure(icons, "https://gone.test/"))

        now += 120
        XCTAssertEqual(ensure(icons, "https://gone.test/"), false)
    }
}
