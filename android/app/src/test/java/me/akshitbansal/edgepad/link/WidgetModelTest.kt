package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.ActionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the home-screen widget shows, and what its buttons send. */
class WidgetModelTest {
    @Test
    fun notConnectedShowsNothing() {
        val model = WidgetModel.of(null)
        assertFalse(model.connected)
        assertNull(model.title)
        assertFalse(model.playing)
    }

    @Test
    fun connectedWithNoTitleIsNothingPlaying() {
        val model = WidgetModel.of(TileStatus("LOQ"))
        assertTrue(model.connected)
        assertNull(model.title)
        assertEquals("LOQ", model.laptop)
        assertEquals("", model.app)
    }

    @Test
    fun aTitleShowsWithItsAppAndPlayState() {
        val model = WidgetModel.of(TileStatus("LOQ", "Night Drive", "Spotify", playing = true))
        assertEquals(WidgetModel(true, "Night Drive", "LOQ", "Spotify", true), model)
    }

    @Test
    fun theButtonsSendTheMediaKeysLeftToRight() {
        assertEquals(
            listOf(
                ActionId.VOLUME_DOWN.frame(),
                ActionId.PREVIOUS_TRACK.frame(),
                ActionId.PLAY_PAUSE.frame(),
                ActionId.NEXT_TRACK.frame(),
                ActionId.VOLUME_UP.frame(),
            ),
            WidgetButton.entries.map { it.frame },
        )
    }

    @Test
    fun everyButtonHasItsOwnIntentAction() {
        val actions = WidgetButton.entries.map { it.intentAction }
        assertEquals(WidgetButton.entries.size, actions.toSet().size)
    }
}
