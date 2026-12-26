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
    fun findsNothingForNoMatchOrABlankQuery() {
        assertEquals(emptyList<String>(), find("zebra"))
        assertEquals(emptyList<String>(), find("   "))
    }
}
