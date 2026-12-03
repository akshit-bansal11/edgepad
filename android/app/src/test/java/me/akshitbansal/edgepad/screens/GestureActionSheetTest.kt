package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.surface.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureActionSheetTest {
    private val actions = listOf(GestureAction.MUTE, GestureAction.MIC_MUTE, GestureAction.LOCK)
    private val names =
        mapOf(
            GestureAction.MUTE to "Mute",
            GestureAction.MIC_MUTE to "Mute microphone",
            GestureAction.LOCK to "Lock screen",
        )

    @Test
    fun aBlankQueryKeepsEverything() {
        assertEquals(actions, matchingActions(actions, names, ""))
        assertEquals(actions, matchingActions(actions, names, "  "))
    }

    @Test
    fun matchesAnywhereInTheNameIgnoringCase() {
        assertEquals(listOf(GestureAction.MUTE, GestureAction.MIC_MUTE), matchingActions(actions, names, "MUTE"))
        assertEquals(listOf(GestureAction.LOCK), matchingActions(actions, names, " screen "))
    }

    @Test
    fun noMatchIsEmpty() {
        assertEquals(emptyList<GestureAction>(), matchingActions(actions, names, "zzz"))
    }
}
