package me.akshitbansal.edgepad.surface

/**
 * Carries each overlay's stored style from the old style lists to the new ones, so an update looks the same. Pure:
 * the caller hands in preference reads and applies the writes. Hidden parts, sizes and per-piece keys are never read
 * or written, and the style keys are shared by both orientations, so landscape needs nothing.
 */
object OverlayLookMigration {
    const val FLAG = "overlay.looks.v2"

    /** Old clock "Thin and large" is Digital at the largest font size. */
    private const val THIN_AND_LARGE = 1.4f

    /**
     * Where one old style goes. A null [layout] is the new style's own default, written out; a null [hours] on the
     * clock is the phone's setting. [accent] names the colour parts set to [ACCENT_TOKEN].
     */
    private class Mapped(
        val style: Int,
        val layout: OverlayLayout? = null,
        val hours: ClockHours? = null,
        val fontSize: Float? = null,
        val accent: List<String> = emptyList(),
    )

    private val ST = OverlayLayout.STACKED
    private val LN = OverlayLayout.ONE_LINE

    /** Indexed by the old stored style. */
    private val CLOCK =
        arrayOf(
            Mapped(0, ST),
            Mapped(0, LN),
            Mapped(0, ST, fontSize = THIN_AND_LARGE),
            Mapped(1, ST),
            Mapped(2, ST, hours = ClockHours.H24),
            Mapped(0, ST, accent = listOf("time", "day", "date")),
            Mapped(3, LN),
            Mapped(4, LN),
            Mapped(5, ST),
            Mapped(6, ST),
            Mapped(0, ST, hours = ClockHours.H12),
            Mapped(7, LN),
        )

    private val STATS =
        arrayOf(
            Mapped(0),
            Mapped(1, ST),
            Mapped(2),
            Mapped(3, LN),
            Mapped(1, LN),
            Mapped(4),
            Mapped(3, ST),
            Mapped(5),
            Mapped(6),
            Mapped(7),
            Mapped(0, accent = listOf("cpu", "gpu", "ram", "vram")),
            Mapped(8),
        )

    private val NETWORK =
        arrayOf(
            Mapped(9, LN),
            Mapped(3, LN),
            Mapped(10),
            Mapped(9, ST),
            Mapped(11),
            Mapped(12),
            Mapped(1, ST),
            Mapped(13),
            Mapped(14),
            Mapped(15),
        )

    private val NOW_PLAYING =
        arrayOf(
            Mapped(0, ST),
            Mapped(0, LN),
            Mapped(1, LN),
            Mapped(2),
            Mapped(3),
            Mapped(4),
            Mapped(5),
            Mapped(6),
            Mapped(1, ST),
            Mapped(7),
        )

    private val TRANSPORT =
        arrayOf(
            Mapped(0),
            Mapped(1),
            Mapped(2, LN),
            Mapped(2, ST),
            Mapped(3),
            Mapped(4),
            Mapped(5),
            Mapped(6),
            Mapped(7),
            Mapped(8),
        )

    private val AI =
        arrayOf(
            Mapped(0),
            Mapped(1, ST),
            Mapped(2),
            Mapped(3),
            Mapped(4),
            Mapped(5),
            Mapped(1, LN),
            Mapped(6),
            Mapped(7),
            Mapped(8),
        )

    private fun table(o: Overlay): Array<Mapped> =
        when (o) {
            Overlay.CLOCK -> CLOCK
            Overlay.STATS -> STATS
            Overlay.NETWORK -> NETWORK
            Overlay.NOW_PLAYING -> NOW_PLAYING
            Overlay.TRANSPORT -> TRANSPORT
            Overlay.AI -> AI
        }

    /**
     * The writes that move every stored old style to its new style, layout and extras, plus [FLAG]; empty once [FLAG]
     * is set. An overlay with no stored style was on old style 0, which is the new default, so it writes nothing,
     * except the clock on a 12 h phone, which writes 12 h hours. An out-of-range old style reads as old 0. A null
     * value means remove the key.
     */
    fun plan(
        has: (String) -> Boolean,
        int: (String, Int) -> Int,
        is24h: Boolean,
    ): Map<String, Any?> {
        if (has(FLAG)) return emptyMap()
        val out = LinkedHashMap<String, Any?>()
        for (o in Overlay.entries) {
            val key = OverlayKeys.style(o)
            if (!has(key)) {
                // Old style 0 followed the phone's hour format; a 12 h phone keeps it.
                val hoursKey = OverlayKeys.hours(o)
                if (o == Overlay.CLOCK && !is24h && !has(hoursKey)) out[hoursKey] = ClockHours.H12.stored
                continue
            }
            val rows = table(o)
            val old = int(key, 0)
            val row = rows[if (old in rows.indices) old else 0]
            out[key] = row.style
            out[OverlayKeys.layout(o)] = (row.layout ?: OverlayCatalogue.defaultLayout(o, row.style)).ordinal
            row.fontSize?.let { out[OverlayKeys.fontSize(o)] = it }
            if (o == Overlay.CLOCK) {
                val hours = row.hours ?: if (is24h) ClockHours.H24 else ClockHours.H12
                out[OverlayKeys.hours(o)] = hours.stored
            }
            for (part in row.accent) out[OverlayKeys.colour(o, part)] = ACCENT_TOKEN
        }
        out[FLAG] = true
        return out
    }
}
