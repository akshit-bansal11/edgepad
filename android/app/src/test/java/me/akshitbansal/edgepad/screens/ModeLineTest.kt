package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** A guest's mode line is the keyboard-mode string cut at its separator, so every language has to have one. */
class ModeLineTest {
    @Test
    fun aGuestReadsOnlyWhatIsWrong() {
        assertEquals("No controller driver", withoutKeyboardMode("Keyboard mode · no controller driver"))
    }

    @Test
    fun everyLanguageHasTheSeparatorInEveryModeLine() {
        val line = Regex("<string name=\"(gamepad_mode_\\w+)\">(.*)</string>")
        val files =
            File("src/main/res")
                .listFiles()
                .orEmpty()
                .map { File(it, "strings_gamepad_play.xml") }
                .filter { it.isFile }
        assertEquals(15, files.size)
        for (file in files) {
            val modes = line.findAll(file.readText()).toList()
            assertEquals(file.path, 6, modes.size)
            for (mode in modes) {
                val (name, text) = mode.destructured
                assertEquals("${file.path} $name", 2, text.split(" · ").size)
            }
        }
    }
}
