package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs the WIREPATH cases of protocol/transfer-vectors.txt, which the C# and Swift suites read too, and TEXT 50. */
class WirePathTest {
    @Test
    fun theWirePathMatchesEveryVector() {
        val cases =
            fixture()
                .readLines(Charsets.UTF_8)
                .filter { it.startsWith(CODEC) }
        for (line in cases) {
            val at = line.indexOf(ARROW)
            val input = field(line.substring(CODEC.length, at))
            val expected = line.substring(at + ARROW.length)
            assertEquals(line, if (expected == NONE) null else unescape(expected), WirePath.clean(input))
        }
        assertTrue(cases.size >= 25)
    }

    @Test
    fun anAnnouncementRoundTrips() {
        val announced = FolderAnnouncement(12, 3_000_000_000L, "Photos 2026")
        assertEquals("12/3000000000/Photos 2026", announced.format())
        assertEquals(announced, FolderAnnouncement.parse(announced.format()))
    }

    @Test
    fun aMalformedAnnouncementIsRefused() {
        for (text in listOf("", "1/2", "+1/2/a", "1/-2/a", "x/2/a", "1/2/a/b", "1/2/..", "1/2/", "1/2/CON")) {
            assertNull(text, FolderAnnouncement.parse(text))
        }
    }

    private fun field(text: String): String = if (text == EMPTY) "" else unescape(text)

    // The escapes of macro-vectors.txt: \n, \t, \\ and \u{HEX}.
    private fun unescape(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '\\') {
                out.append(c)
                i++
                continue
            }
            if (text[i + 1] == 'u') {
                val end = text.indexOf('}', i)
                out.appendCodePoint(text.substring(i + 3, end).toInt(16))
                i = end + 1
                continue
            }
            out.append(
                when (text[i + 1]) {
                    't' -> '\t'
                    'n' -> '\n'
                    '\\' -> '\\'
                    else -> error("bad escape in $text")
                },
            )
            i += 2
        }
        return out.toString()
    }

    private fun fixture(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "protocol/transfer-vectors.txt")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("protocol/transfer-vectors.txt was not found above ${File("").absolutePath}")
    }

    private companion object {
        const val CODEC = "WIREPATH "
        const val ARROW = " => "
        const val NONE = "<none>"
        const val EMPTY = "<empty>"
    }
}
