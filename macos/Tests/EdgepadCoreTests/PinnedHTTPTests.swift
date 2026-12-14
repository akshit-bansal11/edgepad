import XCTest

@testable import EdgepadCore

final class PinnedHTTPTests: XCTestCase {
    private func bytes(_ text: String) -> [UInt8] { Array(text.utf8) }

    func testALengthedReplyIsWholeOnlyOnceItsBodyArrived() throws {
        let head = "HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\n"

        XCTAssertFalse(PinnedHTTP.parse(bytes(head + "abc"), limit: 100, atEnd: false).finished)

        let whole = PinnedHTTP.parse(bytes(head + "abcde"), limit: 100, atEnd: false)
        XCTAssertTrue(whole.finished)
        XCTAssertEqual(try XCTUnwrap(whole.reply).body, Data("abcde".utf8))
    }

    func testARedirectCarriesItsLocation() throws {
        let raw = bytes("HTTP/1.1 301 Moved\r\nLocation: https://b.test/x\r\nContent-Length: 0\r\n\r\n")

        let reply = try XCTUnwrap(PinnedHTTP.parse(raw, limit: 100, atEnd: false).reply)

        XCTAssertEqual(reply.status, 301)
        XCTAssertEqual(reply.location, "https://b.test/x")
    }

    func testAHostileChunkSizeEndsTheBodyWithoutTrapping() {
        let head = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n"

        XCTAssertTrue(PinnedHTTP.parse(bytes(head + "-5\r\nabc\r\n"), limit: 100, atEnd: false).finished)
        XCTAssertFalse(PinnedHTTP.parse(bytes(head + "7fffffffffffffff\r\nabc"), limit: 100, atEnd: false).finished)
    }

    func testAChunkedBodyIsJoined() throws {
        let raw = bytes("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n2\r\nde\r\n0\r\n\r\n")

        let parsed = PinnedHTTP.parse(raw, limit: 100, atEnd: false)

        XCTAssertTrue(parsed.finished)
        XCTAssertEqual(try XCTUnwrap(parsed.reply).body, Data("abcde".utf8))
    }

    func testABodyPastTheLimitStopsOneByteOver() throws {
        let raw = bytes("HTTP/1.1 200 OK\r\nContent-Length: 50\r\n\r\n" + String(repeating: "x", count: 20))

        let parsed = PinnedHTTP.parse(raw, limit: 10, atEnd: false)

        XCTAssertTrue(parsed.finished)
        XCTAssertEqual(try XCTUnwrap(parsed.reply).body.count, 11)
    }

    func testAReplyThatEndedShortOfItsLengthIsNothing() {
        let raw = bytes("HTTP/1.1 200 OK\r\nContent-Length: 9\r\n\r\nabc")

        let parsed = PinnedHTTP.parse(raw, limit: 100, atEnd: true)

        XCTAssertTrue(parsed.finished)
        XCTAssertNil(parsed.reply)
    }

    func testAReplyWithNoLengthEndsWithTheConnection() throws {
        let raw = bytes("HTTP/1.1 200 OK\r\n\r\nabc")

        XCTAssertFalse(PinnedHTTP.parse(raw, limit: 100, atEnd: false).finished)
        XCTAssertEqual(try XCTUnwrap(PinnedHTTP.parse(raw, limit: 100, atEnd: true).reply).body, Data("abc".utf8))
    }
}
