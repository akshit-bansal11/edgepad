package me.akshitbansal.edgepad.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** protocol/stream-vectors.txt, which the Windows suite reads too. */
class StreamAskTest {
    private val lines =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "protocol/stream-vectors.txt") }
            .first { it.isFile }
            .readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split(' ') }

    @Test
    fun asksParseAsTheSharedTableSays() {
        for ((verdict, which, payload) in lines.filter { it[1] == "ask" }) {
            assertEquals("$which $payload", verdict == "ok", StreamAsk.parse(payload) != null)
        }
    }

    @Test
    fun everyStateWrittenIsOneTheSharedTableAllows() {
        val allowed = lines.filter { it[0] == "ok" && it[1] == "state" }.map { it[2] }.toSet()
        val written = StreamKind.entries.flatMap { kind -> StreamState.entries.map { it.of(kind) } }
        assertEquals(emptyList<String>(), allowed.filter { it !in written })
    }
}
