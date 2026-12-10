package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayRulesTest {
    @Test
    fun `style outside the list is the overlay's default style and one inside is kept`() {
        for (o in Overlay.entries) {
            val default = if (o == Overlay.NETWORK) 9 else 0
            assertEquals(default, OverlayRules.style(o, -1))
            assertEquals(default, OverlayRules.style(o, o.styles))
            assertEquals(default, OverlayRules.style(o, 999))
            for (i in 0 until o.styles) assertEquals(i, OverlayRules.style(o, i))
        }
    }

    @Test
    fun `there are 89 styles in all`() {
        assertEquals(89, Overlay.entries.sumOf { it.styles })
    }

    @Test
    fun `hideable order is the stored bit order`() {
        assertEquals(listOf(OverlayPart.DAY, OverlayPart.DATE), Overlay.CLOCK.hideable)
        assertEquals(
            listOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM, OverlayPart.GRAPH),
            Overlay.STATS.hideable,
        )
        assertEquals(listOf(OverlayPart.DOWNLOAD, OverlayPart.UPLOAD), Overlay.NETWORK.hideable)
        assertEquals(
            listOf(OverlayPart.APP_ICON, OverlayPart.APP_LINE, OverlayPart.PROGRESS),
            Overlay.NOW_PLAYING.hideable,
        )
        assertEquals(
            listOf(OverlayPart.SEEK_BACK, OverlayPart.PREVIOUS, OverlayPart.NEXT, OverlayPart.SEEK_FORWARD),
            Overlay.TRANSPORT.hideable,
        )
        assertEquals(listOf(OverlayPart.AGENT_LINE), Overlay.AI.hideable)
    }

    @Test
    fun `clean strips bits outside the hideable parts`() {
        assertEquals(3, OverlayRules.clean(Overlay.CLOCK, 0xFF))
        assertEquals(0, OverlayRules.clean(Overlay.AI, 2))
    }

    @Test
    fun `clean hides nothing when every keep-one part is hidden`() {
        assertEquals(0, OverlayRules.clean(Overlay.STATS, 0b01111))
        assertEquals(0, OverlayRules.clean(Overlay.STATS, 0xFF))
        assertEquals(0, OverlayRules.clean(Overlay.NETWORK, 0b11))
        assertEquals(0b10111, OverlayRules.clean(Overlay.STATS, 0b10111))
        assertEquals(0b01, OverlayRules.clean(Overlay.NETWORK, 0b01))
    }

    @Test
    fun `canHide refuses the last one of a keep-one group and a part that cannot hide`() {
        // Stats: CPU, GPU and RAM hidden (bits 0 to 2), so VRAM is the last one shown.
        assertFalse(OverlayRules.canHide(Overlay.STATS, 0b00111, OverlayPart.VRAM))
        assertTrue(OverlayRules.canHide(Overlay.STATS, 0b00111, OverlayPart.GRAPH))
        assertTrue(OverlayRules.canHide(Overlay.STATS, 0, OverlayPart.CPU))
        assertFalse(OverlayRules.canHide(Overlay.NETWORK, 0b01, OverlayPart.UPLOAD))
        assertTrue(OverlayRules.canHide(Overlay.NETWORK, 0, OverlayPart.UPLOAD))
        assertFalse(OverlayRules.canHide(Overlay.CLOCK, 0, OverlayPart.PROGRESS))
        assertTrue(OverlayRules.canHide(Overlay.CLOCK, 0, OverlayPart.DAY))
    }

    @Test
    fun `hiding then showing a part returns the original set`() {
        val hidden = OverlayRules.setShown(Overlay.STATS, 0b10000, OverlayPart.GPU, false)
        assertEquals(0b10010, hidden)
        assertFalse(OverlayRules.shows(Overlay.STATS, hidden, OverlayPart.GPU))
        assertEquals(0b10000, OverlayRules.setShown(Overlay.STATS, hidden, OverlayPart.GPU, true))
    }

    @Test
    fun `an illegal hide leaves the set as it was`() {
        assertEquals(0b00111, OverlayRules.setShown(Overlay.STATS, 0b00111, OverlayPart.VRAM, false))
        assertEquals(0, OverlayRules.setShown(Overlay.CLOCK, 0, OverlayPart.PROGRESS, false))
    }

    @Test
    fun `scale is kept between half and one and a half`() {
        assertEquals(0.5f, OverlayRules.scale(0.2f), 0f)
        assertEquals(1.5f, OverlayRules.scale(9f), 0f)
        assertEquals(1.2f, OverlayRules.scale(1.2f), 0f)
    }

    @Test
    fun `old media sizes carry over to both pieces in both orientations`() {
        val saved = mapOf("mediaScale" to 1.3f, "landscape.mediaScale" to 0.8f)
        val out = OverlayRules.migratedScales(saved::containsKey) { saved.getValue(it) }
        assertEquals(4, out.size)
        assertEquals(1.3f, out.getValue("piece.NOW_PLAYING.scale"), 0f)
        assertEquals(1.3f, out.getValue("piece.TRANSPORT.scale"), 0f)
        assertEquals(0.8f, out.getValue("landscape.piece.NOW_PLAYING.scale"), 0f)
        assertEquals(0.8f, out.getValue("landscape.piece.TRANSPORT.scale"), 0f)
    }

    @Test
    fun `a size a piece already has is not overwritten`() {
        val saved = mapOf("mediaScale" to 1.3f, "piece.TRANSPORT.scale" to 0.7f)
        val out = OverlayRules.migratedScales(saved::containsKey) { saved.getValue(it) }
        assertEquals(mapOf("piece.NOW_PLAYING.scale" to 1.3f), out)
    }

    @Test
    fun `no old key gives nothing and a wild one is clamped`() {
        assertTrue(OverlayRules.migratedScales({ false }, { 1f }).isEmpty())
        val wild = mapOf("mediaScale" to 9f)
        val out = OverlayRules.migratedScales(wild::containsKey) { wild.getValue(it) }
        assertEquals(1.5f, out.getValue("piece.NOW_PLAYING.scale"), 0f)
    }
}
