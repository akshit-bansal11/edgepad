package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportTilesTest {
    @Test
    fun `plain keeps the gap formula in a row and the rest have ten centres`() {
        assertNull(TransportTiles.bounds(0))
        assertNull(TransportTiles.centres(0))
        for (style in 0 until STYLES) {
            assertTrue(TransportTiles.playRadius(style) > 0f)
            if (style == 0) continue
            assertNotNull(TransportTiles.bounds(style))
            assertEquals(TransportTiles.BUTTONS * 2, TransportTiles.centres(style)?.size)
        }
    }

    @Test
    fun `every style has a tile and centres in both layouts`() {
        for (style in 0 until STYLES) {
            for (layout in OverlayLayout.entries) {
                val look = look(style, 0, layout)
                val box = TransportTiles.bounds(look)
                assertTrue("style $style $layout", box.width > 0f && box.height > 0f)
                assertEquals(TransportTiles.BUTTONS * 2, TransportTiles.centres(look)?.size)
            }
        }
    }

    @Test
    fun `stacked turns the row a quarter`() {
        for (style in 0 until STYLES) {
            // Two rows keeps its chips upright, so its stacked box is not the row's box turned.
            if (style == TWO_ROWS) continue
            for (hidden in 0 until HIDDEN_SETS) {
                val row = TransportTiles.bounds(look(style, hidden, OverlayLayout.ONE_LINE))
                val stacked = TransportTiles.bounds(look(style, hidden, OverlayLayout.STACKED))
                val where = "style $style hidden $hidden"
                assertEquals(where, row.width, stacked.height, EPS)
                assertEquals(where, row.height, stacked.width, EPS)
            }
        }
    }

    @Test
    fun `hit rects sit inside the bitmap and never overlap`() {
        val out = FloatArray(TransportTiles.HIT_FLOATS)
        for (style in 0 until STYLES) {
            for (layout in OverlayLayout.entries) {
                for (hidden in 0 until HIDDEN_SETS) {
                    val look = look(style, hidden, layout)
                    val box = TransportTiles.bounds(look)
                    for ((w, h) in listOf(box.width * 3 to box.height * 3, 500f to 500f)) {
                        TransportTiles.hitRects(look, w, h, out)
                        checkRects(out, w, h, "style $style $layout hidden $hidden ${w}x$h")
                    }
                }
            }
        }
    }

    @Test
    fun `a button the look leaves out has an empty hit rect`() {
        val out = FloatArray(TransportTiles.HIT_FLOATS)
        for (style in 0 until STYLES) {
            for ((bit, button) in listOf(1 to 0, 2 to 1, 4 to 3, 8 to 4)) {
                TransportTiles.hitRects(look(style, bit, OverlayLayout.ONE_LINE), W, H, out)
                for (i in button * 4 until button * 4 + 4) assertEquals("style $style bit $bit", 0f, out[i], 0f)
            }
            TransportTiles.hitRects(look(style, 0, OverlayLayout.ONE_LINE), W, H, out)
            val seek = out[2] > out[0]
            assertEquals("style $style", TransportTiles.hasSeek(style), seek)
        }
        assertFalse(TransportTiles.hasSeek(JUST_THREE))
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
                    // Just three has no seek pair: its rects are empty.
                    if (r[at + 2] <= r[at]) continue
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
                val boxLook = look(style, 0, OverlayLayout.ONE_LINE)
                PieceGeometry.transportBox(W, H, 0.5f, 0.5f, DENSITY, 1f, box, seek, boxLook)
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

    private fun checkRects(
        r: FloatArray,
        w: Float,
        h: Float,
        where: String,
    ) {
        for (a in 0 until TransportTiles.BUTTONS) {
            val i = a * 4
            if (r[i + 2] <= r[i]) continue
            assertTrue(where, r[i] >= -EPS && r[i + 1] >= -EPS && r[i + 2] <= w + EPS && r[i + 3] <= h + EPS)
            for (b in a + 1 until TransportTiles.BUTTONS) {
                val j = b * 4
                if (r[j + 2] <= r[j]) continue
                val apartX = r[i + 2] <= r[j] + EPS || r[j + 2] <= r[i] + EPS
                val apartY = r[i + 3] <= r[j + 1] + EPS || r[j + 3] <= r[i + 1] + EPS
                assertTrue("$where buttons $a and $b", apartX || apartY)
            }
        }
        assertTrue(where, r[PLAY_AT + 2] > r[PLAY_AT])
    }

    private fun look(
        style: Int,
        hidden: Int,
        layout: OverlayLayout,
    ): OverlayLook = OverlayLook(Overlay.TRANSPORT, style, hidden, 1f, layout = layout)

    private fun rects(
        style: Int,
        hidden: Int,
        seek: Boolean,
        scale: Float = 1f,
    ): FloatArray {
        val out = FloatArray(PieceGeometry.TRANSPORT_RECTS)
        val shown = look(style, hidden, OverlayLayout.ONE_LINE)
        PieceGeometry.transport(W, H, 0.5f, 0.5f, DENSITY, scale, Space.TOUCH, out, seek, shown)
        return out
    }

    private companion object {
        const val STYLES = TransportTiles.STYLES
        const val TWO_ROWS = 10
        const val JUST_THREE = 11
        const val HIDDEN_SETS = 16
        const val PLAY_AT = 8
        const val W = 1000f
        const val H = 2000f
        const val DENSITY = 2.75f
        const val EPS = 0.01f
        val MASKS = intArrayOf(0, 1, 2, 4, 8, 6, 15)
    }
}
