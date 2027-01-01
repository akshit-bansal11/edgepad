package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.blob.ClipboardContent
import me.akshitbansal.edgepad.link.blob.ClipboardSync
import me.akshitbansal.edgepad.protocol.BlobKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the app may touch the clipboard, over a fake one: nothing is read or listened for while stopped. */
class ClipboardBridgeTest {
    private val device = FakeDevice()
    private val bridge = ClipboardBridge(device)
    private var changes = 0

    init {
        bridge.onChanged = { changes++ }
    }

    @Test
    fun nothingIsReadWhileStopped() {
        device.current = ClipboardContent(BlobKind.CLIP_TEXT, "x".toByteArray())

        assertNull(bridge.read())
        assertEquals(0, device.reads)
    }

    @Test
    fun readsPassThroughWhileStarted() {
        device.current = ClipboardContent(BlobKind.CLIP_TEXT, "x".toByteArray())
        bridge.start()

        assertNotNull(bridge.read())
        assertEquals(1, device.reads)
    }

    @Test
    fun stoppingStopsReading() {
        device.current = ClipboardContent(BlobKind.CLIP_TEXT, "x".toByteArray())
        bridge.start()
        bridge.stop()

        assertNull(bridge.read())
        assertEquals(0, device.reads)
    }

    @Test
    fun aClipFromTheLaptopIsWrittenWhileStoppedAndNeverRead() {
        val content = ClipboardContent(BlobKind.CLIP_TEXT, "from the laptop".toByteArray())

        bridge.write(content)

        assertEquals(listOf(content), device.writes)
        assertEquals(1, device.settles)
        assertEquals(0, device.reads)
    }

    @Test
    fun listeningIsOnlyBetweenStartAndStop() {
        assertFalse(device.listening)
        bridge.start()
        assertTrue(device.listening)
        bridge.start()
        assertEquals(1, device.listenCalls)
        bridge.stop()
        assertFalse(device.listening)
    }

    @Test
    fun aChangeWhileStartedReachesTheSync() {
        bridge.start()

        device.change()

        assertEquals(1, changes)
    }

    @Test
    fun aChangeAfterStopReachesNothing() {
        bridge.start()
        bridge.stop()

        device.change()

        assertEquals(0, changes)
    }

    @Test
    fun theFocusReadIsOnlyAskedForWhileStarted() {
        bridge.focused()
        assertEquals(0, changes)

        bridge.start()
        bridge.focused()
        assertEquals(1, changes)
    }

    @Test
    fun settlingGoesToTheDevice() {
        bridge.settle()

        assertEquals(1, device.settles)
    }

    @Test
    fun aPngIsToldFromAnythingElse() {
        val png = byteArrayOf(-119, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0)

        assertTrue(isPngSignature(png))
        assertFalse(isPngSignature(byteArrayOf(-1, -40, -1, -32, 0, 16, 74, 70, 73, 70)))
        assertFalse(isPngSignature(png.copyOf(4)))
        assertFalse(isPngSignature(ByteArray(0)))
    }

    // A photo came to more than the cap, and was dropped without a word: the owner's report on build 60.
    @Test
    fun aPictureOverTheCapIsShrunkUntilItFits() {
        val fitted = fittedEncoding(100) { scale -> ByteArray((1000 * scale * scale).toInt()) }

        assertNotNull(fitted)
        assertTrue(fitted!!.size in 50..100)
    }

    @Test
    fun aPictureWithinTheCapKeepsItsSize() {
        val scales = ArrayList<Double>()

        fittedEncoding(100) { scale -> ByteArray(100).also { scales.add(scale) } }

        assertEquals(listOf(1.0), scales)
    }

    @Test
    fun aPictureThatNeverFitsIsNotSent() {
        assertNull(fittedEncoding(100) { ByteArray(101) })
    }

    @Test
    fun aHugePictureIsDecodedSmallerAndASmallOneIsNot() {
        val scale = decodeScale(4000, 3000)

        assertEquals(1.0, decodeScale(100, 100), 0.0)
        assertEquals(2309, scaled(4000, scale))
        assertEquals(1732, scaled(3000, scale))
    }

    @Test
    fun aSideNeverScalesToNothing() {
        assertEquals(1, scaled(1, 0.001))
    }

    @Test
    fun aReadStopsAtItsCap() {
        assertEquals(3, readCapped(ByteArray(3).inputStream(), 3)?.size)
        assertNull(readCapped(ByteArray(4).inputStream(), 3))
    }

    @Test
    fun aClipThatIsTooLargeIsSaidOnce() {
        var said = 0
        val once = OncePerClip { said++ }
        once.say(1L)
        once.say(1L)
        assertEquals(1, said)
        once.say(2L)
        assertEquals(2, said)
    }

    @Test
    fun aTapSendsWhatIsThereWithinTheLimits() {
        fun text(value: String) = checked(ClipboardContent(BlobKind.CLIP_TEXT, value.toByteArray()))

        assertTrue(text("x") is Copied.Ready)
        assertEquals(Copied.Empty, checked(null))
        assertEquals(Copied.Empty, text(" \n"))
        assertEquals(Copied.TooLong, text("x".repeat(ClipboardSync.MAX_TEXT_BYTES.toInt() + 1)))
        val tooBig = ByteArray(ClipboardSync.MAX_IMAGE_BYTES.toInt() + 1)
        assertEquals(Copied.Empty, checked(ClipboardContent(BlobKind.CLIP_IMAGE, tooBig)))
    }

    @Test
    fun aTapNeverSendsASensitiveCopy() {
        val secret = ClipboardContent(BlobKind.CLIP_TEXT, "hunter2".toByteArray(), sensitive = true)

        assertEquals(Copied.Private, checked(secret))
    }

    private class FakeDevice : ClipboardDevice {
        var current: ClipboardContent? = null
        val writes = ArrayList<ClipboardContent>()
        var reads = 0
        var settles = 0
        var listenCalls = 0
        private var callback: (() -> Unit)? = null

        val listening: Boolean get() = callback != null

        override fun read(): ClipboardContent? {
            reads++
            return current
        }

        override fun write(content: ClipboardContent) {
            writes.add(content)
        }

        override fun listen(onChanged: (() -> Unit)?) {
            listenCalls++
            callback = onChanged
        }

        override fun settle() {
            settles++
        }

        /** The platform's change notification, which only arrives while something is listening. */
        fun change() {
            callback?.invoke()
        }
    }
}
