import CryptoKit
import Foundation
import XCTest

@testable import EdgepadCore

/// The foreground watch, the app list, the macro survey and the icon run, through the session.
final class SessionMacroTests: SessionTestCase {
    private func macroStore(icons: MacroIconSource? = nil, windows: MacroWindows? = nil) -> MacroStore {
        let path = directory.appendingPathComponent("macros.txt").path
        let store = MacroStore(path: path, icons: icons, windows: windows)
        dispatcher.macros = store
        return store
    }

    /// The tick armed last, as the timer would fire it.
    private func fireWatchTick() {
        let ticks = watchTicks
        watchTicks = []
        for armed in ticks {
            armed.tick()
        }
    }

    private func macroOpenTexts() -> [String] {
        transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.macroOpen.rawValue else { return nil }
            return value
        }
    }

    private func foregroundTexts() -> [String] {
        transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.foregroundApp.rawValue else { return nil }
            return value
        }
    }

    private func setForeground(_ session: Session, _ value: UInt8) {
        session.receive(FrameCodec.encode(.setValue(control: ControlId.foregroundWatch.rawValue, value: value)))
    }

    func testForegroundIsListedOnlyWithASourceAndNothingIsWatchedUntilAskedFor() {
        let source = FakeForeground()
        dispatcher.foreground = source
        _ = connectedSession()

        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "capture/foreground/appkind/openapps/qrpair")))
        XCTAssertEqual(source.watches, 0)
        XCTAssertEqual(foregroundTexts(), [])
    }

    func testForegroundIsNotListedWithNoSource() {
        _ = connectedSession()

        XCTAssertTrue(transport.frames().contains(.text(kind: TextKind.features.rawValue, value: "capture/qrpair")))
    }

    func testAWatchSendsTheAppAtOnceAndEachChangeAndStopsOnOff() {
        let source = FakeForeground()
        dispatcher.foreground = source
        let session = connectedSession()

        setForeground(session, 1)
        source.change(to: "other.app/Other")
        XCTAssertEqual(foregroundTexts(), ["fake.app/Fake", "other.app/Other"])

        setForeground(session, 0)
        source.change(to: "late.app/Late")
        XCTAssertEqual(foregroundTexts().count, 2)
        XCTAssertEqual(source.cancels, 1)
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    private func kindTexts() -> [String] {
        transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.foregroundKind.rawValue else { return nil }
            return value
        }
    }

    func testAPlayingSpotifyInFrontIsMediaOnceAndChromeIsABrowser() {
        let source = FakeForeground()
        let media = FakeMedia()
        media.info = MediaInfo(
            title: "Song", artist: "", app: "Spotify", identity: "Spotify|Song", playing: true, positionSeconds: 10,
            durationSeconds: 120)
        dispatcher.foreground = source
        dispatcher.media = media
        let session = connectedSession()
        setForeground(session, 1)
        XCTAssertEqual(kindTexts(), [])

        source.change(to: "com.spotify.client/Spotify")
        media.changed?()
        XCTAssertEqual(kindTexts(), ["media"])

        source.change(to: "com.google.Chrome/Chrome")
        XCTAssertEqual(kindTexts(), ["media", "browser"])
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testTheKindIsNotSentOnceTheWatchIsOff() {
        let source = FakeForeground()
        dispatcher.foreground = source
        let session = connectedSession()
        setForeground(session, 1)
        setForeground(session, 0)

        source.change(to: "com.google.Chrome/Chrome")

        XCTAssertEqual(kindTexts(), [])
    }

    func testTheSessionsEndCancelsTheForegroundWatch() {
        let source = FakeForeground()
        dispatcher.foreground = source
        let session = connectedSession()
        setForeground(session, 1)

        session.end()

        XCTAssertEqual(source.cancels, 1)
        XCTAssertNil(dispatcher.foregroundWatch)
    }

    func testRunningIsNamedOnlyWhereThisMacCanSeeApps() {
        _ = macroStore(windows: FakeWindows())
        _ = connectedSession()

        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "capture/running/macrofolders/macrolist/qrpair")))
    }

    func testRunningIsNotNamedWhereThisMacCannotSeeApps() {
        let windows = FakeWindows()
        windows.available = false
        _ = macroStore(windows: windows)
        let session = connectedSession()

        session.receive(watchFrame(.macrosWatch))

        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "capture/macrofolders/macrolist/qrpair")))
        XCTAssertEqual(macroOpenTexts(), [])
        XCTAssertEqual(dispatcher.dropped, 1)
    }

    /// A picker over two apps with a small icon each, on the session's dispatcher. The icons' ticks wait in `appTicks`.
    private func appPicker(store: MacroStore) -> AppPicker {
        let catalog = FakeCatalog()
        catalog.apps = [
            AppEntry(name: "Mail", target: "/Applications/Mail.app"),
            AppEntry(name: "Notes", target: "/Applications/Notes.app"),
        ]
        catalog.iconFor = { _ in [1, 2, 3] }
        let picker = AppPicker(
            catalog: catalog,
            store: store,
            sender: BlobSender(link: .bluetooth, schedule: { _, work in work() }, lastInput: { -.infinity }),
            schedule: { $0() },
            background: { $0() },
            scheduleAfter: { [weak self] _, tick in self?.appTicks.append(tick) }
        )
        dispatcher.apps = picker
        return picker
    }

    func testAppsIsNamedAfterCaptureAndBeforeRunning() {
        let store = macroStore(windows: FakeWindows())
        _ = appPicker(store: store)
        _ = connectedSession()

        XCTAssertTrue(
            transport.frames().contains(
                .text(kind: TextKind.features.rawValue, value: "capture/apps/running/macrofolders/macrolist/qrpair")))
    }

    func testAnAppListAndAnAddGoOutAndBackOnTheLink() {
        let store = macroStore()
        _ = appPicker(store: store)
        let session = connectedSession()
        heldSession = session

        session.receive(FrameCodec.encode(.runAction(id: ActionId.appsList.rawValue)))
        let listSize = UInt32("1.0\tMail\n1.1\tNotes\n".utf8.count)
        let frames = transport.frames()
        XCTAssertTrue(frames.contains(.blobBegin(kind: BlobKind.appList.rawValue, size: listSize, label: "")))
        XCTAssertTrue(frames.contains(.blobBegin(kind: BlobKind.appIcon.rawValue, size: 3, label: "1.0")))

        session.receive(FrameCodec.encode(.text(kind: TextKind.appAdd.rawValue, value: "1.1")))

        XCTAssertEqual(store.macros.map(\.name), ["Notes"])
        XCTAssertTrue(transport.frames().contains(.text(kind: TextKind.appAddStatus.rawValue, value: "added")))
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testAnAddThatNamesNoRowIsAnsweredStaleAndChangesNothing() {
        let store = macroStore()
        _ = appPicker(store: store)
        let session = connectedSession()
        heldSession = session

        session.receive(FrameCodec.encode(.text(kind: TextKind.appAdd.rawValue, value: "7.7")))

        XCTAssertEqual(store.macros, [])
        XCTAssertTrue(transport.frames().contains(.text(kind: TextKind.appAddStatus.rawValue, value: "stale")))
    }

    func testTheSessionsEndStopsAnAppListOnItsWay() {
        let store = macroStore()
        _ = appPicker(store: store)
        let session = connectedSession()
        heldSession = session
        session.receive(FrameCodec.encode(.runAction(id: ActionId.appsList.rawValue)))
        let sent = transport.sent.count
        XCTAssertFalse(appTicks.isEmpty)

        session.end()
        for tick in appTicks {
            tick()
        }

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testTheWatchSendsOneCharacterPerSlotAtOnceAndOnlyAChangeAfter() {
        let windows = FakeWindows()
        windows.state = { $0.name == "Mail" ? .front : .closed }
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        let session = connectedSession()
        XCTAssertEqual(macroOpenTexts(), [])

        session.receive(watchFrame(.macrosWatch))
        XCTAssertEqual(macroOpenTexts(), ["20"])
        XCTAssertEqual(watchTicks.map { $0.seconds }, [1])

        fireWatchTick()
        XCTAssertEqual(macroOpenTexts(), ["20"])

        windows.state = { _ in .open }
        fireWatchTick()
        XCTAssertEqual(macroOpenTexts(), ["20", "11"])
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testUnwatchStopsTheSurveyAndAWatchHearsTheStateAfresh() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))

        session.receive(watchFrame(.macrosUnwatch))
        windows.state = { _ in .open }
        fireWatchTick()
        XCTAssertEqual(macroOpenTexts(), ["0"])
        XCTAssertTrue(watchTicks.isEmpty)

        windows.state = { _ in .closed }
        session.receive(watchFrame(.macrosWatch))
        XCTAssertEqual(macroOpenTexts(), ["0", "0"])
    }

    func testAnEndedSessionSurveysNoMore() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))
        session.end()
        let surveys = windows.surveys

        fireWatchTick()

        XCTAssertEqual(windows.surveys, surveys)
        XCTAssertTrue(watchTicks.isEmpty)
        XCTAssertNil(dispatcher.macroWatch)
    }

    func testARepeatedWatchSkipsTheSurveyAndTheNextTickReportsAfresh() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))
        let surveys = windows.surveys

        session.receive(watchFrame(.macrosWatch))
        session.receive(watchFrame(.macrosWatch))

        XCTAssertEqual(windows.surveys, surveys)
        XCTAssertEqual(watchTicks.count, 1)
        XCTAssertEqual(macroOpenTexts(), ["0"])

        fireWatchTick()
        XCTAssertEqual(windows.surveys, surveys + 1)
        XCTAssertEqual(macroOpenTexts(), ["0", "0"])
        XCTAssertEqual(watchTicks.count, 1)
    }

    func testAWatchAfterAnUnwatchInTheSameTickSurveysAtOnceWithOneTickArmed() {
        let windows = FakeWindows()
        let store = macroStore(windows: windows)
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()
        session.receive(watchFrame(.macrosWatch))

        session.receive(watchFrame(.macrosUnwatch))
        session.receive(watchFrame(.macrosWatch))
        XCTAssertEqual(macroOpenTexts(), ["0", "0"])

        fireWatchTick()
        XCTAssertEqual(watchTicks.count, 1)
    }

    func testTheMacroNamesAreSentAtTheHandshakeAndAgainWhenTheyChange() {
        let store = macroStore()
        store.save([Macro(name: "Mail", target: "Mail.app")])
        let session = connectedSession()

        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])

        let names = transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kind == TextKind.macros.rawValue else { return nil }
            return value
        }
        XCTAssertEqual(names, ["Mail", "Mail/Code"])
        XCTAssertFalse(session.isEnded)
    }

    func testTheFoldersThenEachMacrosKindAndFolderFollowTheNames() {
        let store = macroStore()
        store.save(
            [Macro(name: "Mail", target: "Mail.app", folder: "Chill"), Macro(name: "Hi", target: "x", kind: .text)],
            folders: [MacroFolder(name: "Chill", scene: true)])
        _ = connectedSession()

        let kinds = [TextKind.macros.rawValue, TextKind.macroFolders.rawValue, TextKind.macroInfo.rawValue]
        let texts = transport.frames().compactMap { frame -> String? in
            guard case .text(let kind, let value) = frame, kinds.contains(kind) else { return nil }
            return value
        }
        XCTAssertEqual(texts, ["Mail/Hi", "sChill", "a1/t0"])
    }

    func testASceneRunReachesTheStoreAndJunkIsDropped() {
        let store = macroStore()
        store.save([], folders: [MacroFolder(name: "Plain")])
        let session = connectedSession()

        // Folder 1 is not a scene, and "x" is not a number: both dropped and counted, the session goes on.
        session.receive(FrameCodec.encode(.text(kind: TextKind.sceneRun.rawValue, value: "1")))
        session.receive(FrameCodec.encode(.text(kind: TextKind.sceneRun.rawValue, value: "x")))

        XCTAssertEqual(dispatcher.dropped, 2)
        XCTAssertFalse(session.isEnded)
    }

    func testAnEndedSessionHearsNoMoreChanges() {
        let store = macroStore()
        let session = connectedSession()
        session.end()
        let sent = transport.sent.count

        store.save([Macro(name: "Mail", target: "Mail.app")])

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testAskingForIconsSendsEachSlotsChunks() {
        let png = [UInt8](repeating: 7, count: 400)
        let store = macroStore(icons: FakeIcons(bytes: png))
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        let session = connectedSession()
        let before = transport.frames().count

        session.receive(FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: "")))

        let expected = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: png) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), expected)
        XCTAssertEqual(dispatcher.dropped, 0)
    }

    func testAFrameAfterAskingForIconsIsHandledBeforeAnyIconAndANewerAskSupersedes() {
        let png = [UInt8](repeating: 7, count: 400)
        let store = macroStore(icons: FakeIcons(bytes: png))
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        holdsIcons = true
        let session = connectedSession()
        let before = transport.frames().count
        let wantIcons = FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: ""))

        session.receive(wantIcons)
        session.receive(FrameCodec.encode(.ping(time: 3)))
        XCTAssertEqual(framesSince(before), [.pong(time: 3)])

        // The first run's turn is still queued; only the second run's icons may go out, once each.
        session.receive(wantIcons)
        runIconTurns()

        let icons = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: png) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), [.pong(time: 3)] + icons)
    }

    func testAnEndedSessionSendsNoQueuedIcon() {
        let store = macroStore(icons: FakeIcons(bytes: [UInt8](repeating: 7, count: 400)))
        store.save([Macro(name: "Mail", target: "Mail.app")])
        holdsIcons = true
        let session = connectedSession()
        session.receive(FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: "")))
        session.end()
        let sent = transport.sent.count

        runIconTurns()

        XCTAssertEqual(transport.sent.count, sent)
    }

    /// A live session on a link capped like the real outboxes, with two macros whose icons each outweigh it unpaced.
    private func connectedOverACappedLink(png: [UInt8]) -> Session {
        let store = macroStore(icons: FakeIcons(bytes: png))
        store.save([Macro(name: "Mail", target: "Mail.app"), Macro(name: "Code", target: "Code.app")])
        let session = connectedSession()
        heldSession = session
        transport.cap = 64 * 1024
        return session
    }

    private func wantIcons(_ size: Int) -> [UInt8] {
        FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: String(size)))
    }

    /// Lets the link drain and fires the ticks armed, until none is.
    private func drainTheLink() {
        while !watchTicks.isEmpty {
            transport.backlog = 0
            fireWatchTick()
        }
    }

    func testAnIconHeavierThanTheOutboxIsPacedAndArrivesWhole() {
        let png = [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512))
        let session = connectedOverACappedLink(png: png)
        let before = transport.frames().count

        session.receive(wantIcons(512))

        XCTAssertFalse(session.isEnded)
        XCTAssertEqual(watchTicks.map { $0.seconds }, [CaptureToPhone.tick])
        XCTAssertLessThan(transport.backlog, 64 * 1024)
        drainTheLink()

        XCTAssertFalse(session.isEnded)
        let icons = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: png) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), icons)
    }

    func testANewerAskSupersedesARunWaitingOnTheLink() {
        let old = [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512))
        let session = connectedOverACappedLink(png: old)
        let before = transport.frames().count
        session.receive(wantIcons(512))
        let partWay = framesSince(before)

        session.receive(wantIcons(512))
        drainTheLink()

        let whole = [0, 1].flatMap { MacroIconChunks.chunks(slot: $0, png: old) }
            .map { Frame.text(kind: TextKind.macroIcon.rawValue, value: $0) }
        XCTAssertEqual(framesSince(before), partWay + whole)
        XCTAssertFalse(session.isEnded)
    }

    func testTheSessionsEndStopsARunWaitingOnTheLink() {
        let session = connectedOverACappedLink(png: [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512)))
        session.receive(wantIcons(512))
        XCTAssertFalse(watchTicks.isEmpty)
        session.end()
        let sent = transport.sent.count

        drainTheLink()

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testASaveStopsARunWaitingOnTheLink() {
        let session = connectedOverACappedLink(png: [UInt8](repeating: 7, count: MacroIconChunks.maxBytes(size: 512)))
        session.receive(wantIcons(512))
        dispatcher.macros?.save([Macro(name: "Mail", target: "Mail.app")])
        let sent = transport.sent.count

        drainTheLink()

        XCTAssertEqual(transport.sent.count, sent)
    }

    func testAFullLinkHoldsABlobBackUntilItDrains() {
        let data: [UInt8] = [1, 2, 3]
        let (_, clipboard, _) = sharing(data)
        transport.backlog = CaptureToPhone.maxBacklog

        clipboard.localChanged()

        XCTAssertEqual(blobTicks.count, 1)
        XCTAssertEqual(transport.frames().last, .blobBegin(kind: BlobKind.clipText.rawValue, size: 3, label: ""))

        transport.backlog = 0
        blobTicks.removeFirst()()

        XCTAssertEqual(transport.frames().last, .blobEnd(sha256: Array(SHA256.hash(data: data))))
    }

    func testAskingForIconsWithNoPictureSendsNothing() {
        _ = macroStore()
        let session = connectedSession()
        let before = transport.frames().count

        session.receive(FrameCodec.encode(.text(kind: TextKind.wantIcons.rawValue, value: "")))

        XCTAssertEqual(framesSince(before), [])
    }
}
