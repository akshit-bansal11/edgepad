package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A file sent again after its SAVED was lost with the link is not saved a second time, and only then. */
class UnconfirmedSavesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val saves = UnconfirmedSaves()
    private var now = 1_000_000L
    private val parts by lazy { folder.newFolder("parts") }
    private val dest by lazy { folder.newFolder("dest") }

    @Test
    fun aRetryAfterALostSavedKeepsOneCopy() {
        send(FIRST, loseSaved = true)

        val code = send(FIRST)

        assertEquals(XferCode.SAVED, code)
        assertEquals(listOf("a.bin"), names())
    }

    @Test
    fun aSavedFileDeletedSinceIsReceivedAgain() {
        send(FIRST, loseSaved = true)
        File(dest, "a.bin").delete()

        send(FIRST)

        assertArrayEquals(FIRST, File(dest, "a.bin").readBytes())
    }

    @Test
    fun aSavedFileMovedSinceIsReceivedAgain() {
        send(FIRST, loseSaved = true)
        File(dest, "a.bin").renameTo(File(dest, "kept.bin"))

        send(FIRST)

        assertEquals(listOf("a.bin", "kept.bin"), names())
    }

    @Test
    fun aSavedFileChangedSinceIsLeftAlone() {
        send(FIRST, loseSaved = true)
        File(dest, "a.bin").writeBytes(ByteArray(5))

        send(FIRST)

        assertArrayEquals(ByteArray(5), File(dest, "a.bin").readBytes())
        assertArrayEquals(FIRST, File(dest, "a (1).bin").readBytes())
    }

    @Test
    fun aDifferentFileOfTheSameNameAndSizeIsReceivedWhole() {
        send(FIRST, loseSaved = true)

        val code = send(SECOND)

        assertEquals(XferCode.SAVED, code)
        assertArrayEquals(FIRST, File(dest, "a.bin").readBytes())
        assertArrayEquals(SECOND, File(dest, "a (1).bin").readBytes())
    }

    @Test
    fun aSecondSendAfterAConfirmedSaveMakesASecondCopy() {
        send(FIRST, heardLater = true)

        send(FIRST)

        assertEquals(listOf("a (1).bin", "a.bin"), names())
    }

    @Test
    fun anotherLaptopSendingTheSameFileGetsItsOwnCopy() {
        send(FIRST, loseSaved = true)

        send(FIRST, peer = "other")

        assertEquals(listOf("a (1).bin", "a.bin"), names())
    }

    private fun names() = dest.list()!!.sorted()

    // One link: a receiver and a sender of its own. [loseSaved] ends the link in place of delivering SAVED.
    private fun send(
        data: ByteArray,
        loseSaved: Boolean = false,
        heardLater: Boolean = false,
        peer: String = "laptop",
    ): XferCode {
        var ended = false
        var sender: XferSender? = null
        val receiver =
            XferReceiver(
                Store(File(parts, peer).apply { mkdirs() }, dest),
                { status: Frame.XferStatus ->
                    if (loseSaved && status.status == XferCode.SAVED.value) ended = true else sender?.take(status)
                },
                now = { now },
                runner = { it() },
                peer = peer,
                unconfirmed = saves,
            )
        val made = XferSender({ receiver.take(it) }, Transport.WIFI, { 0L }, { ended }, pause = { true })
        sender = made
        val code = made.send({ data.inputStream() }, "a.bin", data.size.toLong(), 1)
        if (heardLater) {
            now += UnconfirmedSaves.GRACE_MS
            receiver.heard()
        }
        return code
    }

    private class Store(
        val parts: File,
        val dest: File,
    ) : XferStore {
        override fun freeBytes() = Long.MAX_VALUE

        override fun part(
            name: String,
            size: Long,
        ) = File(parts, "$name.$size.part")

        override fun purge(cutoffMs: Long) {}

        override fun publish(
            part: File,
            name: String,
            folder: String?,
        ): String {
            val final = SafeName.unique(name) { File(dest, it).exists() }
            part.copyTo(File(dest, final))
            part.delete()
            return final
        }

        override fun saved(
            name: String,
            folder: String?,
        ): SavedFile? {
            val file = File(dest, name)
            return if (file.isFile) SavedFile(file.length(), file.lastModified()) { file.inputStream() } else null
        }

        override fun folderTaken(name: String) = File(dest, name).exists()
    }

    private companion object {
        val FIRST = ByteArray(3_000) { it.toByte() }
        val SECOND = ByteArray(3_000) { (it + 1).toByte() }
    }
}
