package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayPlacementTest {
    private val out = FloatArray(2)

    @Test
    fun `a wide row at the bottom goes above the corner words and a narrow one stays`() {
        assertEquals(697f, OverlayPlacement.aboveCorners(180f, 720f, 119f, 25f, 360f, 800f, 76f, 78f), EPS)
        assertEquals(720f, OverlayPlacement.aboveCorners(180f, 720f, 90f, 25f, 360f, 800f, 76f, 78f), EPS)
        assertEquals(400f, OverlayPlacement.aboveCorners(180f, 400f, 119f, 25f, 360f, 800f, 76f, 78f), EPS)
    }

    @Test
    fun `an interior centre is untouched`() {
        OverlayPlacement.clampCentre(0.5f, 0.5f, 100f, 50f, 1000f, 2000f, out)
        assertEquals(500f, out[0], EPS)
        assertEquals(1000f, out[1], EPS)
    }

    @Test
    fun `x stays between the two halves`() {
        OverlayPlacement.clampCentre(0f, 0.5f, 100f, 50f, 1000f, 2000f, out)
        assertEquals(100f, out[0], EPS)
        OverlayPlacement.clampCentre(1f, 0.5f, 100f, 50f, 1000f, 2000f, out)
        assertEquals(900f, out[0], EPS)
    }

    @Test
    fun `y reaches the bottom edge and the top half`() {
        OverlayPlacement.clampCentre(0.5f, 1f, 100f, 50f, 1000f, 2000f, out)
        assertEquals(1950f, out[1], EPS)
        OverlayPlacement.clampCentre(0.5f, 0f, 100f, 50f, 1000f, 2000f, out)
        assertEquals(50f, out[1], EPS)
    }

    @Test
    fun `a box wider or taller than the room sits on its own half`() {
        OverlayPlacement.clampCentre(0.9f, 0.9f, 600f, 1100f, 1000f, 2000f, out)
        assertEquals(600f, out[0], EPS)
        assertEquals(1100f, out[1], EPS)
    }

    @Test
    fun `fractions are the clamped centre over the extent`() {
        OverlayPlacement.clampCentre(1f, 1f, 100f, 50f, 1000f, 2000f, out)
        val cx = out[0]
        val cy = out[1]
        OverlayPlacement.clampFractions(1f, 1f, 100f, 50f, 1000f, 2000f, out)
        assertEquals(cx / 1000f, out[0], EPS)
        assertEquals(cy / 2000f, out[1], EPS)
    }

    @Test
    fun `default places are not moved`() {
        for (density in floatArrayOf(1f, 2.75f)) {
            for ((wDp, hDp) in SCREENS) {
                val w = wDp * density
                val h = hDp * density
                val landscape = w > h
                for (o in Overlay.entries) {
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
                            PieceGeometry.transportBox(w, h, fx, fy, density, 1f, box)
                        }
                        box[2] -= box[0]
                        box[3] -= box[1]
                    }
                    OverlayPlacement.clampFractions(fx, fy, box[2] / 2, box[3] / 2, w, h, out)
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
