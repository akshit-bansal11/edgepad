package me.akshitbansal.edgepad.link.xfer

import java.io.InputStream
import java.security.MessageDigest

/**
 * The file digest with `bigfiles` in force: SHA-256 over the SHA-256 of each [BLOCK_BYTES] block, joined in order, the
 * last block short. A file is then checked a block at a time, so a resume trusts the blocks it already has digests for
 * and re-reads only the unfinished tail. Held to protocol/transfer-vectors.txt, which the C# and Swift twins read too.
 */
object BlockDigest {
    const val BLOCK_BYTES = 8 * 1024 * 1024

    /** The file digest from the block digests, in order. No blocks (an empty file) is SHA-256 of nothing. */
    fun combine(blockDigests: Iterable<ByteArray>): ByteArray {
        val sha = sha256()
        for (digest in blockDigests) sha.update(digest)
        return sha.digest()
    }

    /**
     * The block digest of [input] from where it stands to its end, or to [size] bytes when that comes first (a file
     * that grew after its size was announced is hashed only as far as it is sent), read a buffer at a time, so no
     * block is ever held whole. Null once [stop] says so.
     */
    fun of(
        input: InputStream,
        blockBytes: Int,
        size: Long = Long.MAX_VALUE,
        stop: () -> Boolean = { false },
    ): ByteArray? {
        val hasher = BlockHasher(blockBytes)
        val buffer = ByteArray(XferLimits.BUFFER_BYTES)
        var left = size
        while (left > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (read < 0) break
            if (stop()) return null
            hasher.append(buffer, 0, read)
            left -= read
        }
        return hasher.final()
    }

    internal fun sha256(): MessageDigest = MessageDigest.getInstance("SHA-256")
}

/**
 * Takes a file's bytes as they come, in any pieces, and keeps the digest of each block as it fills. [final] is the
 * [BlockDigest] of all of it, the unfinished block included.
 */
class BlockHasher(
    private val blockBytes: Int,
) {
    private val block = BlockDigest.sha256()
    private var filled = 0

    /** The digests of the finished blocks, in order. */
    val done = ArrayList<ByteArray>()

    /** Takes [length] bytes of [data] from [offset]; [finished] hears each block digest as its block fills. */
    fun append(
        data: ByteArray,
        offset: Int = 0,
        length: Int = data.size - offset,
        finished: (ByteArray) -> Unit = {},
    ) {
        var at = offset
        val end = offset + length
        while (at < end) {
            val take = minOf(end - at, blockBytes - filled)
            block.update(data, at, take)
            filled += take
            at += take
            if (filled == blockBytes) {
                val digest = block.digest()
                filled = 0
                done += digest
                finished(digest)
            }
        }
    }

    /** The file digest. Called once, at the end: it closes the unfinished block. */
    fun final(): ByteArray = BlockDigest.combine(if (filled > 0) done + block.digest() else done)
}
