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
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Runs protocol/media-vectors.txt, the same records the Windows suite runs. */
class MediaWireTest {
    private val lines =
        fixture()
            .readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }

    @Test
    fun roundTripsTheGoldenBytes() {
        val records = lines.filterNot { it.startsWith("REJECT") }
        assertTrue("expected every record type, found ${records.size}", records.size >= 7)
        for (line in records) {
            val (fields, bytes) = split(line)
            val (type, payload) = parse(fields)
            assertArrayEquals(line, bytes, MediaWire.encode(type, payload))
            val fromSink = type == MediaWire.REQUEST || type == MediaWire.ACK || type == MediaWire.KEYFRAME
            val read = MediaWire.read(stream(bytes), fromSink)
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
                MediaWire.read(stream(bytes), fields[1] == "source")
            }
        }
    }

    @Test(expected = EOFException::class)
    fun aCutRecordEndsTheStream() {
        MediaWire.read(stream(byteArrayOf(4, 4, 0, 0, 0, 1)), true)
    }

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

        fun buffer(size: Int): ByteBuffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

        return when (fields[0]) {
            "REQUEST" -> MediaWire.REQUEST to buffer(4).putShort(int(1).toShort()).putShort(int(2).toShort()).array()
            "CONFIG" ->
                MediaWire.CONFIG to
                    buffer(5).putShort(int(1).toShort()).putShort(int(2).toShort()).put(int(3).toByte()).array()
            "FRAME" -> {
                val video = fields[4].chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                MediaWire.FRAME to
                    buffer(7 + video.size)
                        .putInt(int(1))
                        .put(int(2).toByte())
                        .putShort(int(3).toShort())
                        .put(video)
                        .array()
            }
            "ACK" -> MediaWire.ACK to buffer(4).putInt(int(1)).array()
            "KEYFRAME" -> MediaWire.KEYFRAME to ByteArray(0)
            "STATE" -> MediaWire.STATE to byteArrayOf(int(1).toByte())
            "ALIVE" -> MediaWire.ALIVE to ByteArray(0)
            else -> error("Unknown fixture record ${fields[0]}")
        }
    }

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
