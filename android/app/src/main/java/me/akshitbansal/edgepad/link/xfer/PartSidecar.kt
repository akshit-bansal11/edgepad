package me.akshitbansal.edgepad.link.xfer

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The block digests of a part file, kept beside it in the app's private store as `name.size.part.blocks`, so a resume
 * re-reads only the unfinished tail block. A 16-byte header (the part's length and last-modified time in milliseconds,
 * little-endian), then 32 bytes per finished block. The header is written only when the part is closed; while it is
 * open it says "unsealed", so a part left by a crash, or changed since it was closed, does not match and is hashed
 * again in full.
 *
 * The digests are trusted as they were taken when the blocks first arrived: the link's encryption covered them in
 * transit, and the length and time catch a part that was written to since. A part damaged on disk without either
 * changing is not caught until the file digest, which then fails and the file starts over.
 */
class PartSidecar private constructor(
    private val part: File,
    private var file: RandomAccessFile?,
) {
    /** Appends the digest of the next finished block. A write that fails drops the sidecar. */
    fun add(digest: ByteArray) {
        try {
            file?.write(digest)
        } catch (e: IOException) {
            delete()
        }
    }

    /** The part is closed and kept: the header now vouches for its length and time. A write that fails drops it. */
    fun seal() {
        val out = file ?: return
        try {
            // The digests reach the disk before the header that vouches for them.
            out.fd.sync()
            out.seek(0)
            out.write(header(part.length(), part.lastModified()))
            out.close()
            file = null
        } catch (e: IOException) {
            delete()
        }
    }

    /** The part is gone (saved or deleted), or the sidecar failed: it goes too. */
    fun delete() {
        try {
            file?.close()
        } catch (e: IOException) {
            // Closing a sidecar that is being dropped has nothing left to lose.
        }
        file = null
        sidecarOf(part).delete()
    }

    companion object {
        const val EXTENSION = ".blocks"
        private const val HEADER_BYTES = 16
        private const val DIGEST_BYTES = 32
        private const val UNSEALED = -1L

        /**
         * The digests of the whole blocks of [part], or null when there is no sidecar or it does not match the part as
         * it is now. Read before the part is opened.
         */
        fun load(
            part: File,
            blockBytes: Int,
        ): List<ByteArray>? {
            val bytes =
                try {
                    sidecarOf(part).readBytes()
                } catch (e: IOException) {
                    return null
                }
            val body = bytes.size - HEADER_BYTES
            if (!part.exists() || body < 0 || body % DIGEST_BYTES != 0) return null
            val count = body / DIGEST_BYTES
            val head = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val length = part.length()
            val matches = head.getLong(0) == length && head.getLong(8) == part.lastModified()
            if (!matches || count.toLong() != length / blockBytes) return null
            return List(count) { i ->
                val at = HEADER_BYTES + i * DIGEST_BYTES
                bytes.copyOfRange(at, at + DIGEST_BYTES)
            }
        }

        /**
         * A new, unsealed sidecar for [part], holding [digests] so far. Null when it cannot be written: the transfer
         * goes on without one, and a later resume hashes the part in full.
         */
        fun create(
            part: File,
            digests: List<ByteArray>,
        ): PartSidecar? {
            val out =
                try {
                    RandomAccessFile(sidecarOf(part), "rw")
                } catch (e: IOException) {
                    return null
                }
            val sidecar = PartSidecar(part, out)
            return try {
                out.setLength(0)
                out.write(header(UNSEALED, 0))
                for (digest in digests) out.write(digest)
                sidecar
            } catch (e: IOException) {
                sidecar.delete()
                null
            }
        }

        private fun header(
            length: Long,
            modified: Long,
        ): ByteArray =
            ByteBuffer
                .allocate(HEADER_BYTES)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putLong(length)
                .putLong(modified)
                .array()

        private fun sidecarOf(part: File) = File(part.path + EXTENSION)
    }
}
