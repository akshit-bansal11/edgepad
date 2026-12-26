package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
    private val finger =
        Finger(cancel = { cancels++ }, open = { open }) { from, to, _, first, last ->
            pieces.add(Piece(from, to, first, last))
            true
        }
    private val area = Area(1000, 2000, margin = 100f, slop = 20f)
    private val a = Dot(500f, 500f)
    private val b = Dot(510f, 500f)
    private val c = Dot(520f, 500f)

    // Lets every piece sent finish, and those that follow from it.
    private fun settle() {
        var finished = 0
        while (finished < pieces.size) {
            finished++
            finger.done()
            assertTrue("never comes to rest", pieces.size < 100)
        }
    }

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
    fun scrollingJoinsKeepsTheDistanceAndRestsBeforeLifting() {
        finger.scroll(a, 0f, 100f, area)
        finger.scroll(a, 0f, 50f, area)
        finger.scroll(a, 0f, 50f, area)
        settle()
        // The first stretch is what Android takes to see a drag.
        assertEquals(Dot(500f, 720f), pieces.last().to)
        assertEquals(1, pieces.count { it.first })
        val rest = pieces[pieces.size - 2]
        assertEquals(rest.from, rest.to)
        assertTrue(pieces.last().last)
    }

    @Test
    fun aScrollLongerThanTheScreenIsSeveralDrags() {
        finger.scroll(Dot(500f, 1900f), 0f, 3000f, area)
        settle()
        val travelled = pieces.sumOf { (it.to.y - it.from.y).toDouble() }
        val drags = pieces.count { it.first }
        assertTrue(drags > 1)
        assertEquals(3000.0 + drags * area.slop, travelled, 1.0)
        assertTrue(pieces.all { it.to.y in 100f..1900f })
    }

    @Test
    fun aClickDuringAScrollLiftsFirst() {
        finger.scroll(a, 0f, 100f, area)
        finger.pointer(Press.DOWN, b)
        settle()
        assertEquals(listOf(true, false, true), pieces.map { it.first })
        assertTrue(pieces[1].last)
    }
}
