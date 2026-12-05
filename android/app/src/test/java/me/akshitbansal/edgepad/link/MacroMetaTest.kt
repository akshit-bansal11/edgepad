package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TEXT 44 MACRO_INFO, TEXT 45 MACRO_FOLDERS and TEXT 47 MEDIA_PLAYERS, as the brief's examples write them. */
class MacroMetaTest {
    @Test
    fun infoReadsAKindLetterAndAFolderPerSlot() {
        assertEquals(
            listOf(
                MacroInfo(MacroKind.OPEN, 0),
                MacroInfo(MacroKind.SHORTCUT, 2),
                MacroInfo(MacroKind.TEXT, 12),
            ),
            MacroMeta.info("a0/k2/t12"),
        )
    }

    @Test
    fun infoReadsACommand() {
        assertEquals(
            listOf(MacroInfo(MacroKind.COMMAND, 0), MacroInfo(MacroKind.COMMAND, 3)),
            MacroMeta.info("c0/c3"),
        )
    }

    @Test
    fun anUnknownKindIsOpenAndAFolderOutOfRangeIsNoneAndEachSlotKeepsItsPlace() {
        assertEquals(
            listOf(
                MacroInfo(MacroKind.OPEN, 3),
                MacroInfo(MacroKind.OPEN, 0),
                MacroInfo(MacroKind.TEXT, 0),
                MacroInfo(MacroKind.SHORTCUT, 1),
            ),
            MacroMeta.info("z3/a13/tx/k1"),
        )
    }

    @Test
    fun emptyInfoIsNoneAndNoMoreThanTheSlotsAreRead() {
        assertEquals(emptyList<MacroInfo>(), MacroMeta.info(""))
        assertEquals(LaptopState.MACRO_SLOTS, MacroMeta.info(List(20) { "a0" }.joinToString("/")).size)
    }

    @Test
    fun foldersAreLinesWithASceneMark() {
        assertEquals(
            listOf(MacroFolder("Work", false), MacroFolder("Chill", true), MacroFolder("Games", false)),
            MacroMeta.folders("fWork\nsChill\nfGames"),
        )
    }

    @Test
    fun noFoldersIsEmptyAndAThirteenthIsDropped() {
        assertEquals(emptyList<MacroFolder>(), MacroMeta.folders(""))
        assertEquals(MacroMeta.MAX_FOLDERS, MacroMeta.folders(List(13) { "f$it" }.joinToString("\n")).size)
    }

    @Test
    fun playersIsAnIndexAmongACount() {
        assertEquals(1 to 2, MacroMeta.players("1/2"))
        assertEquals(0 to 0, MacroMeta.players("0/0"))
        assertNull(MacroMeta.players("2/2"))
        assertNull(MacroMeta.players("-1/2"))
        assertNull(MacroMeta.players("1"))
        assertNull(MacroMeta.players("a/b"))
    }

    @Test
    fun theStateKeepsWhatTheLaptopSaid() {
        val state = LaptopState(clock = { 0L })
        assertTrue(state.take(Frame.Text(TextKind.MACRO_FOLDERS.id, "fWork\nsChill")))
        assertTrue(state.take(Frame.Text(TextKind.MACRO_INFO.id, "a1/k2")))
        assertTrue(state.take(Frame.Text(TextKind.MEDIA_PLAYERS.id, "1/3")))
        assertEquals(listOf(MacroFolder("Work", false), MacroFolder("Chill", true)), state.macroFolders)
        assertEquals(listOf(MacroInfo(MacroKind.OPEN, 1), MacroInfo(MacroKind.SHORTCUT, 2)), state.macroInfo)
        assertEquals(1, state.mediaIndex)
        assertEquals(3, state.mediaCount)
    }

    @Test
    fun aMalformedPlayerCountLeavesTheLastAndANewConnectionForgetsIt() {
        val state = LaptopState(clock = { 0L })
        state.take(Frame.Text(TextKind.MEDIA_PLAYERS.id, "0/2"))
        assertFalse(state.take(Frame.Text(TextKind.MEDIA_PLAYERS.id, "junk")))
        assertEquals(2, state.mediaCount)
        state.forgetFeatures()
        assertEquals(0, state.mediaCount)
    }
}
