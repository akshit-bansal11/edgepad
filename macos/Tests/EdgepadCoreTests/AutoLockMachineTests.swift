import XCTest

@testable import EdgepadCore

final class AutoLockMachineTests: XCTestCase {
    private static let start: Int64 = 1_000_000
    private static let countdown = AutoLockMachine.countdownMs

    private let machine = AutoLockMachine(asleep: { 0 })

    override func setUp() {
        super.setUp()
        machine.enabled = true
    }

    func testGoodbyeNeverCounts() {
        machine.onSessionEnded(.goodbye, nowMs: Self.start)

        XCTAssertEqual(machine.state, .idle)
        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown), .none)
    }

    func testALostLinkCountsThirtySecondsThenLocks() {
        machine.onSessionEnded(.lost, nowMs: Self.start)

        XCTAssertEqual(machine.state, .counting)
        XCTAssertEqual(machine.secondsLeft(nowMs: Self.start), 30)
        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown - 1), .none)
        XCTAssertEqual(machine.secondsLeft(nowMs: Self.start + Self.countdown - 1), 1)
        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown), .lock)
        XCTAssertEqual(machine.state, .locked)
    }

    func testLocalInputCancels() {
        machine.onSessionEnded(.lost, nowMs: Self.start)
        machine.onLocalInput()

        XCTAssertEqual(machine.state, .idle)
        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown), .none)
    }

    func testTheLinkComingBackCancelsAndClearsTheSwitch() {
        machine.onSessionEnded(.lost, nowMs: Self.start)
        machine.admitted("")

        XCTAssertEqual(machine.state, .idle)
        XCTAssertFalse(machine.enabled)
        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown), .none)
    }

    func testALinkLostJustAfterAWakeLocksAfterTheWaitAndTheCountdown() {
        var now = Self.start
        var timers: [() -> Void] = []
        let waking = AutoLockMachine(
            asleep: { 0 },
            clock: { now },
            after: { _, work in
                timers.append(work)
                return {}
            })
        waking.enabled = true
        waking.onSuspend(nowMs: now)

        XCTAssertTrue(waking.onSessionEnded(.lost, nowMs: now + 1000, address: "a"))
        XCTAssertEqual(waking.state, .waiting)

        now += 1000 + AutoLockMachine.silentWaitMs
        timers[0]()
        XCTAssertEqual(waking.state, .counting)
        XCTAssertEqual(waking.poll(nowMs: now + Self.countdown), .lock)
    }

    /// `cancel` is what an unlock, or the system locking the screen, calls.
    func testAWaitAfterAWakeEndsWithThePhoneBackOrAnUnlock() {
        for unlock in [false, true] {
            machine.onSuspend(nowMs: Self.start)
            machine.onSessionEnded(.lost, nowMs: Self.start + 1000, address: "a")
            XCTAssertEqual(machine.state, .waiting)

            if unlock {
                machine.cancel()
            } else {
                machine.admitted("a")
            }
            XCTAssertEqual(machine.state, .idle)
            machine.enabled = true
        }
    }

    func testWithoutSeeingInputALinkLostJustAfterAWakeStartsNothing() {
        machine.seesInput = false
        machine.onSuspend(nowMs: Self.start)

        XCTAssertFalse(machine.onSessionEnded(.lost, nowMs: Self.start + AutoLockMachine.suspendWindowMs - 1))
        XCTAssertEqual(machine.state, .idle)

        XCTAssertTrue(machine.onSessionEnded(.lost, nowMs: Self.start + AutoLockMachine.suspendWindowMs))
        XCTAssertEqual(machine.state, .counting)
    }

    func testReplacedRefusedAndNoHandshakeSkip() {
        machine.onSessionEnded(.replaced, nowMs: Self.start)
        machine.onSessionEnded(.refused, nowMs: Self.start)
        machine.onSessionEnded(.noHandshake, nowMs: Self.start)

        XCTAssertEqual(machine.state, .idle)
    }

    func testSwitchedOffSkips() {
        machine.enabled = false
        machine.onSessionEnded(.lost, nowMs: Self.start)

        XCTAssertEqual(machine.state, .idle)
    }

    func testPollAfterLockReturnsNone() {
        machine.onSessionEnded(.lost, nowMs: Self.start)
        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown), .lock)

        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown + 1), .none)
    }

    func testALockedMacCountsAgainOnlyWhenAnAdmittedPhoneIsLost() {
        machine.onSessionEnded(.lost, nowMs: Self.start, address: "a")
        machine.admitted("b")
        machine.setEnabled(true)
        XCTAssertEqual(machine.poll(nowMs: Self.start + Self.countdown), .lock)

        // No phone's link lost: no new count.
        XCTAssertFalse(machine.onSessionEnded(.goodbye, nowMs: Self.start + Self.countdown, address: "b"))
        XCTAssertEqual(machine.poll(nowMs: Self.start + 2 * Self.countdown), .none)
        XCTAssertEqual(machine.state, .locked)

        // Unlocked without "a", and "b" is lost: it counts, and only "b" coming back ends it.
        XCTAssertTrue(machine.onSessionEnded(.lost, nowMs: Self.start + 2 * Self.countdown, address: "b"))
        XCTAssertEqual(machine.state, .counting)
        machine.admitted("b")
        XCTAssertEqual(machine.state, .idle)
    }

    func testASilentPhoneOnALockedMacWaits() {
        machine.onSessionEnded(.lost, nowMs: Self.start)
        _ = machine.poll(nowMs: Self.start + Self.countdown)

        XCTAssertTrue(machine.onSessionEnded(.silent, nowMs: Self.start + Self.countdown))
        XCTAssertEqual(machine.state, .waiting)
    }

    func testAPhoneLostBeforeItNamesItselfIsKnownByItsLastNetworkAddress() {
        machine.admitted("bt")
        machine.named("net")
        machine.setEnabled(true)
        machine.admitted("bt")
        machine.onSessionEnded(.lost, nowMs: Self.start, address: "bt")

        machine.admitted("net")
        XCTAssertEqual(machine.state, .idle)
    }
}

/// The app's wiring: the end causes the host feeds in, and which phone coming back cancels.
final class AutoLockWatchTests: XCTestCase {
    private static let now: Int64 = 5_000
    private static let phone = "AA:BB:CC:DD:EE:FF"

    private let watch = AutoLockWatch()

    override func setUp() {
        super.setUp()
        watch.machine.enabled = true
    }

    func testThePhoneInUseLostWithoutGoodbyeCounts() {
        XCTAssertTrue(watch.ended(address: Self.phone, live: true, current: true, goodbye: false, nowMs: Self.now))
    }

    func testGoodbyeNeverCounts() {
        XCTAssertFalse(watch.ended(address: Self.phone, live: true, current: true, goodbye: true, nowMs: Self.now))
        XCTAssertEqual(watch.machine.state, .idle)
    }

    func testAReplacedPhoneAndAnUnfinishedHandshakeNeverCount() {
        XCTAssertFalse(watch.ended(address: Self.phone, live: true, current: false, goodbye: false, nowMs: Self.now))
        XCTAssertFalse(watch.ended(address: Self.phone, live: false, current: false, goodbye: false, nowMs: Self.now))
        XCTAssertEqual(SessionEnd.of(live: false, current: true, goodbye: false), .noHandshake)
        XCTAssertEqual(SessionEnd.of(live: true, current: true, goodbye: false, silent: true), .silent)
        var now = Self.now
        var timers: [() -> Void] = []
        var live = 0
        let quiet = AutoLockMachine(
            asleep: { 0 },
            clock: { now },
            after: { _, work in
                timers.append(work)
                live += 1
                return { live -= 1 }
            })
        quiet.enabled = true
        // Silent, heard, then a real loss: the first wait's timer must not take the countdown's lock.
        quiet.onSessionEnded(.silent, nowMs: now)
        XCTAssertEqual(quiet.state, .waiting)
        quiet.admitted("")
        XCTAssertEqual(live, 0)
        quiet.enabled = true
        quiet.onSessionEnded(.lost, nowMs: now)
        now += AutoLockMachine.countdownMs
        timers[0]()
        XCTAssertEqual(quiet.state, .counting)
        XCTAssertEqual(quiet.poll(nowMs: now), .lock)
        // Silent, heard, silent again still locks.
        quiet.admitted("")
        quiet.enabled = true
        quiet.onSessionEnded(.silent, nowMs: now)
        now += AutoLockMachine.silentWaitMs
        timers[1]()
        XCTAssertEqual(quiet.poll(nowMs: now + AutoLockMachine.countdownMs), .lock)
        // A real close during a wait counts at once.
        quiet.admitted("")
        quiet.enabled = true
        quiet.onSessionEnded(.silent, nowMs: now)
        quiet.onSessionEnded(.lost, nowMs: now)
        XCTAssertEqual(quiet.state, .counting)
    }

    func testASleepDuringTheWaitStartsItAgainAndStillLocks() {
        for suspendEvent in [false, true] {
            var slept: Int64 = 0
            var now = Self.now
            var timers: [() -> Void] = []
            let waiting = AutoLockMachine(
                asleep: { slept },
                clock: { now },
                after: { _, work in
                    timers.append(work)
                    return {}
                })
            waiting.enabled = true
            waiting.onSessionEnded(.silent, nowMs: now)
            if suspendEvent {
                waiting.onSuspend(nowMs: now)
            }
            XCTAssertEqual(waiting.state, .waiting)

            // Two sleeps in a row, each starting the wait again.
            for total: Int64 in [5_000, 10_000] {
                slept = total
                now += 3_600_000
                timers[timers.count - 1]()
                XCTAssertEqual(waiting.state, .waiting)
            }
            waiting.onLocalInput()
            XCTAssertEqual(waiting.state, .waiting)

            now += AutoLockMachine.silentWaitMs
            timers[2]()
            XCTAssertEqual(waiting.poll(nowMs: now + AutoLockMachine.countdownMs), .lock)
        }
    }

    func testASuspendDuringTheCountdownWaitsAgainThenLocks() {
        var slept: Int64 = 0
        var now = Self.now
        var timers: [() -> Void] = []
        let machine = AutoLockMachine(
            asleep: { slept },
            clock: { now },
            after: { _, work in
                timers.append(work)
                return {}
            })
        machine.enabled = true
        machine.onSessionEnded(.lost, nowMs: now)
        machine.onSuspend(nowMs: now)
        XCTAssertEqual(machine.state, .waiting)

        now += 3_600_000
        slept = 3_600_000
        XCTAssertEqual(machine.poll(nowMs: now), .none)
        timers[0]()
        XCTAssertEqual(machine.state, .waiting)

        // A second sleep, during the new wait, starts it once more.
        machine.onSuspend(nowMs: now)
        now += 3_600_000
        slept = 7_200_000
        timers[1]()
        XCTAssertEqual(machine.state, .waiting)

        now += AutoLockMachine.silentWaitMs
        timers[2]()
        XCTAssertEqual(machine.poll(nowMs: now + AutoLockMachine.countdownMs), .lock)
    }

    func testALossBeforeTheReconnectedPhoneSpeaksGoesByWhatItLastSaid() {
        for stillOn in [true, false] {
            let machine = AutoLockMachine(asleep: { 0 })
            machine.admitted("A")
            machine.setEnabled(true)
            machine.setEnabled(stillOn)
            machine.admitted("a")

            XCTAssertEqual(machine.onSessionEnded(.lost, nowMs: Self.now, address: "a"), stillOn)
            XCTAssertEqual(machine.state, stillOn ? .counting : .idle)
        }
    }

    func testAnotherPhoneInAndOutLeavesTheWaitForTheLostOne() {
        let machine = AutoLockMachine(asleep: { 0 }, after: { _, _ in {} })
        machine.admitted("A")
        machine.setEnabled(true)
        machine.onSessionEnded(.silent, nowMs: Self.now, address: "A")

        machine.admitted("B")
        machine.setEnabled(false)
        XCTAssertFalse(machine.onSessionEnded(.lost, nowMs: Self.now + 1, address: "B"))
        machine.admitted("B")
        XCTAssertEqual(machine.state, .waiting)

        machine.admitted("A")
        XCTAssertEqual(machine.state, .idle)
        XCTAssertTrue(machine.enabled)
        XCTAssertEqual(machine.poll(nowMs: Self.now + 3_600_000), .none)
    }

    func testTwoLostPhonesMustBothComeBack() {
        let machine = AutoLockMachine(asleep: { 0 }, after: { _, _ in {} })
        machine.admitted("A")
        machine.setEnabled(true)
        machine.onSessionEnded(.silent, nowMs: Self.now, address: "A")
        machine.admitted("B")
        machine.setEnabled(true)
        machine.onSessionEnded(.lost, nowMs: Self.now + 1, address: "B")

        machine.admitted("B")
        XCTAssertEqual(machine.state, .counting)
        machine.admitted("A")
        XCTAssertEqual(machine.state, .idle)
    }

    func testBackOverAnotherLinkThenLostBeforeItSpeaksStillCounts() {
        let machine = AutoLockMachine(asleep: { 0 }, after: { _, _ in {} })
        machine.admitted("net")
        machine.setEnabled(true)
        machine.onSessionEnded(.silent, nowMs: Self.now, address: "net")

        machine.admitted("bt")
        machine.named("net")
        XCTAssertEqual(machine.state, .idle)
        XCTAssertTrue(machine.onSessionEnded(.lost, nowMs: Self.now + 1, address: "bt"))
    }

    func testAPhoneBackAfterASleepNeverLocks() {
        var slept: Int64 = 0
        var timers: [() -> Void] = []
        let waiting = AutoLockMachine(
            asleep: { slept },
            clock: { Self.now },
            after: { _, work in
                timers.append(work)
                return {}
            })
        waiting.enabled = true
        waiting.onSessionEnded(.silent, nowMs: Self.now)
        waiting.onSuspend(nowMs: Self.now)
        slept = 5_000
        timers[0]()
        waiting.admitted("")
        XCTAssertEqual(waiting.state, .idle)
    }

    func testAClockThatCannotBeReadOrAJumpWithNoSleepStillLocks() {
        for slept: Int64? in [nil, 7_000] {
            var timers: [() -> Void] = []
            let late = Self.now + AutoLockMachine.silentWaitMs + 3_600_000
            let waiting = AutoLockMachine(
                asleep: { slept },
                clock: { late },
                after: { _, work in
                    timers.append(work)
                    return {}
                })
            waiting.enabled = true
            waiting.onSessionEnded(.silent, nowMs: Self.now)
            timers[0]()
            XCTAssertEqual(waiting.poll(nowMs: late + AutoLockMachine.countdownMs), .lock)
        }
    }

    func testTheSamePhoneComingBackCancelsWhateverItsCase() {
        _ = watch.ended(address: Self.phone, live: true, current: true, goodbye: false, nowMs: Self.now)
        watch.admitted(address: Self.phone.lowercased())

        XCTAssertEqual(watch.machine.state, .idle)
        XCTAssertFalse(watch.machine.enabled)
    }

    func testTheSamePhoneBackOverAnotherKindOfLinkCancels() {
        let network = "link:00112233445566778899aabbccddeeff"

        // Bluetooth to Wi-Fi: it had said its network address.
        watch.named(network)
        _ = watch.ended(address: Self.phone, live: true, current: true, goodbye: false, nowMs: Self.now)
        watch.admitted(address: network)
        XCTAssertEqual(watch.machine.state, .idle)

        // Wi-Fi to Bluetooth: it says it once connected.
        watch.machine.enabled = true
        _ = watch.ended(address: network, live: true, current: true, goodbye: false, nowMs: Self.now)
        watch.admitted(address: Self.phone)
        XCTAssertEqual(watch.machine.state, .counting)
        watch.named("link:ffffffffffffffffffffffffffffffff")
        XCTAssertEqual(watch.machine.state, .counting)
        watch.named(network)
        XCTAssertEqual(watch.machine.state, .idle)
    }

    func testAnotherPhoneLeavesTheCountdownRunningAndTheSwitchOff() {
        _ = watch.ended(address: Self.phone, live: true, current: true, goodbye: false, nowMs: Self.now)
        watch.admitted(address: "11:22:33:44:55:66")

        XCTAssertEqual(watch.machine.state, .counting)
        XCTAssertFalse(watch.machine.enabled)
        XCTAssertEqual(watch.machine.poll(nowMs: Self.now + AutoLockMachine.countdownMs), .lock)
    }

    func testAnyPhoneAdmittedAfterTheLockClearsIt() {
        _ = watch.ended(address: Self.phone, live: true, current: true, goodbye: false, nowMs: Self.now)
        _ = watch.machine.poll(nowMs: Self.now + AutoLockMachine.countdownMs)
        watch.admitted(address: "11:22:33:44:55:66")

        XCTAssertEqual(watch.machine.state, .idle)
    }
}

/// CONTROL AUTO_LOCK and ACTION GOODBYE reach the app's handlers and never the input.
final class AutoLockDispatchTests: XCTestCase {
    private let input = FakeInput()

    private lazy var dispatcher = Dispatcher(
        input: input, speakers: FakeLevel(level: Level(percent: 50, muted: false)),
        microphone: FakeLevel(level: Level(percent: 50, muted: false)), brightness: FakeBrightness(level: 50),
        display: FakeDisplay(rates: [60], current: 0))

    func testTheAutoLockValueReachesTheAppAndAnythingElseIsDropped() {
        var seen: [Bool] = []
        dispatcher.handle(.setValue(control: ControlId.autoLock.rawValue, value: 1))
        dispatcher.autoLock = { seen.append($0) }
        dispatcher.handle(.setValue(control: ControlId.autoLock.rawValue, value: 1))
        dispatcher.handle(.setValue(control: ControlId.autoLock.rawValue, value: 0))
        dispatcher.handle(.setValue(control: ControlId.autoLock.rawValue, value: 2))

        XCTAssertEqual(dispatcher.dropped, 2)
        XCTAssertEqual(seen, [true, false])
        XCTAssertEqual(input.calls, [])
    }

    func testALinkIdReachesTheAppAsAnAddressAndAMalformedOneIsDropped() {
        var seen: [String] = []
        let id = "00112233445566778899aabbccddeeff"
        dispatcher.handle(.text(kind: TextKind.linkId.rawValue, value: id))
        dispatcher.phoneNamed = { seen.append($0) }
        dispatcher.handle(.text(kind: TextKind.linkId.rawValue, value: id))
        dispatcher.handle(.text(kind: TextKind.linkId.rawValue, value: id.uppercased()))

        XCTAssertEqual(dispatcher.dropped, 2)
        XCTAssertEqual(seen, ["link:" + id])
    }

    func testGoodbyeReachesTheAppAndNeverTheInput() {
        var goodbyes = 0
        dispatcher.handle(.runAction(id: ActionId.goodbye.rawValue))
        dispatcher.goodbye = { goodbyes += 1 }
        dispatcher.handle(.runAction(id: ActionId.goodbye.rawValue))

        XCTAssertEqual(dispatcher.dropped, 1)
        XCTAssertEqual(goodbyes, 1)
        XCTAssertEqual(input.calls, [])
    }
}
