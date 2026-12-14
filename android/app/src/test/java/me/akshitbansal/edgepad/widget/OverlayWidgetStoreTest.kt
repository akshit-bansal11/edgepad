package me.akshitbansal.edgepad.widget

import me.akshitbansal.edgepad.surface.ClockHours
import me.akshitbansal.edgepad.surface.KeyValues
import me.akshitbansal.edgepad.surface.LookCodec
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayFont
import me.akshitbansal.edgepad.surface.OverlayLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayWidgetStoreTest {
    private class MapValues(
        val map: MutableMap<String, Any?> = HashMap(),
    ) : KeyValues {
        override fun has(k: String) = map.containsKey(k)

        override fun int(
            k: String,
            d: Int,
        ) = map[k] as? Int ?: d

        override fun float(
            k: String,
            d: Float,
        ) = map[k] as? Float ?: d
    }

    private fun save(
        values: MapValues,
        id: Int,
        look: OverlayLook,
    ) {
        for ((k, v) in LookCodec.writes(look, OverlayWidgetStore.prefix(id))) {
            if (v == null) values.map.remove(k) else values.map[k] = v
        }
    }

    private fun load(
        values: MapValues,
        id: Int,
        o: Overlay,
    ) = LookCodec.read(o, OverlayWidgetStore.prefix(id), 1f, values)

    private fun look(
        style: Int,
        font: OverlayFont,
        hours: ClockHours,
    ) = OverlayLook(Overlay.CLOCK, style = style, hidden = 0, scale = 1f, font = font, fontSize = 1.2f, hours = hours)

    @Test
    fun `a look round-trips through the store keys`() {
        val values = MapValues()
        save(values, 7, look(3, OverlayFont.OUTFIT, ClockHours.H12))
        val back = load(values, 7, Overlay.CLOCK)
        assertEquals(3, back.style)
        assertEquals(OverlayFont.OUTFIT, back.font)
        assertEquals(ClockHours.H12, back.hours)
        assertEquals(1.2f, back.fontSize, 0.001f)
    }

    @Test
    fun `two ids stay independent`() {
        val values = MapValues()
        save(values, 1, look(2, OverlayFont.INTER, ClockHours.H12))
        save(values, 2, look(5, OverlayFont.MANROPE, ClockHours.H24))
        assertEquals(2, load(values, 1, Overlay.CLOCK).style)
        assertEquals(OverlayFont.INTER, load(values, 1, Overlay.CLOCK).font)
        assertEquals(5, load(values, 2, Overlay.CLOCK).style)
        assertEquals(ClockHours.H24, load(values, 2, Overlay.CLOCK).hours)
    }

    @Test
    fun `delete removes every key of the id and no other`() {
        val values = MapValues()
        save(values, 1, look(2, OverlayFont.INTER, ClockHours.H12))
        save(values, 11, look(5, OverlayFont.MANROPE, ClockHours.H12))
        values.map[OverlayWidgetStore.prefix(1) + "overlay"] = "CLOCK"
        val doomed = OverlayWidgetStore.keysOf(1, values.map.keys)
        assertTrue(doomed.size > 1)
        assertTrue(doomed.all { it.startsWith("w.1.") })
        values.map.keys.removeAll(doomed.toSet())
        assertTrue(values.map.keys.none { it.startsWith("w.1.") })
        assertTrue(values.map.keys.any { it.startsWith("w.11.") })
    }
}
