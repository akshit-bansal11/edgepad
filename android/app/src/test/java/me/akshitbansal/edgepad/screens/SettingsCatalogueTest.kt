package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.Overlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsCatalogueTest {
    private val all = SettingsCatalogue.all()

    @Test
    fun everySettingIsInExactlyOnePlace() {
        assertEquals(all.size, all.map { Triple(it.key, it.dial, it.overlay) }.toSet().size)
        assertEquals(SettingKey.entries.toSet(), all.map { it.key }.toSet())
        assertEquals(DialKind.entries.size, all.count { it.dial != null })
        assertEquals(Overlay.entries.size, all.count { it.overlay != null })
    }

    @Test
    fun everyPageHoldsSomethingAndSitsInItsPagesGroup() {
        SettingPage.entries.forEach { page -> assertTrue(page.name, SettingsCatalogue.on(page).isNotEmpty()) }
        all.forEach { def -> def.page?.let { assertEquals(def.key.name, it.group, def.group) } }
    }

    @Test
    fun overlaysIsARowOfSettingsUnderLookAndFeel() {
        val row = SettingsCatalogue.of(SettingKey.WIDGETS)
        assertEquals(null, row.page)
        assertEquals(SettingGroup.LOOK, row.group)
    }

    @Test
    fun everyNameIsInEveryLanguage() {
        val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        val ids =
            all.map { it.label } + all.flatMap { it.key.also } + SettingPage.entries.map { it.title } +
                SettingGroup.entries.map { it.label }
        val needed = ids.map { names.getValue(it) }.toSet()
        val folders =
            File("src/main/res")
                .listFiles { f -> f.isDirectory && f.name.startsWith("values") }
                .orEmpty()
                .filterNot { it.name.matches(Regex("values-(night|v\\d+|night-v\\d+|(.+-)?sw600dp)")) }
        assertEquals(LANGUAGES, folders.size)
        folders.forEach { folder ->
            val text = folder.listFiles().orEmpty().joinToString("") { it.readText(Charsets.UTF_8) }
            val present = Regex("""<string name="([^"]+)"""").findAll(text).map { it.groupValues[1] }.toSet()
            assertEquals(folder.name, emptySet<String>(), needed - present)
        }
    }

    private companion object {
        const val LANGUAGES = 15
    }
}
