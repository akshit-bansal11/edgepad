package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.blob.BlobSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Runs the BLOCKDIGEST cases of protocol/transfer-vectors.txt, which the C# and Swift suites read too, and the cap and
 * the chunk budget that big files change.
 */
class BlockDigestTest {
    @Test
    fun theBlockDigestMatchesEveryVector() {
        val cases = vectors()
        for ((blockBytes, data, expected) in cases) {
            assertEquals(expected, hex(BlockDigest.of(data.inputStream(), blockBytes)!!))
        }
        assertTrue(cases.size >= 5)
    }

    @Test
    fun bytesTakenOneAtATimeGiveTheSameDigest() {
        for ((blockBytes, data, expected) in vectors()) {
            val hasher = BlockHasher(blockBytes)
            for (i in data.indices) hasher.append(data, i, 1)
            assertEquals(expected, hex(hasher.final()))
        }
    }

    @Test
    fun aStoppedReadGivesNoDigest() {
        assertEquals(null, BlockDigest.of(ByteArray(10).inputStream(), 4) { true })
    }

    @Test
    fun bluetoothKeepsTheTwoGibCapWithBigFiles() =
        assertEquals(XferLimits.MAX_BYTES, XferLimits.capFor(bigFiles = true, bluetooth = true))

    @Test
    fun withoutBigFilesTheCapIsTwoGib() =
        assertEquals(XferLimits.MAX_BYTES, XferLimits.capFor(bigFiles = false, bluetooth = false))

    @Test
    fun bigFilesLiftsTheCapOnANetworkLink() =
        assertTrue(XferLimits.capFor(bigFiles = true, bluetooth = false) > (1L shl 40))

    @Test
    fun anIdleTickOnTheTransferSocketCarriesTheBulkBudget() =
        assertEquals(BlobSender.BULK_CHUNKS_PER_TICK, BlobSender.budget(Transport.WIFI, QUIET, bulk = true))

    @Test
    fun freshInputDropsTheTransferSocketToTheBusyBudget() =
        assertEquals(BlobSender.BUSY_CHUNKS_PER_TICK, BlobSender.budget(Transport.WIFI, 0, bulk = true))

    @Test
    fun theControlLinkKeepsTheNetworkBudget() =
        assertEquals(BlobSender.NETWORK_CHUNKS_PER_TICK, BlobSender.budget(Transport.USB, QUIET, bulk = false))

    @Test
    fun bluetoothKeepsItsBudgetEvenOnATransferSocket() =
        assertEquals(BlobSender.BLUETOOTH_CHUNKS_PER_TICK, BlobSender.budget(Transport.BLUETOOTH, QUIET, bulk = true))

    // Each case: the block size, the data and the expected digest in lowercase hex.
    private fun vectors(): List<Triple<Int, ByteArray, String>> =
        fixture()
            .readLines(Charsets.UTF_8)
            .filter { it.startsWith(CODEC) }
            .map { line ->
                val at = line.indexOf(" => ")
                val (blockBytes, data) = line.substring(CODEC.length, at).split(' ')
                Triple(blockBytes.toInt(), unhex(data), line.substring(at + " => ".length))
            }

    private fun unhex(text: String): ByteArray =
        if (text == "-") {
            ByteArray(0)
        } else {
            ByteArray(text.length / 2) { i -> text.substring(2 * i, 2 * i + 2).toInt(16).toByte() }
        }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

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
        const val CODEC = "BLOCKDIGEST "
        const val QUIET = BlobSender.INPUT_QUIET_MS
    }
}
