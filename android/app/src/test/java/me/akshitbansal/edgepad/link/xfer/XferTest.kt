package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** The phone's receiver and sender wired back to back in memory, and the receiver alone for what a loopback hides. */
class XferTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val replies = ArrayList<Frame.XferStatus>()
    private val arrived = ArrayList<String>()
    private val wire = ArrayList<Frame>()
    private val announced = ArrayList<Int>()

    private val parts by lazy { folder.newFolder("parts") }
    private val dest by lazy { folder.newFolder("dest") }
    private val store by lazy { FakeStore(parts, dest) }

    @Test
    fun aFileCrossesWholeAndIsPublishedUnderItsName() {
        val data = bytes(1000)
        val (sender, _) = loopback()
        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "a.bin", data.size.toLong(), 1))
        assertArrayEquals(data, File(dest, "a.bin").readBytes())
        assertEquals(listOf("a.bin"), arrived)
        assertEquals(0, parts.listFiles()!!.size)
    }

    @Test
    fun aClashIsRenamedAndNothingIsOverwritten() {
        File(dest, "a.bin").writeBytes(byteArrayOf(9))
        val data = bytes(10)
        val (sender, _) = loopback()
        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "a.bin", 10, 1))
        assertArrayEquals(byteArrayOf(9), File(dest, "a.bin").readBytes())
        assertArrayEquals(data, File(dest, "a (1).bin").readBytes())
    }

    @Test
    fun aBrokenLinkResumesWhereThePartStopped() {
        val data = bytes(2000)
        val first = XferReceiver(store, { replies += it }, runner = { it() })
        first.take(Frame.XferBegin(1, 2000uL, "r.bin"))
        first.take(Frame.XferChunk(1, 0uL, data.copyOfRange(0, 700)))
        first.close()
        replies.clear()
        val (sender, _) = loopback()
        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "r.bin", 2000, 2))
        assertEquals(700uL, replies.first { it.status == XferCode.READY.value }.offset)
        assertArrayEquals(data, File(dest, "r.bin").readBytes())
    }

    @Test
    fun aBeginWithTheIdOfTheFileBeingSentIsBusy() {
        val receiver = XferReceiver(store, { replies += it }, runner = { it() }, sendingId = { 4 })
        receiver.take(Frame.XferBegin(4, 10uL, "s.bin"))
        assertEquals(XferCode.BUSY.value, replies.single().status)
        assertEquals(-1, receiver.arrivingId)
    }

    @Test
    fun aHoldDuringTheRehashKeepsReadyBackUntilItIsLetGo() {
        val data = bytes(2000)
        val first = XferReceiver(store, { replies += it }, runner = { it() })
        first.take(Frame.XferBegin(1, 2000uL, "p.bin"))
        first.take(Frame.XferChunk(1, 0uL, data.copyOfRange(0, 700)))
        first.close()
        replies.clear()

        val deferred = ArrayList<() -> Unit>()
        val receiver = XferReceiver(store, { replies += it }, runner = { deferred += it })
        receiver.take(Frame.XferBegin(1, 2000uL, "p.bin"))
        assertTrue(replies.none { it.status == XferCode.READY.value })

        // A chunk while the part is read is not taken, and a hold that comes now stays after the read.
        receiver.take(Frame.XferChunk(1, 700uL, data.copyOfRange(700, 800)))
        assertTrue(receiver.pause())
        deferred.single()()
        assertTrue(replies.none { it.status == XferCode.READY.value })

        assertTrue(receiver.resume())
        assertEquals(700uL, replies.last { it.status == XferCode.READY.value }.offset)
    }

    @Test
    fun aResumeSaysPausedBeforeTheReadAndResumeAndReadyAfterIt() {
        val (receiver, work) = resumingAfter(700)
        assertEquals(listOf(XferCode.PAUSED.value), replies.map { it.status })
        work.single()()
        assertEquals(
            listOf(XferCode.PAUSED.value, XferCode.RESUME.value, XferCode.READY.value),
            replies.map { it.status },
        )
        assertTrue(receiver.busy)
    }

    @Test
    fun theLaptopsPauseOverTheReadIsAnsweredWithReadyOnlyAtItsResume() {
        val (receiver, work) = resumingAfter(700)
        receiver.take(Frame.XferStatus(1, XferCode.PAUSED.value, 0uL))
        work.single()()
        assertEquals(XferCode.RESUME.value, replies.last().status)
        receiver.take(Frame.XferStatus(1, XferCode.RESUME.value, 0uL))
        assertEquals(XferCode.READY.value, replies.last().status)
    }

    @Test
    fun aHoldLetGoDuringTheReadSaysNothingUntilTheReadEnds() {
        val (receiver, work) = resumingAfter(700)
        assertTrue(receiver.pause())
        val before = replies.size
        assertTrue(receiver.resume())
        assertEquals(before, replies.size)
        work.single()()
        assertEquals(XferCode.READY.value, replies.last().status)
    }

    @Test
    fun aCancelOrALinkEndDuringTheReadEndsItAndNothingFollows() {
        val ends =
            listOf<(XferReceiver) -> Unit>(
                { it.take(Frame.XferStatus(1, XferCode.CANCELLED.value, 0uL)) },
                { it.close() },
            )
        for (end in ends) {
            val (receiver, work) = resumingAfter(700)
            end(receiver)
            work.single()()
            assertFalse(receiver.busy)
            assertEquals(listOf(XferCode.PAUSED.value), replies.map { it.status })
        }
    }

    @Test
    fun anEndDuringTheReadIsIgnoredAndASecondBeginOfTheFileStartsTheReadAgain() {
        val (receiver, work) = resumingAfter(700)
        assertFalse(receiver.take(Frame.XferEnd(1, ByteArray(32))))
        receiver.take(Frame.XferBegin(2, 9uL, "other.bin"))
        assertEquals(XferCode.BUSY.value, replies.last().status)
        receiver.take(Frame.XferBegin(3, 2000uL, "p.bin"))
        replies.clear()
        work.forEach { it() }
        assertEquals(listOf(XferCode.RESUME.value, XferCode.READY.value), replies.map { it.status })
        assertEquals(3, replies.last().id)
    }

    // A receiver reading [held] bytes of a 2000-byte part again, the read not yet run.
    private fun resumingAfter(held: Int): Pair<XferReceiver, List<() -> Unit>> {
        parts.listFiles()?.forEach { it.delete() }
        val first = XferReceiver(store, {}, runner = { it() })
        first.take(Frame.XferBegin(1, 2000uL, "p.bin"))
        first.take(Frame.XferChunk(1, 0uL, bytes(held)))
        first.close()
        replies.clear()
        val work = ArrayList<() -> Unit>()
        val receiver = XferReceiver(store, { replies += it }, runner = { work += it })
        receiver.take(Frame.XferBegin(1, 2000uL, "p.bin"))
        return receiver to work
    }

    @Test
    fun aWrongHashDeletesThePartAndSaysSo() {
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 5uL, "h.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, "hello".toByteArray()))
        receiver.take(Frame.XferEnd(1, ByteArray(32)))
        assertEquals(XferCode.BAD_HASH.value, replies.last().status)
        assertEquals(0, parts.listFiles()!!.size)
        assertFalse(File(dest, "h.bin").exists())
        assertFalse(receiver.busy)
    }

    @Test
    fun aSecondBeginIsBusyAndTheFirstGoesOn() {
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 5uL, "one.bin"))
        receiver.take(Frame.XferBegin(2, 5uL, "two.bin"))
        assertEquals(XferCode.BUSY.value, replies.last().status)
        assertEquals(2, replies.last().id)
        assertTrue(receiver.busy)
    }

    @Test
    fun unsafeNamesAndTooBigFilesAreRejectedBeforeAnythingIsCreated() {
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 5uL, "CON.txt"))
        assertEquals(XferCode.REJECTED.value, replies.last().status)
        receiver.take(Frame.XferBegin(2, (XferLimits.MAX_BYTES + 1).toULong(), "big.bin"))
        assertEquals(XferCode.REJECTED.value, replies.last().status)
        store.free = 100
        receiver.take(Frame.XferBegin(3, 5uL, "full.bin"))
        assertEquals(XferCode.REJECTED.value, replies.last().status)
        assertEquals(0, parts.listFiles()!!.size)
        assertFalse(receiver.busy)
    }

    @Test
    fun aPathInTheNameNeverEscapesTheFolder() {
        deliver(receiver(), 1, "../../etc/passwd", bytes(10))
        assertEquals(XferCode.SAVED.value, replies.last().status)
        assertEquals(listOf("passwd"), dest.list()!!.toList())
    }

    @Test
    fun theSenderRefusesAFolderPathTheWireRules() {
        val sender = sender()
        assertEquals(XferCode.REJECTED, sender.send({ bytes(1).inputStream() }, "Top/../x", 1, 1))
        assertTrue(wire.isEmpty())
    }

    @Test
    fun withFoldersAFolderLandsWholeAndASecondOfTheSameNameIsNamedAroundTheFirst() {
        File(dest, "Top").mkdir()
        val (sender, receiver) = loopback(folders = true)
        assertTrue(receiver.take(Frame.Text(TextKind.XFER_FOLDER.id, "2/20/Top")))
        assertEquals(XferCode.SAVED, sender.send({ bytes(10).inputStream() }, "Top/sub/a.txt", 10, 1))
        assertEquals(XferCode.SAVED, sender.send({ bytes(10).inputStream() }, "Top/b.txt", 10, 2))
        assertArrayEquals(bytes(10), File(dest, "Top (1)/sub/a.txt").readBytes())
        assertArrayEquals(bytes(10), File(dest, "Top (1)/b.txt").readBytes())
        assertEquals(listOf(2), announced)
        assertEquals(listOf("a.txt", "b.txt"), arrived)
    }

    @Test
    fun aFolderTriedAgainAfterALostLinkGoesOnFillingTheSameFolder() {
        val places = FolderPlaces()
        val before = receiver(folders = true, places = places)
        assertTrue(before.take(Frame.Text(TextKind.XFER_FOLDER.id, "2/20/Top")))
        deliver(before, 1, "Top/a.txt", bytes(10))
        deliver(receiver(folders = true, places = places), 1, "Top/b.txt", bytes(10))
        assertEquals(listOf("Top"), dest.list()!!.toList())
        assertEquals(setOf("a.txt", "b.txt"), File(dest, "Top").list()!!.toSet())
    }

    @Test
    fun aFileTriedAgainAfterALaterFolderStillJoinsItsOwn() {
        val receiver = receiver(folders = true)
        assertTrue(receiver.take(Frame.Text(TextKind.XFER_FOLDER.id, "2/20/Top")))
        deliver(receiver, 1, "Top/a.txt", bytes(10))
        assertTrue(receiver.take(Frame.Text(TextKind.XFER_FOLDER.id, "${WirePath.MAX_FILES + 1}/10/Big")))
        assertTrue(receiver.take(Frame.Text(TextKind.XFER_FOLDER.id, "1/10/Other")))
        deliver(receiver, 2, "Other/c.txt", bytes(10))
        deliver(receiver, 3, "Top/b.txt", bytes(10))
        assertEquals(setOf("Top", "Other"), dest.list()!!.toSet())
        assertEquals(setOf("a.txt", "b.txt"), File(dest, "Top").list()!!.toSet())
        receiver.take(Frame.XferBegin(4, 5uL, "Big/a.txt"))
        assertEquals(XferCode.REJECTED.value, replies.last().status)
    }

    @Test
    fun aSecondFolderOfOneNameInABatchGoesOutUnderItsOwn() {
        val names = FolderNames()
        assertEquals("Pics", names.take("Pics", sending = false))
        assertEquals("Pics (1)", names.take("Pics", sending = true))
        assertEquals("Pics", names.take("Pics", sending = false))
    }

    @Test
    fun withFoldersAnUnsafePathIsRejectedBeforeAnythingIsCreated() {
        val receiver = receiver(folders = true)
        for (name in listOf("Top/../x", "/etc/passwd", "Top//x", "Top/C:x", "Top/CON")) {
            receiver.take(Frame.XferBegin(1, 5uL, name))
            assertEquals(name, XferCode.REJECTED.value, replies.last().status)
        }
        assertEquals(0, parts.listFiles()!!.size)
        assertEquals(0, dest.listFiles()!!.size)
    }

    @Test
    fun aFolderAnnouncedOverTheFileLimitHasItsFilesRefused() {
        val receiver = receiver(folders = true)
        assertTrue(receiver.take(Frame.Text(TextKind.XFER_FOLDER.id, "${WirePath.MAX_FILES + 1}/10/Top")))
        receiver.take(Frame.XferBegin(1, 5uL, "Top/a.txt"))
        assertEquals(XferCode.REJECTED.value, replies.last().status)
        assertTrue(announced.isEmpty())
    }

    @Test
    fun withoutFoldersTheAnnouncementIsDroppedAndAPathIsCutToItsName() {
        val receiver = receiver()
        assertFalse(receiver.take(Frame.Text(TextKind.XFER_FOLDER.id, "1/10/Top")))
        deliver(receiver, 1, "Top/sub/a.txt", bytes(10))
        assertEquals(listOf("a.txt"), dest.list()!!.toList())
    }

    @Test
    fun aChunkOutOfOrderIsAnsweredWithTheBytesHeld() {
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 10uL, "o.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        receiver.take(Frame.XferChunk(1, 8uL, bytes(2)))
        assertEquals(XferCode.PROGRESS.value, replies.last().status)
        assertEquals(4uL, replies.last().offset)
    }

    @Test
    fun cancelDeletesThePartAndTellsTheLaptop() {
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 10uL, "c.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        assertTrue(receiver.cancel())
        assertEquals(XferCode.CANCELLED.value, replies.last().status)
        assertEquals(0, parts.listFiles()!!.size)
        assertFalse(receiver.cancel())
    }

    @Test
    fun theLaptopsCancelDropsThePartWithoutAnswering() {
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 10uL, "c.bin"))
        val before = replies.size
        assertTrue(receiver.take(Frame.XferStatus(1, XferCode.CANCELLED.value, 0uL)))
        assertEquals(before, replies.size)
        assertEquals(0, parts.listFiles()!!.size)
    }

    @Test
    fun aFileIdleForThirtySecondsIsDroppedKeepingItsPartAndTheLaptopIsTold() {
        var now = 1_000L
        val timers = ArrayList<Pair<Long, () -> Unit>>()
        val receiver =
            XferReceiver(
                store,
                { replies += it },
                runner = { it() },
                now = { now },
                after = { delay, work ->
                    timers += delay to work
                    {}
                },
            )
        receiver.take(Frame.XferBegin(1, 10uL, "i.bin"))
        now += 20_000
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        now += 15_000
        timers.last().second()
        assertTrue(receiver.busy)
        assertEquals(15_000L, timers.last().first)
        now += 15_000
        timers.last().second()
        assertFalse(receiver.busy)
        assertEquals(XferCode.CANCELLED.value, replies.last().status)
        assertEquals(1, parts.listFiles()!!.size)
        receiver.take(Frame.XferBegin(2, 10uL, "i.bin"))
        assertEquals(4uL, replies.last().offset)
    }

    @Test
    fun oldPartsAreDeletedWhenTheReceiverIsMade() {
        val old = File(parts, "x.5.part").apply { writeBytes(byteArrayOf(1)) }
        old.setLastModified(1_000L)
        XferReceiver(store, { replies += it }, now = { XferLimits.PARTIAL_KEPT_MS + 5_000L })
        assertFalse(old.exists())
    }

    @Test
    fun theSenderCancelsWhenAskedAndTellsTheLaptop() {
        val sender = sender()
        var polls = 0
        val code = sender.send({ bytes(10).inputStream() }, "n.bin", 10, 1, cancelled = { ++polls > 1 })
        assertEquals(XferCode.CANCELLED, code)
        assertEquals(XferCode.CANCELLED.value, (wire.last() as Frame.XferStatus).status)
    }

    @Test
    fun theSenderGivesUpWhenNoAnswerComes() {
        var now = 0L
        val clock = {
            now += 600
            now
        }
        val sender = XferSender({ wire += it }, Transport.WIFI, { 0L }, { false }, 1_000L, clock)
        assertEquals(XferCode.TIMED_OUT, sender.send({ bytes(10).inputStream() }, "n.bin", 10, 1))
    }

    @Test
    fun theSenderTellsTheLaptopWhenItGivesUp() {
        var now = 0L
        val clock = {
            now += 600
            now
        }
        val sender = XferSender({ wire += it }, Transport.WIFI, { 0L }, { false }, 1_000L, clock)
        sender.send({ bytes(10).inputStream() }, "n.bin", 10, 1)
        assertEquals(XferCode.CANCELLED.value, (wire.last() as Frame.XferStatus).status)
    }

    @Test
    fun aLinkLostAtTheEndLeavesOnlyTheAnswerUnknown() {
        for (takes in listOf(true, false)) {
            lateinit var sender: XferSender
            val write: (Frame) -> Unit = { frame ->
                if (frame is Frame.XferBegin) sender.take(Frame.XferStatus(frame.id, XferCode.READY.value, 0uL))
                if (frame is Frame.XferEnd) throw IOException("cut")
            }
            sender = XferSender(write, Transport.WIFI, { 0L }, { false }, tellsStop = { takes })
            assertEquals(XferCode.SESSION_ENDED, sender.send({ bytes(10).inputStream() }, "n.bin", 10, 1))
            assertEquals(takes, sender.unanswered)
        }
    }

    @Test
    fun aLostChunkInTheMiddleIsSentAgainFromTheReportedOffset() = lostChunkIsResent(lostIndex = 1)

    @Test
    fun aLostLastChunkIsSentAgainWhenTheEndIsAnsweredShort() = lostChunkIsResent(lostIndex = 3)

    private fun lostChunkIsResent(lostIndex: Int) {
        val step = FrameCodec.MAX_XFER_CHUNK_BYTES
        val data = bytes(step * 4)
        lateinit var sender: XferSender
        val receiver =
            XferReceiver(
                store,
                { status ->
                    replies += status
                    sender.take(status)
                },
                { arrived += it },
                runner = { it() },
            )
        var lost = false
        sender =
            XferSender(
                { frame ->
                    val dropped = !lost && frame is Frame.XferChunk && frame.offset == (lostIndex * step).toULong()
                    if (dropped) lost = true else receiver.take(frame)
                },
                Transport.WIFI,
                { 0L },
                { false },
                answerTimeoutMs = 200L,
                pause = { true },
            )
        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "g.bin", data.size.toLong(), 1))
        assertArrayEquals(data, File(dest, "g.bin").readBytes())
    }

    @Test
    fun staleProgressAfterARewindDoesNotReopenTheFileAgain() {
        val step = FrameCodec.MAX_XFER_CHUNK_BYTES
        val data = bytes(step * 4)
        val seen = HashSet<ULong>()
        var opens = 0
        lateinit var sender: XferSender
        sender =
            XferSender(
                { frame ->
                    when (frame) {
                        is Frame.XferBegin -> {
                            sender.take(Frame.XferStatus(1, XferCode.READY.value, 0uL))
                        }

                        is Frame.XferChunk -> {
                            // The first pass loses the chunk at `step`; each later chunk is answered with that gap.
                            if (seen.add(frame.offset) && frame.offset > step.toULong()) {
                                sender.take(Frame.XferStatus(1, XferCode.PROGRESS.value, step.toULong()))
                            }
                        }

                        is Frame.XferEnd -> {
                            sender.take(Frame.XferStatus(1, XferCode.SAVED.value, data.size.toULong()))
                        }

                        else -> {
                            Unit
                        }
                    }
                },
                Transport.WIFI,
                { 0L },
                { false },
                answerTimeoutMs = 200L,
                pause = { true },
            )
        val result =
            sender.send(
                { data.also { opens++ }.inputStream() },
                "s.bin",
                data.size.toLong(),
                1,
                progress = { at ->
                    // The resent chunk is on the wire; two answers to the chunks before the rewind land late.
                    if (opens == 2 && at == 2L * step) {
                        repeat(2) { sender.take(Frame.XferStatus(1, XferCode.PROGRESS.value, step.toULong())) }
                    }
                },
            )
        assertEquals(XferCode.SAVED, result)
        assertEquals(2, opens)
    }

    @Test
    fun theSenderStopsWhenTheLinkEnds() {
        val sender = XferSender({ wire += it }, Transport.WIFI, { 0L }, { true })
        assertEquals(XferCode.SESSION_ENDED, sender.send({ bytes(10).inputStream() }, "n.bin", 10, 1))
    }

    @Test
    fun theSenderRefusesAnUnsafeNameAndTooBigAFile() {
        val sender = sender()
        assertEquals(XferCode.REJECTED, sender.send({ bytes(1).inputStream() }, "NUL", 1, 1))
        assertEquals(XferCode.REJECTED, sender.send({ bytes(1).inputStream() }, "a", XferLimits.MAX_BYTES + 1, 1))
        assertTrue(wire.isEmpty())
    }

    @Test
    fun theSenderPausesAfterABudgetOfChunks() {
        var pauses = 0
        val (sender, _) = loopback { pauses++ >= 0 }
        val data = bytes(300 * 247)
        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "p.bin", data.size.toLong(), 1))
        assertTrue(pauses >= 1)
    }

    @Test
    fun everyXferFrameIsRoutedNotOnlyStatuses() {
        val receiver = receiver()
        val sender = sender()
        routeXfer(Frame.XferBegin(1, 4uL, "b.bin"), sender) { receiver }
        routeXfer(Frame.XferChunk(1, 0uL, bytes(4)), sender) { receiver }
        assertTrue(receiver.busy)
        assertEquals(XferCode.READY.value, replies.first().status)
    }

    @Test
    fun theProgressGateLetsOnePercentThrough() {
        val gate = PercentGate()
        assertTrue(gate.pass(0, 1000))
        assertFalse(gate.pass(5, 1000))
        assertTrue(gate.pass(10, 1000))
        assertFalse(gate.pass(19, 1000))
        assertTrue(gate.pass(1000, 1000))
    }

    @Test
    fun theLocalOnlyCodesAreOutOfTheWireRangeAndNoReceiverTakesThem() {
        assertEquals(8, XferCode.PAUSED.value)
        assertEquals(9, XferCode.RESUME.value)
        assertEquals(0xF0, XferCode.TIMED_OUT.value)
        assertEquals(0xF1, XferCode.SESSION_ENDED.value)
        assertEquals(XferCode.RESUME, XferCode.of(9))
        for (local in listOf(0xF0, 0xF1, 10)) assertNull(XferCode.of(local))
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 10uL, "z.bin"))
        assertFalse(receiver.take(Frame.XferStatus(1, XferCode.TIMED_OUT.value, 0uL)))
        assertFalse(receiver.take(Frame.XferStatus(1, XferCode.SESSION_ENDED.value, 0uL)))
    }

    @Test
    fun aReceiverPauseKeepsThePartAndResumeAnswersReadyAtTheBytesHeld() {
        val held = ArrayList<Boolean>()
        val receiver = XferReceiver(store, { replies += it }, runner = { it() }, pausedChanged = { held += it })
        receiver.take(Frame.XferBegin(1, 10uL, "r.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        assertTrue(receiver.pause())
        assertFalse(receiver.pause())
        assertEquals(XferCode.PAUSED.value, replies.last().status)
        assertEquals(4uL, replies.last().offset)
        // The chunk in flight is still taken.
        receiver.take(Frame.XferChunk(1, 4uL, bytes(2)))
        assertTrue(receiver.resume())
        val tail = replies.takeLast(2)
        assertEquals(listOf(XferCode.RESUME.value, XferCode.READY.value), tail.map { it.status })
        assertEquals(6uL, tail.last().offset)
        assertEquals(listOf(true, false), held)
        assertFalse(receiver.resume())
    }

    @Test
    fun theLaptopsPauseSuspendsTheIdleDropAndItsResumeIsAnsweredWithReady() {
        var now = 1_000L
        val timers = ArrayList<Pair<Long, () -> Unit>>()
        val held = ArrayList<Boolean>()
        val receiver =
            XferReceiver(
                store,
                { replies += it },
                runner = { it() },
                now = { now },
                after = { delay, work ->
                    timers += delay to work
                    {}
                },
                pausedChanged = { held += it },
            )
        receiver.take(Frame.XferBegin(1, 10uL, "l.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        assertTrue(receiver.take(Frame.XferStatus(1, XferCode.PAUSED.value, 4uL)))
        assertEquals(XferLimits.PAUSE_CAP_MS, timers.last().first)
        now += 60_000
        timers.last().second()
        assertTrue(receiver.busy)
        assertTrue(receiver.held)
        val before = replies.size
        assertTrue(receiver.take(Frame.XferStatus(1, XferCode.RESUME.value, 4uL)))
        assertEquals(XferCode.READY.value, replies.last().status)
        assertEquals(4uL, replies.last().offset)
        assertEquals(before + 1, replies.size)
        assertEquals(XferLimits.IDLE_MS, timers.last().first)
        assertEquals(listOf(true, false), held)
    }

    @Test
    fun aHoldOlderThanTenMinutesEndsCancelledAndKeepsThePart() {
        var now = 1_000L
        val timers = ArrayList<Pair<Long, () -> Unit>>()
        val held = ArrayList<Boolean>()
        val receiver =
            XferReceiver(
                store,
                { replies += it },
                runner = { it() },
                now = { now },
                after = { delay, work ->
                    timers += delay to work
                    {}
                },
                pausedChanged = { held += it },
            )
        receiver.take(Frame.XferBegin(1, 10uL, "c.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        assertTrue(receiver.pause())
        now += 5 * 60_000
        timers.last().second()
        assertTrue(receiver.busy)
        assertEquals(5 * 60_000L, timers.last().first)
        now += 5 * 60_000
        timers.last().second()
        assertFalse(receiver.busy)
        assertEquals(XferCode.CANCELLED.value, replies.last().status)
        assertEquals(1, parts.listFiles()!!.size)
        assertEquals(listOf(true, false), held)
    }

    @Test
    fun aBeginForTheSameHeldFileTakesItOverFromItsOffsetAndAnyOtherIsBusy() {
        val receiver = receiver()
        receiver.take(Frame.XferBegin(1, 10uL, "h.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        receiver.pause()
        receiver.take(Frame.XferBegin(2, 11uL, "h.bin"))
        assertEquals(XferCode.BUSY.value, replies.last().status)
        assertTrue(receiver.held)
        receiver.take(Frame.XferBegin(3, 10uL, "h.bin"))
        assertEquals(XferCode.READY.value, replies.last().status)
        assertEquals(3, replies.last().id)
        assertEquals(4uL, replies.last().offset)
        assertFalse(receiver.held)
        // Not held now: a further BEGIN is BUSY.
        receiver.take(Frame.XferBegin(4, 10uL, "h.bin"))
        assertEquals(XferCode.BUSY.value, replies.last().status)
    }

    @Test
    fun theSessionEndingWhileHeldKeepsThePartAndLetsGo() {
        val held = ArrayList<Boolean>()
        val receiver = XferReceiver(store, { replies += it }, runner = { it() }, pausedChanged = { held += it })
        receiver.take(Frame.XferBegin(1, 10uL, "e.bin"))
        receiver.take(Frame.XferChunk(1, 0uL, bytes(4)))
        receiver.pause()
        receiver.close()
        assertFalse(receiver.busy)
        assertEquals(1, parts.listFiles()!!.size)
        assertEquals(listOf(true, false), held)
    }

    @Test
    fun aSenderPauseHoldsTheFileAfterTheChunkInFlightAndResumeFinishesItWithTheSameHash() {
        val data = bytes(FrameCodec.MAX_XFER_CHUNK_BYTES * 3)
        val rig = HeldRig()
        val sending = thread { rig.result = rig.sender.send({ data.inputStream() }, "p.bin", data.size.toLong(), 1) }
        waitFor { rig.receiver.held }
        Thread.sleep(100)
        assertEquals(1, rig.chunks.get())
        val told = rig.frames.filterIsInstance<Frame.XferStatus>().first { it.status == XferCode.PAUSED.value }
        assertEquals(FrameCodec.MAX_XFER_CHUNK_BYTES.toULong(), told.offset)
        assertEquals(listOf(true), rig.held)
        assertTrue(rig.sender.resume())
        sending.join(5_000)
        assertEquals(XferCode.SAVED, rig.result)
        assertArrayEquals(data, File(dest, "p.bin").readBytes())
        assertEquals(listOf(true, false), rig.held)
        assertTrue(rig.frames.any { it is Frame.XferStatus && it.status == XferCode.RESUME.value })
        assertTrue(rig.statuses().none { it >= 0xF0 })
    }

    @Test
    fun aPauseAskedBeforeAFileStartsHoldsTheNextOne() {
        val data = bytes(FrameCodec.MAX_XFER_CHUNK_BYTES * 2)
        val rig = HeldRig(pauseAtChunk = 0)
        assertFalse(rig.sender.pause())
        assertEquals(listOf(true), rig.held)
        val sending = thread { rig.result = rig.sender.send({ data.inputStream() }, "q.bin", data.size.toLong(), 1) }
        waitFor { rig.receiver.held }
        Thread.sleep(100)
        assertEquals(0, rig.chunks.get())
        assertTrue(rig.sender.resume())
        sending.join(5_000)
        assertEquals(XferCode.SAVED, rig.result)
        assertEquals(listOf(true, false), rig.held)
    }

    @Test
    fun aResumeBetweenFilesTakesBackAPendingPause() {
        val rig = HeldRig(pauseAtChunk = 0)
        rig.sender.pause()
        assertFalse(rig.sender.resume())
        assertEquals(listOf(true, false), rig.held)
    }

    @Test
    fun theLaptopsPauseHoldsTheSenderAndNoAnswerTimeoutRunsWhileHeld() {
        val data = bytes(FrameCodec.MAX_XFER_CHUNK_BYTES * 2)
        val now = AtomicLong()
        val rig = HeldRig(pauseAtChunk = 0, receiverPausesAtChunk = 1, clock = { now.get() }, answerTimeoutMs = 1_000)
        val sending = thread { rig.result = rig.sender.send({ data.inputStream() }, "t.bin", data.size.toLong(), 1) }
        // The laptop holds the file: PAUSED from it, and the clock runs far past the answer timeout.
        waitFor { rig.held.isNotEmpty() }
        now.addAndGet(60_000)
        Thread.sleep(400)
        assertTrue(sending.isAlive)
        rig.receiver.resume()
        sending.join(5_000)
        assertEquals(XferCode.SAVED, rig.result)
    }

    @Test
    fun aHoldOlderThanTenMinutesEndsTheSendCancelledWithoutTellingTheLaptop() {
        val data = bytes(FrameCodec.MAX_XFER_CHUNK_BYTES * 2)
        val now = AtomicLong()
        val rig = HeldRig(clock = { now.get() })
        val sending = thread { rig.result = rig.sender.send({ data.inputStream() }, "x.bin", data.size.toLong(), 1) }
        waitFor { rig.receiver.held }
        now.addAndGet(XferLimits.PAUSE_CAP_MS + 1)
        sending.join(5_000)
        assertEquals(XferCode.CANCELLED, rig.result)
        assertTrue(rig.frames.none { it is Frame.XferStatus && it.status == XferCode.CANCELLED.value })
        assertEquals(1, parts.listFiles()!!.size)
    }

    @Test
    fun theLinkEndingWhileHeldEndsTheSend() {
        val data = bytes(FrameCodec.MAX_XFER_CHUNK_BYTES * 2)
        val rig = HeldRig()
        val sending = thread { rig.result = rig.sender.send({ data.inputStream() }, "e.bin", data.size.toLong(), 1) }
        waitFor { rig.receiver.held }
        rig.linkEnded = true
        sending.join(5_000)
        assertEquals(XferCode.SESSION_ENDED, rig.result)
        assertEquals(listOf(true, false), rig.held)
    }

    // A sender and a receiver back to back; the sender pauses itself after the chunk numbered [pauseAtChunk], and the
    // receiver after [receiverPausesAtChunk] (0: never).
    private inner class HeldRig(
        pauseAtChunk: Int = 1,
        receiverPausesAtChunk: Int = 0,
        clock: () -> Long = { System.nanoTime() / 1_000_000 },
        answerTimeoutMs: Long = XferLimits.ANSWER_TIMEOUT_MS,
    ) {
        val frames = CopyOnWriteArrayList<Frame>()
        val held = CopyOnWriteArrayList<Boolean>()
        val chunks = AtomicInteger()

        @Volatile var linkEnded = false

        @Volatile var result: XferCode? = null

        val receiver: XferReceiver =
            XferReceiver(
                store,
                { status ->
                    frames += status
                    sender.take(status)
                },
                { arrived += it },
                runner = { it() },
            )
        val sender: XferSender =
            XferSender(
                { frame ->
                    frames += frame
                    receiver.take(frame)
                    if (frame is Frame.XferChunk) {
                        val n = chunks.incrementAndGet()
                        if (n == pauseAtChunk) sender.pause()
                        if (n == receiverPausesAtChunk) receiver.pause()
                    }
                },
                Transport.WIFI,
                { 0L },
                { linkEnded },
                answerTimeoutMs = answerTimeoutMs,
                clock = clock,
                pause = { true },
                pausedChanged = { held += it },
            )

        fun statuses() = frames.filterIsInstance<Frame.XferStatus>().map { it.status }
    }

    @Test
    fun withBigFilesAnUninterruptedFileEndsWithTheBlockDigest() {
        val blockBytes = 2 * CHUNK
        val data = bytes(5 * CHUNK + 17)
        val ends = ArrayList<Frame.XferEnd>()
        val (sender, _) = blockLoopback(blockBytes) { frame -> frame.also { if (it is Frame.XferEnd) ends += it } }
        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "whole.bin", data.size.toLong(), 1))
        assertArrayEquals(BlockDigest.of(data.inputStream(), blockBytes), ends.last().sha256)
        assertArrayEquals(data, File(dest, "whole.bin").readBytes())
        assertEquals(0, parts.listFiles()!!.size)
    }

    @Test
    fun whileTheDigestIsStillRunningAKeepAliveReachesTheLaptopThroughAWriterThatGathersChunks() {
        val blockBytes = 2 * CHUNK
        val (_, receiver) = blockLoopback(blockBytes)
        val gathered = mutableListOf<Frame>()
        val keptAlive = CountDownLatch(1)
        var heard = false
        val push = {
            val out = gathered.toList()
            gathered.clear()
            for (frame in out) {
                if (frame is Frame.XferChunk && frame.offset == ULong.MAX_VALUE) keptAlive.countDown()
                receiver.take(frame)
            }
        }
        val sender =
            XferSender(
                { frame ->
                    gathered += frame
                    if (frame !is Frame.XferChunk) push()
                },
                Transport.WIFI,
                { 0L },
                { false },
                pause = { true },
                flush = push,
                bigFiles = { true },
                blockBytes = blockBytes,
                keepAliveMs = 10,
            )
        replyTo = sender
        val data = bytes(10)
        val open = {
            // The digest's own read of the file, held until the laptop has heard from the phone.
            if (Thread.currentThread().name == "edgepad-xfer-digest") heard = keptAlive.await(5, TimeUnit.SECONDS)
            data.inputStream()
        }
        assertEquals(XferCode.SAVED, sender.send(open, "a.bin", 10, 1))
        assertTrue(heard)
    }

    @Test
    fun aResumeAfterACutAtABlockBoundaryGivesTheSameBlockDigest() = resumeAfterACut(chunksPerBlock = 2)

    @Test
    fun aResumeAfterACutMidBlockGivesTheSameBlockDigest() = resumeAfterACut(chunksPerBlock = 3)

    // Four chunks are held when the fifth cuts: two whole blocks of two chunks, or one block of three and a chunk of
    // the next. The resume starts at once from what is held, and only the tail after the sidecar's blocks is read again.
    private fun resumeAfterACut(chunksPerBlock: Int) {
        val blockBytes = chunksPerBlock * CHUNK
        val data = bytes(7 * CHUNK + 5)
        cutAtTheFifthChunk(data, "cut.bin", blockBytes)
        assertTrue(File(parts, "cut.bin.${data.size}.part${PartSidecar.EXTENSION}").isFile)

        replies.clear()
        val ends = ArrayList<Frame.XferEnd>()
        val (sender, _) = blockLoopback(blockBytes) { frame -> frame.also { if (it is Frame.XferEnd) ends += it } }
        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "cut.bin", data.size.toLong(), 2))
        val ready = replies.first { it.status == XferCode.READY.value }
        assertEquals((4L * CHUNK).toULong(), ready.offset)
        assertArrayEquals(BlockDigest.of(data.inputStream(), blockBytes), ends.last().sha256)
        assertArrayEquals(data, File(dest, "cut.bin").readBytes())
        assertEquals(0, parts.listFiles()!!.size)
    }

    @Test
    fun aTamperedHeadWithItsSidecarGoneIsHashedAgainAndRefused() {
        val blockBytes = 2 * CHUNK
        val data = bytes(7 * CHUNK)
        cutAtTheFifthChunk(data, "t.bin", blockBytes)
        val part = File(parts, "t.bin.${data.size}.part")
        assertTrue(File(part.path + PartSidecar.EXTENSION).delete())
        val held = part.readBytes()
        held[0] = (held[0].toInt() xor 0xFF).toByte()
        part.writeBytes(held)

        val (sender, _) = blockLoopback(blockBytes)
        assertEquals(XferCode.BAD_HASH, sender.send({ data.inputStream() }, "t.bin", data.size.toLong(), 2))
        assertFalse(File(dest, "t.bin").exists())
        assertEquals(0, parts.listFiles()!!.size)
    }

    @Test
    fun bigFilesLetsAFileOverTwoGibBeginOnANetworkLink() {
        val receiver = XferReceiver(store, { replies += it }, runner = { it() }, bigFiles = { true })
        receiver.take(Frame.XferBegin(1, (3L * 1024 * 1024 * 1024).toULong(), "big.iso"))
        assertEquals(XferCode.READY.value, replies.last().status)
    }

    @Test
    fun bigFilesOverBluetoothRefusesAFileOverTwoGib() {
        val receiver = XferReceiver(store, { replies += it }, runner = { it() }, bigFiles = { true }, bluetooth = true)
        receiver.take(Frame.XferBegin(1, (XferLimits.MAX_BYTES + 1).toULong(), "big.iso"))
        assertEquals(XferCode.REJECTED.value, replies.last().status)
    }

    @Test
    fun aTebibyteDeclaredOnASmallDiskIsRefused() {
        store.free = 10L * 1024 * 1024 * 1024
        val receiver = XferReceiver(store, { replies += it }, runner = { it() }, bigFiles = { true })
        receiver.take(Frame.XferBegin(1, (1L shl 40).toULong(), "huge.bin"))
        assertEquals(XferCode.REJECTED.value, replies.last().status)
        assertEquals(0, parts.listFiles()!!.size)
    }

    // Sends [data] with `bigfiles` in force and cuts the link at the fifth chunk; the receiver keeps the part, and its
    // sidecar, for a resume.
    private fun cutAtTheFifthChunk(
        data: ByteArray,
        name: String,
        blockBytes: Int,
    ) {
        var chunks = 0
        val (sender, receiver) =
            blockLoopback(blockBytes) { frame ->
                if (frame is Frame.XferChunk && ++chunks == 5) throw IOException("cut")
                frame
            }
        assertEquals(XferCode.SESSION_ENDED, sender.send({ data.inputStream() }, name, data.size.toLong(), 1))
        receiver.close()
    }

    // [loopback] with `bigfiles` in force and [blockBytes] blocks; [wire] sees, and may cut, each frame sent.
    private fun blockLoopback(
        blockBytes: Int,
        wire: (Frame) -> Frame = { it },
    ): Pair<XferSender, XferReceiver> {
        val receiver = receiver(bigFiles = true, blockBytes = blockBytes, onStatus = ::answer)
        val sender =
            XferSender(
                { frame -> receiver.take(wire(frame)) },
                Transport.WIFI,
                { 0L },
                { false },
                pause = { true },
                bigFiles = { true },
                blockBytes = blockBytes,
            )
        replyTo = sender
        return sender to receiver
    }

    private fun waitFor(what: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!what()) {
            check(System.nanoTime() < end) { "timed out" }
            Thread.sleep(5)
        }
    }

    private var replyTo: XferSender? = null

    private fun receiver(
        folders: Boolean = false,
        places: FolderPlaces = FolderPlaces(),
        bigFiles: Boolean = false,
        blockBytes: Int = BlockDigest.BLOCK_BYTES,
        onStatus: (Frame.XferStatus) -> Unit = { replies += it },
    ) = XferReceiver(
        store,
        onStatus,
        { arrived += it },
        runner = { it() },
        bigFiles = { bigFiles },
        blockBytes = blockBytes,
        folders = { folders },
        places = places,
        folderAnnounced = { announced += it.files },
    )

    // A status of a looped-back pair: kept, and handed to the sender.
    private fun answer(status: Frame.XferStatus) {
        replies += status
        replyTo?.take(status)
    }

    private fun sender() = XferSender({ wire += it }, Transport.WIFI, { 0L }, { false }, pause = { true })

    @Test
    fun anEndTakenDownWithTheTransferSocketIsSaidAgain() = losesSocket(Lost.END)

    @Test
    fun theLastChunksTakenDownWithTheTransferSocketAreSentAgain() = losesSocket(Lost.LAST_CHUNKS)

    @Test
    fun anAnswerTakenDownWithTheTransferSocketIsAskedFor() = losesSocket(Lost.ANSWER)

    @Test
    fun aCancelWhileAskingAfterABrokenTransferSocketEndsTheFile() = losesSocket(Lost.END, cancels = true)

    private enum class Lost { END, LAST_CHUNKS, ANSWER }

    // A file of four batches on a transfer socket that breaks under the wait for the answer, taking [lost] with it.
    private fun losesSocket(
        lost: Lost,
        cancels: Boolean = false,
    ) {
        val batch = FrameCodec.MAX_XFER_CHUNK_BYTES * 254
        val data = bytes(batch * 4)
        var saved: Frame.XferStatus? = null
        var up = true
        var cancel = false
        var batches = 0
        var ends = 0
        var resent = 0
        val receiver =
            receiver {
                if (it.status == XferCode.SAVED.value) saved = it
                // The answer goes down the socket with the rest of it.
                if (lost != Lost.ANSWER || it.status != XferCode.SAVED.value) answer(it)
            }
        val sender =
            XferSender(
                { frame ->
                    if (up && frame is Frame.XferEnd) {
                        if (lost == Lost.ANSWER) receiver.take(frame)
                        up = false
                    } else if (!up && cancels) {
                        cancel = true
                        wire += frame
                    } else {
                        if (frame is Frame.XferEnd) ends++
                        if (frame is Frame.XferChunk && frame.offset != ULong.MAX_VALUE) resent += frame.data.size
                        // The laptop says its last answer again to the chunk no part can hold.
                        val last = saved
                        if (last != null && frame is Frame.XferChunk) answer(last) else receiver.take(frame)
                    }
                },
                Transport.WIFI,
                { -1_000_000L },
                { false },
                pause = { true },
                onBulkSocket = { up },
                writeBulk = { frames, length ->
                    val gone = lost == Lost.LAST_CHUNKS && batches++ == 3
                    val input = DataInputStream(ByteArrayInputStream(frames, 0, length))
                    while (!gone && input.available() > 0) receiver.take(FrameCodec.read(input, "cut"))
                },
            )
        replyTo = sender

        val code = sender.send({ data.inputStream() }, "s.bin", data.size.toLong(), 1, { cancel })

        if (cancels) {
            assertEquals(XferCode.CANCELLED, code)
            assertEquals(XferCode.CANCELLED.value, (wire.last() as Frame.XferStatus).status)
            assertFalse(File(dest, "s.bin").exists())
            return
        }
        assertEquals(XferCode.SAVED, code)
        assertArrayEquals(data, File(dest, "s.bin").readBytes())
        assertEquals(if (lost == Lost.LAST_CHUNKS) batch else 0, resent)
        // Said again once; the file that had to be sent on from a gap ends once more after it.
        assertEquals(if (lost == Lost.LAST_CHUNKS) 2 else 1, ends)
    }

    @Test
    fun aDirectLinkThatBreaksMidFileIsLeftAndTheFileGoesOn() = leavesDirect(breakAt = 1)

    @Test
    fun aDirectLinkThatBreaksUnderTheLastBatchIsLeftBeforeTheEnd() = leavesDirect(breakAt = 3)

    @Test
    fun aDirectLinkThatTakesTheEndWithItIsAskedWhereTheFileStands() = leavesDirect(loseEnd = true)

    @Test
    fun aSlowDirectLinkIsLeft() = leavesDirect(batchMs = 6_000, slow = true)

    @Test
    fun aSlowDirectLinkTheLaptopSendsOnIsKeptAndTheFileArrives() =
        leavesDirect(batchMs = 6_000, slow = true, keeps = true)

    // A file of four batches on a direct link that breaks, drops the END or is slow; after [leaveDirect] it is whole.
    private fun leavesDirect(
        breakAt: Int = -1,
        batchMs: Long = 0,
        loseEnd: Boolean = false,
        slow: Boolean = false,
        keeps: Boolean = false,
    ) {
        val data = bytes(FrameCodec.MAX_XFER_CHUNK_BYTES * 254 * 4)
        val receiver = receiver(onStatus = ::answer)
        var direct = true
        var up = true
        var batches = 0
        var extra = 0L
        val left = ArrayList<Boolean>()
        val sender =
            XferSender(
                { frame ->
                    if (loseEnd && direct && frame is Frame.XferEnd) up = false else receiver.take(frame)
                },
                Transport.WIFI,
                { -1_000_000L },
                { false },
                clock = { System.nanoTime() / 1_000_000 + extra },
                pause = { true },
                onBulkSocket = { up },
                writeBulk = { frames, length ->
                    if (direct) extra += batchMs
                    if (batches++ == breakAt) up = false
                    val input = DataInputStream(ByteArrayInputStream(frames, 0, length))
                    while (up && input.available() > 0) receiver.take(FrameCodec.read(input, "cut"))
                },
                onDirect = { direct },
                leaveDirect = {
                    left += it
                    if (!keeps) {
                        direct = false
                        up = true
                    }
                    !keeps
                },
            )
        replyTo = sender

        assertEquals(XferCode.SAVED, sender.send({ data.inputStream() }, "d.bin", data.size.toLong(), 1))

        assertArrayEquals(data, File(dest, "d.bin").readBytes())
        // A link that is kept is measured afresh, so it may be offered for leaving again.
        assertEquals(listOf(slow), if (keeps) left.distinct() else left)
    }

    @Test
    fun aFileMovesToADirectLinkPartWayWithEveryByteSentOnce() = movesToDirect()

    @Test
    fun aLaptopThatDoesNotAnswerKeepsTheFileWhereItIs() = movesToDirect(answers = false)

    @Test
    fun aFileNearItsEndStaysWhereItIs() = movesToDirect(spare = -1)

    @Test
    fun aPauseWhileAskingHoldsTheFileAndItMovesAfter() = movesToDirect(during = Interrupt.PAUSE)

    @Test
    fun aCancelWhileAskingEndsTheFileAndMovesNothing() = movesToDirect(during = Interrupt.CANCEL)

    private enum class Interrupt { NONE, PAUSE, CANCEL }

    // A file on the router whose direct link is ready from the start; [spare] is what it has over the least worth moving.
    private fun movesToDirect(
        answers: Boolean = true,
        spare: Int = 1_000_000,
        during: Interrupt = Interrupt.NONE,
    ) {
        val data = bytes(XferSender.MOVE_MIN_BYTES.toInt() + spare)
        val receiver = receiver(onStatus = ::answer)
        var moved = 0
        var probes = 0
        var sentBytes = 0L
        var cancel = false
        var extra = 0L
        lateinit var sender: XferSender
        sender =
            XferSender(
                { frame ->
                    if (frame is Frame.XferChunk && frame.offset == ULong.MAX_VALUE) {
                        probes++
                        if (during == Interrupt.CANCEL) cancel = true
                        if (during == Interrupt.PAUSE && probes == 1) {
                            sender.pause()
                            thread {
                                Thread.sleep(100)
                                sender.resume()
                            }
                        } else if (answers && !cancel) {
                            receiver.take(frame)
                        }
                    } else {
                        receiver.take(frame)
                    }
                },
                Transport.WIFI,
                { -1_000_000L },
                { false },
                // An unanswered wait is run out by the clock, a second at each look.
                clock = {
                    if (!answers) extra += 1_000
                    System.nanoTime() / 1_000_000 + extra
                },
                pause = { true },
                onBulkSocket = { true },
                writeBulk = { frames, length ->
                    val input = DataInputStream(ByteArrayInputStream(frames, 0, length))
                    while (input.available() > 0) {
                        val frame = FrameCodec.read(input, "cut")
                        sentBytes += (frame as Frame.XferChunk).data.size
                        receiver.take(frame)
                    }
                },
                directReady = { moved == 0 && sentBytes > 0 },
                moveDirect = { moved++ },
            )
        replyTo = sender

        val code = sender.send({ data.inputStream() }, "m.bin", data.size.toLong(), 1, { cancel })

        if (during == Interrupt.CANCEL) {
            assertEquals(XferCode.CANCELLED, code)
            assertEquals(0, moved)
            return
        }
        assertEquals(XferCode.SAVED, code)
        assertArrayEquals(data, File(dest, "m.bin").readBytes())
        assertEquals(data.size.toLong(), sentBytes)
        assertEquals(if (answers && spare >= 0) 1 else 0, moved)
        if (spare < 0) assertEquals(0, probes)
    }

    // A file sent by hand, frame by frame, with its true digest.
    private fun deliver(
        receiver: XferReceiver,
        id: Int,
        name: String,
        data: ByteArray,
    ) {
        receiver.take(Frame.XferBegin(id, data.size.toULong(), name))
        receiver.take(Frame.XferChunk(id, 0uL, data))
        receiver.take(Frame.XferEnd(id, MessageDigest.getInstance("SHA-256").digest(data)))
    }

    // A sender and a receiver whose frames go straight to each other on the calling thread.
    private fun loopback(
        folders: Boolean = false,
        pause: (Int) -> Boolean = { true },
    ): Pair<XferSender, XferReceiver> {
        val receiver = receiver(folders = folders, onStatus = ::answer)
        val sender =
            XferSender(
                { frame -> receiver.take(frame) },
                Transport.WIFI,
                { 0L },
                { false },
                pause = pause,
            )
        replyTo = sender
        return sender to receiver
    }

    private fun bytes(n: Int) = ByteArray(n) { (it * 31 + 7).toByte() }

    private class FakeStore(
        val parts: File,
        val dest: File,
        var free: Long = Long.MAX_VALUE,
    ) : XferStore {
        override fun freeBytes() = free

        override fun part(
            name: String,
            size: Long,
        ) = File(parts, "$name.$size.part")

        override fun purge(cutoffMs: Long) {
            parts.listFiles()?.filter { it.lastModified() < cutoffMs }?.forEach { it.delete() }
        }

        override fun publish(
            part: File,
            name: String,
            folder: String?,
        ): String {
            val into = if (folder == null) dest else File(dest, folder)
            val final = SafeName.unique(name) { File(into, it).exists() }
            part.copyTo(File(into, final))
            part.delete()
            return final
        }

        override fun saved(
            name: String,
            folder: String?,
        ): SavedFile? {
            val file = File(if (folder == null) dest else File(dest, folder), name)
            return if (file.isFile) SavedFile(file.length(), file.lastModified()) { file.inputStream() } else null
        }

        override fun folderTaken(name: String) = File(dest, name).exists()
    }

    private companion object {
        const val CHUNK = FrameCodec.MAX_XFER_CHUNK_BYTES
    }
}
