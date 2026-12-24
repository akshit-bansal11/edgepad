package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** protocol/direct-vectors.txt, which the Windows suite reads too. */
class DirectOfferTest {
    @Test
    fun theSharedVectorsParseOrAreRefused() {
        val lines = fixture().readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue(lines.isNotEmpty())
        for (line in lines) {
            val payload = line.substringAfter(' ').replace("\\n", "\n")
            val offer = DirectOffer.parse(payload)
            if (line.startsWith("ok ")) {
                val mhz =
                    offer
                        ?.frequency
                        ?.takeIf { it > 0 }
                        ?.toString()
                        .orEmpty()
                assertEquals(line, payload, offer?.let { "${it.ssid}\n${it.passphrase}\n${it.ip}\n$mhz" })
            } else {
                assertNull(line, offer)
            }
        }
    }

    private fun fixture(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "protocol/direct-vectors.txt")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("protocol/direct-vectors.txt was not found above ${File("").absolutePath}")
    }
}
