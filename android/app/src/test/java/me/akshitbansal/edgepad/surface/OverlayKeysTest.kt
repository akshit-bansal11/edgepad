package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test

/** The keys are a storage format: a rename loses every owner's saved overlays. */
class OverlayKeysTest {
    @Test
    fun `look keys are pinned`() {
        assertEquals("overlay.STATS.style", OverlayKeys.style(Overlay.STATS))
        assertEquals("overlay.STATS.hidden", OverlayKeys.hidden(Overlay.STATS))
        assertEquals("overlay.NOW_PLAYING.style", OverlayKeys.style(Overlay.NOW_PLAYING))
    }

    @Test
    fun `size keys keep the old widget and piece names`() {
        assertEquals("widget.SYSTEM.scale", OverlayKeys.scale(Overlay.STATS))
        assertEquals("widget.CLOCK.scale", OverlayKeys.scale(Overlay.CLOCK))
        assertEquals("piece.TRANSPORT.scale", OverlayKeys.scale(Overlay.TRANSPORT))
        assertEquals("piece.NOW_PLAYING.scale", OverlayKeys.scale(Overlay.NOW_PLAYING))
    }

    @Test
    fun `the names that build the position keys are unchanged`() {
        // Settings builds widget.<NAME>.x and piece.<NAME>.y from these names.
        assertEquals(listOf("CLOCK", "SYSTEM", "NETWORK", "AI"), SurfaceWidget.entries.map { it.name })
        assertEquals(listOf("NOW_PLAYING", "TRANSPORT"), MediaPiece.entries.map { it.name })
        assertEquals(
            listOf("CLOCK", "STATS", "NETWORK", "NOW_PLAYING", "TRANSPORT", "AI"),
            Overlay.entries.map { it.name },
        )
    }
}
