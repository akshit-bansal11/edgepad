package me.akshitbansal.edgepad.gamepad

import me.akshitbansal.edgepad.protocol.PadButton
import me.akshitbansal.edgepad.surface.OverlayRules
import org.junit.Assert.assertEquals
import org.junit.Test

private const val CLOSE = 0.01f

class ControlSizesTest {
    private val button = Control("a", ControlKind.BUTTON, "A", 0.5f, 0.5f, 64f, Binding.Button(PadButton.A))

    @Test
    fun theMiddleIsTheControlsOwnSizeAndTheEndsAreHeld() {
        assertEquals(OverlayRules.SIZE_STEPS / 2, ControlSizes.step(button))
        assertEquals(64f, ControlSizes.at(button, OverlayRules.SIZE_STEPS / 2, 400f), CLOSE)
        assertEquals(48f, ControlSizes.at(button, 0, 400f), CLOSE)
        assertEquals(256f, ControlSizes.at(button, OverlayRules.SIZE_STEPS, 400f), CLOSE)
        assertEquals(200f, ControlSizes.at(button, OverlayRules.SIZE_STEPS, 200f), CLOSE)
    }
}
