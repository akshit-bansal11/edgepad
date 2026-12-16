package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val UPRIGHT = ControlSurface.TOP_BUTTON_OFFSET_PORTRAIT_DP
private const val SIDEWAYS = ControlSurface.TOP_BUTTON_OFFSET_LANDSCAPE_DP

class BatteryStripTest {
    /** The buttons' half of the keep-out, before the margin, as [ControlSurface.onSizeChanged] works it out. */
    private fun rowHalf(step: Float) = 1.5f * step + Space.TOUCH / 2

    /** The row reaches 1.5 steps either side of the centre. */
    private fun room(step: Float) = BatteryStrip.roomDp(1.5f * step)

    @Test
    fun theStripFitsTheButtonsKeepOutUpright() {
        assertTrue(room(UPRIGHT) / 2 <= rowHalf(UPRIGHT))
    }

    @Test
    fun theStripFitsTheButtonsKeepOutSideways() {
        assertTrue(room(SIDEWAYS) / 2 <= rowHalf(SIDEWAYS))
    }

    @Test
    fun theUprightRoomIsTheRowsWidth() {
        assertEquals(BatteryStrip.MIN_ROOM_DP, room(UPRIGHT), 0f)
    }

    @Test
    fun theShapesStayAboveTheButtonsAndTheTapRectMeetsTheTouchTarget() {
        val shapesBottom = BatteryStrip.CENTRE_DP + BatteryStrip.HEIGHT_DP / 2
        assertTrue(shapesBottom <= ControlSurface.TOP_DP - Space.TOUCH / 2)
        assertTrue(BatteryStrip.CENTRE_DP - BatteryStrip.HEIGHT_DP / 2 >= BatteryStrip.HIT_TOP_DP)
        assertTrue(BatteryStrip.HIT_BOTTOM_DP - BatteryStrip.HIT_TOP_DP >= Space.TOUCH)
    }

    @Test
    fun theShapesFitInsideTheStripsHeight() {
        assertTrue(BatteryShape.ICON_DP <= BatteryStrip.HEIGHT_DP)
        assertTrue(BatteryShape.BODY_H_DP <= BatteryStrip.HEIGHT_DP)
    }

    private val room = BatteryStrip.MIN_ROOM_DP
    private val floor = 9f / 13f

    /** The needed text scale of two charging devices and a "+N" chip, as the strip measures them. */
    private fun needed(
        icons: Boolean,
        bolts: Boolean,
        text: Float,
    ): Float {
        val chip = BatteryShape.fixedWidth(device = true, icon = icons, charging = bolts)
        val fixed = 2 * chip + 2 * BatteryShape.SPACING_DP
        return BatteryShape.neededScale(fixed, text, room)
    }

    @Test
    fun theBoltsGoBeforeTheIcons() {
        // Two charging devices with 60 dp of text in 192 dp: too wide with both, fits above the floor with icons only.
        assertTrue(StripFit.dropsIcons(needed(icons = true, bolts = true, text = 60f), floor))
        assertFalse(StripFit.dropsIcons(needed(icons = true, bolts = false, text = 60f), floor))
    }

    @Test
    fun theWidestCaseDropsBoltsThenIconsThenShrinksTheTextInsteadOfOverflowing() {
        // Two charging devices at 100% (36 dp of text each) and a +99 (24 dp).
        val text = 2 * 36f + 24f
        assertTrue(StripFit.dropsIcons(needed(icons = true, bolts = true, text = text), floor))
        assertTrue(StripFit.dropsIcons(needed(icons = true, bolts = false, text = text), floor))
        assertFalse(StripFit.dropsIcons(needed(icons = false, bolts = false, text = text), floor))
    }
}
