import XCTest

@testable import EdgepadCore

final class MediaPickTests: XCTestCase {
    private func playing(_ id: String, front: Bool = false) -> MediaPlayer {
        MediaPlayer(id: id, playing: true, inFront: front)
    }

    private func paused(_ id: String, front: Bool = false) -> MediaPlayer {
        MediaPlayer(id: id, playing: false, inFront: front)
    }

    func testTheOnePlayerPlayingIsShownWhereverItIs() {
        let players = [paused("spotify", front: true), playing("music")]
        XCTAssertEqual(MediaPick.rule(players, since: [:], previous: "spotify"), "music")
    }

    func testOfSeveralPlayingTheOneInFrontIsShown() {
        let players = [playing("music"), playing("spotify", front: true)]
        XCTAssertEqual(MediaPick.rule(players, since: [:], previous: "music"), "spotify")
    }

    func testOfSeveralPlayingWithNoneInFrontTheLastToStartIsShown() {
        let players = [playing("music"), playing("spotify")]
        let since = ["music": 1.0, "spotify": 2.0]
        XCTAssertEqual(MediaPick.rule(players, since: since, previous: "music"), "spotify")
    }

    func testATieKeepsThePreviousChoice() {
        let players = [playing("spotify"), playing("music")]
        let since = ["music": 1.0, "spotify": 1.0]
        XCTAssertEqual(MediaPick.rule(players, since: since, previous: "music"), "music")
    }

    func testWithNothingPlayingTheOnePlayerInFrontIsShown() {
        let players = [paused("spotify", front: true), paused("music")]
        XCTAssertEqual(MediaPick.rule(players, since: [:], previous: nil), "spotify")
    }

    func testWithNothingPlayingAndNoneInFrontThePreviousStaysWhileItIsOpen() {
        XCTAssertEqual(MediaPick.rule([paused("spotify"), paused("music")], since: [:], previous: "music"), "music")
        XCTAssertNil(MediaPick.rule([paused("spotify"), paused("music")], since: [:], previous: nil))
    }

    func testAPlayerPausedFromThePhoneKeepsTheCardOverOneInFront() {
        let players = [paused("spotify", front: true), paused("music")]
        XCTAssertEqual(MediaPick.rule(players, since: [:], previous: "music"), "music")
    }

    func testWithNothingPlayingALoneOpenPlayerIsShownEvenNotInFront() {
        XCTAssertEqual(MediaPick.rule([paused("spotify")], since: [:], previous: nil), "spotify")
        XCTAssertEqual(MediaPick.rule([paused("spotify")], since: [:], previous: "music"), "spotify")
    }

    func testWithNothingPlayingAndTwoInFrontThePreviousStays() {
        // One player on top of each display: a paused one stays on the card instead of emptying it.
        let bothInFront = [paused("spotify", front: true), paused("music", front: true)]
        XCTAssertEqual(MediaPick.rule(bothInFront, since: [:], previous: "music"), "music")
        XCTAssertNil(MediaPick.rule(bothInFront, since: [:], previous: nil))
        XCTAssertNil(MediaPick.rule([], since: [:], previous: nil))
    }

    func testThePlayerThatStartsLaterTakesTheCard() {
        let pick = MediaPick()
        XCTAssertEqual(pick.choose([playing("music"), paused("spotify")], now: 1), "music")
        XCTAssertEqual(pick.choose([playing("music"), playing("spotify")], now: 2), "spotify")
        XCTAssertEqual(pick.choose([paused("music"), playing("spotify")], now: 3), "spotify")
        XCTAssertEqual(pick.choose([playing("music"), playing("spotify")], now: 4), "music")
        XCTAssertEqual(pick.chosen, "music")
    }

    func testThePinnedPlayerStartingKeepsThePin() {
        // Swiped to paused Spotify, then Play on the card: Music in front must not take the card back.
        let pick = MediaPick()
        pick.choose([playing("music", front: true), paused("spotify")], now: 1)
        pick.switchPlayer(1, now: 2)
        XCTAssertEqual(pick.choose([playing("music", front: true), playing("spotify")], now: 3), "spotify")
    }
}
