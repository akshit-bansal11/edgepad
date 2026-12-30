package me.akshitbansal.edgepad.protocol

import java.io.DataInputStream
import java.io.StreamCorruptedException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException

/**
 * The records of a media socket, after HELLO_ACK: type u8, length u32 little-endian, payload. The source makes video
 * and the sink shows it. The twin of the laptop's MediaWire; `protocol/media-vectors.txt` holds the bytes both are
 * tested against.
 */
object MediaWire {
    const val MAX_LENGTH = 2 * 1024 * 1024

    /** The most bytes of one [AUDIO] record: 40 ms. */
    const val MAX_AUDIO = 7680

    /** One sample of each of the two channels. */
    private const val AUDIO_FRAME = 4

    /** Sink, first: maxWidth u16, maxHeight u16. */
    const val REQUEST = 1

    /** Source, before the first frame and on every size change: width u16, height u16, fps u8. */
    const val CONFIG = 2

    /** Source: seq u32, flags u8 (bit 0 keyframe), delayMs u16 (0xFFFF unknown), Annex B H.264. */
    const val FRAME = 3

    /** Sink, once per frame, shown or dropped: seq u32. */
    const val ACK = 4

    /** Sink: asks for a keyframe. */
    const val KEYFRAME = 5

    /** A STATE code. From the source; a sink sends one only to say why it is ending the stream. */
    const val STATE = 6

    /** Source, every second. */
    const val ALIVE = 7

    // Records 8 to 12 are the phone's screen stream alone: the sink's input, and the source's word on taking it.

    /** Sink: state u8 (0 up, 1 down, 2 move, 3 cancel), x u16, y u16, across the picture. */
    const val POINTER = 8

    /** Sink: x u16, y u16, dx i16, dy i16; 120 is one wheel notch. */
    const val SCROLL = 9

    /** Sink: 1 to [MAX_TEXT] bytes of UTF-8, no control characters but line feed and tab. */
    const val TEXT = 10

    /** Sink: key u8, mods u8 (bit 0 shift, bit 1 ctrl). */
    const val KEY = 11

    /** Source: u8, 1 when the phone takes input from the laptop. */
    const val CONTROL = 12

    /** Sink, screens only, after REQUEST and on every change: maxFps u8 (24..120), fixed u8 (0 flexible, 1 fixed). */
    const val RATE = 13

    const val MAX_TEXT = 1024
    private const val MAX_POINTER_STATE = 3

    /**
     * Either end, screens only. From the source: u8, 1 when sound can be asked for, 0 when none can be sent. From the
     * sink: u8, 1 to send sound, 0 to stop.
     */
    const val SOUND = 14

    /** Source, only while the sink asked: PCM, 48 kHz, stereo, signed 16-bit little-endian, interleaved. */
    const val AUDIO = 15

    private const val MAX_KEY = 16
    private const val MAX_MODS = 3

    const val STATE_LIVE = 1
    const val STATE_BLOCKED = 2
    const val STATE_NO_ENCODER = 3
    const val STATE_STOPPED = 4
    const val STATE_BUSY = 5
    const val STATE_FAILED = 6

    /** The laptop's camera only: there is none, or it was removed. */
    const val STATE_NO_CAMERA = 7

    /** The laptop's camera only: its system's privacy settings refuse it. */
    const val STATE_DENIED = 8

    private val RATES = 24..120
    private const val U8 = 0xFF
    private const val CONFIG_RATE_AT = 4
    private const val HEADER_LENGTH = 5

    /** A frame's sequence number, flags and delay, and at least one byte of video. */
    private const val MIN_FRAME_LENGTH = 8

    class Record(
        val type: Int,
        val payload: ByteArray,
    )

    /** One whole record. */
    fun encode(
        type: Int,
        payload: ByteArray = ByteArray(0),
    ): ByteArray {
        require(payload.size <= MAX_LENGTH) { "A media record is at most $MAX_LENGTH bytes" }
        return ByteBuffer
            .allocate(HEADER_LENGTH + payload.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(type.toByte())
            .putInt(payload.size)
            .put(payload)
            .array()
    }

    /**
     * Reads one record from the sink or from the source. An unknown type, a type that end does not send or a wrong
     * length throws before anything is allocated, and the caller closes the socket.
     */
    fun read(
        input: DataInputStream,
        fromSink: Boolean,
        /** Sound is read into this when it is the record's size; the record is then good until the next read. */
        spare: ByteArray? = null,
    ): Record {
        val type = input.readUnsignedByte()
        val length = Integer.reverseBytes(input.readInt())
        val fromThere =
            when (type) {
                REQUEST, ACK, KEYFRAME, RATE, POINTER, SCROLL, TEXT, KEY -> fromSink

                CONFIG, FRAME, ALIVE, CONTROL, AUDIO -> !fromSink

                // Either end: a sink says why it is ending the stream, and asks for sound the source offers.
                STATE, SOUND -> true

                else -> throw StreamCorruptedException("Unknown media record $type")
            }
        val lengths =
            when (type) {
                REQUEST, ACK -> 4..4
                CONFIG -> 5..5
                FRAME -> MIN_FRAME_LENGTH..MAX_LENGTH
                STATE, CONTROL, SOUND -> 1..1
                RATE -> 2..2
                POINTER -> 5..5
                SCROLL -> 8..8
                TEXT -> 1..MAX_TEXT
                KEY -> 2..2
                AUDIO -> AUDIO_FRAME..MAX_AUDIO
                else -> 0..0
            }
        if (!fromThere || length !in lengths || (type == AUDIO && length % AUDIO_FRAME != 0)) {
            throw StreamCorruptedException("Media record $type of $length bytes is not allowed here")
        }
        val payload = spare?.takeIf { type == AUDIO && it.size == length } ?: ByteArray(length)
        input.readFully(payload)
        if (!inRange(type, payload)) throw StreamCorruptedException("Media record $type has a value out of range")
        return Record(type, payload)
    }

    private fun inRange(
        type: Int,
        payload: ByteArray,
    ): Boolean =
        when (type) {
            POINTER -> payload[0].toInt() in 0..MAX_POINTER_STATE
            KEY -> payload[0].toInt() in 1..MAX_KEY && payload[1].toInt() in 0..MAX_MODS
            CONTROL, SOUND -> payload[0].toInt() in 0..1
            TEXT -> isText(payload)
            RATE -> payload[0].toInt() and U8 in RATES && payload[1].toInt() in 0..1
            CONFIG -> payload[CONFIG_RATE_AT].toInt() and U8 in 1..RATES.last
            else -> true
        }

    private fun isText(payload: ByteArray): Boolean =
        try {
            // A new decoder reports bad bytes instead of replacing them.
            val decoder = Charsets.UTF_8.newDecoder()
            decoder.decode(ByteBuffer.wrap(payload)).all { it == '\n' || it == '\t' || !it.isISOControl() }
        } catch (e: CharacterCodingException) {
            false
        }
}
