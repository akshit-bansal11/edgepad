package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LatestFrameTest {
    private val acked = mutableListOf<Int>()
    private var asked = 0
    private val latest = LatestFrame(ack = { acked += it }, askKeyframe = { asked++ })

    private fun offer(
        seq: Int,
        key: Boolean = false,
    ) = latest.offer(LatestFrame.Picture(seq, key, ByteArray(0)))

    @Test
    fun nothingIsDecodedBeforeAKeyframe() {
        offer(1)
        assertNull(latest.take())
        offer(2, key = true)
        assertEquals(2, latest.take()?.seq)
        assertEquals(listOf(1), acked)
        assertEquals(0, asked)
    }

    @Test
    fun aSecondWaitingPictureDropsBothAndAsksOnce() {
        offer(1, key = true)
        latest.take()
        offer(2)
        offer(3)
        offer(4)
        assertNull(latest.take())
        assertEquals(listOf(2, 3, 4), acked)
        assertEquals(1, asked)
    }

    @Test
    fun aKeyframeReplacesWhatWaits() {
        offer(1, key = true)
        offer(2, key = true)
        assertEquals(2, latest.take()?.seq)
        assertEquals(listOf(1), acked)
        assertEquals(0, asked)
    }
}
