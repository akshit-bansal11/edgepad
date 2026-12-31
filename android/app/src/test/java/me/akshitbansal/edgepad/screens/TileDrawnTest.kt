package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.protocol.Feature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TileDrawnTest {
    @Test
    fun theDeveloperTileNeedsDeveloperMode() {
        assertFalse(tileDrawn(ControlsPopup.Target.DEVELOPER, false))
        assertTrue(tileDrawn(ControlsPopup.Target.DEVELOPER, true))
    }

    @Test
    fun actAsDisplayIsDrawnOnlyWhenItIsOffered() {
        assertFalse(tileDrawn(ControlsPopup.Target.SECOND_SCREEN, false))
        assertTrue(tileDrawn(ControlsPopup.Target.SECOND_SCREEN, false, secondScreen = true))
    }

    @Test
    fun actAsDisplayIsNeverOfferedWithoutTheFeature() {
        assertFalse(secondScreenOffered(emptySet(), bluetooth = false, away = false))
        assertFalse(secondScreenOffered(setOf(Feature.SCREEN), bluetooth = false, away = false))
    }

    @Test
    fun actAsDisplayNeedsWifiOrUsb() {
        val named = setOf(Feature.DISPLAY)
        assertTrue(secondScreenOffered(named, bluetooth = false, away = false))
        assertFalse(secondScreenOffered(named, bluetooth = true, away = false))
    }

    @Test
    fun everyOtherTileIsDrawnEitherWay() {
        val conditional = setOf(ControlsPopup.Target.DEVELOPER, ControlsPopup.Target.SECOND_SCREEN)
        for (target in ControlsPopup.Target.entries.filter { it !in conditional }) {
            assertTrue(tileDrawn(target, false))
        }
    }

    @Test
    fun theScreenTilesStandInTheirOrder() {
        val names = ControlsPopup.Target.entries.map { it.name }
        val at = names.indexOf("MIRROR")
        assertEquals(listOf("MIRROR", "CAMERA", "SECOND_SCREEN"), names.subList(at, at + 3))
    }
}
