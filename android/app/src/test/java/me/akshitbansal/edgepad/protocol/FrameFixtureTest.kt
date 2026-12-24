package me.akshitbansal.edgepad.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StreamCorruptedException

/** Runs protocol/frames.txt — the same golden frames the Windows suite runs. */
class FrameFixtureTest {
    private val lines =
        fixture()
            .readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }

    @Test
    fun fixtureIsNotEmpty() {
        // Guards the loops below from passing vacuously if the file ever comes back empty.
        assertTrue("expected golden frames, found ${lines.size}", lines.size >= 10)
    }

    @Test
    fun encodesToTheGoldenBytes() {
        for (line in lines) {
            val (frame, bytes) = parse(line)
            assertArrayEquals(line, bytes, FrameCodec.encode(frame))
        }
    }

    @Test
    fun decodesTheGoldenBytes() {
        for (line in lines) {
            val (frame, bytes) = parse(line)
            assertEquals(line, frame, FrameCodec.decode(bytes[0].toInt() and 0xFF, bytes.copyOfRange(1, bytes.size)))
        }
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsAnUnknownType() {
        FrameCodec.decode(0x7f, ByteArray(0))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsHelloWithoutTheMagic() {
        FrameCodec.decode(0x01, byteArrayOf(0, 0, 0, 0, 1))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsAButtonFlagOtherThanZeroOrOne() {
        FrameCodec.decode(0x11, byteArrayOf(0, 2))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsAShortPayload() {
        FrameCodec.decode(0x10, byteArrayOf(1, 2))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsTextWhoseLengthDoesNotMatchItsHeader() {
        FrameCodec.decode(0x41, byteArrayOf(0, 3, 0x41))
    }

    @Test
    fun longTextIsCutToTheLimitWithoutSplittingACharacter() {
        val bytes = FrameCodec.encode(Frame.Text(0, "a".repeat(254) + "\u00e9"))
        assertEquals(1 + FrameCodec.TEXT_HEADER_LENGTH + 254, bytes.size)
        assertEquals(
            Frame.Text(0, "a".repeat(254)),
            FrameCodec.decode(bytes[0].toInt(), bytes.copyOfRange(1, bytes.size)),
        )
    }

    // The next three are the Windows suite's own vectors (FrameCodecTests), repeated byte for byte: the two
    // codecs only cut a name at the same place if both are held to the same cases.

    @Test
    fun anEmojiStraddlingTheLimitIsDroppedWholeNotHalved() {
        // 252 bytes of ASCII, then a four-byte note that would end at byte 256. The whole pair goes: the old
        // cut kept its high surrogate, which went out as a character nobody typed.
        val bytes = FrameCodec.encode(Frame.Text(0, "a".repeat(252) + MUSICAL_NOTE))
        assertEquals(0xfc, bytes[2].toInt() and 0xFF)
        assertArrayEquals(ByteArray(252) { 'a'.code.toByte() }, bytes.copyOfRange(3, bytes.size))
    }

    @Test
    fun anEmojiEndingExactlyAtTheLimitIsKept() {
        val bytes = FrameCodec.encode(Frame.Text(0, "a".repeat(251) + MUSICAL_NOTE))
        assertEquals(0xff, bytes[2].toInt() and 0xFF)
        assertEquals(1 + FrameCodec.TEXT_HEADER_LENGTH + FrameCodec.MAX_TEXT_BYTES, bytes.size)
        val tail = bytes.copyOfRange(bytes.size - 4, bytes.size).map { it.toInt() and 0xFF }
        assertEquals(listOf(0xf0, 0x9f, 0x8e, 0xb5), tail)
    }

    @Test(timeout = 2_000)
    fun aHugeTextIsCutInOnePass() {
        // A million characters: the old cut re-encoded the whole string once for every character it dropped.
        val bytes = FrameCodec.encode(Frame.Text(0, "a".repeat(1_000_000)))
        assertEquals(1 + FrameCodec.TEXT_HEADER_LENGTH + FrameCodec.MAX_TEXT_BYTES, bytes.size)
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsAFileBeginTooShortToHoldASize() {
        FrameCodec.decode(0x50, byteArrayOf(0, 3, 1, 2, 3))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsAFileEndThatIsNotAWholeHash() {
        FrameCodec.decode(0x52, ByteArray(31))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsABlobBeginTooShortToHoldASize() {
        FrameCodec.decode(0x54, byteArrayOf(0, 3, 1, 2, 3))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsABlobEndThatIsNotAWholeHash() {
        FrameCodec.decode(0x56, ByteArray(31))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsABlobChunkWhoseLengthDoesNotMatchItsHeader() {
        FrameCodec.decode(0x55, byteArrayOf(0, 3, 1))
    }

    @Test
    fun aLongBlobLabelIsCutSoTheBeginFrameStillFits() {
        val bytes = FrameCodec.encode(Frame.BlobBegin(0, 10, "a".repeat(400)))
        assertEquals(FrameCodec.MAX_FRAME_LENGTH, bytes.size)
    }

    @Test
    fun aFullChunkIsTheLongestFrameAndNoLonger() {
        val bytes = FrameCodec.encode(Frame.FileChunk(7, ByteArray(FrameCodec.MAX_CHUNK_BYTES) { it.toByte() }))
        assertEquals(FrameCodec.MAX_FRAME_LENGTH, bytes.size)
        assertEquals(
            Frame.FileChunk(7, ByteArray(FrameCodec.MAX_CHUNK_BYTES) { it.toByte() }),
            FrameCodec.decode(bytes[0].toInt() and 0xFF, bytes.copyOfRange(1, bytes.size)),
        )
    }

    @Test
    fun aFileChunkAndABlobChunkWithTheSameContentAreNotEqual() {
        assertNotEquals(Frame.FileChunk(0, byteArrayOf(1)), Frame.BlobChunk(0, byteArrayOf(1)))
    }

    @Test
    fun aLongFileNameIsCutSoTheBeginFrameStillFits() {
        val bytes = FrameCodec.encode(Frame.FileBegin(0, 10, "a".repeat(400) + ".png"))
        assertEquals(FrameCodec.MAX_FRAME_LENGTH, bytes.size)
    }

    @Test
    fun padStateKeepsSignedSticksSignedAndUnsignedFieldsUnsigned() {
        // The three mistakes that are invisible in hex: a stick read as a u16 comes back 32768 and not
        // -32768, a trigger read as an i8 comes back -1 and not 255, and the button mask read as a short
        // turns Y, the top bit, negative. One frame holding all three at once, through both directions.
        val frame = Frame.PadState(0xF7FF, 255, 255, -32768, 32767, -1, 1)
        val bytes = FrameCodec.encode(frame)
        assertEquals(1 + 12, bytes.size)
        assertEquals(frame, FrameCodec.decode(bytes[0].toInt() and 0xFF, bytes.copyOfRange(1, bytes.size)))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsAPinDigitAboveNine() {
        FrameCodec.decode(0x04, byteArrayOf(1, 2, 3, 4, 5, 10))
    }

    @Test(expected = StreamCorruptedException::class)
    fun rejectsAFiveByteAnswer() {
        FrameCodec.decode(0x04, byteArrayOf(1, 2, 3, 4, 5))
    }

    @Test
    fun noWayOfPrintingAPinShowsADigit() {
        val answer = Frame.PinAnswer(Pin("123456"))
        for (text in listOf(Pin("123456").toString(), answer.toString(), "$answer")) {
            assertTrue(text, text.none { it.isDigit() })
        }
    }

    private fun parse(line: String): Pair<Frame, ByteArray> {
        val (left, right) = line.split("=")
        val fields = left.trim().split(" ").filter { it.isNotEmpty() }
        val bytes =
            right
                .trim()
                .split(" ")
                .map { it.toInt(16).toByte() }
                .toByteArray()

        fun field(i: Int): Long = fields[i].toLong()

        fun int(i: Int): Int = field(i).toInt()

        val frame =
            when (fields[0]) {
                "HELLO" -> Frame.Hello(int(1))
                "HELLO_ACK" -> Frame.HelloAck(int(1))
                "MOVE" -> Frame.Move(int(1), int(2))
                "BUTTON" -> Frame.PointerButton(int(1), int(2) == 1)
                "SCROLL" -> Frame.Scroll(int(1), int(2))
                "ZOOM" -> Frame.Zoom(int(1))
                "ACTION" -> Frame.RunAction(int(1))
                "SET" -> Frame.SetValue(int(1), int(2))
                "PING" -> Frame.Ping(field(1))
                "PONG" -> Frame.Pong(field(1))
                "STATE" -> Frame.StateReport(int(1), int(2), int(3))
                "TEXT" -> Frame.Text(int(1), fields.getOrNull(2) ?: "")
                "KEY" -> Frame.Key(int(1), int(2) == 1)
                "PAD_STATE" -> Frame.PadState(int(1), int(2), int(3), int(4), int(5), int(6), int(7))
                "PIN_REQUEST" -> Frame.PinRequest(int(1), int(2))
                "PEN" -> Frame.Pen(int(1), int(2), int(3))
                "MEDIA_HELLO" -> Frame.MediaHello(int(1), int(2))
                "POINT" -> Frame.PointAt(int(1), int(2))
                "PIN_ANSWER" -> Frame.PinAnswer(Pin(fields.drop(1).joinToString("")))
                "FILE_BEGIN" -> Frame.FileBegin(int(1), field(2), fields[3])
                "FILE_CHUNK" -> Frame.FileChunk(int(1), hex(fields[2]))
                "FILE_END" -> Frame.FileEnd(hex(fields[1]))
                "FILE_RESULT" -> Frame.FileResult(int(1))
                "BLOB_BEGIN" -> Frame.BlobBegin(int(1), field(2), fields[3])
                "BLOB_CHUNK" -> Frame.BlobChunk(int(1), hex(fields[2]))
                "BLOB_END" -> Frame.BlobEnd(hex(fields[1]))
                "BULK_HELLO" -> Frame.BulkHello(int(1))
                "XFER_BEGIN" -> Frame.XferBegin(int(1), fields[2].toULong(), fields[3])
                "XFER_CHUNK" -> Frame.XferChunk(int(1), fields[2].toULong(), hex(fields[3]))
                "XFER_END" -> Frame.XferEnd(int(1), hex(fields[2]))
                "XFER_STATUS" -> Frame.XferStatus(int(1), int(2), fields[3].toULong())
                else -> error("Unknown fixture frame ${fields[0]}")
            }
        return frame to bytes
    }

    private fun hex(run: String): ByteArray = run.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun fixture(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "protocol/frames.txt")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("protocol/frames.txt was not found above ${File("").absolutePath}")
    }

    private companion object {
        /** U+1F3B5, four bytes of UTF-8 (f0 9f 8e b5) and two UTF-16 units. */
        const val MUSICAL_NOTE = "\uD83C\uDFB5"
    }
}
