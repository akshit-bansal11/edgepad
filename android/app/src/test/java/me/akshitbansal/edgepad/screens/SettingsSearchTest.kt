package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSearchTest {
    private fun entry(
        name: String,
        place: String,
    ) = SettingsSearch.Entry(name, name, place)

    private val entries =
        listOf(
            entry("Function keys", "Keyboard Screens and tools"),
            entry("Keyboard text size", "Keyboard Screens and tools"),
            entry("Thème", "Apparence"),
            entry("سرعة المؤشّر", "لوحة اللمس"),
            entry("指针速度", "触控板"),
        )

    private fun find(query: String) = SettingsSearch.find(query, entries)

    @Test
    fun findsFromTheFirstLettersWithoutCaseOrAccents() {
        assertEquals(listOf("Thème"), find("THEM"))
    }

    @Test
    fun findsByPageAndGroupWithNamesFirst() {
        assertEquals(listOf("Keyboard text size", "Function keys"), find("keyboard"))
        assertEquals(listOf("Function keys"), find("tools function"))
    }

    @Test
    fun findsArabicWithoutItsVowelMarksAndChinese() {
        assertEquals(listOf("سرعة المؤشّر"), find("المؤشر"))
        assertEquals(listOf("指针速度"), find("速度"))
        assertEquals(listOf("指针速度"), find("触控"))
    }

    @Test
    fun forgivesADroppedDoubledSwappedOrWrongLetter() {
        for (typed in listOf("fnction", "funnction", "fucntion", "funxtion")) {
            assertEquals(typed, listOf("Function keys"), find(typed))
        }
        assertEquals(listOf("Function keys"), find("fumct"))
        assertEquals(listOf("Keyboard text size", "Function keys"), find("kyeboard"))
        assertEquals(listOf("Thème"), find("thamé"))
    }

    @Test
    fun shortWordsMustBeExactAndExactResultsStandAlone() {
        assertEquals(emptyList<String>(), find("kez"))
        assertEquals(listOf("Function keys"), find("keys"))
    }

    @Test
    fun forgivesArabicAndKeepsJapaneseShortWordsExact() {
        assertEquals(listOf("سرعة المؤشّر"), find("المؤشز"))
        assertEquals(emptyList<String>(), find("指計"))
        val speed = listOf(entry("ポインターの速度", "トラックパッド"))
        assertEquals(listOf("ポインターの速度"), SettingsSearch.find("ポインタの", speed))
    }

    @Test
    fun seekFindsWhatTheAppCallsScrub() {
        val dial = listOf(entry("Media scrub", "Dials"))
        assertEquals(listOf("Media scrub"), SettingsSearch.find("seek", dial))
    }

    @Test
    fun findsNothingForNoMatchOrABlankQuery() {
        assertEquals(emptyList<String>(), find("zebra"))
        assertEquals(emptyList<String>(), find("   "))
    }

    @Test
    fun scopedSearchesOnlyThisPageUntilSwitchedToAll() {
        val pages =
            mapOf(
                "Function keys" to SettingPage.KEYBOARD,
                "Pointer speed" to SettingPage.TRACKPAD,
                "Scroll speed" to SettingPage.TRACKPAD,
            )
        val scopedEntries =
            listOf(
                entry("Function keys", "Keyboard"),
                entry("Pointer speed", "Trackpad"),
                entry("Scroll speed", "Trackpad"),
            )
        val onKeyboard = SettingsSearch.scoped(scopedEntries, SettingPage.KEYBOARD, all = false) { pages[it] }
        assertEquals(emptyList<String>(), SettingsSearch.find("speed", onKeyboard))
        assertEquals(listOf("Function keys"), SettingsSearch.find("fnction", onKeyboard))

        val everywhere = SettingsSearch.scoped(scopedEntries, SettingPage.KEYBOARD, all = true) { pages[it] }
        assertEquals(listOf("Pointer speed", "Scroll speed"), SettingsSearch.find("speed", everywhere))
        assertEquals(2, SettingsSearch.find("speed", everywhere).size)

        val main = SettingsSearch.scoped(scopedEntries, null, all = false) { pages[it] }
        assertEquals(listOf("Pointer speed", "Scroll speed"), SettingsSearch.find("speed", main))
    }

    @Test
    fun scopedForgivesTypingMistakesInBothScopesAndCountsZeroWhenAbsent() {
        val pages =
            mapOf(
                "Function keys" to SettingPage.KEYBOARD,
                "Pointer speed" to SettingPage.TRACKPAD,
            )
        val scopedEntries =
            listOf(
                entry("Function keys", "Keyboard"),
                entry("Pointer speed", "Trackpad"),
            )
        val onKeyboard = SettingsSearch.scoped(scopedEntries, SettingPage.KEYBOARD, all = false) { pages[it] }
        val everywhere = SettingsSearch.scoped(scopedEntries, SettingPage.KEYBOARD, all = true) { pages[it] }
        assertEquals(listOf("Function keys"), SettingsSearch.find("funxtion", onKeyboard))
        assertEquals(emptyList<String>(), SettingsSearch.find("pionter", onKeyboard))
        assertEquals(listOf("Pointer speed"), SettingsSearch.find("pionter", everywhere))
        assertEquals(0, SettingsSearch.find("zebra", everywhere).size)
    }
}
