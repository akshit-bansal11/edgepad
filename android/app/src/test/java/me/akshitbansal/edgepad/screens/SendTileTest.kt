package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SendTileTest {
    @Test
    fun theOneSendTileTakesTheFirstPlace() {
        assertEquals(listOf("send", "keyboard"), DeckLayout.mergedSend(listOf("sendfolder", "keyboard", "send")))
        assertEquals(listOf("keyboard", "send"), DeckLayout.mergedSend(listOf("keyboard", "send", "sendfolder")))
        assertEquals(listOf("keyboard"), DeckLayout.mergedSend(listOf("keyboard")))
    }

    @Test
    fun aSavedLayoutShowsSendOnceWhereTheFirstStood() {
        val keys = listOf("keyboard", "send", "gamepad")
        val stored = listOf("gamepad", "sendfolder", "keyboard", "send")
        assertEquals(listOf(2, 1, 0), DeckLayout.order(DeckLayout.mergedSend(stored), keys))
    }

    @Test
    fun sendStaysHiddenOnlyWhereTheFileTileWas() {
        assertEquals(setOf("send"), DeckLayout.mergedSendHidden(setOf("send", "sendfolder")))
        assertEquals(emptySet<String>(), DeckLayout.mergedSendHidden(setOf("sendfolder")))
    }
}
