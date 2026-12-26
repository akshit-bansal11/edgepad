package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportMotionTest {
    private val motion = TransportMotion()

    @Test
    fun `play turns into pause from start to end`() {
        assertEquals(0f, motion.shape(false, 1_000), EPS)
        assertEquals(0f, motion.shape(true, 2_000), EPS)
        val middle = motion.shape(true, 2_120)
        assertTrue(middle > 0f && middle < 1f)
        assertTrue(motion.running(2_120))
        assertEquals(1f, motion.shape(true, 2_240), EPS)
        assertFalse(motion.running(2_240))
    }

    @Test
    fun `the glyph's halves are a triangle's at one end and two bars at the other`() {
        val at = FloatArray(TransportMotion.POINTS)
        TransportMotion.points(0f, at)
        assertEquals(-5f, at[0], EPS)
        assertEquals(1.5f, at[2], EPS)
        TransportMotion.points(0.5f, at)
        assertEquals(-6f, at[0], EPS)
        TransportMotion.points(1f, at)
        // The bars' inner edges: 5 apart, 3.5 once the stroke is on them.
        assertEquals(5f, at[8] - at[2], EPS)
    }

    @Test
    fun `a change back starts from where the glyph is`() {
        motion.shape(false, 1_000)
        motion.shape(true, 2_000)
        val middle = motion.shape(true, 2_060)
        assertEquals(middle, motion.shape(false, 2_060), EPS)
    }

    @Test
    fun `a second tap starts the motion over`() {
        motion.press(1, 1_000)
        val early = motion.move(1, 1_040)
        assertTrue(motion.move(1, 1_200) > early)
        motion.press(1, 1_200)
        assertEquals(0f, motion.move(1, 1_200), EPS)
        assertEquals(early, motion.move(1, 1_240), EPS)
        assertEquals(1f, motion.dip(1, 1_200), EPS)
        assertTrue(motion.dip(1, 1_230) < 1f)
        assertEquals(0f, motion.move(3, 1_240), EPS)
        assertFalse(motion.running(1_440))
    }

    @Test
    fun `nothing moves when animations are removed`() {
        motion.animate = false
        motion.shape(false, 1_000)
        motion.press(2, 2_000)
        assertEquals(1f, motion.shape(true, 2_001), EPS)
        assertEquals(1f, motion.dip(2, 2_030), EPS)
        assertEquals(0f, motion.move(2, 2_030), EPS)
        assertFalse(motion.running(2_030))
    }

    @Test
    fun `a held button fades only when animations are removed`() {
        motion.press(1, 1_000)
        assertEquals(1f, motion.opacity(1), EPS)
        motion.animate = false
        assertEquals(0.6f, motion.opacity(1), EPS)
        assertEquals(1f, motion.opacity(3), EPS)
        motion.release()
        assertEquals(1f, motion.opacity(1), EPS)
    }

    @Test
    fun `seconds of three digits are set smaller`() {
        assertEquals(13f, TransportTiles.seekTextSize(5.toString()), EPS)
        assertEquals(13f, TransportTiles.seekTextSize(30.toString()), EPS)
        assertEquals(9.5f, TransportTiles.seekTextSize(120.toString()), EPS)
    }

    private companion object {
        const val EPS = 0.001f
    }
}
