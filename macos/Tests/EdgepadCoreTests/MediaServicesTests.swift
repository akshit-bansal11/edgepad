import XCTest

@testable import EdgepadCore

final class MediaServicesTests: XCTestCase {
    func testTheTableEqualsTheSharedFile() throws {
        let file = try Fixtures.lines("media-services.txt").compactMap { line -> String? in
            guard line.hasPrefix("SERVICE ") else { return nil }
            let row = line.dropFirst(8).components(separatedBy: " #")[0]
            return row.trimmingCharacters(in: .whitespaces)
        }
        let code = MediaServices.table.map { "\($0.name)|\($0.matches.joined(separator: ","))" }
        XCTAssertEqual(file, code)
    }

    func testAHostIsTheHostOrASubDomain() {
        XCTAssertEqual(MediaServices.name(host: "www.netflix.com"), "Netflix")
        XCTAssertEqual(MediaServices.name(host: "music.youtube.com"), "YouTube Music")
        XCTAssertEqual(MediaServices.name(host: "www.youtube.com"), "YouTube")
        XCTAssertNil(MediaServices.name(host: "notnetflix.com"))
    }

    func testATitleWordStandsAlone() {
        XCTAssertEqual(MediaServices.name(title: "Prime Video: The Boys"), "Prime Video")
        XCTAssertNil(MediaServices.name(title: "Time complexity"))
    }

    func testTheHostBeatsATitleWordInAnEarlierRow() {
        XCTAssertEqual(MediaServices.name(host: "www.youtube.com", title: "Netflix trailer"), "YouTube")
        XCTAssertEqual(MediaServices.name(host: "example.org", title: "Netflix trailer"), "Netflix")
    }

    func testASocialSiteNamesATabOnlyOnAVideoPage() {
        func name(_ host: String, _ path: String, title: String = "Netflix") -> String? {
            MediaServices.streamingName(host: host, path: path, title: title)
        }
        XCTAssertEqual(name("www.netflix.com", "/watch/1", title: ""), "Netflix")
        for path in ["/reel/abc", "/reels/", "/reels", "/Reel/abc/"] {
            XCTAssertEqual(name("www.instagram.com", path), "Instagram", path)
        }
        for path in ["/reel/1", "/watch", "/watch/"] {
            XCTAssertEqual(name("WWW.Facebook.com", path), "Facebook", path)
        }
        for path in ["", "/", "/p/abc", "/reelz/1", "/myreel", "/someone/reel/1", "/watchparty"] {
            XCTAssertNil(name("www.instagram.com", path), path)
            XCTAssertNil(name("facebook.com", path), path)
        }
        for host in ["www.linkedin.com", "x.com"] {
            XCTAssertNil(name(host, "/reel/1"), host)
        }
        for host in ["instagram.com.evil.example", "notinstagram.com", "example.org"] {
            XCTAssertNil(name(host, "/reel/1", title: "Instagram"), host)
        }
        XCTAssertEqual(MediaServices.name(bundleId: "com.burbn.instagram"), "Instagram")
    }

    func testADesktopAppIsFoundByItsBundleId() {
        XCTAssertEqual(MediaServices.name(bundleId: "com.apple.Music"), "Apple Music")
        XCTAssertEqual(MediaServices.name(bundleId: "com.spotify.client"), "Spotify")
        XCTAssertNil(MediaServices.name(bundleId: "org.videolan.vlc"))
    }
}
