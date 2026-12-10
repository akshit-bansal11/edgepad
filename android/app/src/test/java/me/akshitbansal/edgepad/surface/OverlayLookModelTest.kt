package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayLookModelTest {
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

        fun apply(writes: Map<String, Any?>) {
            for ((k, v) in writes) if (v == null) map.remove(k) else map[k] = v
        }
    }

    private fun prefix(o: Overlay) = "overlay.${o.name}."

    private fun read(
        o: Overlay,
        values: MapValues = MapValues(),
        scale: Float = 1f,
    ) = LookCodec.read(o, prefix(o), scale, values)

    @Test
    fun `style counts are 11, 21, 21, 11, 13 and 12`() {
        assertEquals(11, OverlayCatalogue.count(Overlay.CLOCK))
        assertEquals(21, OverlayCatalogue.count(Overlay.STATS))
        assertEquals(21, OverlayCatalogue.count(Overlay.NETWORK))
        assertEquals(11, OverlayCatalogue.count(Overlay.NOW_PLAYING))
        assertEquals(13, OverlayCatalogue.count(Overlay.TRANSPORT))
        assertEquals(12, OverlayCatalogue.count(Overlay.AI))
    }

    @Test
    fun `style ids are unique inside each overlay`() {
        for (o in Overlay.entries) {
            val ids = OverlayCatalogue.styles(o).map { it.id }
            assertEquals(o.name, ids.size, ids.toSet().size)
        }
    }

    @Test
    fun `stats and network share one style list`() {
        assertSame(OverlayCatalogue.styles(Overlay.STATS), OverlayCatalogue.styles(Overlay.NETWORK))
    }

    @Test
    fun `default style is the first, except network at 9`() {
        for (o in Overlay.entries) {
            assertEquals(o.name, if (o == Overlay.NETWORK) 9 else 0, OverlayCatalogue.defaultStyle(o))
        }
    }

    @Test
    fun `an untouched install reads as today's look`() {
        for (o in Overlay.entries) {
            val look = read(o)
            val style = OverlayCatalogue.defaultStyle(o)
            assertEquals(style, look.style)
            assertEquals(0, look.hidden)
            assertEquals(OverlayFont.LATO, look.font)
            assertEquals(1f, look.fontSize, 0f)
            assertEquals(OverlayCatalogue.defaultLayout(o, style), look.layout)
            assertEquals(ClockHours.H24, look.hours)
            assertTrue(look.colours.all { it == 0 })
        }
    }

    @Test
    fun `absent layout reads as the style's catalogue default`() {
        for (o in Overlay.entries) {
            for (i in 0 until OverlayCatalogue.count(o)) {
                val values = MapValues(mutableMapOf(prefix(o) + "style" to i))
                assertEquals("$o $i", OverlayCatalogue.styles(o)[i].defaultLayout, read(o, values).layout)
            }
        }
    }

    @Test
    fun `stored layout wins over the style's default`() {
        val values = MapValues(mutableMapOf("overlay.CLOCK.style" to 3, "overlay.CLOCK.layout" to 0))
        assertEquals(OverlayLayout.STACKED, read(Overlay.CLOCK, values).layout)
        values.map["overlay.CLOCK.layout"] = 1
        assertEquals(OverlayLayout.ONE_LINE, read(Overlay.CLOCK, values).layout)
    }

    @Test
    fun `colours has one entry per catalogue colour`() {
        for (o in Overlay.entries) assertEquals(o.name, OverlayCatalogue.colours(o).size, read(o).colours.size)
    }

    @Test
    fun `font size is kept between 0_70 and 1_40`() {
        val low = MapValues(mutableMapOf("overlay.CLOCK.fontSize" to 0.1f))
        val high = MapValues(mutableMapOf("overlay.CLOCK.fontSize" to 9f))
        val mid = MapValues(mutableMapOf("overlay.CLOCK.fontSize" to 1.15f))
        assertEquals(0.7f, read(Overlay.CLOCK, low).fontSize, 0f)
        assertEquals(1.4f, read(Overlay.CLOCK, high).fontSize, 0f)
        assertEquals(1.15f, read(Overlay.CLOCK, mid).fontSize, 0f)
    }

    @Test
    fun `unknown font id reads as Lato and known ids are kept`() {
        for (f in OverlayFont.entries) {
            val values = MapValues(mutableMapOf("overlay.AI.font" to f.id))
            assertEquals(f, read(Overlay.AI, values).font)
        }
        for (bad in listOf(-1, 6, 99)) {
            val values = MapValues(mutableMapOf("overlay.AI.font" to bad))
            assertEquals(OverlayFont.LATO, read(Overlay.AI, values).font)
        }
    }

    @Test
    fun `font ids are stored 0 to 5 in order`() {
        assertEquals(
            listOf(OverlayFont.LATO, OverlayFont.INTER, OverlayFont.MANROPE),
            (0..2).map { OverlayFont.of(it) },
        )
        assertEquals(OverlayFont.SPACE_GROTESK, OverlayFont.of(3))
        assertEquals(OverlayFont.OUTFIT, OverlayFont.of(4))
        assertEquals(OverlayFont.JETBRAINS_MONO, OverlayFont.of(5))
    }

    @Test
    fun `every field round-trips for every style of every overlay`() {
        for (o in Overlay.entries) {
            val parts = OverlayCatalogue.colours(o)
            for (style in 0 until OverlayCatalogue.count(o)) {
                for (layout in OverlayLayout.entries) {
                    val picked = IntArray(parts.size) { if (it % 2 == 0) ACCENT_TOKEN else 0xFF112233.toInt() + it }
                    val look =
                        OverlayLook(
                            overlay = o,
                            style = style,
                            hidden = 1,
                            scale = 1.2f,
                            font = OverlayFont.OUTFIT,
                            fontSize = 1.25f,
                            layout = layout,
                            hours = ClockHours.H12,
                            colours = picked,
                        )
                    val values = MapValues()
                    values.apply(LookCodec.writes(look, prefix(o)))
                    val back = read(o, values, scale = 1.2f)
                    val tag = "$o style $style $layout"
                    assertEquals(tag, o, back.overlay)
                    assertEquals(tag, style, back.style)
                    assertEquals(tag, 1, back.hidden)
                    assertEquals(tag, 1.2f, back.scale, 0f)
                    assertEquals(tag, OverlayFont.OUTFIT, back.font)
                    assertEquals(tag, 1.25f, back.fontSize, 0f)
                    assertEquals(tag, layout, back.layout)
                    assertEquals(tag, ClockHours.H12, back.hours)
                    assertEquals(tag, picked.toList(), back.colours.toList())
                }
            }
        }
    }

    @Test
    fun `a default look round-trips to a default look`() {
        for (o in Overlay.entries) {
            val values = MapValues()
            val style = OverlayCatalogue.defaultStyle(o)
            val look = OverlayLook(o, style, 0, 1f)
            values.apply(LookCodec.writes(look, prefix(o)))
            val back = read(o, values)
            assertEquals(style, back.style)
            assertEquals(OverlayFont.LATO, back.font)
            assertEquals(1f, back.fontSize, 0f)
            assertEquals(look.layout, back.layout)
            assertEquals(ClockHours.H24, back.hours)
            assertTrue(back.colours.all { it == 0 })
        }
    }

    @Test
    fun `a widget prefix keeps its keys apart from the surface`() {
        val values = MapValues()
        val look = OverlayLook(Overlay.AI, 3, 0, 1f, font = OverlayFont.INTER)
        values.apply(LookCodec.writes(look, "w.7."))
        assertTrue(values.map.keys.all { it.startsWith("w.7.") })
        assertEquals(OverlayFont.INTER, LookCodec.read(Overlay.AI, "w.7.", 1f, values).font)
        assertEquals(OverlayFont.LATO, read(Overlay.AI, values).font)
    }
}
