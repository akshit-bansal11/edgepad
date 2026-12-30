package me.akshitbansal.edgepad.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.StreamCorruptedException

/** Runs protocol/media-vectors.txt, the same records the Windows suite runs. */
class MediaWireTest {
    private val sinkOnly = listOf(MediaWire.REQUEST, MediaWire.ACK, MediaWire.KEYFRAME, MediaWire.RATE)
    private val lines =
        fixture()
            .readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }

    @Test
    fun roundTripsTheGoldenBytes() {
        val records = lines.filterNot { it.startsWith("REJECT") }
        assertTrue("expected every record type, found ${records.size}", records.size >= 7)
        for (line in records) {
            val (words, bytes) = split(line)
            val second = words.first() == "SECOND"
            val rest = if (second) words.drop(1) else words
            // A record both ends may send is marked when the sink is the sender.
            val marked = rest.first() == "SINK"
            val (type, payload) = parse(if (marked) rest.drop(1) else rest)
            assertArrayEquals(line, bytes, MediaWire.encode(type, payload))
            val fromSink = marked || type in sinkOnly
            val read = MediaWire.read(stream(bytes), fromSink, stream = kind(second))
            assertEquals(line, type, read.type)
            assertArrayEquals(line, payload, read.payload)
        }
    }

    @Test
    fun refusesTheRejectedRecords() {
        for (line in lines.filter { it.startsWith("REJECT") }) {
            val (fields, bytes) = split(line)
            // The word names the end that reads, so the record came from the other one.
            assertThrows(line, StreamCorruptedException::class.java) {
                MediaWire.read(stream(bytes), fields[1] == "source", stream = kind("SECOND" in fields))
            }
        }
    }

    @Test
    fun aRateIsTheSinksAndOnlyInItsRange() {
        fun rate(vararg bytes: Int) = stream(MediaWire.encode(MediaWire.RATE, bytes.map { it.toByte() }.toByteArray()))
        assertEquals(MediaWire.RATE, MediaWire.read(rate(24, 0), true).type)
        assertEquals(MediaWire.RATE, MediaWire.read(rate(120, 1), true).type)
        for (bad in listOf(rate(23, 0), rate(121, 0), rate(60, 2), rate(60))) {
            assertThrows(StreamCorruptedException::class.java) { MediaWire.read(bad, true) }
        }
        assertThrows(StreamCorruptedException::class.java) { MediaWire.read(rate(60, 0), false) }
    }

    @Test
    fun soundGoesBothWaysAndIsZeroOrOne() {
        fun sound(vararg values: Int) =
            stream(MediaWire.encode(MediaWire.SOUND, values.map { it.toByte() }.toByteArray()))
        for (fromSink in listOf(true, false)) {
            assertEquals(MediaWire.SOUND, MediaWire.read(sound(0), fromSink).type)
            assertEquals(MediaWire.SOUND, MediaWire.read(sound(1), fromSink).type)
            for (bad in listOf(sound(2), sound(), sound(1, 1))) {
                assertThrows(StreamCorruptedException::class.java) { MediaWire.read(bad, fromSink) }
            }
        }
    }

    @Test
    fun audioIsTheSourcesAndWholeSamples() {
        fun audio(size: Int) = stream(MediaWire.encode(MediaWire.AUDIO, ByteArray(size)))
        for (size in listOf(4, 1920, MediaWire.MAX_AUDIO)) {
            assertEquals(size, MediaWire.read(audio(size), false).payload.size)
        }
        for (size in listOf(0, 2, 6, MediaWire.MAX_AUDIO + 4)) {
            assertThrows(StreamCorruptedException::class.java) { MediaWire.read(audio(size), false) }
        }
        assertThrows(StreamCorruptedException::class.java) { MediaWire.read(audio(4), true) }
    }

    @Test
    fun audioIsReadIntoASpareOfItsSize() {
        val spare = ByteArray(8)
        val record = MediaWire.encode(MediaWire.AUDIO, ByteArray(8) { 1 })
        assertTrue(MediaWire.read(stream(record), false, spare).payload === spare)
        assertArrayEquals(ByteArray(8) { 1 }, spare)
    }

    @Test(expected = EOFException::class)
    fun aCutRecordEndsTheStream() {
        MediaWire.read(stream(byteArrayOf(4, 4, 0, 0, 0, 1)), true)
    }

    private fun kind(second: Boolean): Int =
        if (second) MediaWire.STREAM_SECOND_SCREEN else MediaWire.STREAM_PHONE_SCREEN

    private fun stream(bytes: ByteArray) = DataInputStream(ByteArrayInputStream(bytes))

    private fun split(line: String): Pair<List<String>, ByteArray> {
        val (left, right) = line.split("=")
        return left.trim().split(" ") to
            right
                .trim()
                .split(" ")
                .map { it.toInt(16).toByte() }
                .toByteArray()
    }

    private fun parse(fields: List<String>): Pair<Int, ByteArray> {
        fun int(i: Int): Int = fields[i].toInt()

        return when (fields[0]) {
            "REQUEST" -> MediaWire.REQUEST to words(int(1), int(2))
            "CONFIG" -> MediaWire.CONFIG to words(int(1), int(2)) + int(3).toByte()
            "FRAME" -> MediaWire.FRAME to frame(int(1), int(2), int(3), fields[4])
            "ACK" -> MediaWire.ACK to number(int(1))
            "KEYFRAME" -> MediaWire.KEYFRAME to ByteArray(0)
            "STATE" -> MediaWire.STATE to byteArrayOf(int(1).toByte())
            "ALIVE" -> MediaWire.ALIVE to ByteArray(0)
            "RATE" -> MediaWire.RATE to byteArrayOf(int(1).toByte(), int(2).toByte())
            "POINTER" -> MediaWire.POINTER to byteArrayOf(int(1).toByte()) + words(int(2), int(3))
            "SCROLL" -> MediaWire.SCROLL to words(int(1), int(2), int(3), int(4))
            "TEXT" -> MediaWire.TEXT to hex(fields[1])
            "KEY" -> MediaWire.KEY to byteArrayOf(int(1).toByte(), int(2).toByte())
            "CONTROL" -> MediaWire.CONTROL to byteArrayOf(int(1).toByte())
            "SOUND" -> MediaWire.SOUND to byteArrayOf(int(1).toByte())
            "AUDIO" -> MediaWire.AUDIO to hex(fields[1])
            // A sink's MODE is the choice alone; a source's carries its flags.
            "MODE" -> MediaWire.MODE to fields.drop(1).map { it.toInt().toByte() }.toByteArray()
            "LEVEL" -> MediaWire.LEVEL to byteArrayOf(int(1).toByte(), int(2).toByte())
            else -> error("Unknown fixture record ${fields[0]}")
        }
    }

    // Little-endian u16 and u32, as the records carry them.
    private fun words(vararg values: Int): ByteArray =
        values.fold(ByteArray(0)) { all, v -> all + byteArrayOf(v.toByte(), (v shr 8).toByte()) }

    private fun number(value: Int): ByteArray = words(value and 0xFFFF, value ushr 16)

    private fun frame(
        seq: Int,
        flags: Int,
        delayMs: Int,
        video: String,
    ): ByteArray = number(seq) + flags.toByte() + words(delayMs) + hex(video)

    private fun hex(digits: String): ByteArray = digits.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun fixture(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "protocol/media-vectors.txt")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("protocol/media-vectors.txt was not found above ${File("").absolutePath}")
    }
}
