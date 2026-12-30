package me.akshitbansal.edgepad.video

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun unit(type: Int) = byteArrayOf(0, 0, 0, 1, type.toByte(), 42)

private val keyframe = unit(0x67) + unit(0x68) + unit(0x65)
private val between = unit(0x41)

private class FakeMovie(
    var begins: Boolean = true,
    var writes: Boolean = true,
) : Movie {
    val times = mutableListOf<Long>()
    var closedKeeping: Boolean? = null

    override fun begin(
        sps: ByteArray,
        pps: ByteArray,
    ) = begins

    override fun write(
        data: ByteArray,
        from: Int,
        key: Boolean,
        us: Long,
    ): Boolean {
        if (writes) times += us
        return writes
    }

    override fun close(keep: Boolean): Boolean {
        closedKeeping = keep
        return keep
    }
}

class RecordingTest {
    @Test
    fun itWaitsForAKeyframeAndCountsFromIt() {
        val movie = FakeMovie()
        val recording = Recording(movie)
        recording.frame(between, 0, key = false, us = 5)
        assertEquals(Recording.State.WAITING, recording.state)
        recording.frame(keyframe, 0, key = true, us = 100)
        recording.frame(between, 0, key = false, us = 100)
        assertEquals(listOf(0L, 1L), movie.times)
        assertEquals(Recording.End.SAVED, recording.end())
        assertEquals(Recording.End.SAVED, recording.end())
        assertEquals(true, movie.closedKeeping)
    }

    @Test
    fun aRecordingWithNoPictureIsRemoved() {
        val movie = FakeMovie()
        assertEquals(Recording.End.EMPTY, Recording(movie).end())
        assertEquals(false, movie.closedKeeping)
    }

    @Test
    fun aFullDiskKeepsWhatIsThere() {
        val movie = FakeMovie()
        val recording = Recording(movie)
        recording.frame(keyframe, 0, key = true, us = 0)
        movie.writes = false
        assertEquals(false, recording.frame(between, 0, key = false, us = 9))
        assertEquals(Recording.State.ENDED, recording.state)
        assertEquals(Recording.End.SAVED, recording.end())
        assertEquals(true, movie.closedKeeping)
    }

    @Test
    fun aFileThatCannotBeMadeFails() {
        val recording = Recording(FakeMovie(begins = false))
        assertEquals(false, recording.frame(keyframe, 0, key = true, us = 0))
        assertEquals(Recording.End.FAILED, recording.end())
    }

    @Test
    fun parameterSetsAreFoundPastAHeader() {
        val sets = parameterSets(byteArrayOf(9, 9) + keyframe, 2)
        assertArrayEquals(unit(0x67), sets?.first)
        assertArrayEquals(unit(0x68), sets?.second)
        assertNull(parameterSets(between, 0))
    }
}
