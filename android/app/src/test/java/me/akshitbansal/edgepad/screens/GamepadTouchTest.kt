package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.gamepad.Binding
import me.akshitbansal.edgepad.gamepad.ControlKind
import me.akshitbansal.edgepad.gamepad.PadAxis
import me.akshitbansal.edgepad.gamepad.PadMouse
import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class GamepadTouchTest {
    private val sent = mutableListOf<Frame>()
    private val mouse = PadMouse(gain = 1.5f, slopPx = 8f) { sent += it }

    @Test
    fun aMouseButtonGoesDownAndUpOnce() {
        mouse.button(Binding.Side.LEFT, true)
        mouse.button(Binding.Side.LEFT, true)
        mouse.button(Binding.Side.LEFT, false)
        mouse.button(Binding.Side.LEFT, false)
        assertEquals(listOf<Frame>(Frame.PointerButton(0, true), Frame.PointerButton(0, false)), sent)
    }

    /** Pushes a look stick's thumb to [x], [y] of a travel of 100 with a dead zone of 8, as the screen does. */
    private fun push(
        x: Float,
        y: Float,
        pointer: Int = 0,
    ) {
        val distance = hypot(x, y)
        mouse.push(pointer, PadAxis.stick(x, distance, 100f, 8f), PadAxis.stick(y, distance, 100f, 8f))
    }

    private fun hold(frames: Int = 60) = repeat(frames) { mouse.tick(1_000_000_000L / 60) }

    private fun movedX() = sent.filterIsInstance<Frame.Move>().sumOf { it.dx }

    private fun movedY() = sent.filterIsInstance<Frame.Move>().sumOf { it.dy }

    @Test
    fun aLookStickHeldHalfWayKeepsTurning() {
        mouse.down(0, 0f, 0f, onStick = true)
        push(50f, 0f)
        hold()
        val expected = (50f - 8f) / 92f * 1000f * 1.5f
        assertEquals(expected, movedX().toFloat(), expected * 0.02f)
        assertEquals(0, movedY())
        hold()
        assertEquals(2 * expected, movedX().toFloat(), expected * 0.04f)
    }

    @Test
    fun aDiagonalPushTurnsTheWayTheThumbPoints() {
        mouse.down(0, 0f, 0f, onStick = true)
        push(-60f, 80f)
        hold()
        assertEquals(-900f, movedX().toFloat(), 18f)
        assertEquals(1200f, movedY().toFloat(), 24f)
    }

    @Test
    fun aThumbInsideTheDeadZoneTurnsNothing() {
        mouse.down(0, 0f, 0f, onStick = true)
        push(8f, 0f)
        assertFalse(mouse.turning)
        hold()
        assertEquals(emptyList<Frame>(), sent)
    }

    @Test
    fun liftingOrStoppingEndsTheTurnAtOnce() {
        mouse.down(0, 0f, 0f, onStick = true)
        push(100f, 0f)
        mouse.up(0)
        assertFalse(mouse.turning)
        mouse.down(0, 0f, 0f, onStick = true)
        push(100f, 0f)
        mouse.stop()
        // A finger still down after a stop moves nothing until it lands again.
        push(100f, 0f)
        assertFalse(mouse.turning)
        hold()
        assertEquals(emptyList<Frame>(), sent)
    }

    @Test
    fun aStalledFrameDoesNotJumpTheView() {
        mouse.down(0, 0f, 0f, onStick = true)
        push(100f, 0f)
        mouse.tick(2_000_000_000L)
        assertEquals(75f, movedX().toFloat(), 1f)
    }

    @Test
    fun aSlowTurnKeepsItsFractions() {
        mouse.down(0, 0f, 0f, onStick = true)
        push(9f, 0f)
        hold()
        // 16 pixels a second, well under one a frame.
        assertEquals(1f / 92f * 1500f, movedX().toFloat(), 1f)
    }

    @Test
    fun aFingerOnAButtonTurnsOnlyPastTheSlop() {
        mouse.down(0, 0f, 0f, onStick = false)
        mouse.move(0, 8f, 0f)
        mouse.move(0, 10f, 0f)
        assertEquals(emptyList<Frame>(), sent)
        mouse.move(0, 14f, 0f)
        assertEquals(listOf<Frame>(Frame.Move(6, 0)), sent)
    }

    @Test
    fun oneFingerTurnsAtATimeAndTheLookStickTakesOver() {
        mouse.down(0, 0f, 0f, onStick = false)
        mouse.move(0, 10f, 0f)
        mouse.move(0, 12f, 0f)
        mouse.down(1, 0f, 0f, onStick = true)
        push(100f, 0f, pointer = 1)
        mouse.move(0, 20f, 0f)
        mouse.tick(11_000_000L)
        assertEquals(listOf<Frame>(Frame.Move(3, 0), Frame.Move(16, 0)), sent)
        mouse.up(1)
        mouse.move(0, 22f, 0f)
        assertEquals(Frame.Move(3, 0), sent.last())
    }

    @Test
    fun aHeldDpadStickOrTriggerRefusesASecondFinger() {
        assertFalse(accepts(ControlKind.DPAD, true))
        assertFalse(accepts(ControlKind.STICK, true))
        assertFalse(accepts(ControlKind.SHOULDER, true, trigger = true))
    }

    @Test
    fun aHeldButtonOrBumperAcceptsIt() {
        assertTrue(accepts(ControlKind.BUTTON, true))
        assertTrue(accepts(ControlKind.SHOULDER, true))
    }

    @Test
    fun anythingNotHeldAccepts() {
        ControlKind.entries.forEach { assertTrue(accepts(it, false, trigger = true)) }
    }
}
