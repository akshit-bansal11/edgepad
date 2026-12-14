package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.OPAQUE
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.ThemeColours

/** One style of an overlay: its spec [id] and the layout the style starts in. */
class StyleDef(
    val id: String,
    val defaultLayout: OverlayLayout,
)

/**
 * One colour an overlay lets the owner pick. [key] is the stored suffix, [defaultRgb] (0xFFRRGGBB) only the picker's
 * starting swatch, and [alpha] (0..255) the transparency a picked colour keeps.
 */
class PartColour(
    val key: String,
    val nameRes: Int,
    val defaultRgb: Int,
    val alpha: Int,
)

/** Every style and colour of every overlay. Append-only: the index of a style is what is stored. Pure. */
object OverlayCatalogue {
    private const val STATS_NETWORK_DEFAULT = 9

    private val ST = OverlayLayout.STACKED
    private val LN = OverlayLayout.ONE_LINE

    private val CLOCK =
        listOf(
            StyleDef("k1", ST),
            StyleDef("k2", ST),
            StyleDef("k3", ST),
            StyleDef("k4", LN),
            StyleDef("k5", LN),
            StyleDef("k6", ST),
            StyleDef("k7", ST),
            StyleDef("k8", LN),
            StyleDef("x1", ST),
            StyleDef("x2", ST),
            StyleDef("x3", ST),
        )

    private val STATS_NETWORK =
        listOf(
            StyleDef("u1", LN),
            StyleDef("u2", ST),
            StyleDef("u3", LN),
            StyleDef("u4", ST),
            StyleDef("u5", ST),
            StyleDef("u6", LN),
            StyleDef("u7", ST),
            StyleDef("u8", ST),
            StyleDef("u9", LN),
            StyleDef("u10", LN),
            StyleDef("u11", ST),
            StyleDef("u12", ST),
            StyleDef("u13", LN),
            StyleDef("u14", LN),
            StyleDef("u15", ST),
            StyleDef("u16", LN),
            StyleDef("x1", LN),
            StyleDef("x2", LN),
            StyleDef("x3", ST),
            StyleDef("x4", LN),
            StyleDef("x5", ST),
        )

    private val NOW_PLAYING =
        listOf(
            StyleDef("p1", ST),
            StyleDef("p2", LN),
            StyleDef("p3", ST),
            StyleDef("p4", ST),
            StyleDef("p5", LN),
            StyleDef("p6", LN),
            StyleDef("p7", LN),
            StyleDef("p8", ST),
            StyleDef("x1", LN),
            StyleDef("x2", LN),
            StyleDef("x3", ST),
        )

    private val TRANSPORT =
        listOf("m1", "m2", "m3", "m5", "m6", "m7", "m8", "m9", "m10", "x1", "x2", "x3", "x4")
            .map { StyleDef(it, LN) }

    private val AI =
        listOf(
            StyleDef("a1", ST),
            StyleDef("a2", ST),
            StyleDef("a3", LN),
            StyleDef("a4", LN),
            StyleDef("a5", ST),
            StyleDef("a6", ST),
            StyleDef("a8", ST),
            StyleDef("a9", ST),
            StyleDef("a10", ST),
            StyleDef("x1", LN),
            StyleDef("x2", LN),
            StyleDef("x4", ST),
        )

    private val CLOCK_COLOURS =
        listOf(
            PartColour("time", R.string.ocol_time, ThemeColours.DARK_INK, 0xB4),
            PartColour("day", R.string.part_day, ThemeColours.DARK_INK, 0x99),
            PartColour("date", R.string.part_date, ThemeColours.DARK_INK, 0x99),
            PartColour("accent", R.string.ocol_accent, ThemeColours.DARK_ACCENT, 0xB4),
        )

    private val STATS_COLOURS =
        listOf(
            PartColour("cpu", R.string.sys_cpu, OPAQUE or 0x4CC26A, 0xCC),
            PartColour("gpu", R.string.sys_gpu, OPAQUE or 0xFF8A8A, 0xCC),
            PartColour("ram", R.string.stat_ram, ThemeColours.DARK_ACCENT, 0xCC),
            PartColour("vram", R.string.sys_vram, OPAQUE or 0xF29D38, 0xCC),
        )

    private val NETWORK_COLOURS =
        listOf(
            PartColour("down", R.string.sys_down, OPAQUE or 0x4FD1C5, 0xCC),
            PartColour("up", R.string.sys_up, OPAQUE or 0xE0A030, 0xCC),
        )

    private val NOW_PLAYING_COLOURS =
        listOf(
            PartColour("title", R.string.ocol_title, ThemeColours.DARK_INK, 0xFF),
            PartColour("app", R.string.part_app_line, ThemeColours.DARK_INK, 0xBD),
            PartColour("accent", R.string.ocol_accent, ThemeColours.DARK_ACCENT, 0xFF),
            PartColour("panel", R.string.ocol_panel, ThemeColours.DARK_INK, 0x40),
        )

    private val TRANSPORT_COLOURS =
        listOf(
            PartColour("play", R.string.ocol_play_button, ThemeColours.DARK_ACCENT, 0xFF),
            PartColour("playicon", R.string.ocol_play_icon, ThemeColours.DARK_ON_ACCENT, 0xFF),
            PartColour("icons", R.string.ocol_icons, ThemeColours.DARK_INK, 0xFF),
            PartColour("frames", R.string.ocol_frames, ThemeColours.DARK_INK, 0x40),
        )

    private val AI_COLOURS =
        listOf(
            PartColour("meter", R.string.ocol_meter, ThemeColours.DARK_ACCENT, 0xB4),
            PartColour("pct", R.string.ocol_percent, ThemeColours.DARK_INK, 0xB4),
            PartColour("labels", R.string.ocol_labels, ThemeColours.DARK_INK, 0x99),
            PartColour("codex", R.string.ocol_second_agent, OPAQUE or 0xE0A030, 0xFF),
        )

    fun styles(o: Overlay): List<StyleDef> =
        when (o) {
            Overlay.CLOCK -> CLOCK
            Overlay.STATS, Overlay.NETWORK -> STATS_NETWORK
            Overlay.NOW_PLAYING -> NOW_PLAYING
            Overlay.TRANSPORT -> TRANSPORT
            Overlay.AI -> AI
        }

    fun count(o: Overlay): Int = styles(o).size

    /** The style an untouched install shows: the first, except Network, which starts at Arrow boxes. */
    fun defaultStyle(o: Overlay): Int = if (o == Overlay.NETWORK) STATS_NETWORK_DEFAULT else 0

    /** The layout [style] of [o] starts in; an out-of-range [style] reads as the first. */
    fun defaultLayout(
        o: Overlay,
        style: Int,
    ): OverlayLayout = styles(o).let { it[if (style in it.indices) style else 0].defaultLayout }

    fun colours(o: Overlay): List<PartColour> =
        when (o) {
            Overlay.CLOCK -> CLOCK_COLOURS
            Overlay.STATS -> STATS_COLOURS
            Overlay.NETWORK -> NETWORK_COLOURS
            Overlay.NOW_PLAYING -> NOW_PLAYING_COLOURS
            Overlay.TRANSPORT -> TRANSPORT_COLOURS
            Overlay.AI -> AI_COLOURS
        }
}
