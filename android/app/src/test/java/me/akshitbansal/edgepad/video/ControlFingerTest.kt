package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ControlFingerTest {
    private data class Piece(
        val from: Dot,
        val to: Dot,
        val first: Boolean,
        val last: Boolean,
    )

    private val pieces = mutableListOf<Piece>()
    private var cancels = 0
    private var open = true
    private var time = 0L
    private var guarded: Box? = null
    private var magnified = false
    private val timers = mutableListOf<Pair<Long, () -> Unit>>()

    /** What Android will answer each thing sent, oldest first: false for cancelled. */
    private val answers = ArrayDeque<Boolean>()
    private var pressed = false
    private var still = 0
    private var refuse = false
    private var ran = 0

    /** When each piece was sent. */
    private val times = mutableListOf<Long>()
    private val notes = mutableListOf<String>()
    private val finger =
        Finger(
            cancel = {
                cancels++
                pressed = false
                answers.addLast(true)
                true
            },
            open = { open },
            now = { time },
            clear = { from, to -> guarded?.crosses(from, to) != true },
            shut = { magnified },
            later = { ms, run -> timers.add(ms to run) },
            note = { notes.add(it) },
        ) { from, to, ms, first, last ->
            if (refuse) return@Finger false
            times.add(time)
            time += ms
            pieces.add(Piece(from, to, first, last))
            // As Android: a continued piece where nothing moves makes no event, is answered as cancelled, and the
            // touch stays down.
            val empty = !first && !last && from == to
            if (empty) still++
            pressed = empty || !last
            answers.addLast(!empty)
            true
        }
    private val area = Area(1000, 2000, margin = 100f, slop = 20f)
    private val a = Dot(500f, 500f)
    private val b = Dot(510f, 500f)
    private val c = Dot(520f, 500f)

    private fun answer() {
        if (answers.removeFirst()) finger.done() else finger.lost()
    }

    // Lets every piece sent finish and every rest run out, and what follows from them.
    private fun settle() {
        var turns = 0
        while (answers.isNotEmpty() || ran < timers.size) {
            if (answers.isNotEmpty()) {
                answer()
            } else {
                val (ms, run) = timers[ran++]
                // The longer ones give up on a callback, and every callback here comes.
                if (ms <= REST_MS) {
                    time += ms
                    run()
                }
            }
            assertTrue("never comes to rest", ++turns < 10_000)
        }
        assertEquals("a still piece", 0, still)
    }

    // The pieces that carry travel, without the single steps that ask whether the touch is still there.
    private fun travel() = pieces.filter { it.first || abs(it.to.x - it.from.x) + abs(it.to.y - it.from.y) != 1f }

    @Test
    fun aDragWaitsForEachPieceAndTakesTheNewestPoint() {
        finger.pointer(Press.DOWN, a)
        finger.pointer(Press.MOVE, b)
        finger.pointer(Press.MOVE, c)
        assertEquals(listOf(Piece(a, a, first = true, last = false)), pieces)
        finger.done()
        assertEquals(Piece(a, c, first = false, last = false), pieces.last())
        finger.done()
        assertEquals(2, pieces.size)
        finger.pointer(Press.UP, c)
        assertEquals(Piece(c, c, first = false, last = true), pieces.last())
    }

    @Test
    fun aQuickDoubleClickLosesNeitherClick() {
        repeat(2) {
            finger.pointer(Press.DOWN, a)
            finger.pointer(Press.UP, a)
        }
        settle()
        assertEquals(listOf(true, false, true, false), pieces.map { it.first })
        assertEquals(listOf(false, true, false, true), pieces.map { it.last })
    }

    @Test
    fun cancelAndReleaseEndTheStroke() {
        finger.pointer(Press.DOWN, a)
        finger.pointer(Press.MOVE, b)
        finger.pointer(Press.CANCEL, c)
        // Cancelled at once: no lift is sent, which would click.
        finger.done()
        assertEquals(1, cancels)
        assertEquals(1, pieces.size)
        finger.pointer(Press.DOWN, a)
        finger.release()
        assertEquals(2, cancels)
        finger.done()
        assertTrue(pieces.none { it.last })
    }

    @Test
    fun aQuestionOpeningDropsWaitingTapsAndDrags() {
        finger.pointer(Press.DOWN, a)
        finger.pointer(Press.MOVE, b)
        repeat(3) {
            finger.pointer(Press.UP, b)
            finger.pointer(Press.DOWN, c)
        }
        open = false
        finger.done()
        assertEquals(1, pieces.size)
        assertEquals(1, cancels)
        // Nothing was kept for when the question has gone.
        open = true
        finger.done()
        assertEquals(1, pieces.size)
    }

    @Test
    fun aQuestionOpeningDropsAScrollBacklog() {
        finger.scroll(a, 0f, 100f, area)
        finger.scroll(a, 0f, 500f, area)
        open = false
        settle()
        assertEquals(1, pieces.size)
        assertEquals(1, cancels)
    }

    @Test
    fun comingBackToAQuestionEmptiesTheQueue() {
        finger.pointer(Press.DOWN, a)
        finger.pointer(Press.UP, a)
        finger.pointer(Press.DOWN, b)
        // What Consents.returned does.
        finger.release()
        settle()
        assertEquals(1, pieces.size)
        assertEquals(1, cancels)
    }

    @Test
    fun aFullQueueDropsMovesFirstAndNeverALift() {
        finger.pointer(Press.DOWN, a)
        finger.pointer(Press.MOVE, b)
        repeat(100) {
            finger.pointer(Press.UP, a)
            finger.pointer(Press.DOWN, a)
        }
        finger.pointer(Press.UP, a)
        settle()
        assertTrue(pieces.size <= MAX_WAITING + 2)
        assertEquals(pieces.count { it.first }, pieces.count { it.last })
        assertTrue(pieces.last().last)
    }

    @Test
    fun aStrokeAndroidCancelledStaysEnded() {
        finger.pointer(Press.DOWN, a)
        finger.lost()
        finger.done()
        finger.pointer(Press.MOVE, b)
        finger.pointer(Press.UP, b)
        assertEquals(1, pieces.size)
        finger.pointer(Press.DOWN, c)
        assertEquals(Piece(c, c, first = true, last = false), pieces.last())
    }

    @Test
    fun scrollingJoinsKeepsTheDistanceAndRestsBeforeEnding() {
        finger.scroll(a, 0f, 100f, area)
        finger.scroll(a, 0f, 50f, area)
        finger.scroll(a, 0f, 50f, area)
        settle()
        // The first stretch is what Android takes to see a drag.
        assertEquals(Dot(500f, 720f), travel().last().to)
        assertEquals(1, pieces.count { it.first })
        assertEquals(1, cancels)
        assertTrue(pieces.none { it.last })
    }

    @Test
    fun aScrollLongerThanTheScreenIsSeveralDrags() {
        finger.scroll(Dot(500f, 1900f), 0f, 3000f, area)
        settle()
        val travelled = travel().sumOf { (it.to.y - it.from.y).toDouble() }
        val drags = pieces.count { it.first }
        assertTrue(drags > 1)
        assertEquals(3000.0 + drags * area.slop, travelled, 1.0)
        assertTrue(pieces.all { it.to.y in 100f..1900f })
    }

    @Test
    fun aClickDuringAScrollCancelsFirst() {
        finger.scroll(a, 0f, 100f, area)
        finger.pointer(Press.DOWN, b)
        finger.done()
        assertEquals(1, cancels)
        // Nothing goes out until the cancel has landed.
        assertEquals(1, pieces.size)
        finger.done()
        assertEquals(Piece(b, b, first = true, last = false), pieces.last())
        assertTrue(pieces.none { it.last })
    }

    private val row = Box(0f, 600f, 1000f, 700f)

    @Test
    fun aPressOnAGuardedRowIsNotSentAndOneBesideItIs() {
        guarded = row
        finger.pointer(Press.DOWN, Dot(500f, 650f))
        finger.pointer(Press.UP, Dot(500f, 650f))
        settle()
        assertTrue(pieces.isEmpty())
        finger.pointer(Press.DOWN, a)
        assertEquals(1, pieces.size)
    }

    @Test
    fun aDragOntoAGuardedRowIsCancelledThere() {
        guarded = row
        finger.pointer(Press.DOWN, a)
        finger.done()
        finger.pointer(Press.MOVE, Dot(500f, 900f))
        finger.pointer(Press.UP, Dot(500f, 900f))
        settle()
        assertEquals(1, cancels)
        assertEquals(1, pieces.size)
    }

    @Test
    fun aRowThatMovedUnderAHeldFingerIsNeverLiftedOn() {
        finger.pointer(Press.DOWN, a)
        finger.done()
        guarded = Box(0f, 400f, 1000f, 600f)
        finger.pointer(Press.UP, a)
        assertEquals(1, cancels)
        assertTrue(pieces.none { it.last })
    }

    @Test
    fun aVerticalScrollCrossesAGuardedRowAndAHorizontalOneDoesNot() {
        guarded = row
        finger.scroll(Dot(500f, 650f), 0f, 300f, area)
        settle()
        assertEquals(Dot(500f, 970f), travel().last().to)
        pieces.clear()
        cancels = 0
        finger.scroll(Dot(500f, 650f), 300f, 0f, area)
        settle()
        assertTrue(pieces.isEmpty())
    }

    @Test
    fun aCallbackThatNeverComesDoesNotStopTheNextPress() {
        finger.pointer(Press.DOWN, a)
        timers.last().second()
        assertEquals("no callback", notes.single())
        assertEquals(1, cancels)
        // The cancel never lands either.
        timers.last().second()
        finger.pointer(Press.DOWN, b)
        assertEquals(Piece(b, b, first = true, last = false), pieces.last())
    }

    @Test
    fun aTimerOfAFinishedPieceChangesNothing() {
        finger.pointer(Press.DOWN, a)
        finger.done()
        timers.first().second()
        assertTrue(notes.isEmpty())
        assertEquals(0, cancels)
    }

    @Test
    fun aVerticalScrollIsNeverDownAsLongAsALongPress() {
        var downAt = 0L
        var longest = 0L
        var drags = 0
        finger.scroll(a, 0f, 10f, area)
        // Notches that keep coming would hold one drag down for good.
        repeat(100) {
            if (pieces.size > drags && pieces.last().first) {
                drags = pieces.size
                downAt = time
            }
            val before = cancels
            finger.scroll(a, 0f, 2f, area)
            finger.done()
            if (cancels > before) longest = maxOf(longest, time - downAt)
        }
        assertTrue(cancels > 1)
        assertTrue(longest <= SCROLL_HOLD_MS)
        assertTrue(pieces.none { it.last })
    }

    @Test
    fun aHorizontalScrollEndsInACancelAndHasNoLimit() {
        finger.scroll(a, 100f, 0f, area)
        time += 10_000
        settle()
        assertEquals(1, pieces.count { it.first })
        assertEquals(1, cancels)
        assertTrue(pieces.none { it.last })
    }

    @Test
    fun turningEndsTheDragBeforeTheNextOne() {
        finger.scroll(a, 0f, 100f, area)
        finger.scroll(a, 100f, 0f, area)
        finger.scroll(a, 50f, 0f, area)
        settle()
        assertEquals(2, cancels)
        assertEquals(2, pieces.count { it.first })
        assertEquals(Dot(670f, 500f), travel().last().to)
    }

    @Test
    fun noRunOfScrollsAndTurnsEverLifts() {
        val notches = listOf(0f to 40f, 0f to -40f, 40f to 0f, -40f to 0f)
        // Every run of three, with the piece in flight finished or not between notches.
        for (run in 0 until 64) {
            for (finishing in 0 until 4) {
                val order = listOf(run % 4, run / 4 % 4, run / 16)
                order.forEachIndexed { index, notch ->
                    finger.scroll(a, notches[notch].first, notches[notch].second, area)
                    if (index < 2 && finishing and (1 shl index) != 0) finger.done()
                }
                settle()
                assertTrue("$order $finishing", !pressed && pieces.none { it.last })
                pieces.clear()
            }
        }
    }

    @Test
    fun everyPieceIsInWholePixelsAndStartsWhereTheLastEnded() {
        val random = Random(1)

        fun place() = Dot(random.nextFloat() * 999, random.nextFloat() * 1999)
        repeat(500) {
            when (random.nextInt(5)) {
                0 -> finger.pointer(Press.DOWN, place())
                1 -> finger.pointer(Press.MOVE, place())
                2 -> finger.pointer(Press.UP, place())
                else -> finger.scroll(place(), random.nextFloat() * 90 - 45, random.nextFloat() * 90 - 45, area)
            }
            if (random.nextBoolean()) finger.done()
        }
        settle()
        var end: Dot? = null
        for (piece in pieces) {
            for (dot in listOf(piece.from, piece.to)) {
                assertEquals(dot.x.toInt().toFloat(), dot.x, 0f)
                assertEquals(dot.y.toInt().toFloat(), dot.y, 0f)
            }
            if (!piece.first && end != null) assertEquals(end, piece.from)
            end = piece.to
        }
    }

    @Test
    fun aTouchIsItsOwnFromTheDownToTheLiftsCallback() {
        assertTrue(!finger.touching)
        finger.pointer(Press.DOWN, a)
        finger.done()
        assertTrue(finger.touching)
        finger.pointer(Press.UP, a)
        assertTrue(finger.touching)
        finger.done()
        assertTrue(!finger.touching)
    }

    @Test
    fun magnifiedBesideASettingNothingIsSent() {
        magnified = true
        finger.pointer(Press.DOWN, a)
        finger.scroll(a, 0f, 100f, area)
        finger.scroll(a, 100f, 0f, area)
        assertTrue(pieces.isEmpty())
    }

    @Test
    fun oneNotchEndsByItself() {
        finger.scroll(a, 0f, 64f, area)
        settle()
        assertTrue(!pressed && !finger.touching)
        assertEquals(1, pieces.count { it.first })
        assertEquals(1, cancels)
        assertTrue(time <= REST_MS + 50)
    }

    @Test
    fun aRestSendsNothingAndKeepsTheFingerDown() {
        finger.scroll(a, 0f, 64f, area)
        while (answers.isNotEmpty()) answer()
        assertEquals(2, pieces.size)
        assertEquals(0, cancels)
        assertTrue(finger.touching)
        val rest = timers.last()
        // New travel carries the same drag on, and the old rest is of nothing.
        finger.scroll(a, 0f, 64f, area)
        rest.second()
        assertEquals(3, pieces.size)
        assertEquals(0, cancels)
        settle()
        assertEquals(1, pieces.count { it.first })
        assertEquals(1, cancels)
    }

    @Test
    fun tenQuickNotchesAreOneDragUntilTheHoldLimit() {
        var cancelledAt = -1L
        repeat(10) {
            finger.scroll(a, 0f, 30f, area)
            while (answers.isNotEmpty()) answer()
            if (cancels > 0 && cancelledAt < 0) cancelledAt = time
            if (cancelledAt < 0) assertEquals(1, pieces.count { it.first })
            time += 45
        }
        assertTrue(cancelledAt >= SCROLL_HOLD_MS - 50)
        settle()
    }

    @Test
    fun aTouchTakenDuringARestIsNeverCancelled() {
        finger.scroll(a, 0f, 64f, area)
        while (answers.isNotEmpty()) answer()
        timers.last().second()
        // The single step is refused, as it is when a person has touched the phone.
        finger.lost()
        assertEquals(0, cancels)
        assertTrue(!finger.touching)
    }

    @Test
    fun aRestsTimerAfterAReleaseAndANewPressChangesNothing() {
        finger.scroll(a, 0f, 64f, area)
        while (answers.isNotEmpty()) answer()
        val rest = timers.last()
        finger.release()
        finger.done()
        finger.pointer(Press.DOWN, b)
        finger.done()
        val count = pieces.size
        rest.second()
        assertEquals(count, pieces.size)
        assertEquals(1, cancels)
        assertTrue(finger.touching)
    }

    @Test
    fun aContinuedPieceThatCannotBeSentEndsTheTouch() {
        finger.pointer(Press.DOWN, a)
        finger.done()
        refuse = true
        finger.pointer(Press.MOVE, b)
        assertEquals(1, cancels)
        assertTrue(!finger.touching)
    }

    // A wheel turned steadily for three seconds: a notch of 128 px every 90 ms, answered as it goes.
    private fun scrollThreeSeconds() {
        repeat(34) {
            finger.scroll(a, 0f, 128f, area)
            while (answers.isNotEmpty()) answer()
            time += 90
        }
    }

    @Test
    fun aLongSteadyScrollIsAFewDragsEachToTheEndOfTheArea() {
        scrollThreeSeconds()
        // 4352 px of wheel, and 1380 of them fit between the pointer and the edge.
        assertEquals(4, pieces.count { it.first })
        assertEquals(3, cancels)
        val travelled = travel().sumOf { (it.to.y - it.from.y).toDouble() }
        assertEquals(4352.0 + 4 * area.slop, travelled, 1.0)
        settle()
        assertEquals(4, cancels)
        assertTrue(!pressed && !finger.touching && pieces.none { it.last })
    }

    @Test
    fun aPauseAfterALongScrollEndsTheTouch() {
        repeat(5) {
            finger.scroll(a, 0f, 128f, area)
            while (answers.isNotEmpty()) answer()
            time += 90
        }
        assertEquals(0, cancels)
        assertTrue(finger.touching)
        assertEquals(REST_MS, timers.last().first)
        settle()
        assertEquals(1, cancels)
        assertTrue(!finger.touching)
    }

    @Test
    fun aDragThatHasNotGoneFarByTheLongPressGoesNoFurther() {
        // Every pace from a crawl to a flick: a press is moved on after the limit only if it was far away before it.
        for (notch in listOf(2f, 10f, 20f, 40f, 80f, 200f)) {
            repeat(60) {
                finger.scroll(a, 0f, notch, area)
                while (answers.isNotEmpty()) answer()
                time += 40
            }
            settle()
        }
        var down = 0
        var far = 0f
        pieces.forEachIndexed { i, piece ->
            if (piece.first) {
                down = i
                far = 0f
            }
            val gone = abs(piece.to.y - pieces[down].from.y)
            val step = !piece.first && abs(piece.to.y - piece.from.y) == 1f
            if (times[i] - times[down] < SCROLL_HOLD_MS) {
                far = maxOf(far, gone)
            } else if (!step) {
                assertTrue("piece $i", far >= 2 * area.margin)
            }
        }
        assertTrue(pieces.none { it.last })
    }

    @Test
    fun aPressAndAScrollWorkAfterACancel() {
        finger.scroll(a, 0f, 100f, area)
        settle()
        finger.pointer(Press.DOWN, b)
        finger.pointer(Press.UP, b)
        settle()
        assertTrue(pieces.last().last)
        finger.scroll(a, 0f, 100f, area)
        settle()
        assertEquals(2, cancels)
        assertEquals(3, pieces.count { it.first })
    }
}
