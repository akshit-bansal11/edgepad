package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.Space
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayPlacementTest {
    private val out = FloatArray(2)

    @Test
    fun `an interior centre is untouched`() {
        OverlayPlacement.clampCentre(0.5f, 0.5f, 100f, 50f, 1000f, 2000f, 80f, out)
        assertEquals(500f, out[0], EPS)
        assertEquals(1000f, out[1], EPS)
    }

    @Test
    fun `x stays between the two halves`() {
        OverlayPlacement.clampCentre(0f, 0.5f, 100f, 50f, 1000f, 2000f, 80f, out)
        assertEquals(100f, out[0], EPS)
        OverlayPlacement.clampCentre(1f, 0.5f, 100f, 50f, 1000f, 2000f, 80f, out)
        assertEquals(900f, out[0], EPS)
    }

    @Test
    fun `y stops at the floor above the bottom inset and at the top half`() {
        OverlayPlacement.clampCentre(0.5f, 1f, 100f, 50f, 1000f, 2000f, 80f, out)
        // 2000 - 50 - 80
        assertEquals(1870f, out[1], EPS)
        OverlayPlacement.clampCentre(0.5f, 0f, 100f, 50f, 1000f, 2000f, 80f, out)
        assertEquals(50f, out[1], EPS)
    }

    @Test
    fun `a box wider or taller than the room sits on its own half`() {
        OverlayPlacement.clampCentre(0.9f, 0.9f, 600f, 1100f, 1000f, 2000f, 80f, out)
        assertEquals(600f, out[0], EPS)
        assertEquals(1100f, out[1], EPS)
    }

    @Test
    fun `fractions are the clamped centre over the extent`() {
        OverlayPlacement.clampCentre(1f, 1f, 100f, 50f, 1000f, 2000f, 80f, out)
        val cx = out[0]
        val cy = out[1]
        OverlayPlacement.clampFractions(1f, 1f, 100f, 50f, 1000f, 2000f, 80f, out)
        assertEquals(cx / 1000f, out[0], EPS)
        assertEquals(cy / 2000f, out[1], EPS)
    }

    @Test
    fun `the inset is the navigation bar plus twelve dp`() {
        // 48 + 12 * 2.75 = 48 + 33
        assertEquals(81f, OverlayPlacement.bottomInsetPx(48, 2.75f), EPS)
    }

    @Test
    fun `a bottom stat box lands where the old surface formula put it`() {
        // 360 x 800 dp at 2.75: w = 990, h = 2200. A 62 dp box is 170.5 px, half 85.25. Inset 81.
        // Old formula: cy <= h - halfH - bottomInset = 2200 - 85.25 - 81 = 2033.75.
        val inset = OverlayPlacement.bottomInsetPx(48, 2.75f)
        OverlayPlacement.clampCentre(0.5f, 1f, 100f, 85.25f, 990f, 2200f, inset, out)
        assertEquals(2033.75f, out[1], EPS)
    }

    @Test
    fun `default places are not moved, apart from the landscape transport`() {
        for (density in floatArrayOf(1f, 2.75f)) {
            val inset = OverlayPlacement.bottomInsetPx(0, density)
            for ((wDp, hDp) in SCREENS) {
                val w = wDp * density
                val h = hDp * density
                val landscape = w > h
                for (o in Overlay.entries) {
                    // NOTE: the transport default (0.9 of a 360 dp tall screen) sits 2 dp under the floor.
                    if (landscape && o == Overlay.TRANSPORT) continue
                    val fx: Float
                    val fy: Float
                    val box = FloatArray(4)
                    val widget = o.widget
                    val piece = o.piece
                    if (widget != null) {
                        fx = if (landscape) widget.landscapeX else widget.portraitX
                        fy = if (landscape) widget.landscapeY else widget.portraitY
                        val (bw, bh) = WidgetPainter.boxSize(widget, w, h, density)
                        box[2] = bw
                        box[3] = bh
                    } else {
                        checkNotNull(piece)
                        fx = piece.defaultX
                        fy = if (landscape) piece.landscapeY else piece.defaultY
                        if (piece == MediaPiece.NOW_PLAYING) {
                            PieceGeometry.nowPlayingStyled(w, h, fx, fy, density, 1f, 0, box)
                        } else {
                            PieceGeometry.transportBox(w, h, fx, fy, density, 1f, Space.TOUCH, box)
                        }
                        box[2] -= box[0]
                        box[3] -= box[1]
                    }
                    OverlayPlacement.clampFractions(fx, fy, box[2] / 2, box[3] / 2, w, h, inset, out)
                    val where = "$o on $wDp x $hDp dp at $density"
                    assertEquals("$where x", fx, out[0], EPS)
                    assertEquals("$where y", fy, out[1], EPS)
                }
            }
        }
    }

    private companion object {
        const val EPS = 0.001f
        val SCREENS =
            listOf(
                360f to 640f,
                360f to 780f,
                411f to 890f,
                640f to 360f,
                800f to 360f,
                915f to 412f,
            )
    }
}
