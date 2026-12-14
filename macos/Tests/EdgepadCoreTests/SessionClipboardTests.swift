import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

/// Blobs, what is playing, and the log's digits, through the session.
final class SessionClipboardTests: SessionTestCase {

    func testABlobGoesOutThroughTheSession() {
        let data: [UInt8] = [1, 2, 3]
        let (_, clipboard, _) = sharing(data)

        clipboard.localChanged()

        XCTAssertEqual(
            Array(transport.frames().suffix(3)),
            [
                .blobBegin(kind: BlobKind.clipText.rawValue, size: 3, label: ""),
                .blobChunk(seq: 0, data: data),
                .blobEnd(sha256: Array(SHA256.hash(data: data))),
            ]
        )
    }

    func testABlobFromThePhoneReachesTheClipboardThroughTheSession() {
        let (session, _, surface) = sharing([1])
        let data = Array("hi".utf8)

        session.receive(FrameCodec.encode(.blobBegin(kind: BlobKind.clipText.rawValue, size: 2, label: "")))
        session.receive(FrameCodec.encode(.blobChunk(seq: 0, data: data)))
        session.receive(FrameCodec.encode(.blobEnd(sha256: Array(SHA256.hash(data: data)))))

        XCTAssertEqual(surface.writes.map(\.data), [data])
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testADeadLinkEndsTheSessionWhenABlobIsSent() {
        let (session, clipboard, _) = sharing([UInt8](repeating: 7, count: 100 * FrameCodec.maxChunkBytes))
        transport.alive = false

        clipboard.localChanged()

        XCTAssertTrue(session.isEnded)
        XCTAssertTrue(blobTicks.isEmpty)
    }

    func testTheSessionsEndStopsABlobOnItsWay() {
        let (session, clipboard, _) = sharing([UInt8](repeating: 7, count: 100 * FrameCodec.maxChunkBytes))
        clipboard.localChanged()
        let sent = transport.sent.count

        session.end()
        for tick in blobTicks {
            tick()
        }

        XCTAssertEqual(transport.sent.count, sent)
    }

    private func mediaTexts() -> [Frame] {
        transport.frames().filter {
            if case .text(let kind, _) = $0 {
                let media: [TextKind] = [.nowPlaying, .nowPlayingFull, .app, .timeline]
                return media.map(\.rawValue).contains(kind)
            }
            return false
        }
    }

    func testWhatIsPlayingIsSentCleanedWithTheOriginalOnlyWhenItDiffersAndOnlyOnAChange() {
        let media = FakeMedia()
        dispatcher.media = media
        dispatcher.mediaBlobs = BlobSender(link: .bluetooth, lastInput: { 0 })
        media.info = MediaInfo(
            title: "Song (Live)", artist: "Artist", app: "Music", identity: "Music|Song (Live) - Artist", playing: true,
            positionSeconds: 30, durationSeconds: 120)
        let session = connectedSession()

        XCTAssertEqual(
            mediaTexts(),
            [
                .text(kind: TextKind.nowPlaying.rawValue, value: "Song - Artist"),
                .text(kind: TextKind.nowPlayingFull.rawValue, value: "Song (Live) - Artist"),
                .text(kind: TextKind.app.rawValue, value: "Music"),
                .text(kind: TextKind.timeline.rawValue, value: "30/120"),
            ])
        XCTAssertTrue(
            transport.frames().contains(.state(control: ControlId.mediaPosition.rawValue, value: 25, flags: 1)))
        XCTAssertEqual(media.iconApps, ["Music"])

        session.poll()
        XCTAssertEqual(mediaTexts().count, 4)

        media.info = MediaInfo(
            title: "Plain", artist: "", app: "Music", identity: "Music|Plain", playing: true, positionSeconds: 31,
            durationSeconds: 120)
        media.changed?()
        XCTAssertEqual(
            mediaTexts().suffix(3),
            [
                .text(kind: TextKind.nowPlaying.rawValue, value: "Plain"),
                .text(kind: TextKind.nowPlayingFull.rawValue, value: ""),
                .text(kind: TextKind.timeline.rawValue, value: "31/120"),
            ])
        XCTAssertEqual(media.iconApps, ["Music"])
    }

    func testSeekIsDroppedWithNoMediaSource() {
        _ = connectedSession()

        dispatcher.handle(.setValue(control: ControlId.mediaPosition.rawValue, value: 50))

        XCTAssertEqual(dispatcher.dropped, 1)
    }

    func testNoLogLineHoldsTheDigits() {
        setLevel(3)
        let offset = logSize()

        let first = makeSession()
        first.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        first.receive(answer("654321"))
        first.receive(answer("123456"))
        let second = makeSession()
        second.receive(FrameCodec.encode(.hello(version: ProtocolConstants.version)))
        for _ in 0..<5 {
            second.receive(answer("654321"))
        }

        let log = logSince(offset)
        XCTAssertTrue(log.contains("PIN rejected for \(phone)"))
        XCTAssertFalse(log.contains("123456"))
        XCTAssertFalse(log.contains("654321"))
    }
}
