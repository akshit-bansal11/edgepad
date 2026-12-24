package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.gamepad.ControlKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadTouchTest {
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
