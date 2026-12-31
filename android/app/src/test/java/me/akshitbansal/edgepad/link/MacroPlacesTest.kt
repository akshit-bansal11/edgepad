package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.screens.DeckLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroPlacesTest {
    private val folders =
        listOf(MacroFolder("Work", false), MacroFolder("Code", true), MacroFolder("Games", false))

    @Test
    fun scenesComeFirstThenPlainFolders() {
        assertEquals(listOf(2, 1, 3), MacroPlaces.groups(folders))
    }

    @Test
    fun homeShowsTheGroupsThenTheMacrosInNeitherPlainFolder() {
        val folder = MacroPlaces.folder("", 0)
        assertEquals(MacroPages.HOME, folder)
        assertEquals(listOf(2, 1, 3), MacroPlaces.shown(folder, folders))
        assertEquals(0..11, MacroPlaces.macros(0..14, 3))
        assertEquals(12..26, MacroPlaces.macros(15..29, 3))
    }

    @Test
    fun aSearchShowsMacrosOnlyFromEveryFolder() {
        val folder = MacroPlaces.folder("ma", 2)
        assertEquals(0, folder)
        assertEquals(emptyList<Int>(), MacroPlaces.shown(folder, folders))
    }

    @Test
    fun anOpenFolderShowsItsMacrosOnly() {
        val folder = MacroPlaces.folder("", 3)
        assertEquals(3, folder)
        assertEquals(emptyList<Int>(), MacroPlaces.shown(folder, folders))
    }

    @Test
    fun pagesCountTheGroupsAndTheMacros() {
        assertEquals(2, DeckLayout.pages(MacroPlaces.count(3, 13), 15).size)
        assertEquals(1, DeckLayout.pages(MacroPlaces.count(3, 12), 15).size)
    }

    @Test
    fun noMacrosLeavesTheGroups() {
        assertEquals(3, MacroPlaces.count(3, 0))
        assertEquals(3, MacroPlaces.count(3, -1))
        assertEquals(0, MacroPlaces.count(0, -1))
        assertEquals(0..0, MacroPlaces.macros(0..2, 3))
    }

    @Test
    fun onePageHasNoDots() {
        assertFalse(DeckLayout.hasDots(0))
        assertFalse(DeckLayout.hasDots(1))
        assertTrue(DeckLayout.hasDots(2))
    }
}
