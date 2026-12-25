package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTouchTest {
    private val sent = mutableListOf<Frame>()
    private val touch =
        ScreenTouch(slopPx = 10f, longPressMs = 500, scrollUnitsPerPx = 2f, send = { sent += it }).also {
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

    @Test
    fun aTapClicksWhereItLanded() {
        touch.down(1, 100f, 200f, 0)
        touch.up(1, 102f, 201f)
        assertEquals(listOf(at(100f, 200f), down, up), sent)
    }

    @Test
    fun aDragPressesOnlyPastTheSlop() {
        touch.down(1, 100f, 100f, 0)
        touch.move(1, 105f, 100f)
        assertEquals(emptyList<Frame>(), sent)
        touch.move(1, 150f, 100f)
        // Pressed where the finger landed, and nothing moves it along in the same breath.
        assertEquals(listOf(at(100f, 100f), down), sent)
        touch.move(1, 155f, 100f)
        touch.up(1, 160f, 100f)
        assertEquals(listOf(at(100f, 100f), down, at(155f, 100f), at(160f, 100f), up), sent)
    }

    @Test
    fun aStillFingerRightClicksOnce() {
        touch.down(1, 100f, 100f, 1_000)
        touch.tick(1_499)
        assertEquals(emptyList<Frame>(), sent)
        touch.tick(1_500)
        touch.up(1, 100f, 100f)
        assertEquals(listOf(at(100f, 100f), Frame.PointerButton(1, true), Frame.PointerButton(1, false)), sent)
    }

    @Test
    fun twoFingersScrollAndNeverClick() {
        touch.down(1, 100f, 100f, 0)
        touch.down(2, 200f, 100f, 1)
        touch.move(1, 100f, 140f)
        touch.move(2, 200f, 140f)
        touch.up(1, 100f, 140f)
        touch.up(2, 200f, 140f)
        assertEquals(listOf(at(150f, 100f), Frame.Scroll(0, 40), Frame.Scroll(0, 40)), sent)
    }

    @Test
    fun theBarsDoNothingAndADragMayLeaveThePicture() {
        touch.box = Letterbox.fit(1000f, 1000f, 1000, 500)
        touch.down(1, 100f, 100f, 0)
        touch.tick(600)
        touch.up(1, 100f, 100f)
        assertEquals(emptyList<Frame>(), sent)
        touch.down(1, 100f, 300f, 700)
        touch.move(1, 100f, 900f)
        touch.up(1, 100f, 900f)
        assertEquals(listOf(at(100f, 300f), down, at(100f, 900f), up), sent)
    }

    @Test
    fun aSecondFingerOnABarStillScrolls() {
        touch.box = Letterbox.fit(1000f, 1000f, 1000, 500)
        touch.down(1, 100f, 300f, 0)
        touch.down(2, 200f, 100f, 1)
        touch.move(1, 100f, 340f)
        assertEquals(listOf(at(150f, 200f), Frame.Scroll(0, 40)), sent)
    }

    @Test
    fun cancelLetsAHeldButtonGo() {
        touch.down(1, 100f, 100f, 0)
        touch.move(1, 200f, 100f)
        touch.down(2, 300f, 300f, 1)
        sent.clear()
        touch.cancel()
        touch.cancel()
        assertEquals(listOf<Frame>(up), sent)
    }
}
