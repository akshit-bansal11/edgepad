package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTouchTest {
    private data class Pinch(
        val factor: Float,
        val focusX: Float,
        val focusY: Float,
        val dx: Float,
        val dy: Float,
    )

    private val sent = mutableListOf<Frame>()
    private val pinches = mutableListOf<Pinch>()
    private var isZoomed = false
    private var ticks = 0
    private val touch =
        ScreenTouch(
            slopPx = 10f,
            longPressMs = 500,
            tapAgainMs = 300,
            tapAgainPx = 50f,
            scrollUnitsPerPx = 2f,
            send = { sent += it },
            onHeld = { ticks++ },
            zoomed = { isZoomed },
            onPinch = { factor, focusX, focusY, dx, dy -> pinches += Pinch(factor, focusX, focusY, dx, dy) },
        ).also {
            it.box = Letterbox.fit(1000f, 1000f, 1000, 1000)
        }
    private val down = Frame.PointerButton(0, true)
    private val up = Frame.PointerButton(0, false)

    private fun at(
        x: Float,
        y: Float,
    ): Frame {
        val (wx, wy) = checkNotNull(touch.box).toWire(x, y)
        return Frame.PointAt(wx, wy)
    }

    private val rightClick = listOf<Frame>(Frame.PointerButton(1, true), Frame.PointerButton(1, false))

    private fun tap(
        x: Float,
        t: Long,
    ) {
        touch.down(1, x, 100f, t)
        touch.up(1, x, 100f, t + 50)
    }

    @Test
    fun aTapClicksWhereItLanded() {
        touch.down(1, 100f, 200f, 0)
        touch.up(1, 102f, 201f, 50)
        assertEquals(listOf(at(100f, 200f), down, up), sent)
    }

    @Test
    fun aMovingFingerOnlyMovesThePointer() {
        touch.down(1, 100f, 100f, 0)
        touch.move(1, 105f, 100f)
        assertEquals(emptyList<Frame>(), sent)
        touch.move(1, 150f, 100f)
        touch.tick(600)
        touch.up(1, 160f, 100f, 700)
        assertEquals(listOf(at(150f, 100f), at(160f, 100f)), sent)
        assertEquals(0, ticks)
    }

    @Test
    fun twoQuickTapsDoubleClickOnTheFirstSpot() {
        tap(100f, 0)
        tap(130f, 200)
        assertEquals(listOf(at(100f, 100f), down, up, at(100f, 100f), down, up), sent)
    }

    @Test
    fun tapsFarApartInTimeOrPlaceAreTwoClicks() {
        tap(100f, 0)
        tap(100f, 1_000)
        tap(400f, 1_100)
        assertEquals(listOf(at(100f, 100f), down, up, at(100f, 100f), down, up, at(400f, 100f), down, up), sent)
    }

    @Test
    fun holdingThenLiftingRightClicksWithOneTick() {
        touch.down(1, 100f, 100f, 1_000)
        touch.tick(1_499)
        assertEquals(0, ticks)
        touch.tick(1_500)
        assertEquals(emptyList<Frame>(), sent)
        assertEquals(1, ticks)
        touch.up(1, 100f, 100f, 1_600)
        assertEquals(listOf(at(100f, 100f)) + rightClick, sent)
    }

    @Test
    fun holdingThenMovingDragsFromWhereItLanded() {
        touch.down(1, 100f, 100f, 0)
        touch.tick(500)
        touch.move(1, 150f, 100f)
        assertEquals(listOf(at(100f, 100f), down), sent)
        touch.move(1, 155f, 100f)
        touch.up(1, 160f, 100f, 900)
        assertEquals(listOf(at(100f, 100f), down, at(155f, 100f), at(160f, 100f), up), sent)
    }

    @Test
    fun aTapThenATouchThatMovesDrags() {
        tap(100f, 0)
        sent.clear()
        touch.down(1, 100f, 100f, 200)
        touch.move(1, 200f, 100f)
        touch.up(1, 200f, 100f, 400)
        assertEquals(listOf(at(100f, 100f), down, at(200f, 100f), up), sent)
    }

    @Test
    fun aGestureInBetweenEndsTheTap() {
        tap(100f, 0)
        touch.down(1, 100f, 100f, 100)
        touch.tick(600)
        touch.up(1, 100f, 100f, 150)
        sent.clear()
        touch.down(1, 100f, 100f, 200)
        touch.move(1, 100f, 200f)
        assertEquals(listOf(at(100f, 200f)), sent)
    }

    @Test
    fun aSecondFingerAfterMovingOrHoldingScrollsWithNoButton() {
        touch.down(1, 100f, 100f, 0)
        touch.move(1, 100f, 150f)
        touch.down(2, 200f, 150f, 10)
        touch.move(1, 100f, 190f)
        touch.up(1, 100f, 190f, 20)
        touch.up(2, 200f, 150f, 20)
        touch.cancel()
        touch.down(1, 100f, 100f, 1_000)
        touch.tick(1_500)
        touch.down(2, 200f, 100f, 1_600)
        touch.up(1, 100f, 100f, 1_700)
        touch.up(2, 200f, 100f, 1_700)
        assertEquals(0, sent.count { it is Frame.PointerButton })
        assertEquals(1, sent.count { it is Frame.Scroll })
    }

    @Test
    fun aSecondFingerDuringADragLeavesNoButtonDown() {
        touch.down(1, 100f, 100f, 0)
        touch.tick(500)
        touch.move(1, 200f, 100f)
        touch.down(2, 300f, 300f, 600)
        touch.up(2, 300f, 300f, 700)
        touch.up(1, 200f, 100f, 800)
        assertEquals(listOf(down, up), sent.filterIsInstance<Frame.PointerButton>())
    }

    @Test
    fun twoFingersScrollAndNeverClick() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 1)
        touch.move(1, 100f, 140f)
        touch.move(2, 200f, 140f)
        touch.up(1, 100f, 140f, 700)
        touch.up(2, 200f, 140f, 700)
        assertEquals(listOf(at(150f, 100f), Frame.Scroll(0, 40), Frame.Scroll(0, 40)), sent)
    }

    @Test
    fun theBarsDoNothingAndAFingerMayLeaveThePicture() {
        touch.box = Letterbox.fit(1000f, 1000f, 1000, 500)
        touch.down(1, 100f, 100f, 0)
        touch.tick(600)
        touch.up(1, 100f, 100f, 700)
        assertEquals(emptyList<Frame>(), sent)
        touch.down(1, 100f, 300f, 700)
        touch.move(1, 100f, 900f)
        touch.up(1, 100f, 900f, 700)
        assertEquals(listOf(at(100f, 900f), at(100f, 900f)), sent)
    }

    @Test
    fun aSecondFingerOnABarStillScrolls() {
        touch.box = Letterbox.fit(1000f, 1000f, 1000, 500)
        touch.down(1, 100f, 300f, 0)
        touch.down(2, 200f, 100f, 1)
        touch.move(1, 100f, 320f, last = false)
        touch.move(2, 200f, 120f, last = true)
        assertEquals(listOf(at(150f, 200f), Frame.Scroll(0, 40)), sent)
    }

    @Test
    fun cancelLetsAHeldButtonGo() {
        touch.down(1, 100f, 100f, 0)
        touch.tick(500)
        touch.move(1, 200f, 100f)
        touch.down(2, 300f, 300f, 1)
        sent.clear()
        touch.cancel()
        touch.cancel()
        assertEquals(listOf<Frame>(up), sent)
    }

    /** Two fingers 100 apart, down 20 a step every 10 ms, then lifted [rest] ms after the last step. */
    private fun flick(rest: Long = 0) {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 0)
        for (step in 1..5) {
            touch.move(1, 100f, 100f + step * 20, step * 10L)
            touch.move(2, 200f, 100f + step * 20, step * 10L)
        }
        touch.up(1, 100f, 200f, 50 + rest)
        touch.up(2, 200f, 200f, 50 + rest)
    }

    private fun turned(): Int = sent.filterIsInstance<Frame.Scroll>().sumOf { it.dy }

    @Test
    fun aLiftedScrollRunsOutAndThenDoesNothing() {
        flick()
        val byHand = turned()
        assertEquals(200, byHand)
        var t = 50L
        // Room for the whole unit a carried remainder adds.
        var last = 1_000
        while (touch.coasting) {
            t += 16
            val before = turned()
            touch.coast(t)
            val step = turned() - before
            assertTrue("each step is no longer than the one before", step <= last + 1)
            last = step
            assertTrue("it ends", t < 5_000)
        }
        assertTrue(turned() > byHand)
        val frames = sent.size
        assertFalse(touch.coast(t + 16))
        assertEquals(frames, sent.size)
    }

    @Test
    fun aFingerThatRestedLeavesNoFling() {
        flick(rest = 200)
        assertFalse(touch.coasting)
    }

    @Test
    fun aTouchStopsTheFlingAndDoesNotClick() {
        flick()
        touch.cancel()
        assertFalse(touch.coasting)
        sent.clear()
        touch.down(1, 100f, 100f, 100)
        touch.up(1, 100f, 100f, 150)
        assertEquals(emptyList<Frame>(), sent)
    }

    @Test
    fun smallMovementsAddUpInsteadOfBeingLost() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 0)
        for (step in 0..100) {
            val y = 120f + step * 0.3f
            touch.move(1, 100f, y)
            touch.move(2, 200f, y)
        }
        assertEquals(100f, turned().toFloat(), 2f)
    }

    @Test
    fun aPinchZoomsAndSendsNothing() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 0)
        touch.move(1, 80f, 100f, last = false)
        touch.move(2, 220f, 100f, last = true)
        touch.move(1, 10f, 100f, last = false)
        touch.move(2, 290f, 100f, last = true)
        assertEquals(emptyList<Frame>(), sent)
        assertEquals(listOf(Pinch(1.4f, 150f, 100f, 0f, 0f), Pinch(2f, 150f, 100f, 0f, 0f)), pinches)
    }

    @Test
    fun aFastTwoFingerScrollReportedOneByOneStillScrolls() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 0)
        touch.move(1, 200f, 100f, last = false)
        assertEquals(emptyList<Frame>(), sent)
        assertEquals(emptyList<Pinch>(), pinches)
        touch.move(2, 300f, 100f, last = true)
        assertEquals(emptyList<Pinch>(), pinches)
        assertEquals(listOf(at(150f, 100f), Frame.Scroll(-200, 0)), sent)
    }

    @Test
    fun anUntrackedLastFingerLetsTheTwoFollowedOnesAct() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 0)
        touch.move(1, 100f, 140f, last = false)
        touch.move(2, 200f, 140f, last = false)
        assertEquals(emptyList<Frame>(), sent)
        touch.move(3, 500f, 500f, last = true)
        assertEquals(listOf(at(150f, 100f), Frame.Scroll(0, 80)), sent)
    }

    @Test
    fun twoFingersMoveThePictureWhenZoomed() {
        isZoomed = true
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 0)
        touch.move(1, 130f, 140f, last = false)
        touch.move(2, 230f, 140f, last = true)
        assertEquals(emptyList<Frame>(), sent)
        assertEquals(listOf(Pinch(1f, 180f, 140f, 30f, 40f)), pinches)
    }

    @Test
    fun liftingAfterAPinchStartsNoScrollAndSpendsTheGesture() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 0)
        for (step in 1..5) {
            val spread = step * 10f
            touch.move(1, 100f - spread, 100f, step * 10L, last = false)
            touch.move(2, 200f + spread, 100f, step * 10L, last = true)
        }
        val count = pinches.size
        touch.up(1, 50f, 100f, 50)
        touch.move(2, 280f, 100f, 60)
        touch.up(2, 280f, 100f, 70)
        assertFalse(touch.coasting)
        assertEquals(emptyList<Frame>(), sent)
        assertEquals(count, pinches.size)
    }

    @Test
    fun aPinchFromZeroSpanUsesFactorOneFirst() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 100f, 100f, 0)
        touch.move(1, 80f, 100f, last = false)
        touch.move(2, 120f, 100f, last = true)
        touch.move(1, 60f, 100f, last = false)
        touch.move(2, 140f, 100f, last = true)
        assertEquals(listOf(Pinch(1f, 100f, 100f, 0f, 0f), Pinch(2f, 100f, 100f, 0f, 0f)), pinches)
    }
}
