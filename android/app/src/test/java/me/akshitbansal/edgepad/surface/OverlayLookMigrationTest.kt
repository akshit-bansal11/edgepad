package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayLookMigrationTest {
    /** One row of the plan's migration table: what old stored index [old] becomes. [hours] null = phone setting. */
    private class Row(
        val old: Int,
        val style: Int,
        val layout: OverlayLayout,
        val hours: Int? = null,
        val fontSize: Float? = null,
        val accent: List<String> = emptyList(),
    )

    private val st = OverlayLayout.STACKED
    private val ln = OverlayLayout.ONE_LINE

    private val tables: Map<Overlay, List<Row>> =
        mapOf(
            Overlay.CLOCK to
                listOf(
                    Row(0, 0, st),
                    Row(1, 0, ln),
                    Row(2, 0, st, fontSize = 1.4f),
                    Row(3, 1, st),
                    Row(4, 2, st, hours = 24),
                    Row(5, 0, st, accent = listOf("time", "day", "date")),
                    Row(6, 3, ln),
                    Row(7, 4, ln),
                    Row(8, 5, st),
                    Row(9, 6, st),
                    Row(10, 0, st, hours = 12),
                    Row(11, 7, ln),
                ),
            Overlay.STATS to
                listOf(
                    Row(0, 0, ln),
                    Row(1, 1, st),
                    Row(2, 2, ln),
                    Row(3, 3, ln),
                    Row(4, 1, ln),
                    Row(5, 4, st),
                    Row(6, 3, st),
                    Row(7, 5, ln),
                    Row(8, 6, st),
                    Row(9, 7, st),
                    Row(10, 0, ln, accent = listOf("cpu", "gpu", "ram", "vram")),
                    Row(11, 8, ln),
                ),
            Overlay.NETWORK to
                listOf(
                    Row(0, 9, ln),
                    Row(1, 3, ln),
                    Row(2, 10, st),
                    Row(3, 9, st),
                    Row(4, 11, st),
                    Row(5, 12, ln),
                    Row(6, 1, st),
                    Row(7, 13, ln),
                    Row(8, 14, st),
                    Row(9, 15, ln),
                ),
            Overlay.NOW_PLAYING to
                listOf(
                    Row(0, 0, st),
                    Row(1, 0, ln),
                    Row(2, 1, ln),
                    Row(3, 2, st),
                    Row(4, 3, st),
                    Row(5, 4, ln),
                    Row(6, 5, ln),
                    Row(7, 6, ln),
                    Row(8, 1, st),
                    Row(9, 7, st),
                ),
            Overlay.TRANSPORT to
                listOf(
                    Row(0, 0, ln),
                    Row(1, 1, ln),
                    Row(2, 2, ln),
                    Row(3, 2, st),
                    Row(4, 3, ln),
                    Row(5, 4, ln),
                    Row(6, 5, ln),
                    Row(7, 6, ln),
                    Row(8, 7, ln),
                    Row(9, 8, ln),
                ),
            Overlay.AI to
                listOf(
                    Row(0, 0, st),
                    Row(1, 1, st),
                    Row(2, 2, ln),
                    Row(3, 3, ln),
                    Row(4, 4, st),
                    Row(5, 5, st),
                    Row(6, 1, ln),
                    Row(7, 6, st),
                    Row(8, 7, st),
                    Row(9, 8, st),
                ),
        )

    private fun key(
        o: Overlay,
        name: String,
    ) = "overlay.${o.name}.$name"

    private fun plan(
        store: Map<String, Any?>,
        is24h: Boolean = true,
    ): Map<String, Any?> =
        OverlayLookMigration.plan(
            has = store::containsKey,
            int = { k, d -> store[k] as? Int ?: d },
            is24h = is24h,
        )

    private fun apply(
        store: MutableMap<String, Any?>,
        writes: Map<String, Any?>,
    ) {
        for ((k, v) in writes) if (v == null) store.remove(k) else store[k] = v
    }

    /** Only [o] has a stored style, [old]; what the migration writes for it. */
    private fun migrate(
        o: Overlay,
        old: Int,
        is24h: Boolean,
    ): Map<String, Any?> = plan(mapOf(key(o, "style") to old), is24h)

    @Test
    fun `the tables cover every old style of every overlay`() {
        assertEquals(12, tables.getValue(Overlay.CLOCK).size)
        assertEquals(12, tables.getValue(Overlay.STATS).size)
        assertEquals(10, tables.getValue(Overlay.NETWORK).size)
        assertEquals(10, tables.getValue(Overlay.NOW_PLAYING).size)
        assertEquals(10, tables.getValue(Overlay.TRANSPORT).size)
        assertEquals(10, tables.getValue(Overlay.AI).size)
    }

    @Test
    fun `every old index of every overlay maps as the plan says`() {
        for ((o, rows) in tables) {
            for (row in rows) {
                for (is24h in listOf(true, false)) {
                    val out = migrate(o, row.old, is24h)
                    val tag = "$o old ${row.old} is24h $is24h"
                    assertEquals(tag, row.style, out[key(o, "style")])
                    assertEquals(tag, row.layout.ordinal, out[key(o, "layout")])
                    assertEquals(tag, true, out[OverlayLookMigration.FLAG])
                    assertEquals(tag, row.fontSize, out[key(o, "fontSize")])
                    val hours =
                        if (o != Overlay.CLOCK) null else row.hours ?: if (is24h) 24 else 12
                    assertEquals(tag, hours, out[key(o, "hours")])
                    val colours = out.keys.filter { it.startsWith(key(o, "col.")) }.toSet()
                    assertEquals(tag, row.accent.map { key(o, "col.$it") }.toSet(), colours)
                    for (c in colours) assertEquals(tag, ACCENT_TOKEN, out[c])
                }
            }
        }
    }

    @Test
    fun `every new style is inside the new list`() {
        for ((o, rows) in tables) {
            for (row in rows) assertTrue("$o ${row.old}", row.style < OverlayCatalogue.count(o))
        }
    }

    @Test
    fun `an old index outside the list behaves as old 0`() {
        for ((o, rows) in tables) {
            val first = rows.first()
            for (bad in listOf(-1, rows.size, 99)) {
                val out = migrate(o, bad, true)
                assertEquals("$o $bad", first.style, out[key(o, "style")])
                assertEquals("$o $bad", first.layout.ordinal, out[key(o, "layout")])
            }
        }
    }

    @Test
    fun `digital rows follow the phone's hours except hours over minutes and 12-hour`() {
        assertEquals(12, migrate(Overlay.CLOCK, 0, false)[key(Overlay.CLOCK, "hours")])
        assertEquals(12, migrate(Overlay.CLOCK, 1, false)[key(Overlay.CLOCK, "hours")])
        assertEquals(24, migrate(Overlay.CLOCK, 4, false)[key(Overlay.CLOCK, "hours")])
        assertEquals(12, migrate(Overlay.CLOCK, 10, true)[key(Overlay.CLOCK, "hours")])
        assertEquals(24, migrate(Overlay.CLOCK, 0, true)[key(Overlay.CLOCK, "hours")])
    }

    @Test
    fun `absent keys write only the flag on a 24 hour phone`() {
        assertEquals(mapOf<String, Any?>(OverlayLookMigration.FLAG to true), plan(emptyMap(), is24h = true))
    }

    @Test
    fun `absent keys on a 12 hour phone write the flag and clock hours 12`() {
        val out = plan(emptyMap(), is24h = false)
        assertEquals(
            mapOf<String, Any?>(OverlayLookMigration.FLAG to true, key(Overlay.CLOCK, "hours") to 12),
            out,
        )
    }

    @Test
    fun `a stored clock hours key is not overwritten when no style is stored`() {
        val out = plan(mapOf(key(Overlay.CLOCK, "hours") to 24), is24h = false)
        assertEquals(mapOf<String, Any?>(OverlayLookMigration.FLAG to true), out)
    }

    @Test
    fun `an overlay with no stored style writes nothing even when others are stored`() {
        val out = plan(mapOf(key(Overlay.STATS, "style") to 5))
        assertFalse(out.keys.any { it.startsWith("overlay.NETWORK.") || it.startsWith("overlay.AI.") })
        assertEquals(4, out[key(Overlay.STATS, "style")])
    }

    @Test
    fun `running twice writes nothing the second time`() {
        val store = HashMap<String, Any?>()
        for (o in Overlay.entries) store[key(o, "style")] = 1
        apply(store, plan(store, is24h = false))
        assertTrue(plan(store, is24h = false).isEmpty())
        assertTrue(plan(store, is24h = true).isEmpty())
    }

    @Test
    fun `hidden and size keys are never written`() {
        val store = HashMap<String, Any?>()
        for (o in Overlay.entries) {
            store[key(o, "style")] = 2
            store[key(o, "hidden")] = 1
        }
        store["widget.CLOCK.scale"] = 1.2f
        store["piece.TRANSPORT.scale"] = 0.8f
        store["landscape.widget.CLOCK.scale"] = 1.1f
        val out = plan(store, is24h = false)
        assertFalse(out.keys.any { it.endsWith(".hidden") || it.endsWith(".scale") })
        assertFalse(out.keys.any { it.startsWith("widget.") || it.startsWith("piece.") || it.startsWith("landscape.") })
    }

    @Test
    fun `nothing is written once the flag is set`() {
        val store = mapOf<String, Any?>(OverlayLookMigration.FLAG to true, key(Overlay.CLOCK, "style") to 5)
        assertTrue(plan(store, is24h = false).isEmpty())
    }

    @Test
    fun `the flag key is overlay looks v2`() {
        assertEquals("overlay.looks.v2", OverlayLookMigration.FLAG)
    }
}
