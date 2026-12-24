package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.net.LinkWire
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import java.io.EOFException
import java.io.InputStream
import java.io.StreamCorruptedException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The frames of a transfer socket, read big. Consecutive XFER_CHUNKs of one file that are already here come out as one
 * [Frame.XferChunk] of up to a record's bytes, so the receiver locks, writes and hashes once for dozens of wire chunks.
 * That longer chunk never goes on the wire. It waits for nothing: what has arrived is handed on at once. Its two
 * buffers are all it keeps, so a slow disk slows the laptop by TCP's own back-pressure.
 *
 * @param closed The [EOFException] message when the stream ends.
 */
internal class ChunkReader(
    private val input: InputStream,
    private val closed: String = "The laptop closed the transfer socket",
) {
    private val buffer = ByteArray(2 * LinkWire.MAX_RECORD_PLAIN)
    private val view = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
    private val merged = ByteArray(LinkWire.MAX_RECORD_PLAIN)
    private var start = 0
    private var end = 0

    /** The next frame; throws as [FrameCodec.read] does. */
    fun read(): Frame {
        while (true) {
            chunks()?.let { return it }
            frame()?.let { return it }
            fill()
        }
    }

    // Every whole chunk at the head that carries on from the one before it, or null when the head is no such chunk.
    private fun chunks(): Frame.XferChunk? {
        var id = 0
        var from = 0L
        var filled = 0
        while (end - start > CHUNK_DATA_AT && buffer[start] == CHUNK_TYPE) {
            val next = buffer[start + 1].toInt() and 0xFF
            val data = (buffer[start + 2].toInt() and 0xFF) - OFFSET_BYTES
            // A bad one is left for [frame], which refuses it.
            if (next == 0 || data < 1 || end - start < CHUNK_DATA_AT + data) break
            val offset = view.getLong(start + 1 + FrameCodec.TEXT_HEADER_LENGTH)
            if (filled == 0) {
                id = next
                from = offset
            } else if (next != id || offset != from + filled || filled + data > merged.size) {
                break
            }
            buffer.copyInto(merged, filled, start + CHUNK_DATA_AT, start + CHUNK_DATA_AT + data)
            filled += data
            start += CHUNK_DATA_AT + data
        }
        return if (filled == 0) null else Frame.XferChunk(id, from.toULong(), merged.copyOf(filled))
    }

    private fun frame(): Frame? {
        if (end == start) return null
        val type = buffer[start].toInt() and 0xFF
        var length = FrameCodec.payloadLength(type)
        if (length == FrameCodec.LENGTH_PREFIXED) {
            if (end - start < 1 + FrameCodec.TEXT_HEADER_LENGTH) return null
            length = FrameCodec.TEXT_HEADER_LENGTH + (buffer[start + 2].toInt() and 0xFF)
        } else if (length < 0) {
            throw StreamCorruptedException("Unknown frame type 0x%02x".format(type))
        }
        if (end - start < 1 + length) return null
        val frame = FrameCodec.decode(type, buffer.copyOfRange(start + 1, start + 1 + length))
        start += 1 + length
        return frame
    }

    private fun fill() {
        buffer.copyInto(buffer, 0, start, end)
        end -= start
        start = 0
        val read = input.read(buffer, end, buffer.size - end)
        if (read < 0) throw EOFException(closed)
        end += read
    }

    private companion object {
        const val CHUNK_TYPE: Byte = 0x58
        const val OFFSET_BYTES = 8

        // The type, the id and the length, then the offset.
        const val CHUNK_DATA_AT = 1 + FrameCodec.TEXT_HEADER_LENGTH + OFFSET_BYTES
    }
}
