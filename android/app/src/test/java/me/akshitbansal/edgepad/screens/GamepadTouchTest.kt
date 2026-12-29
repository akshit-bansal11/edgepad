package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.gamepad.Binding
import me.akshitbansal.edgepad.gamepad.ControlKind
import me.akshitbansal.edgepad.gamepad.PadMouse
import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test
    fun aLookFingerMovesByItsTravelAndCarriesTheFraction() {
        mouse.down(0, 100f, 100f, onStick = true)
        assertEquals(emptyList<Frame>(), sent)
        mouse.move(0, 101f, 100f)
        mouse.move(0, 102f, 98f)
        assertEquals(listOf<Frame>(Frame.Move(1, 0), Frame.Move(2, -3)), sent)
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
        mouse.move(1, 4f, 0f)
        mouse.move(0, 20f, 0f)
        assertEquals(listOf<Frame>(Frame.Move(3, 0), Frame.Move(6, 0)), sent)
    }

    @Test
    fun aLiftedFingerMovesNothing() {
        mouse.down(0, 0f, 0f, onStick = true)
        mouse.up(0)
        mouse.move(0, 20f, 0f)
        assertEquals(emptyList<Frame>(), sent)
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
