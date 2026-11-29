import XCTest

@testable import EdgepadCore

final class OpenAppsTests: XCTestCase {
    func testOpenAppsComeFirstThenMacroAppsNotAlreadyListed() {
        let body = OpenApps.body([
            "com.apple.Notes/Notes",
            "com.spotify.client/Spotify",
            "com.spotify.client/Spotify again",
        ])

        XCTAssertEqual(body, "com.apple.Notes\tNotes\ncom.spotify.client\tSpotify")
    }

    func testAnEmptyEntryIsSkippedAndNothingIsEmptyText() {
        XCTAssertEqual(OpenApps.body(["", "a.b/A"]), "a.b\tA")
        XCTAssertEqual(OpenApps.body([]), "")
    }

    func testTheListStopsAtFortyLines() {
        let many = (0..<60).map { "app.n\($0)/App \($0)" }

        XCTAssertEqual(OpenApps.body(many).split(separator: "\n").count, OpenApps.maxLines)
    }

    func testALongListSplitsIntoWholeLineChunksThatFitAndJoinBackToTheBody() {
        let body = OpenApps.body((0..<40).map { "application\($0).app/Application \($0)" })

        let chunks = OpenApps.chunks(body)

        XCTAssertGreaterThan(chunks.count, 1)
        for chunk in chunks {
            XCTAssertLessThanOrEqual(chunk.utf8.count, FrameCodec.maxTextBytes)
            XCTAssertFalse(chunk.isEmpty)
            for line in chunk.split(separator: "\n") {
                XCTAssertTrue(line.contains("\t"))
            }
        }
        XCTAssertEqual(chunks.joined(separator: "\n"), body)
    }

    func testALineTooLongForOneFrameLosesTheEndOfItsNameAndKeepsItsToken() {
        let name = String(repeating: "Caf\u{E9} \u{65E5}\u{672C}\u{8A9E} ", count: 40)

        let chunks = OpenApps.chunks("long.app\t" + name)

        XCTAssertEqual(chunks.count, 1)
        XCTAssertTrue(chunks[0].hasPrefix("long.app\t"))
        XCTAssertTrue(name.hasPrefix(chunks[0].dropFirst("long.app\t".count)))
        XCTAssertGreaterThan(chunks[0].utf8.count, 200)
        XCTAssertLessThanOrEqual(chunks[0].utf8.count, FrameCodec.maxTextBytes)
    }

    func testNothingIsOneEmptyChunk() {
        XCTAssertEqual(OpenApps.chunks(""), [""])
    }

    func testTheOpenAppsAskIsDroppedWithoutAnAnswererAndAnsweredWithOne() {
        let dispatcher = Dispatcher(
            input: FakeInput(),
            speakers: FakeLevel(level: Level(percent: 50, muted: false)),
            microphone: FakeLevel(level: Level(percent: 50, muted: false)),
            brightness: FakeBrightness(level: 50),
            display: FakeDisplay(rates: [60, 120], current: 0)
        )
        dispatcher.handle(.runAction(id: ActionId.openAppsList.rawValue))
        XCTAssertEqual(dispatcher.dropped, 1)

        var asked = 0
        dispatcher.openApps = {
            asked += 1
            return true
        }
        dispatcher.handle(.runAction(id: ActionId.openAppsList.rawValue))

        XCTAssertEqual(asked, 1)
        XCTAssertEqual(dispatcher.dropped, 1)
    }
}
