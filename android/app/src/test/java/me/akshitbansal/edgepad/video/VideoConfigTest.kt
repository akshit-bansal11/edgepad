package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoConfigTest {
    private fun payload(
        width: Int,
        height: Int,
        fps: Int,
    ) = byteArrayOf(width.toByte(), (width shr 8).toByte(), height.toByte(), (height shr 8).toByte(), fps.toByte())

    @Test
    fun aGoodConfigIsRead() {
        val config = checkNotNull(VideoConfig.parse(payload(1280, 720, 30)))
        assertEquals(1280, config.width)
        assertEquals(720, config.height)
        assertEquals(30, config.fps)
    }

    @Test
    fun theLimitsThemselvesAreTaken() {
        checkNotNull(VideoConfig.parse(payload(160, 4096, 1)))
        checkNotNull(VideoConfig.parse(payload(4096, 160, 120)))
    }

    @Test
    fun anythingOutsideThemIsRefused() {
        assertNull(VideoConfig.parse(payload(158, 720, 30)))
        assertNull(VideoConfig.parse(payload(1280, 4098, 30)))
        assertNull(VideoConfig.parse(payload(1281, 720, 30)))
        assertNull(VideoConfig.parse(payload(1280, 719, 30)))
        assertNull(VideoConfig.parse(payload(65535, 720, 30)))
        assertNull(VideoConfig.parse(payload(1280, 720, 0)))
        assertNull(VideoConfig.parse(payload(1280, 720, 121)))
        assertNull(VideoConfig.parse(payload(1280, 720, 255)))
        assertNull(VideoConfig.parse(ByteArray(4)))
    }
}
