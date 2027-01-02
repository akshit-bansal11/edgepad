package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayDrawnTest {
    @Test
    fun `every style draws only parts the overlay can hide, and its keep-one parts`() {
        for (o in Overlay.entries) {
            for (style in 0 until o.styles) {
                val drawn = OverlayCatalogue.drawn(o, style)
                assertTrue(o.hideable.containsAll(drawn))
                assertTrue(drawn.containsAll(o.keepOne))
            }
        }
    }

    @Test
    fun `a style offers no switch for what it does not draw`() {
        assertFalse(OverlayPart.DATE in OverlayCatalogue.drawn(Overlay.CLOCK, 9))
        assertTrue(OverlayPart.GRAPH in OverlayCatalogue.drawn(Overlay.STATS, 0))
        assertFalse(OverlayPart.GRAPH in OverlayCatalogue.drawn(Overlay.STATS, 1))
        assertFalse(OverlayPart.SEEK_BACK in OverlayCatalogue.drawn(Overlay.TRANSPORT, 11))
    }
}
