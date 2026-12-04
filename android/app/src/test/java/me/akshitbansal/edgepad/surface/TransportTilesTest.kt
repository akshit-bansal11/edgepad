package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportTilesTest {
    @Test
    fun `the first style has no tile and the rest have ten centres`() {
        assertNull(TransportTiles.bounds(0))
        assertNull(TransportTiles.centres(0))
        for (style in 1 until STYLES) {
            assertNotNull(TransportTiles.bounds(style))
            assertEquals(TransportTiles.BUTTONS * 2, TransportTiles.centres(style)?.size)
            assertTrue(TransportTiles.playRadius(style) > 0f)
        }
    }

    @Test
    fun `play always has a rect`() {
        for (style in 0 until STYLES) {
            for (hidden in MASKS) {
                val r = rects(style, hidden, seek = true)
                assertTrue("style $style hidden $hidden", r[2] > r[0] && r[3] > r[1])
            }
        }
    }

    @Test
    fun `a hidden button has an empty rect`() {
        for (style in 0 until STYLES) {
            for ((bit, slot) in listOf(1 to 12, 2 to 4, 4 to 8, 8 to 16)) {
                val r = rects(style, bit, seek = true)
                for (i in slot until slot + 4) assertEquals("style $style bit $bit", 0f, r[i], 0f)
            }
        }
    }

    @Test
    fun `seek rects are empty when seeking is off`() {
        for (style in 0 until STYLES) {
            val r = rects(style, 0, seek = false)
            for (i in 12 until 20) assertEquals("style $style", 0f, r[i], 0f)
        }
    }

    @Test
    fun `every shown rect is at least a touch target square`() {
        val touch = Space.TOUCH * DENSITY
        for (style in 0 until STYLES) {
            for (scale in floatArrayOf(0.5f, 1f)) {
                val r = rects(style, 0, seek = true, scale = scale)
                for (at in 0 until PieceGeometry.TRANSPORT_RECTS step 4) {
                    assertTrue("style $style scale $scale slot $at", r[at + 2] - r[at] >= touch - EPS)
                    assertTrue("style $style scale $scale slot $at", r[at + 3] - r[at + 1] >= touch - EPS)
                }
            }
        }
    }

    @Test
    fun `the box holds every shown rect centre`() {
        val box = FloatArray(4)
        for (style in 0 until STYLES) {
            for (seek in listOf(false, true)) {
                PieceGeometry.transportBox(W, H, 0.5f, 0.5f, DENSITY, 1f, Space.TOUCH, box, seek, style)
                val r = rects(style, 0, seek)
                for (at in 0 until PieceGeometry.TRANSPORT_RECTS step 4) {
                    if (r[at + 2] <= r[at]) continue
                    val cx = (r[at] + r[at + 2]) / 2
                    val cy = (r[at + 1] + r[at + 3]) / 2
                    val where = "style $style seek $seek slot $at"
                    assertTrue(where, cx >= box[0] - EPS && cx <= box[2] + EPS)
                    assertTrue(where, cy >= box[1] - EPS && cy <= box[3] + EPS)
                }
            }
        }
    }

    private fun rects(
        style: Int,
        hidden: Int,
        seek: Boolean,
        scale: Float = 1f,
    ): FloatArray {
        val out = FloatArray(PieceGeometry.TRANSPORT_RECTS)
        PieceGeometry.transport(W, H, 0.5f, 0.5f, DENSITY, scale, Space.TOUCH, out, seek, style, hidden)
        return out
    }

    private companion object {
        const val STYLES = 10
        const val W = 1000f
        const val H = 2000f
        const val DENSITY = 2.75f
        const val EPS = 0.01f
        val MASKS = intArrayOf(0, 1, 2, 4, 8, 6, 15)
    }
}
