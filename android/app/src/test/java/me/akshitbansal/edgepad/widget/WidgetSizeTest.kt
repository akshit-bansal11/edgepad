package me.akshitbansal.edgepad.widget

import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayLook
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

class WidgetSizeTest {
    private val cap = OverlayBitmapRenderer.MAX_PIXELS

    @Test
    fun `the pixel cap holds from 40 to 800 dp at densities 1 to 4`() {
        for (w in 40..800 step 40) {
            for (h in 40..800 step 40) {
                for (d in 1..4) {
                    val px = OverlayBitmapRenderer.pxPerDp(w.toFloat(), h.toFloat(), d.toFloat(), cap)
                    val pixels = ceil(w * px).toLong() * ceil(h * px).toLong()
                    assertTrue("$w x $h at $d: $pixels", pixels <= OverlayBitmapRenderer.cap + w + h + 1)
                    assertTrue("$w x $h at $d", pixels * 4 < 1_000_000)
                    assertTrue(px <= d)
                }
            }
        }
    }

    @Test
    fun `tap rect fractions stay within 0 to 1`() {
        val look = OverlayLook(Overlay.TRANSPORT, style = 0, hidden = 0, scale = 1f)
        for ((w, h) in listOf(40f to 40f, 160f to 60f, 800f to 800f, 300f to 100f)) {
            val out = FloatArray(20)
            OverlayBitmapRenderer.tapRects(look, w, h, out)
            for (v in out) assertTrue("$w x $h: $v", v in 0f..1f)
        }
    }
}
